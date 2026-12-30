package com.vinijnq.diari

import android.app.Application
import com.vinijnq.diari.diary.Diary
import com.vinijnq.diari.settings.Settings
import java.io.File

class DiariApplication : Application() {
    /** Lives with the process, so turning the phone or changing the theme never goes through the disk. */
    val diary: Diary by lazy { Diary(File(filesDir, "dias")) }

    val settings: Settings by lazy {
        Settings(getSharedPreferences("ajustes", MODE_PRIVATE), cache = File(cacheDir, "modelos.json"))
    }
}
