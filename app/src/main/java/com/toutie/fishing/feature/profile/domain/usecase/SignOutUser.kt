package com.toutie.fishing.feature.profile.domain.usecase

import com.toutie.fishing.core.firebase.auth.domain.AuthRepository
import javax.inject.Inject

class SignOutUser @Inject constructor(private val authRepository: AuthRepository) {

    suspend operator fun invoke() = authRepository.signOut()
}
