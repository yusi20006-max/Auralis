package com.auralis.app

internal enum class IntroPlaybackOutcome {
    COMPLETED,
    FAILED,
    ABORTED,
}

internal object IntroLaunchPolicy {
    const val PREFERENCES_NAME = "auralis_intro"
    const val COMPLETED_KEY = "intro_completed"

    fun shouldShowIntro(hasCompleted: Boolean): Boolean = !hasCompleted

    fun shouldPersistCompletion(outcome: IntroPlaybackOutcome): Boolean =
        outcome == IntroPlaybackOutcome.COMPLETED
}
