package com.toutie.fishing.core.firebase.auth.data

import com.toutie.fishing.core.common.util.Resource
import com.toutie.fishing.core.firebase.auth.data.dto.SignOutResponse
import com.toutie.fishing.core.firebase.auth.data.dto.SignedInResponse
import com.toutie.fishing.core.firebase.auth.domain.AuthRepository
import javax.inject.Inject
import javax.inject.Singleton

/** Pas de compte: l'app est utilisée par un seul pêcheur, local. */
@Singleton
class AuthRepositoryImpl @Inject constructor() : AuthRepository {
    private val localUser = SignedInResponse("local", "Pêcheur", null, null)

    override suspend fun signInWithGoogle(token: String): Resource<SignedInResponse> =
        Resource.Success(localUser)

    override suspend fun signInWithFacebook(token: String): Resource<SignedInResponse> =
        Resource.Success(localUser)

    override suspend fun signOut(): Resource<SignOutResponse> =
        Resource.Success(SignOutResponse(true))

    override fun getSignedInUser(): Resource<SignedInResponse> = Resource.Success(localUser)
}
