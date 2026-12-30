package com.vinijnq.diari

import android.app.Application
import com.vinijnq.diari.ai.Mind
import com.vinijnq.diari.ai.OpenRouterMind
import com.vinijnq.diari.ai.Questions
import com.vinijnq.diari.diary.Diary
import com.vinijnq.diari.settings.Settings
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

open class DiariApplication : Application() {
    /** Lives with the process, so turning the phone or changing the theme never goes through the disk. */
    val diary: Diary by lazy { Diary(File(filesDir, "dias")) }

    val settings: Settings by lazy {
        Settings(getSharedPreferences("ajustes", MODE_PRIVATE), cache = File(cacheDir, "modelos.json"))
    }

    /** Also with the process, so a question that is on its way still arrives after he turns the phone. */
    val questions: Questions by lazy {
        Questions(filesDir, diary, mind(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
    }

    /** Replaced in tests, where there is no one to talk to. */
    protected open fun mind(): Mind = OpenRouterMind(settings)
}
