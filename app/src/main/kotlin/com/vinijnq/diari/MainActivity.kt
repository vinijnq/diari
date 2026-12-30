package com.vinijnq.diari

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.SideEffect
import com.vinijnq.diari.lock.LockChoice
import com.vinijnq.diari.lock.Locked
import com.vinijnq.diari.lock.PhoneLock
import com.vinijnq.diari.ui.DiariTheme

class MainActivity : ComponentActivity() {
    private val app get() = application as DiariApplication
    private val phoneLock by lazy { PhoneLock(this, app.lock) }

    /** The phone asks by itself once each time the app comes back. Turned down, it waits for a tap. */
    private var asksByItself = true

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        window.isNavigationBarContrastEnforced = false
        val lock = app.lock
        phoneLock.hideFromRecents(lock.isOn)
        setContent {
            DiariTheme {
                SideEffect { phoneLock.hideFromRecents(lock.isOn) }
                Locked(lock, app.diary.openDate, onAsk = ::unlock) {
                    DiariApp(
                        diary = app.diary,
                        questions = app.questions,
                        settings = app.settings,
                        onDelete = app::deleteDay,
                        moreSettings = { LockChoice(lock, phoneLock::ask) },
                    )
                }
            }
        }
    }

    private fun unlock() = phoneLock.ask("Abrir o diari")

    override fun onStart() {
        super.onStart()
        if (!app.lock.isAsking) asksByItself = true
        app.lock.appReturned()
    }

    override fun onResume() {
        super.onResume()
        if (app.lock.isClosed && asksByItself) {
            asksByItself = false
            unlock()
        }
    }

    override fun onStop() {
        super.onStop()
        app.lock.appLeft()
        app.diary.flush()
        app.questions.flush()
    }

    override fun onDestroy() {
        phoneLock.drop()
        super.onDestroy()
    }
}
