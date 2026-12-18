package com.auralis.app

internal object IntroLaunchPolicy {
    const val PREFERENCES_NAME = "auralis_intro"
    const val COMPLETED_KEY = "intro_completed"

    fun shouldShowIntro(hasCompleted: Boolean): Boolean = !hasCompleted
}
