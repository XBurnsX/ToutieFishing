package com.toutie.fishing.core.firebase.firestore.data

import com.toutie.fishing.core.common.util.Resource
import com.toutie.fishing.core.firebase.firestore.domain.UserPlanRepository
import com.toutie.fishing.core.firebase.firestore.domain.model.UserPlan
import com.toutie.fishing.core.local.db.CatchDao
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Pas d'abonnement ni de limite dans ToutieFishing: tout est illimité. */
@Singleton
class UserPlanRepositoryImpl @Inject constructor(private val dao: CatchDao) : UserPlanRepository {
    override suspend fun getUserPlan(): Resource<UserPlan> =
        Resource.Success(UserPlan(isPlus = true))

    override suspend fun updateUserPlan(userPlan: UserPlan): Resource<Boolean> =
        Resource.Success(true)

    override fun getLogbookCountThisMonth(): Flow<Resource<Int>> =
        dao.observeCount().map { Resource.Success(it) }
}
