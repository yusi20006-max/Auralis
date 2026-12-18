package com.auralis.app.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SilenceWindowDetectorTest {

    private val sampleRate = 16_000

    @Test
    fun detectsLongQuietIntervalAndPreservesConfiguredPadding() {
        val pcm = signal(
            sampleRate = sampleRate,
            parts = listOf(
                Part(700, 0.2f),
                Part(1_200, 0.0001f),
                Part(600, 0.2f),
            ),
        )

        val segments = SilenceWindowDetector.detect(
            pcm,
            sampleRate,
            channelCount = 1,
            config = SilenceDetectionConfig(
                minimumSilenceDurationMs = 500,
                thresholdDbfs = -40f,
                paddingMs = 100,
            ),
        )

        assertEquals(1, segments.size)
        assertTrue(segments.single().startMs in 790L..810L)
        assertTrue(segments.single().endMs in 1_790L..1_810L)
    }

    @Test
    fun ignoresShortPausesBelowMinimumDuration() {
        val pcm = signal(sampleRate, listOf(Part(300, 0.2f), Part(300, 0f), Part(300, 0.2f)))

        val segments = SilenceWindowDetector.detect(
            pcm,
            sampleRate,
            1,
            SilenceDetectionConfig(minimumSilenceDurationMs = 500, paddingMs = 0),
        )

        assertTrue(segments.isEmpty())
    }

    @Test
    fun loudSpeechOrMusicDoesNotProduceSilence() {
        val pcm = signal(sampleRate, listOf(Part(2_000, 0.08f)))

        val segments = SilenceWindowDetector.detect(pcm, sampleRate, 1)

        assertTrue(segments.isEmpty())
    }

    @Test
    fun handlesInterleavedStereoFrames() {
        val mono = signal(sampleRate, listOf(Part(800, 0f)))
        val stereo = FloatArray(mono.size * 2)
        mono.indices.forEach { index ->
            stereo[index * 2] = mono[index]
            stereo[index * 2 + 1] = mono[index]
        }

        val segments = SilenceWindowDetector.detect(
            stereo,
            sampleRate,
            channelCount = 2,
            config = SilenceDetectionConfig(paddingMs = 0),
        )

        assertEquals(1, segments.size)
        assertEquals(800L, segments.single().durationMs)
    }

    @Test
    fun nonFiniteSamplesFailSafeAsNonSilence() {
        val pcm = FloatArray(sampleRate) { 0f }
        pcm[sampleRate / 2] = Float.NaN

        val segments = SilenceWindowDetector.detect(
            pcm,
            sampleRate,
            1,
            SilenceDetectionConfig(frameDurationMs = 20, minimumSilenceDurationMs = 500, paddingMs = 0),
        )

        assertTrue(segments.isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsIncompleteInterleavedFrames() {
        SilenceWindowDetector.detect(floatArrayOf(0f, 0f, 0f), sampleRate, channelCount = 2)
    }

    private data class Part(val durationMs: Int, val amplitude: Float)

    private fun signal(sampleRate: Int, parts: List<Part>): FloatArray {
        val samples = parts.sumOf { it.durationMs * sampleRate / 1_000 }
        val result = FloatArray(samples)
        var offset = 0
        parts.forEach { part ->
            val count = part.durationMs * sampleRate / 1_000
            repeat(count) { result[offset++] = part.amplitude }
        }
        return result
    }
}
