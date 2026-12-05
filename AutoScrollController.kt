package com.medad.reader.autoscroll

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class AutoScrollStatus {
    STOPPED,
    RUNNING,
    PAUSED
}

data class AutoScrollState(
    val status: AutoScrollStatus = AutoScrollStatus.STOPPED,
    val durationSeconds: Int = 180,
    val currentVelocityPxPerSec: Float = 0f,
    val measuredCalibrationHeightPx: Float = 0f,
    val reachedEnd: Boolean = false
)

object AutoScrollCalculator {
    /**
     * Internal calibration unit is strictly fixed at 5 pages.
     * The user never chooses the page count — only the time in minutes and seconds.
     */
    const val INTERNAL_CALIBRATION_PAGES = 5

    /**
     * Computes the target scroll velocity (px/sec) from the measured vertical distance
     * of the 5-page calibration window and the user's selected duration in seconds.
     *
     * If fewer than 5 pages are currently measured (e.g. a 2-page or 3-page document),
     * scales proportionally to the 5-page calibration unit so scroll speed stays consistent.
     */
    fun computeTargetVelocityPxPerSec(
        measuredHeightPx: Float,
        measuredPageCount: Int,
        durationSeconds: Int
    ): Float {
        if (measuredHeightPx <= 0f || measuredPageCount <= 0 || durationSeconds <= 0) {
            return 0f
        }
        val normalizedFivePageDistance = if (measuredPageCount >= INTERNAL_CALIBRATION_PAGES) {
            measuredHeightPx
        } else {
            (measuredHeightPx / measuredPageCount.toFloat()) * INTERNAL_CALIBRATION_PAGES.toFloat()
        }
        return normalizedFivePageDistance / durationSeconds.toFloat()
    }

    /**
     * Smoothly interpolates current velocity toward target velocity to avoid sudden jumps
     * when the user adjusts time live or when page heights vary across the document.
     */
    fun smoothVelocity(currentPxPerSec: Float, targetPxPerSec: Float, alpha: Float = 0.18f): Float {
        if (currentPxPerSec <= 0f) return targetPxPerSec
        return currentPxPerSec + (targetPxPerSec - currentPxPerSec) * alpha.coerceIn(0.05f, 1f)
    }
}

class AutoScrollController(
    private val scope: CoroutineScope,
    private val measureFivePageWindowPx: () -> Pair<Float, Int>,
    private val scrollByPx: suspend (Float) -> Float,
    private val canScrollForward: () -> Boolean
) {
    private val _state = MutableStateFlow(AutoScrollState())
    val state: StateFlow<AutoScrollState> = _state.asStateFlow()

    private var job: Job? = null

    fun setDurationSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(10, 3600)
        _state.value = _state.value.copy(durationSeconds = clamped)
    }

    fun adjustDurationBy(deltaSeconds: Int) {
        setDurationSeconds(_state.value.durationSeconds + deltaSeconds)
    }

    fun start(initialDurationSeconds: Int = _state.value.durationSeconds) {
        setDurationSeconds(initialDurationSeconds)
        if (_state.value.status == AutoScrollStatus.RUNNING) return
        _state.value = _state.value.copy(status = AutoScrollStatus.RUNNING, reachedEnd = false)
        launchLoop()
    }

    fun pause() {
        if (_state.value.status == AutoScrollStatus.RUNNING) {
            job?.cancel()
            job = null
            _state.value = _state.value.copy(status = AutoScrollStatus.PAUSED)
        }
    }

    fun resume() {
        if (_state.value.status == AutoScrollStatus.PAUSED) {
            _state.value = _state.value.copy(status = AutoScrollStatus.RUNNING, reachedEnd = false)
            launchLoop()
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        _state.value = _state.value.copy(
            status = AutoScrollStatus.STOPPED,
            currentVelocityPxPerSec = 0f
        )
    }

    private fun launchLoop() {
        job?.cancel()
        job = scope.launch {
            var lastTimeNs = System.nanoTime()
            var smoothedVelocity = _state.value.currentVelocityPxPerSec

            while (isActive && _state.value.status == AutoScrollStatus.RUNNING) {
                if (!canScrollForward()) {
                    _state.value = _state.value.copy(
                        status = AutoScrollStatus.STOPPED,
                        currentVelocityPxPerSec = 0f,
                        reachedEnd = true
                    )
                    break
                }

                val nowNs = System.nanoTime()
                val dtSec = ((nowNs - lastTimeNs) / 1_000_000_000f).coerceIn(0.005f, 0.05f)
                lastTimeNs = nowNs

                val (measuredPx, measuredPages) = measureFivePageWindowPx()
                val targetVelocity = AutoScrollCalculator.computeTargetVelocityPxPerSec(
                    measuredHeightPx = measuredPx,
                    measuredPageCount = measuredPages,
                    durationSeconds = _state.value.durationSeconds
                )

                smoothedVelocity = AutoScrollCalculator.smoothVelocity(smoothedVelocity, targetVelocity)
                _state.value = _state.value.copy(
                    currentVelocityPxPerSec = smoothedVelocity,
                    measuredCalibrationHeightPx = measuredPx
                )

                val deltaPx = smoothedVelocity * dtSec
                if (deltaPx > 0.05f) {
                    val consumed = scrollByPx(deltaPx)
                    if (consumed <= 0.01f && !canScrollForward()) {
                        _state.value = _state.value.copy(
                            status = AutoScrollStatus.STOPPED,
                            currentVelocityPxPerSec = 0f,
                            reachedEnd = true
                        )
                        break
                    }
                }
                delay(16L) // ~60 FPS smooth frame pacing
            }
        }
    }
}
