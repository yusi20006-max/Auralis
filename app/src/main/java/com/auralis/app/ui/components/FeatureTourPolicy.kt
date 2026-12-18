package com.auralis.app.ui.components

object FeatureTourPolicy {
    fun shouldStart(completed: Boolean, stepCount: Int): Boolean =
        !completed && stepCount > 0

    fun initialIndex(savedIndex: Int, stepCount: Int): Int =
        if (stepCount <= 0) 0 else savedIndex.coerceIn(0, stepCount - 1)

    fun nextIndex(currentIndex: Int, stepCount: Int): Int =
        if (stepCount <= 0) 0 else (currentIndex + 1).coerceIn(0, stepCount - 1)

    fun previousIndex(currentIndex: Int, stepCount: Int): Int =
        if (stepCount <= 0) 0 else (currentIndex - 1).coerceIn(0, stepCount - 1)
}
