package com.flamyoad.tsukiviewer.utils

import com.flamyoad.tsukiviewer.core.storage.libraryChildren
import java.io.File

val imageExtensions = arrayOf("jpg", "png", "gif", "jpeg", "webp", "jpe", "bmp")

object FileUtils {
    fun getCoverImage(dir: File): File =
        dir.libraryChildren(ImageFileFilter())?.firstOrNull() ?: File("")

    fun getCoverImage(path: String): File = getCoverImage(File(path))
}
