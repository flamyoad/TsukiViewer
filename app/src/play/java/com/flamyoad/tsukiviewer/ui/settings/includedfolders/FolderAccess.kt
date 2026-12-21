package com.flamyoad.tsukiviewer.ui.settings.includedfolders

import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import com.flamyoad.tsukiviewer.R
import com.flamyoad.tsukiviewer.core.model.IncludedPath
import com.flamyoad.tsukiviewer.core.storage.externalLibraryKey
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class FolderAccess(private val host: IncludedFolderActivity) {
    private var previous: File? = null
    private val picker = host.registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) chooseMapping(tree)
    }

    fun attach() {
        val registry = host.savedStateRegistry
        previous = registry.consumeRestoredStateForKey("reconnect")?.getString("path")?.let(::File)
        registry.registerSavedStateProvider("reconnect") {
            android.os.Bundle().apply { putString("path", previous?.path) }
        }
    }

    fun pick(path: IncludedPath? = null) {
        previous = path?.dir
        picker.launch(path?.treeUri?.let(Uri::parse))
    }

    private fun chooseMapping(tree: Uri) {
        val id = DocumentsContract.getTreeDocumentId(tree)
        val local = if (tree.authority == "com.android.externalstorage.documents") {
            externalLibraryKey(id, Environment.getExternalStorageDirectory())
        } else null
        val key = local ?: File("/saf", UUID.nameUUIDFromBytes(tree.toString().toByteArray()).toString())
        val old = previous
        if (old == null || key.startsWith(old)) {
            // A subfolder of a blocked parent keeps its exact legacy prefix.
            connect(tree, key)
            return
        }
        AlertDialog.Builder(host)
            .setMessage(host.getString(R.string.tree_confirm, local?.path ?: id, old.path))
            .setPositiveButton(R.string.tree_connect) { _, _ -> connect(tree, old) }
            .setNeutralButton(R.string.tree_new) { _, _ -> connect(tree, key) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun connect(tree: Uri, key: File) {
        host.lifecycleScope.launch {
            val resolver = host.contentResolver
            val granted = withContext(Dispatchers.IO) {
                try {
                    resolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    true
                } catch (_: SecurityException) {
                    false
                }
            }
            if (granted) host.connect(IncludedPath(key, tree.toString()))
            else Toast.makeText(host, R.string.tree_failed, Toast.LENGTH_LONG).show()
        }
    }
}
