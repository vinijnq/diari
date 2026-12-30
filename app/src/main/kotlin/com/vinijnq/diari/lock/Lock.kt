package com.vinijnq.diari.lock

import android.content.SharedPreferences
import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/**
 * Whether the diary has to be opened with the phone's own lock. Lives with the process and used from the main thread.
 *
 * It never keeps him out: the phone's PIN always works, and a phone without any lock opens the diary right away.
 */
@Stable
class Lock(
    private val saved: SharedPreferences,
    private val phoneHasLock: () -> Boolean,
    private val now: () -> Long = SystemClock::elapsedRealtime,
) {
    var isOn: Boolean by mutableStateOf(saved.getBoolean(ON, false))
        private set

    /** While closed, nothing of the diary is on the screen but the date. */
    var isClosed: Boolean by mutableStateOf(isOn && phoneHasLock())
        private set

    /** The phone is asking right now. Its own screen may cover the app, and that is not leaving it. */
    var isAsking: Boolean = false
        private set

    private var leftAt: Long? = null

    fun canTurnOn(): Boolean = phoneHasLock()

    fun turn(on: Boolean) {
        isOn = on
        saved.edit { putBoolean(ON, on) }
        if (!on) isClosed = false
    }

    fun asks() {
        isAsking = true
    }

    fun answered(yes: Boolean) {
        isAsking = false
        if (yes) {
            leftAt = null
            isClosed = false
        }
    }

    fun appLeft() {
        leftAt = now()
    }

    fun appReturned() {
        if (isAsking) return
        val left = leftAt
        leftAt = null
        when {
            !isOn -> return
            !phoneHasLock() -> isClosed = false
            left != null && now() - left >= PATIENCE -> isClosed = true
        }
    }

    companion object {
        /** Going to answer a message and coming back should not cost a finger. */
        const val PATIENCE = 30_000L
        private const val ON = "digital"
    }
}
