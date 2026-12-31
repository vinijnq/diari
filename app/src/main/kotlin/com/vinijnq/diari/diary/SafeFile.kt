package com.vinijnq.diari.diary

import android.system.Os
import android.system.OsConstants
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** What a save is called until it is whole. */
internal const val DRAFT = ".novo"

/** Puts [text] in this file. The previous version stays untouched until the new one is safely on disk. */
@Throws(IOException::class)
fun File.replaceWith(text: String) {
    val folder = checkNotNull(parentFile)
    if (!folder.isDirectory && !folder.mkdirs() && !folder.isDirectory) throw IOException("No folder $folder")
    val draft = File(folder, name + DRAFT)
    FileOutputStream(draft).use {
        it.write(text.toByteArray())
        it.flush()
        it.fd.sync()
    }
    if (!draft.renameTo(this)) throw IOException("Could not replace $this")
    folder.sync()
}

/** Makes the rename itself survive a power cut. Best effort: the text is already on disk. */
internal fun File.sync() {
    runCatching {
        val fd = Os.open(path, OsConstants.O_RDONLY, 0)
        try {
            Os.fsync(fd)
        } finally {
            Os.close(fd)
        }
    }
}
