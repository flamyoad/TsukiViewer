package com.flamyoad.tsukiviewer.ui.settings.includedfolders

import com.flamyoad.tsukiviewer.core.repository.RelatedMangaRepository
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import com.flamyoad.tsukiviewer.core.storage.LibraryFiles
import androidx.lifecycle.LiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flamyoad.tsukiviewer.core.db.dao.IncludedPathDao
import com.flamyoad.tsukiviewer.core.model.IncludedPath
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

class IncludedFolderViewModel @Inject constructor(
    private val pathDao: IncludedPathDao
) : ViewModel() {

    val pathList: LiveData<List<IncludedPath>> = pathDao.getAll()

    fun insert(dir: File) {
        val folder = IncludedPath(dir = dir.canonicalFile)
        viewModelScope.launch {
            pathDao.insert(folder)
            RelatedMangaRepository.invalidateLibrary()
        }
    }

    fun connect(path: IncludedPath, resolver: ContentResolver) {
        viewModelScope.launch {
            val previous = pathDao.treeFor(path.dir)
            pathDao.connect(path)
            if (previous != null && previous != path.treeUri) releaseUnused(previous, resolver)
            LibraryFiles.refresh()
            RelatedMangaRepository.invalidateLibrary()
        }
    }

    fun delete(includedPath: IncludedPath, resolver: ContentResolver) {
        viewModelScope.launch {
            pathDao.delete(includedPath)
            includedPath.treeUri?.let { releaseUnused(it, resolver) }
            LibraryFiles.refresh()
            RelatedMangaRepository.invalidateLibrary()
        }
    }

    private suspend fun releaseUnused(tree: String, resolver: ContentResolver) {
        if (pathDao.hasTree(tree)) return
        try {
            resolver.releasePersistableUriPermission(Uri.parse(tree), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) {
            // Already revoked in Android settings.
        }
    }
}
