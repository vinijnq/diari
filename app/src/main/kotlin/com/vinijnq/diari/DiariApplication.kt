package com.vinijnq.diari

import android.app.Application
import android.app.KeyguardManager
import android.content.SharedPreferences
import androidx.core.content.getSystemService
import com.vinijnq.diari.diary.Diary
import com.vinijnq.diari.lock.Lock
import com.vinijnq.diari.settings.Settings
import java.io.File
import java.time.LocalDate

class DiariApplication : Application() {
    /** Lives with the process, so turning the phone or changing the theme never goes through the disk. */
    val diary: Diary by lazy { Diary(File(filesDir, "dias")) }

    private val choices: SharedPreferences by lazy { getSharedPreferences("ajustes", MODE_PRIVATE) }

    val settings: Settings by lazy { Settings(choices, cache = File(cacheDir, "modelos.json")) }

    val lock: Lock by lazy { Lock(choices, phoneHasLock = { getSystemService<KeyguardManager>()?.isDeviceSecure == true }) }

    /** For whoever keeps something else about a day. Called once its words are gone. */
    var onDeleted: (LocalDate) -> Unit = {}

    /** False when the phone could not erase it. */
    fun deleteDay(date: LocalDate): Boolean = diary.delete(date).also { if (it) onDeleted(date) }
}
