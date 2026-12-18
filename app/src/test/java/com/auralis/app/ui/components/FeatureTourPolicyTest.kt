package com.auralis.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureTourPolicyTest {
    @Test
    fun firstVisitStartsOnlyWhenThereAreSteps() {
        assertTrue(FeatureTourPolicy.shouldStart(completed = false, stepCount = 3))
        assertFalse(FeatureTourPolicy.shouldStart(completed = true, stepCount = 3))
        assertFalse(FeatureTourPolicy.shouldStart(completed = false, stepCount = 0))
    }

    @Test
    fun savedProgressIsRestoredWithinCurrentStepRange() {
        assertEquals(0, FeatureTourPolicy.initialIndex(savedIndex = -4, stepCount = 4))
        assertEquals(2, FeatureTourPolicy.initialIndex(savedIndex = 2, stepCount = 4))
        assertEquals(3, FeatureTourPolicy.initialIndex(savedIndex = 99, stepCount = 4))
        assertEquals(0, FeatureTourPolicy.initialIndex(savedIndex = 99, stepCount = 0))
    }

    @Test
    fun previousAndNextStayWithinTourBounds() {
        assertEquals(0, FeatureTourPolicy.previousIndex(currentIndex = 0, stepCount = 4))
        assertEquals(2, FeatureTourPolicy.previousIndex(currentIndex = 3, stepCount = 4))
        assertEquals(1, FeatureTourPolicy.nextIndex(currentIndex = 0, stepCount = 4))
        assertEquals(3, FeatureTourPolicy.nextIndex(currentIndex = 3, stepCount = 4))
        assertEquals(0, FeatureTourPolicy.nextIndex(currentIndex = 0, stepCount = 0))
    }

    @Test
    fun everyRegisteredScreenHasValidUniqueTourTargets() {
        assertEquals(FeatureTourCatalog.screenKeys.size, FeatureTourCatalog.screenKeys.distinct().size)
        FeatureTourCatalog.screenKeys.forEach { screen ->
            val steps = FeatureTourCatalog.steps(screen)
            assertTrue("Missing tour steps for $screen", steps.isNotEmpty())
            assertEquals("Duplicate targets for $screen", steps.size, steps.map { it.targetId }.distinct().size)
            steps.forEach { step ->
                assertTrue(step.targetId.isNotBlank())
                assertTrue(step.title.isNotBlank())
                assertTrue(step.description.isNotBlank())
            }
        }
    }
}
