package com.toutie.fishing.core.firebase.firestore.domain.usecase

import com.toutie.fishing.core.firebase.firestore.domain.UserPlanRepository
import javax.inject.Inject

class GetUserPlan @Inject constructor(private val userPlanRepository: UserPlanRepository) {
    suspend operator fun invoke() = userPlanRepository.getUserPlan()
}
