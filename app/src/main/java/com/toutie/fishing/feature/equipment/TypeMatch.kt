package com.toutie.fishing.feature.equipment

import java.text.Normalizer

/** Forme comparable: sans accents, minuscules, sans pluriel simple ("Poisson nageurs" = "poisson nageur"). */
fun normalizeType(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase()
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()
        .split(' ')
        .filter { it.isNotEmpty() }
        .joinToString(" ") { w -> if (w.length > 3 && (w.endsWith("s") || w.endsWith("x"))) w.dropLast(1) else w }

private fun distance(a: String, b: String): Int {
    val dp = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        var prev = dp[0]
        dp[0] = i
        for (j in 1..b.length) {
            val tmp = dp[j]
            dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
            prev = tmp
        }
    }
    return dp[b.length]
}

/** Retourne le type déjà connu qui correspond (même au pluriel, accent ou faute d'une lettre), sinon le texte nettoyé. */
fun snapType(input: String, known: List<String>): String {
    val clean = input.trim()
    if (clean.isEmpty()) return ""
    val n = normalizeType(clean)
    known.firstOrNull { normalizeType(it) == n }?.let { return it }
    if (n.length >= 6) known.firstOrNull { distance(normalizeType(it), n) <= 1 }?.let { return it }
    return clean.replaceFirstChar { it.uppercase() }
}
