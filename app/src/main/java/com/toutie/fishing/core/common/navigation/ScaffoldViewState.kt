package com.toutie.fishing.core.common.navigation

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable

@Immutable
data class ScaffoldViewState(
    val topAppBarTitle: String? = null,
    @DrawableRes val navigationIcon: Int? = null,
    val onBackClick: (() -> Unit)? = null,
    val onActionClick: (() -> Unit)? = null,
    /** Petit texte à droite de la barre du haut (ville sur l'accueil). */
    val topAppBarTrailingText: String? = null,
    /** Affiche une épingle devant le texte de droite (ville). */
    val topAppBarTrailingPin: Boolean = false,
)
