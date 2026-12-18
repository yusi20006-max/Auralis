package com.auralis.app.playback

/**
 * Experimental, offline PCM silence analysis. This detector only reports candidate time ranges;
 * it never changes media, seeks the player, or participates in the playback pipeline.
 */
data class SilenceDetectionConfig(
    val frameDurationMs: Int = 20,
    val minimumSilenceDurationMs: Int = 500,
    val thresholdDbfs: Float = -45f,
    val paddingMs: Int = 120,
) {
    init {
        require(frameDurationMs in 5..100) { "frameDurationMs must be between 5 and 100" }
        require(minimumSilenceDurationMs >= frameDurationMs) {
            "minimumSilenceDurationMs must be at least one frame"
        }
        require(thresholdDbfs in -90f..0f) { "thresholdDbfs must be between -90 and 0 dBFS" }
        require(paddingMs >= 0) { "paddingMs must not be negative" }
    }
}

data class SilenceSegment(
    val startMs: Long,
    val endMs: Long,
) {
    val durationMs: Long get() = endMs - startMs
}

/**
 * RMS-based baseline for evaluating silence detection on normalized, interleaved Float PCM.
 *
 * A frame is considered quiet only when its RMS level is below the configured dBFS threshold.
 * Non-finite samples fail safe as non-silence. Callers must provide decoded PCM; compressed media
 * and the ExoPlayer playback path are deliberately outside this prototype.
 */
object SilenceWindowDetector {

    fun detect(
        interleavedPcm: FloatArray,
        sampleRateHz: Int,
        channelCount: Int,
        config: SilenceDetectionConfig = SilenceDetectionConfig(),
    ): List<SilenceSegment> {
        require(sampleRateHz in 8_000..192_000) { "Unsupported sample rate" }
        require(channelCount in 1..8) { "Unsupported channel count" }
        require(interleavedPcm.size % channelCount == 0) {
            "PCM sample count must contain complete interleaved frames"
        }
        if (interleavedPcm.isEmpty()) return emptyList()

        val totalFrames = interleavedPcm.size / channelCount
        val framesPerWindow = ((sampleRateHz.toLong() * config.frameDurationMs) / 1_000L)
            .coerceAtLeast(1L).toInt()
        val thresholdAmplitude = Math.pow(10.0, config.thresholdDbfs / 20.0)
        val minimumFrames = ((config.minimumSilenceDurationMs.toLong() * sampleRateHz) + 999L) / 1_000L
        val paddingFrames = (config.paddingMs.toLong() * sampleRateHz) / 1_000L
        val segments = mutableListOf<SilenceSegment>()

        var candidateStartFrame = -1
        var frameStart = 0

        fun finishCandidate(endFrameExclusive: Int) {
            if (candidateStartFrame < 0) return
            val candidateLength = endFrameExclusive - candidateStartFrame
            if (candidateLength.toLong() >= minimumFrames) {
                val paddedStart = (candidateStartFrame.toLong() + paddingFrames)
                    .coerceAtMost(endFrameExclusive.toLong())
                val paddedEnd = (endFrameExclusive.toLong() - paddingFrames)
                    .coerceAtLeast(candidateStartFrame.toLong())
                if (paddedEnd > paddedStart) {
                    segments += SilenceSegment(
                        startMs = paddedStart * 1_000L / sampleRateHz,
                        endMs = paddedEnd * 1_000L / sampleRateHz,
                    )
                }
            }
            candidateStartFrame = -1
        }

        while (frameStart < totalFrames) {
            val frameEnd = minOf(frameStart + framesPerWindow, totalFrames)
            var sumSquares = 0.0
            var sampleCount = 0
            var finite = true
            for (frame in frameStart until frameEnd) {
                val sampleOffset = frame * channelCount
                for (channel in 0 until channelCount) {
                    val sample = interleavedPcm[sampleOffset + channel]
                    if (!sample.isFinite()) {
                        finite = false
                        break
                    }
                    sumSquares += sample.toDouble() * sample.toDouble()
                    sampleCount++
                }
                if (!finite) break
            }

            val rms = if (finite && sampleCount > 0) Math.sqrt(sumSquares / sampleCount) else Double.POSITIVE_INFINITY
            val isQuiet = rms < thresholdAmplitude
            if (isQuiet) {
                if (candidateStartFrame < 0) candidateStartFrame = frameStart
            } else {
                finishCandidate(frameStart)
            }
            frameStart = frameEnd
        }

        finishCandidate(totalFrames)
        return segments
    }
}
