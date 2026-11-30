package com.farimarwat.krossmap.core

/**
 * Decides when the platform location provider should run, so both platforms behave the same.
 *
 * Tracks continuous updates and one-shot requests separately: a one-shot request finishing
 * does not stop continuous updates, and pausing (app in background) remembers what was asked for.
 */
internal class LocationSession(
    private val startPlatform: () -> Unit,
    private val stopPlatform: () -> Unit
) {
    private var continuous = false
    private var single = false
    private var paused = false

    var isRunning: Boolean = false
        private set

    /** Whether updates are wanted right now. */
    val isWanted: Boolean get() = (continuous || single) && !paused

    fun startContinuous() { continuous = true; apply() }
    fun requestSingle() { single = true; apply() }
    fun stopAll() { continuous = false; single = false; apply() }
    fun pause() { paused = true; apply() }
    fun resume() { paused = false; apply() }

    /** Call when a location fix arrives. */
    fun onFix() {
        if (single) { single = false; apply() }
    }

    private fun apply() {
        if (isWanted && !isRunning) {
            isRunning = true
            startPlatform()
        } else if (!isWanted && isRunning) {
            isRunning = false
            stopPlatform()
        }
    }
}
