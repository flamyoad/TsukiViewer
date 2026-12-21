package com.flamyoad.tsukiviewer.ui.settings.includedfolders

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.activity.viewModels
import com.flamyoad.tsukiviewer.security.LockableActivity
import androidx.lifecycle.Observer
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import com.flamyoad.tsukiviewer.MyApplication
import com.flamyoad.tsukiviewer.R
import com.flamyoad.tsukiviewer.adapter.IncludedFolderAdapter
import com.flamyoad.tsukiviewer.databinding.ActivityIncludedFolderBinding
import com.flamyoad.tsukiviewer.di.ViewModelFactory
import com.flamyoad.tsukiviewer.core.model.IncludedPath
import java.io.File
import javax.inject.Inject

class IncludedFolderActivity : LockableActivity(),
    AddFolderListener,
    RemoveFolderListener {

    private lateinit var binding: ActivityIncludedFolderBinding

    @Inject
    lateinit var viewModelFactory: ViewModelFactory
    
    private val viewModel: IncludedFolderViewModel by viewModels { viewModelFactory }

    private val access = FolderAccess(this)
    private lateinit var adapter: IncludedFolderAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as MyApplication).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        binding = ActivityIncludedFolderBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)

        initRecyclerview()

        access.attach()
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.menu_included_folder, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_add_folder -> {
                access.pick()
                return true
            }
        }
        return false
    }

    private fun initRecyclerview() {
        adapter = IncludedFolderAdapter(this)
        binding.listDirectoryChosen.adapter = adapter

        val linearLayoutManager = LinearLayoutManager(this, LinearLayoutManager.VERTICAL, false)
        binding.listDirectoryChosen.layoutManager = linearLayoutManager

        val dividerItemDecoration = DividerItemDecoration(
            this,
            linearLayoutManager.orientation
        )
        binding.listDirectoryChosen.addItemDecoration(dividerItemDecoration)

        viewModel.pathList.observe(this, Observer {
            val grants = if (com.flamyoad.tsukiviewer.USE_SAF) {
                contentResolver.persistedUriPermissions.filter { grant -> grant.isReadPermission }
                    .mapTo(mutableSetOf()) { grant -> grant.uri.toString() }
            } else emptySet()
            adapter.setList(it, grants)
        })
    }

    override fun addFolder(dir: File) {
        viewModel.insert(dir)
    }

    override fun reconnect(folder: IncludedPath) = access.pick(folder)

    internal fun connect(folder: IncludedPath) = viewModel.connect(folder, contentResolver)

    override fun deleteFolder(includedPath: IncludedPath) {
        viewModel.delete(includedPath, contentResolver)
    }

}

interface AddFolderListener {
    fun addFolder(dir: File)
}

interface RemoveFolderListener {
    fun reconnect(folder: IncludedPath)
    fun deleteFolder(includedPath: IncludedPath)
}
