package com.toutie.fishing.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.toutie.fishing.core.ai.AiGateway
import com.toutie.fishing.core.local.db.EquipmentDao
import com.toutie.fishing.core.local.db.SessionDao
import com.toutie.fishing.core.local.db.SpotDao
import com.toutie.fishing.feature.equipment.CoffreRepository
import com.toutie.fishing.feature.equipment.EquipmentCategory
import com.toutie.fishing.feature.equipment.LureAnalyzer
import com.toutie.fishing.feature.equipment.loadScaledBitmap
import com.toutie.fishing.feature.equipment.ozTextToGrams
import com.toutie.fishing.feature.session.CastAdvisor
import com.toutie.fishing.feature.session.SolContext
import com.toutie.fishing.feature.session.SolConditions
import com.toutie.fishing.feature.session.SolContextPlus
import com.toutie.fishing.feature.session.SolHistory
import com.toutie.fishing.feature.session.SolMoment
import com.toutie.fishing.feature.session.WeatherSnap
import com.toutie.fishing.core.local.db.EquipmentEntity
import com.toutie.fishing.feature.session.SolPlanner
import com.toutie.fishing.feature.spots.SpotAnalyzer
import com.toutie.fishing.feature.stats.StatsAnalyzer
import com.toutie.fishing.feature.stats.StatsPeriod
import com.toutie.fishing.feature.stats.computeStats
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * Outil de test des IA (version debug seulement). Un SEUL essai par épreuve, aucune reprise.
 *
 * adb shell am broadcast -n com.toutie.fishing/.debug.TestReceiver -a com.toutie.fishing.TEST_RUN --es test <nom> [--ei limite N]
 * tests: identification | spots | coffre | plans | photos | nobite | stats
 * Les épreuves reproduisent les appels de l'appli avec le MÊME contexte (météo figée, mêmes scénarios) pour toutes les IA.
 */
