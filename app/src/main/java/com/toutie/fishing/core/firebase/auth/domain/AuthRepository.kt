package com.toutie.fishing.core.firebase.auth.domain

import com.toutie.fishing.core.common.util.Resource
import com.toutie.fishing.core.firebase.auth.data.dto.SignOutResponse
import com.toutie.fishing.core.firebase.auth.data.dto.SignedInResponse

interface AuthRepository {

    suspend fun signInWithGoogle(token: String): Resource<SignedInResponse>

    suspend fun signInWithFacebook(token: String): Resource<SignedInResponse>

    suspend fun signOut(): Resource<SignOutResponse>

    fun getSignedInUser(): Resource<SignedInResponse>
}
