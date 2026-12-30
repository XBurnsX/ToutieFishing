package com.toutie.fishing.feature.profile.data

import com.toutie.fishing.core.firebase.auth.data.dto.SignedInResponse
import com.toutie.fishing.feature.profile.domain.model.UserData

internal fun SignedInResponse.toUserData() =
    UserData(
        userId = userId,
        userName = userName,
        email = email,
        profilePictureUrl = profilePictureUrl,
    )
