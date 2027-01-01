package com.toutie.fishing.core.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "logbooks")
data class LogbookEntity(
    @PrimaryKey val id: String,
    val jenisIkan: String?,
    val jumlahIkan: Int?,
    val waktuMillis: Long?,
    val tempatPenangkapan: String?,
    val fotoIkan: String?,
    val beratIkan: Double?,
    val panjangIkan: Double?,
    val umpan: String?,
    val dilepaskan: Boolean?,
    val catatan: String?,
    /** Météo relevée à l'enregistrement de la prise (vide/null si prise ancienne ou saisie rétroactive). */
    @androidx.room.ColumnInfo(defaultValue = "") val sky: String = "",
    val tempC: Double? = null,
    val windKmh: Double? = null,
    val pressureHpa: Double? = null,
)

@Entity(tableName = "maps")
data class MapEntity(
    @PrimaryKey val id: String,
    val logbookId: String?,
    val placeName: String?,
    val lat: Double?,
    val lon: Double?,
)

@Entity(tableName = "equipment")
data class EquipmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val subcategory: String,
    val brand: String,
    val name: String,
    val color: String,
    val depth: String,
    val weightG: Double?,
    val photoPath: String?,
    val conditions: String,
    val species: String,
    val notes: String,
    @androidx.room.ColumnInfo(defaultValue = "") val advice: String = "",
    @androidx.room.ColumnInfo(defaultValue = "") val specs: String = "",
    val favorite: Boolean,
    val createdAt: Long,
    /** Exemplaires possédés. À 0, l'article reste visible (à racheter) mais n'est plus utilisable. */
    @androidx.room.ColumnInfo(defaultValue = "1") val quantity: Int = 1,
    /** Exemplaires perdus en pêche, au total. */
    @androidx.room.ColumnInfo(defaultValue = "0") val lostCount: Int = 0,
    /** Retiré du coffre mais gardé pour que l'historique (stats, prises) reste lisible. */
    @androidx.room.ColumnInfo(defaultValue = "0") val archived: Boolean = false,
)

@Entity(tableName = "spots")
data class SpotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val waterType: String,
    val lat: Double,
    val lng: Double,
    val notes: String,
    val createdAt: Long,
    @androidx.room.ColumnInfo(defaultValue = "") val species: String = "",
    @androidx.room.ColumnInfo(defaultValue = "") val current: String = "",
    @androidx.room.ColumnInfo(defaultValue = "") val clarity: String = "",
    @androidx.room.ColumnInfo(defaultValue = "") val photos: String = "",
    @androidx.room.ColumnInfo(defaultValue = "") val analysis: String = "",
    @androidx.room.ColumnInfo(defaultValue = "") val width: String = "",
    @androidx.room.ColumnInfo(defaultValue = "") val structure: String = "",
    @androidx.room.ColumnInfo(defaultValue = "0") val favorite: Boolean = false,
)

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val spotId: Long?,
    val spotName: String,
    val rodId: Long?,
    val species: String,
    val startedAt: Long,
    val endedAt: Long?,
    val pausedTotalMs: Long,
    val pausedAt: Long?,
    val currentLureId: Long?,
    @androidx.room.ColumnInfo(defaultValue = "") val sky: String = "",
    val tempC: Double? = null,
    val windKmh: Double? = null,
    val pressureHpa: Double? = null,
    /** Score de pêche annoncé au départ (0 à 100), gardé pour le comparer au rendement réel. */
    val startScore: Int? = null,
    /** Points par facteur au départ: lumière,vent,pluie,pression,eau. */
    @androidx.room.ColumnInfo(defaultValue = "") val startScoreParts: String = "",
    /** Courant et clarté choisis par le pêcheur avant de partir ("" = il n'a rien changé: on prend la fiche du spot). */
    @androidx.room.ColumnInfo(defaultValue = "") val chosenCurrent: String = "",
    @androidx.room.ColumnInfo(defaultValue = "") val chosenClarity: String = "",
    /** Courant et clarté observés par le pêcheur PENDANT la session ("" = pas corrigés). */
    @androidx.room.ColumnInfo(defaultValue = "") val obsCurrent: String = "",
    @androidx.room.ColumnInfo(defaultValue = "") val obsClarity: String = "",
)

@Entity(tableName = "session_catches")
data class SessionCatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val at: Long,
    val species: String,
    val lureId: Long?,
    val lengthCm: Double? = null,
    val weightLb: Double? = null,
    val released: Boolean? = null,
    @androidx.room.ColumnInfo(defaultValue = "") val place: String = "",
    @androidx.room.ColumnInfo(defaultValue = "") val note: String = "",
    val lat: Double? = null,
    val lng: Double? = null,
    /** Météo relevée au moment de la prise (vide/null pour les prises d'avant cette version). */
    @androidx.room.ColumnInfo(defaultValue = "") val sky: String = "",
    val tempC: Double? = null,
    val windKmh: Double? = null,
    val pressureHpa: Double? = null,
    /** Chemin de la photo de la prise (vide = pas de photo). */
    @androidx.room.ColumnInfo(defaultValue = "") val photo: String = "",
    /** Prise de quelqu'un d'autre (ex.: mon père): épingle mauve sur la carte seulement, jamais dans les statistiques. */
    @androidx.room.ColumnInfo(defaultValue = "0") val byOther: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "") val otherName: String = "",
    /** Leurre approximatif de l'autre pêcheur (ex.: wobbler blanc et rouge). */
    @androidx.room.ColumnInfo(defaultValue = "") val otherLure: String = "",
)

/** Un leurre perdu en pêche: quand, pendant quelle sortie et à quel spot. */
@Entity(tableName = "lure_losses")
data class LureLossEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val lureId: Long,
    val sessionId: Long,
    val at: Long,
    val spotId: Long?,
    val spotName: String,
)

/** Une pause de session: début et fin réels, pour savoir à quelle heure on pêchait vraiment. */
@Entity(tableName = "session_pauses")
data class SessionPauseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val startedAt: Long,
    val endedAt: Long? = null,
)

@Entity(tableName = "session_lure_uses")
data class SessionLureUseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val lureId: Long,
    val startedAt: Long,
    val pausedMs: Long = 0,
    /** Fin d'utilisation du leurre avant le prochain changement (ex.: leurre perdu). */
    val endedAt: Long? = null,
    /** Position du leurre dans les suggestions au moment du choix (1 = première), 0 = pas suggéré, null = inconnu (avant cette version). */
    val suggestedRank: Int? = null,
)
