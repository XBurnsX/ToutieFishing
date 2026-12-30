package com.toutie.fishing.core.firebase.firestore.domain.usecase

import com.toutie.fishing.core.firebase.firestore.domain.FirestoreRepository
import javax.inject.Inject

class GetMaps @Inject constructor(private val firestoreRepository: FirestoreRepository) {
    operator fun invoke() = firestoreRepository.getMap()
}
