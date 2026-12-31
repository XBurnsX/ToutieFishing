package com.toutie.fishing.core

import java.util.Locale

/** Unités de pêche du Québec: longueur en pouces, poids en livres. La base garde les longueurs en cm. */
object Units {
    private const val CM_PER_IN = 2.54

    fun inToCm(inches: Double): Double = inches * CM_PER_IN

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
