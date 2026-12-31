package com.vinijnq.diari

import android.app.Application
import android.app.KeyguardManager
import android.content.SharedPreferences
import androidx.core.content.getSystemService
import com.vinijnq.diari.ai.Mind
import com.vinijnq.diari.ai.OpenRouterMind
import com.vinijnq.diari.ai.Questions
import com.vinijnq.diari.diary.Diary
import com.vinijnq.diari.lock.Lock
import com.vinijnq.diari.settings.Settings
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

open class DiariApplication : Application() {
    /** Lives with the process, so turning the phone or changing the theme never goes through the disk. */
    val diary: Diary by lazy { Diary(File(filesDir, "dias")) }

    private val choices: SharedPreferences by lazy { getSharedPreferences("ajustes", MODE_PRIVATE) }

    val settings: Settings by lazy { Settings(choices, cache = File(cacheDir, "modelos.json")) }

    val lock: Lock by lazy { Lock(choices, phoneHasLock = { getSystemService<KeyguardManager>()?.isDeviceSecure == true }) }

    /** Also with the process, so a question that is on its way still arrives after he turns the phone. */
    val questions: Questions by lazy {
        Questions(filesDir, diary, mind(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
    }

    /** Replaced in tests, where there is no one to talk to. */
    protected open fun mind(): Mind = OpenRouterMind(settings)

    /** Takes the day with its questions and its note. False when the phone could not erase it. */
    fun deleteDay(date: LocalDate): Boolean = diary.delete(date).also { if (it) questions.forget(date) }
}
