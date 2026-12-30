package com.toutie.fishing.core.firebase.auth.domain.usecase

import com.toutie.fishing.core.firebase.auth.domain.AuthRepository
import javax.inject.Inject

class GetSignedInUser @Inject constructor(private val authRepository: AuthRepository) {

    operator fun invoke() = authRepository.getSignedInUser()
}
