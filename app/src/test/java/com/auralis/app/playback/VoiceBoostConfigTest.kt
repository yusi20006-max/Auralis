package com.auralis.app.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceBoostConfigTest {

    @Test
    fun usesConservativeEvaluationGainByDefault() {
        assertEquals(400, VoiceBoostConfig().targetGainMb)
    }

    @Test
    fun acceptsDocumentedGainBoundaries() {
        assertEquals(0, VoiceBoostConfig(0).targetGainMb)
        assertEquals(1_000, VoiceBoostConfig(1_000).targetGainMb)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNegativeGain() {
        VoiceBoostConfig(-1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsGainAbovePlatformRange() {
        VoiceBoostConfig(1_001)
    }
}
