package com.toutie.fishing.core

import java.util.Locale

/** Unités de pêche du Québec: longueur en pouces, poids en livres. La base garde les longueurs en cm. */
object Units {
    private const val CM_PER_IN = 2.54

    fun inToCm(inches: Double): Double = inches * CM_PER_IN

    private const val LB_PER_KG = 2.20462262

    /** Les anciennes prises (écran du +) gardent leur poids en kg dans la base. */
    fun lbToKg(lb: Double): Double = lb / LB_PER_KG

    fun fmtLbFromKg(kg: Double): String {
        val v = Math.round(kg * LB_PER_KG * 100) / 100.0
        return String.format(Locale.FRENCH, "%.2f", v).trimEnd('0').trimEnd(',') + " lb"
    }

    fun lbField(kg: Double): String = (Math.round(kg * LB_PER_KG * 100) / 100.0).toString().removeSuffix(".0")

    /** Ex.: 31 cm → "12,2 po", 25,4 cm → "10 po". */
    fun fmtIn(cm: Double): String {
        val v = Math.round(cm / CM_PER_IN * 10) / 10.0
        val n = if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.FRENCH, "%.1f", v)
        return "$n po"
    }

    /** Nombre seul (sans unité) pour remplir un champ de saisie en pouces. */
    fun inField(cm: Double): String {
        val v = Math.round(cm / CM_PER_IN * 10) / 10.0
        return if (v % 1.0 == 0.0) v.toInt().toString() else v.toString()
    }
}