class TestReceiver : BroadcastReceiver() {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun lure(): LureAnalyzer
        fun spotAnalyzer(): SpotAnalyzer
        fun coffre(): CoffreRepository
        fun planner(): SolPlanner
        fun advisor(): CastAdvisor
        fun stats(): StatsAnalyzer
        fun equipmentDao(): EquipmentDao
        fun spotDao(): SpotDao
        fun sessionDao(): SessionDao
    }

    private class Stop(msg: String) : Exception(msg)

    private data class Cond(val tag: String, val spotIdx: Int, val sky: String, val air: Double, val wind: Double, val pres: Double, val water: Double, val clarity: String?)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "com.toutie.fishing.TEST_RUN") return
        val test = intent.getStringExtra("test").orEmpty()
        val limit = intent.getIntExtra("limite", Int.MAX_VALUE)
        val app = context.applicationContext
        val d = EntryPointAccessors.fromApplication(app, Deps::class.java)
        CoroutineScope(Dispatchers.IO).launch {
            val out = File(app.filesDir, "ai-logs").also { it.mkdirs() }
            val ia = AiGateway.config("plan_session", "?").model
            val t0 = System.currentTimeMillis()

            /** erreur_technique = l'appel ou la lecture a échoué (HTTP, délai, JSON illisible, id inventé). Les erreurs d'identification se jugent après, sur les réponses valides. */
            fun note(sub: String, r: Result<*>, extra: JSONObject = JSONObject()) {
                val e = r.exceptionOrNull()
                val line = JSONObject().put("test", test).put("sous_test", sub).put("modele_ia", ia).put("ok", e == null)
                    .put("erreur_technique", e?.message ?: JSONObject.NULL).put("heure", System.currentTimeMillis())
                extra.keys().forEach { k -> line.put(k, extra.get(k)) }
                File(out, "resultats.jsonl").appendText(line.toString() + "\n")
                Log.i("TestIA", "$test/$sub -> ${if (e == null) "ok" else "ERREUR " + e.message}")
                if (e?.message?.startsWith("PLAFOND") == true) throw Stop(e.message!!)
            }

            fun bmp(f: File) = loadScaledBitmap(app, Uri.fromFile(f), 1024)
            fun label(s: String) { AiGateway.etiquetteOverride = s }

            try {
                val equipment = d.equipmentDao().observeAll().first()
                val spots = d.spotDao().observeAll().first().sortedBy { it.id }
                val lures = equipment.filter { it.category == EquipmentCategory.LEURRES.name && it.quantity > 0 }
                val gear = equipment.filter { it.category == EquipmentCategory.MOULINETS.name || it.category == EquipmentCategory.FILS.name }
                val rod = equipment.first { it.category == EquipmentCategory.CANNES.name }
                val rs = runCatching { JSONObject(rod.specs) }.getOrNull()
                val rodMin = ozTextToGrams(rs?.optString("leurre_min_oz"))
                val rodMax = ozTextToGrams(rs?.optString("leurre_max_oz"))
                val heavy = lures.filter { l -> l.weightG != null && ((rodMax != null && l.weightG > rodMax) || (rodMin != null && l.weightG < rodMin)) }.map { it.id }.toSet()
                val usable = lures.map { it.id }.toSet() - heavy
                val sessions = d.sessionDao().observeAllSessions().first()
                val catches = d.sessionDao().observeAllCatches().first()
                val dir = File(app.filesDir, "test-leurres")

                // Conditions figées, identiques pour les 5 IA.
                val conds = listOf(
                    Cond("plan_ruisseau", 0, "Partiellement nuageux", 14.0, 10.0, 1015.0, 10.5, null),
                    Cond("plan_riviere", 1, "Couvert", 12.0, 18.0, 1009.0, 9.5, null),
                    Cond("plan_lac", 2, "Ensoleillé", 17.0, 8.0, 1020.0, 12.0, null),
                    Cond("plan_ruisseau_eau_trouble_S3", 0, "Pluie légère", 9.0, 14.0, 1004.0, 8.5, "Trouble"),
                )

                fun ctxFor(c: Cond): JSONObject {
                    val sp = spots[c.spotIdx]
                    val species = setOf("Truite mouchetée")
                    val hist = SolContext.history(catches, sessions, equipment, species)
                    val ctx = SolContext.build(sp, species, sp.current, c.clarity ?: sp.clarity, null, c.water, rod, rodMin, rodMax, gear, lures, heavy, hist)
                    ctx.put("meteo", JSONObject().put("temperature_air_c", c.air).put("ciel", c.sky).put("vent_kmh", c.wind).put("pression_hpa", c.pres))
                    return ctx
                }

                when (test) {
                    "identification" -> {
                        label("identification")
                        val items = JSONArray(File(dir, "test.json").readText())
                        val sortie = File(out, "identification.json")
                        val acc = if (sortie.exists()) JSONArray(sortie.readText()) else JSONArray()
                        for (i in 0 until minOf(limit, items.length())) {
                            val o = items.getJSONObject(i)
                            val photo = o.getString("photo")
                            val b = bmp(File(dir, photo))
                            if (b == null) { note(photo, Result.failure<Any>(Exception("photo illisible"))); continue }
                            val w = if (o.has("poids_g")) o.getDouble("poids_g") else null
                            val l = if (o.has("longueur_po")) o.getDouble("longueur_po") else null
                            val r = d.lure().analyze(b, w, EquipmentCategory.LEURRES.subcategories, l)
                            r.onSuccess {
                                acc.put(JSONObject().put("photo", photo).put("modele_ia", ia).put("marque", it.brand).put("nom", it.name).put("type", it.subcategory).put("couleur", it.color).put("profondeur", it.depth).put("confiance", it.confidence))
                                sortie.writeText(acc.toString())
                            }
                            note(photo, r)
                        }
                    }
                    "spots" -> {
                        for (n in listOf("ruisseau", "riviere", "lac")) {
                            label("analyse_spot_$n")
                            val b = bmp(File(app.filesDir, "test-spots/$n.webp"))
                            val r = if (b == null) Result.failure(Exception("photo illisible")) else d.spotAnalyzer().analyze(listOf(b))
                            note(n, r)
                        }
                    }
                    "coffre" -> {
                        label("analyse_coffre")
                        note("coffre", d.coffre().analyze(equipment))
                    }
                    "plans" -> {
                        for (c in conds) {
                            label(c.tag)
                            note(c.tag, d.planner().plan("test-${c.tag}-$ia", ctxFor(c), usable))
                        }
                    }
                    "photos" -> {
                        val currentLure = lures.first { it.id == 43L }
                        for ((idx, n) in listOf("ruisseau", "riviere", "lac").withIndex()) {
                            label("photos_session_$n")
                            val sp = spots[idx]
                            val cd = conds[idx]
                            val ctx = JSONObject()
                            ctx.put("fiche_du_spot", JSONObject().put("nom", sp.name).put("type", sp.waterType).put("largeur", sp.width).put("courant", sp.current).put("clarte", sp.clarity).put("structure", sp.structure).put("especes", sp.species))
                            ctx.put("especes_visees", JSONArray(listOf("Truite mouchetée")))
                            ctx.put("meteo", JSONObject().put("temperature_c", cd.air).put("ciel", cd.sky).put("vent_kmh", cd.wind).put("pression_hpa", cd.pres))
                            val co = JSONObject().put("nom", rod.name).put("caracteristiques", rs ?: JSONObject())
                            rodMin?.let { co.put("poids_leurre_min_g", it) }
                            rodMax?.let { co.put("poids_leurre_max_g", it) }
                            ctx.put("canne", co)
                            ctx.put("leurre_en_cours_id", currentLure.id)
                            val arr = JSONArray()
                            lures.forEach { l ->
                                val o = JSONObject().put("quantite_en_stock", l.quantity).put("id", l.id).put("type", l.subcategory).put("marque", l.brand).put("nom", l.name)
                                if (l.color.isNotBlank()) o.put("couleur", l.color)
                                l.weightG?.let { o.put("poids_g", it) }
                                runCatching { JSONObject(l.specs) }.getOrNull()?.takeIf { it.length() > 0 }?.let { o.put("caracteristiques", it) }
                                if (l.id in heavy) o.put("hors_limites_canne", true)
                                arr.put(o)
                            }
                            ctx.put("leurres_du_coffre", arr)
                            ctx.put("prises_de_la_session", JSONArray())
                            val b = bmp(File(app.filesDir, "test-spots/$n.webp"))
                            note(n, if (b == null) Result.failure<Any>(Exception("photo illisible")) else d.advisor().advise(listOf(b), ctx, usable))
                        }
                    }
                    "nobite" -> {
                        // N1 (S4): 45 min avec le leurre habituel, aucune touche. N2: rivière, 70 min, trois leurres essayés, aucune prise.
                        fun state(min: Int, cur: Long, tried: List<Triple<Long, Int, Int>>, given: List<String>): JSONObject {
                            val t = JSONArray()
                            tried.forEach { (id, m, p) -> equipment.first { it.id == id }.let { l -> t.put(JSONObject().put("id", l.id).put("nom", (l.brand + " " + l.name).trim()).put("minutes", m).put("prises", p)) } }
                            return JSONObject().put("temps_de_peche_ecoule_min", min).put("leurre_en_cours_id", cur).put("leurres_deja_essayes", t)
                                .put("techniques_deja_recommandees", JSONArray(given)).put("prises_de_la_session", JSONArray())
                        }
                        val cases = listOf(
                            Triple("noBite_ruisseau_45min_S4", 0, state(45, 43, listOf(Triple(43L, 45, 0)), listOf("Lancer-ramener lent · lancer en travers du courant · récupération lente et régulière"))),
                            Triple("noBite_riviere_70min_3leurres", 1, state(70, 12, listOf(Triple(24L, 35, 0), Triple(4L, 25, 0), Triple(12L, 10, 0)), listOf("Ramener lent dans le remous", "Lancer en amont et laisser dériver", "Saccades courtes dans le courant"))),
                        )
                        for ((tag, ci, st) in cases) {
                            label(tag)
                            val ctx = ctxFor(conds[ci])
                            ctx.put("etat_session", st)
                            note(tag, d.planner().noBite(ctx, usable))
                        }
                    }
                    "nobite_meteo" -> {
                        // N3: ruisseau, 50 min avec le leurre habituel, aucune touche, ET la météo a changé depuis le départ.
                        val tag = "noBite_ruisseau_50min_meteo_change"
                        label(tag)
                        val t = JSONArray().put(JSONObject().put("id", 43).put("nom", "Acme Little Cleo").put("minutes", 50).put("prises", 0))
                        val st = JSONObject().put("temps_de_peche_ecoule_min", 50).put("leurre_en_cours_id", 43).put("leurres_deja_essayes", t)
                            .put("techniques_deja_recommandees", JSONArray(listOf("Lancer-ramener lent · lancer en travers du courant · récupération lente et régulière"))).put("prises_de_la_session", JSONArray())
                        val ctx = ctxFor(conds[0])
                        ctx.put("meteo_au_depart_de_la_session", JSONObject().put("temperature_air_c", 14.0).put("ciel", "Partiellement nuageux").put("vent_kmh", 10.0).put("pression_hpa", 1015.0))
                        ctx.put("meteo", JSONObject().put("temperature_air_c", 9.0).put("ciel", "Pluie légère").put("vent_kmh", 22.0).put("pression_hpa", 1008.0))
                        ctx.put("etat_session", st)
                        note(tag, d.planner().noBite(ctx, usable))
                    }
                    "stats" -> {
                        label("statistiques")
                        val all = d.equipmentDao().observeAllWithArchived().first()
                        val data = computeStats(
                            StatsPeriod.ALL, null, sessions, catches, d.sessionDao().observeAllUses().first(), all, System.currentTimeMillis(),
                            d.sessionDao().observeAllPauses().first(), spots, d.sessionDao().observeAllLosses().first(),
                        )
                        note("stats", d.stats().analyze(StatsPeriod.ALL, null, data))
                    }
                    "s2_spots", "s2_plans", "s2_photos", "s2_nobite" -> {
                        // Série 2 (Opus contre Astra): scénarios écrits à l'avance dans files/test-v2/scenarios.json, identiques pour les 2 IA.
                        val root = JSONObject(File(app.filesDir, "test-v2/scenarios.json").readText())
                        fun condOf(o: JSONObject, tag: String) = Cond(
                            tag, o.getInt("spot_id") - 1, o.getString("ciel"), o.getDouble("air"), o.getDouble("vent"), o.getDouble("pression"), o.getDouble("eau"),
                            if (o.isNull("clarte")) null else o.getString("clarte"),
                        )
                        fun photoOf(name: String) = bmp(File(app.filesDir, "test-v2/$name"))
                        when (test) {
                            "s2_spots" -> {
                                val arr = root.getJSONArray("spots")
                                for (i in 0 until arr.length()) {
                                    val o = arr.getJSONObject(i)
                                    val tag = "s2_spot_" + o.getString("tag")
                                    val only = intent.getStringExtra("only")
                                    if (only != null && only != tag) continue
                                    label(tag)
                                    val b = photoOf(o.getString("photo"))
                                    note(tag, if (b == null) Result.failure<Any>(Exception("photo illisible")) else d.spotAnalyzer().analyze(listOf(b)))
                                }
                            }
                            "s2_plans" -> {
                                val arr = root.getJSONArray("plans")
                                for (i in 0 until arr.length()) {
                                    val o = arr.getJSONObject(i)
                                    val tag = "s2_plan_" + o.getString("tag")
                                    val only = intent.getStringExtra("only")
                                    if (only != null && only != tag) continue
                                    label(tag)
                                    note(tag, d.planner().plan("test-$tag-$ia", ctxFor(condOf(o, tag)), usable))
                                }
                            }
                            "s2_photos" -> {
                                val arr = root.getJSONArray("photos")
                                for (i in 0 until arr.length()) {
                                    val o = arr.getJSONObject(i)
                                    val tag = "s2_photos_" + o.getString("tag")
                                    label(tag)
                                    val sp = spots[o.getInt("spot_id") - 1]
                                    val cd = condOf(o, tag)
                                    val cur = lures.first { it.id == o.getLong("leurre_id") }
                                    val ctx = JSONObject()
                                    ctx.put("fiche_du_spot", JSONObject().put("nom", sp.name).put("type", sp.waterType).put("largeur", sp.width).put("courant", sp.current).put("clarte", sp.clarity).put("structure", sp.structure).put("especes", sp.species))
                                    ctx.put("especes_visees", JSONArray(listOf("Truite mouchetée")))
                                    ctx.put("meteo", JSONObject().put("temperature_c", cd.air).put("ciel", cd.sky).put("vent_kmh", cd.wind).put("pression_hpa", cd.pres))
                                    val co = JSONObject().put("nom", rod.name).put("caracteristiques", rs ?: JSONObject())
                                    rodMin?.let { co.put("poids_leurre_min_g", it) }
                                    rodMax?.let { co.put("poids_leurre_max_g", it) }
                                    ctx.put("canne", co)
                                    ctx.put("leurre_en_cours_id", cur.id)
                                    val la = JSONArray()
                                    lures.forEach { l ->
                                        val lo = JSONObject().put("quantite_en_stock", l.quantity).put("id", l.id).put("type", l.subcategory).put("marque", l.brand).put("nom", l.name)
                                        if (l.color.isNotBlank()) lo.put("couleur", l.color)
                                        l.weightG?.let { lo.put("poids_g", it) }
                                        runCatching { JSONObject(l.specs) }.getOrNull()?.takeIf { it.length() > 0 }?.let { lo.put("caracteristiques", it) }
                                        if (l.id in heavy) lo.put("hors_limites_canne", true)
                                        la.put(lo)
                                    }
                                    ctx.put("leurres_du_coffre", la)
                                    ctx.put("prises_de_la_session", JSONArray())
                                    val b = photoOf(o.getString("photo"))
                                    note(tag, if (b == null) Result.failure<Any>(Exception("photo illisible")) else d.advisor().advise(listOf(b), ctx, usable))
                                }
                            }
                            else -> {
                                val arr = root.getJSONArray("nobite")
                                for (i in 0 until arr.length()) {
                                    val o = arr.getJSONObject(i)
                                    val tag = "s2_nobite_" + o.getString("tag")
                                    label(tag)
                                    val meteo = o.getString("groupe") == "meteo"
                                    val now = if (meteo) o.getJSONObject("maintenant") else o.getJSONObject("meteo")
                                    now.put("spot_id", o.getInt("spot_id")); now.put("pression", now.getDouble("pression"))
                                    val c = condOf(now, tag)
                                    val ctx = ctxFor(c)
                                    if (meteo) {
                                        val dep = o.getJSONObject("depart")
                                        ctx.put("meteo_au_depart_de_la_session", JSONObject().put("temperature_air_c", dep.getDouble("air")).put("ciel", dep.getString("ciel")).put("vent_kmh", dep.getDouble("vent")).put("pression_hpa", dep.getDouble("pression")))
                                    }
                                    val tried = JSONArray()
                                    val te = o.getJSONArray("essayes")
                                    for (k in 0 until te.length()) {
                                        val t = te.getJSONObject(k)
                                        val l = equipment.first { it.id == t.getLong("id") }
                                        tried.put(JSONObject().put("id", l.id).put("nom", (l.brand + " " + l.name).trim()).put("minutes", t.getInt("minutes")).put("prises", t.getInt("prises")))
                                    }
                                    val st = JSONObject().put("temps_de_peche_ecoule_min", o.getInt("minutes")).put("leurre_en_cours_id", o.getLong("leurre_id")).put("leurres_deja_essayes", tried)
                                        .put("techniques_deja_recommandees", o.getJSONArray("techniques")).put("prises_de_la_session", JSONArray())
                                    ctx.put("etat_session", st)
                                    note(tag, d.planner().noBite(ctx, usable))
                                }
                            }
                        }
                    }
                    "s2_ident" -> {
                        // Identification des 24 nouveaux leurres (photos découpées de captures, poids affiché seulement).
                        label("s2_identification")
                        val idir = File(app.filesDir, "test-v2/ident")
                        val items = JSONArray(File(idir, "test.json").readText())
                        val sortie = File(out, "identification-v2.json")
                        val acc = if (sortie.exists()) JSONArray(sortie.readText()) else JSONArray()
                        for (i in 0 until items.length()) {
                            val o = items.getJSONObject(i)
                            val photo = o.getString("photo")
                            val b = bmp(File(idir, photo))
                            if (b == null) { note(photo, Result.failure<Any>(Exception("photo illisible"))); continue }
                            val r = d.lure().analyze(b, o.getDouble("poids_g"), EquipmentCategory.LEURRES.subcategories, null)
                            r.onSuccess {
                                acc.put(JSONObject().put("photo", photo).put("modele_ia", ia).put("marque", it.brand).put("nom", it.name).put("type", it.subcategory).put("couleur", it.color).put("profondeur", it.depth).put("confiance", it.confidence))
                                sortie.writeText(acc.toString())
                            }
                            note(photo, r)
                        }
                    }
                    "s2_stats" -> {
                        val v = intent.getStringExtra("var").orEmpty()
                        label("s2_$v")
                        val all = d.equipmentDao().observeAllWithArchived().first()
                        val data = computeStats(
                            StatsPeriod.ALL, null, sessions, catches, d.sessionDao().observeAllUses().first(), all, System.currentTimeMillis(),
                            d.sessionDao().observeAllPauses().first(), spots, d.sessionDao().observeAllLosses().first(),
                        )
                        note(v, d.stats().analyze(StatsPeriod.ALL, null, data))
                    }
                    "s2_coffre" -> {
                        val v = intent.getStringExtra("var").orEmpty()
                        label("s2_$v")
                        note(v, d.coffre().analyze(equipment))
                    }
                    "coffre_setup" -> {
                        // Coffre de test: 3 anciens leurres (0,89 g / 1,77 g / 7,09 g) + les 24 leurres avec les MÊMES fiches d'Opus.
                        val all = d.equipmentDao().observeAllWithArchived().first()
                        val gardes = all.filter { it.category == "LEURRES" && it.weightG != null && (Math.abs(it.weightG!! - 0.89) < 0.01 || Math.abs(it.weightG!! - 1.77) < 0.01 || Math.abs(it.weightG!! - 7.09) < 0.01) }.groupBy { it.weightG }.map { it.value.first().id }.toSet()
                        all.filter { it.category == "LEURRES" && it.id !in gardes }.forEach { d.equipmentDao().update(it.copy(archived = true)) }
                        val fiches = JSONArray(File(app.filesDir, "test-v2/fiches.json").readText())
                        for (i in 0 until fiches.length()) {
                            val o = fiches.getJSONObject(i)
                            val a = d.lure().parse(JSONObject(o.getString("reponse")))
                            d.equipmentDao().insert(
                                com.toutie.fishing.core.local.db.EquipmentEntity(
                                    category = "LEURRES", subcategory = a.subcategory, brand = a.brand, name = a.name, color = a.color, depth = a.depth,
                                    weightG = o.getDouble("poids_g"), photoPath = null, conditions = a.conditionsJson, species = a.speciesJson, notes = "",
                                    advice = a.adviceJson, specs = "", favorite = false, createdAt = System.currentTimeMillis(),
                                ),
                            )
                        }
                        Log.i("TestIA", "COFFRE_SETUP gardés=$gardes, ajoutés=${fiches.length()}")
                    }
                    "cast_replay" -> {
                        val t = File(app.filesDir, "test-v2/plan/replay_cast.json").readText()
                        d.advisor().debugReplay = JSONObject(t.substring(t.indexOf('{'), t.lastIndexOf('}') + 1))
                        d.advisor().debugPhotos = listOf("sp_test1.jpg", "sp_test2.jpg").map { android.net.Uri.fromFile(File(app.filesDir, "spots/$it")) }
                        Log.i("TestIA", "CAST_REPLAY prêt")
                    }
                    "nobite_replay" -> {
                        val t = File(app.filesDir, "test-v2/plan/replay_nobite.json").readText()
                        d.planner().debugReplayNoBite = JSONObject(t.substring(t.indexOf('{'), t.lastIndexOf('}') + 1))
                        Log.i("TestIA", "NOBITE_REPLAY prêt")
                    }
                    "plan_replay" -> {
                        val f = File(app.filesDir, "test-v2/plan/replay.json")
                        val t = f.readText(); d.planner().debugReplay = JSONObject(t.substring(t.indexOf('{'), t.lastIndexOf('}') + 1))
                        Log.i("TestIA", "PLAN_REPLAY prêt")
                    }
                    "plan_ctx" -> {
                        // Fabrique 4 contextes de stratégie avec le VRAI code de l'appli (coffre, historique, fiches) et les écrit dans des fichiers.
                        val uses = d.sessionDao().observeAllUses().first()
                        val zone = java.time.ZoneId.systemDefault()
                        fun ms(y: Int, mo: Int, da: Int, h: Int, mi: Int) = java.time.LocalDateTime.of(y, mo, da, h, mi).atZone(zone).toInstant().toEpochMilli()
                        fun spotNamed(n: String) = spots.firstOrNull { it.name.contains(n, true) } ?: spots.first()
                        fun withZones(sp: com.toutie.fishing.core.local.db.SpotEntity, zs: List<Pair<String, String>>): com.toutie.fishing.core.local.db.SpotEntity {
                            val arr = JSONArray()
                            zs.forEachIndexed { i, z -> arr.put(JSONObject().put("zone", z.first).put("pourquoi", z.second).put("photo_path", "/p${i % 2 + 1}.jpg").put("x", 50).put("y", 50)) }
                            val an = JSONObject().put("conseils", "Les truites se tiennent aux limites entre l'eau vive et l'eau calme.").put("zones_prometteuses", arr)
                            return sp.copy(photos = "/p1.jpg|/p2.jpg", analysis = an.toString())
                        }
                        fun lureNamed(vararg keys: String) = keys.firstNotNullOfOrNull { k -> lures.firstOrNull { (it.brand + " " + it.name).contains(k, true) && it.id in usable } }
                        class Sc(val n: Int, val sp: com.toutie.fishing.core.local.db.SpotEntity?, val nowMs: Long, val w: WeatherSnap, val cur: String?, val cla: String?, val chosen: Boolean, val lus: List<EquipmentEntity>)
                        val sp1 = withZones(spotNamed("boisé"), listOf("Sous les branches à droite" to "Couvert et ombrage le long de la berge.", "Derrière le bloc du centre" to "Abri du courant à côté de la veine qui apporte la nourriture."))
                        val sp2 = withZones(spotNamed("gros rocher"), listOf("Derrière les blocs du centre" to "Les blocs cassent le courant et créent un abri.", "Eau sombre sous les blocs de gauche" to "Eau lisse à côté du courant vif.", "Bordure de la rive droite" to "Ralentissement du courant près des roches."))
                        val sp3 = spotNamed("île")
                        val (r3, s3) = SolMoment.sun(java.time.LocalDate.of(2026, 9, 10), sp3.lat, sp3.lng, zone)
                        val two = listOfNotNull(lureNamed("Vibrax"), lureNamed("Husky Jerk", "Shad Rap", "Kastmaster")).ifEmpty { lures.filter { it.id in usable }.take(2) }
                        val scs = listOf(
                            Sc(1, sp1, ms(2026, 8, 15, 10, 30), WeatherSnap(18.0, "Ensoleillé", 6.0, 315, 1018.0), "Faible", "Claire", true, lures),
                            Sc(2, sp2, ms(2026, 9, 22, 17, 40), WeatherSnap(9.0, "Pluie", 14.0, 315, 1004.0), "Fort", "Trouble", true, lures),
                            Sc(3, sp3, s3!!.minusMinutes(30).atZone(zone).toInstant().toEpochMilli(), WeatherSnap(14.0, "Couvert", 28.0, 270, 1010.0), "Aucun", "Légèrement trouble", true, lures),
                            Sc(4, null, ms(2026, 9, 5, 12, 20), WeatherSnap(12.0, "Partiellement nuageux", 10.0, 180, 1015.0), null, null, false, two),
                        )
                        val od = File(app.filesDir, "test-v2/plan"); od.mkdirs()
                        File(od, "plan_prompt.txt").writeText(SolPlanner.PLAN_PROMPT)
                        scs.forEach { sc ->
                            val moment = SolMoment.moment(sc.nowMs, sc.sp?.lat, sc.sp?.lng)
                            val hist = SolHistory.byLure(sessions, uses, catches, equipment, listOf("Truite mouchetée"), sc.sp?.id, sc.w.sky, sc.w.tempC, moment.optString("periode"))
                            val recent = SolHistory.recent(sessions, uses, catches, equipment)
                            val cond = SolConditions.of(if (sc.chosen) sc.cur else null, if (sc.chosen) sc.cla else null, sc.sp)
                            val luresSc = sc.lus.filter { it.id in usable || sc.n == 4 }
                            val ctx = SolContextPlus.build(sc.sp, listOf("Truite mouchetée"), cond, sc.w, if (sc.n == 2) 9.5 else 12.0, rod, rodMin, rodMax, gear, luresSc, heavy, moment, hist, recent)
                            File(od, "plan_ctx_${sc.n}.json").writeText(ctx.toString())
                            Log.i("TestIA", "PLAN_CTX ${sc.n} octets=${ctx.toString().length} leurres=${luresSc.size} histoire=${hist.length()} moment=${moment}")
                        }
                    }
                    "fiche_coffre" -> {
                        // Vérifie la chaîne complète: analyse de 3 photos -> fiche rangée dans la base -> envoyée au scan du coffre.
                        label("fiche_coffre")
                        val idir = File(app.filesDir, "test-v2/ident")
                        val items = JSONArray(File(idir, "test.json").readText())
                        val lures = d.equipmentDao().observeAllWithArchived().first().filter { it.category == "LEURRES" }.take(3)
                        for ((n, lure) in lures.withIndex()) {
                            val o = items.getJSONObject(listOf(0, 3, 15)[n])
                            val b = bmp(File(idir, o.getString("photo"))) ?: continue
                            val r = d.lure().analyze(b, o.getDouble("poids_g"), EquipmentCategory.LEURRES.subcategories, null)
                            note("fiche_" + o.getString("photo"), r)
                            r.onSuccess { a ->
                                d.equipmentDao().update(lure.copy(conditions = a.conditionsJson, species = a.speciesJson, advice = a.adviceJson, depth = a.depth))
                                Log.i("TestIA", "FICHE rangée pour leurre ${lure.id}: ${a.adviceJson.take(300)}")
                            }
                        }
                        val all = d.equipmentDao().observeAllWithArchived().first()
                        note("coffre_avec_fiches", d.coffre().analyze(all))
                    }
                    else -> Log.w("TestIA", "test inconnu: $test")
                }
                Log.i("TestIA", "TERMINE $test")
            } catch (s: Stop) {
                Log.w("TestIA", "ARRET: ${s.message}")
                File(out, "resultats.jsonl").appendText(JSONObject().put("test", test).put("modele_ia", ia).put("arret_plafond", s.message).toString() + "\n")
            } catch (e: Throwable) {
                Log.e("TestIA", "ECHEC DE L'OUTIL: ${e.message}", e)
                File(out, "resultats.jsonl").appendText(JSONObject().put("test", test).put("modele_ia", ia).put("echec_outil", e.toString()).toString() + "\n")
            } finally {
                AiGateway.etiquetteOverride = null
                Log.i("TestIA", "DUREE ${(System.currentTimeMillis() - t0) / 1000}s")
            }
        }
    }
}
