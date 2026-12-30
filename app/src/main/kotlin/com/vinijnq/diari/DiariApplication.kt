package com.vinijnq.diari

import android.app.Application
import com.vinijnq.diari.diary.Diary
import java.io.File

class DiariApplication : Application() {
    /** Lives with the process, so turning the phone or changing the theme never goes through the disk. */
    val diary: Diary by lazy { Diary(File(filesDir, "dias")) }
}
