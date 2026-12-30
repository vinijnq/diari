package com.vinijnq.diari.lock

import android.app.Activity
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.core.content.getSystemService

/** Asks for the finger, the face or the PIN, whatever this phone has, with the phone's own screen. */
class PhoneLock(private val activity: ComponentActivity, private val lock: Lock) {
    private var then: () -> Unit = {}
    private var asking: CancellationSignal? = null

    private val plainScreen = activity.registerForActivityResult(StartActivityForResult()) {
        answer(it.resultCode == Activity.RESULT_OK)
    }

    /** [onYes] runs only when it was really him. */
    fun ask(title: String, onYes: () -> Unit = {}) {
        if (lock.isAsking) return
        if (!lock.canTurnOn()) {
            // Nothing on this phone to ask for.
            lock.answered(true)
            return onYes()
        }
        then = onYes
        lock.asks()
        val signal = CancellationSignal().also { asking = it }
        BiometricPrompt.Builder(activity)
            .setTitle(title)
            .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
            .setConfirmationRequired(false)
            .build()
            .authenticate(signal, activity.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (asking === signal) answer(true)
                }

                override fun onAuthenticationError(code: Int, message: CharSequence) {
                    if (asking !== signal) return
                    val given = code == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED ||
                        code == BiometricPrompt.BIOMETRIC_ERROR_CANCELED ||
                        code == BiometricPrompt.BIOMETRIC_ERROR_TIMEOUT
                    if (given) answer(false) else askThePlainWay(title)
                }
            })
    }

    /** The sensor is broken, or too many wrong fingers: the PIN screen of the phone does not depend on it. */
    @Suppress("DEPRECATION")
    private fun askThePlainWay(title: String) {
        val screen = activity.getSystemService<KeyguardManager>()?.createConfirmDeviceCredentialIntent(title, null)
        if (screen == null) answer(!lock.canTurnOn()) else plainScreen.launch(screen)
    }

    private fun answer(yes: Boolean) {
        lock.answered(yes)
        val next = then
        then = {}
        if (yes) next()
    }

    /** The activity is going away, and the question goes with it. */
    fun drop() {
        val signal = asking
        asking = null
        signal?.cancel()
        if (lock.isAsking) answer(false)
    }

    /** While the lock is on, the list of recent apps shows nothing of the page. */
    fun hideFromRecents(hide: Boolean) {
        if (Build.VERSION.SDK_INT >= 33) {
            activity.setRecentsScreenshotEnabled(!hide)
        } else {
            activity.window.setFlags(if (hide) WindowManager.LayoutParams.FLAG_SECURE else 0, WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}
