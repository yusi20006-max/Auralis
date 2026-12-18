package com.auralis.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroLaunchPolicyTest {

    @Test
    fun firstLaunchShowsIntro() {
        assertTrue(IntroLaunchPolicy.shouldShowIntro(hasCompleted = false))
    }

    @Test
    fun completedIntroIsSkippedOnLaterLaunches() {
        assertFalse(IntroLaunchPolicy.shouldShowIntro(hasCompleted = true))
    }

    @Test
    fun onlyNaturalSuccessfulCompletionIsPersisted() {
        assertTrue(
            IntroLaunchPolicy.shouldPersistCompletion(IntroPlaybackOutcome.COMPLETED),
        )
        assertFalse(
            IntroLaunchPolicy.shouldPersistCompletion(IntroPlaybackOutcome.FAILED),
        )
        assertFalse(
            IntroLaunchPolicy.shouldPersistCompletion(IntroPlaybackOutcome.ABORTED),
        )
    }
}
