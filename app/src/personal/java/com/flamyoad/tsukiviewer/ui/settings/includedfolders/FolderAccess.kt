package com.flamyoad.tsukiviewer.ui.settings.includedfolders

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.flamyoad.tsukiviewer.ui.settings.folderpicker.FolderPickerDialog
import com.gun0912.tedpermission.coroutine.TedPermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

internal class FolderAccess(private val host: IncludedFolderActivity) {
    fun attach() {
        host.checkPermission()
    }

    private fun IncludedFolderActivity.checkPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Android 11+ requires MANAGE_EXTERNAL_STORAGE
            if (!Environment.isExternalStorageManager()) {
                AlertDialog.Builder(this)
                    .setTitle("Storage Permission Required")
                    .setMessage("This app needs access to all files to browse your image folders. Please grant 'All files access' permission.")
                    .setPositiveButton("Grant") { _, _ ->
                        val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                            data = Uri.parse("package:$packageName")
                        }
                        startActivity(intent)
                    }
                    .setNegativeButton("Cancel") { dialog, _ ->
                        dialog.dismiss()
                        Toast.makeText(this, "Permission required to browse folders", Toast.LENGTH_SHORT).show()
                    }
                    .show()
            }
        } else {
            // Android 10 and below - use runtime permissions
            CoroutineScope(Dispatchers.Main).launch {
                val permissionResult = TedPermission.create()
                    .setPermissions(Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE)
                    .check()

                if (!permissionResult.isGranted) {
                    Toast.makeText(host, "Permission Denied\n" + permissionResult.deniedPermissions.toString(), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun pick(path: com.flamyoad.tsukiviewer.core.model.IncludedPath? = null) = with(host) {
        FolderPickerDialog().let {
            it.setAddFolderListener(this)
            it.show(supportFragmentManager, "dialog")
        }
    }

}
