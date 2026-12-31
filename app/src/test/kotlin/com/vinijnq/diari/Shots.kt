package com.vinijnq.diari

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import java.io.File

/** What is on the screen. It goes through the hardware pipeline (see `app/build.gradle.kts`), so the glass is the real shader. */
fun ComposeTestRule.picture(): Bitmap = onRoot().captureToImage().asAndroidBitmap()

/** Keeps a picture of the screen in the folder of `DIARI_SHOTS`, if there is one. */
fun ComposeTestRule.shot(name: String) {
    val folder = System.getenv("DIARI_SHOTS") ?: return
    waitForIdle()
    File(folder).mkdirs()
    File(folder, "$name.png").outputStream().use { picture().compress(Bitmap.CompressFormat.PNG, 100, it) }
}
