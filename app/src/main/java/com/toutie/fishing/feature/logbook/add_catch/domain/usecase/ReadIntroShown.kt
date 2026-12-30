package com.toutie.fishing.feature.logbook.add_catch.domain.usecase

import com.toutie.fishing.feature.logbook.add_catch.domain.IntroManager
import javax.inject.Inject

class ReadIntroShown @Inject constructor(private val introManager: IntroManager) {
    operator fun invoke() = introManager.readIntroShown()
}
