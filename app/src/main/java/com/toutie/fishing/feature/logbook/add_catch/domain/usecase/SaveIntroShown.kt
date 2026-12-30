package com.toutie.fishing.feature.logbook.add_catch.domain.usecase

import com.toutie.fishing.feature.logbook.add_catch.domain.IntroManager
import javax.inject.Inject

class SaveIntroShown @Inject constructor(private val introManager: IntroManager) {
    suspend operator fun invoke() = introManager.saveIntroShown()
}
