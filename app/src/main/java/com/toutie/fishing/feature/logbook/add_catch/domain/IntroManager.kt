package com.toutie.fishing.feature.logbook.add_catch.domain

import kotlinx.coroutines.flow.Flow

interface IntroManager {

    suspend fun saveIntroShown()

    fun readIntroShown(): Flow<Boolean>
}
