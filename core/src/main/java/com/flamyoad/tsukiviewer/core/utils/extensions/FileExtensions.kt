package com.flamyoad.tsukiviewer.core.utils.extensions

import com.flamyoad.tsukiviewer.core.storage.libraryChildren
import com.flamyoad.tsukiviewer.core.storage.libraryModified
import com.flamyoad.tsukiviewer.core.storage.libraryUri
import com.flamyoad.tsukiviewer.core.model.Doujin
import com.flamyoad.tsukiviewer.core.utils.ImageFileFilter
import java.io.File

fun File.toDoujin(): Doujin? {
    val imageList = this.libraryChildren(ImageFileFilter()) ?: return null
    if (imageList.isEmpty()) return null

    val doujin = Doujin(
        pic = imageList.first().libraryUri(),
        title = this.name,
        path = this,
        lastModified = this.libraryModified(),
        numberOfItems = imageList.size
    )
    return doujin
}
