package com.flamyoad.tsukiviewer.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.flamyoad.tsukiviewer.R
import com.flamyoad.tsukiviewer.core.model.IncludedPath
import com.flamyoad.tsukiviewer.ui.settings.includedfolders.RemoveFolderListener
import com.flamyoad.tsukiviewer.utils.ui.EmptyViewHolder
import java.lang.IllegalArgumentException

class IncludedFolderAdapter(private val listener: RemoveFolderListener) :
    RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val FOLDER_ITEM = 0
    private val EMPTY_INDICATOR = 1

    private var folderList = emptyList<IncludedPath>()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        when (viewType) {
            FOLDER_ITEM -> {
                val view = LayoutInflater.from(parent.context)
                    .inflate(R.layout.included_folders_item, parent, false)

                val holder = FolderViewHolder(view)

                val btnDelete = view.findViewById<ImageButton>(R.id.btnDelete)
                btnDelete.setOnClickListener {
                    val folder = folderList[holder.adapterPosition]
                    listener.deleteFolder(folder)
                }

                return holder
            }

            EMPTY_INDICATOR -> {
                val view = LayoutInflater.from(parent.context)
                    .inflate(R.layout.no_result_found, parent, false)

                return EmptyViewHolder(view)
            }

            else ->  {
                throw IllegalArgumentException("Illegal view type")
            }
        }
    }

    override fun getItemCount(): Int {
        return if (folderList.isNotEmpty()) {
            folderList.size
        } else {
            1
        }
    }

    override fun getItemViewType(position: Int): Int {
        return if (folderList.isNullOrEmpty()) {
            EMPTY_INDICATOR
        } else {
            FOLDER_ITEM
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (holder.itemViewType) {
            FOLDER_ITEM -> {
                val folderHolder = holder as FolderViewHolder
                folderHolder.bind(folderList[holder.adapterPosition])
            }
        }
    }

    private var grants = emptySet<String>()

    fun setList(list: List<IncludedPath>, grants: Set<String>) {
        this.grants = grants
        folderList = list
        notifyDataSetChanged()
    }

    inner class FolderViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val txtDirectory: TextView = itemView.findViewById(R.id.txtDirectory)
        private val btnDelete: ImageButton = itemView.findViewById(R.id.btnDelete)

        fun bind(path: IncludedPath) {
            if (!com.flamyoad.tsukiviewer.USE_SAF) {
                txtDirectory.text = path.dir.path
                return
            }
            val connected = path.treeUri in grants
            val status = if (connected) R.string.tree_connected else R.string.tree_reconnect
            txtDirectory.text = itemView.context.getString(status, path.dir.path)
            itemView.setOnClickListener { listener.reconnect(path) }
        }
    }
}