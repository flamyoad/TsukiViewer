package com.flamyoad.tsukiviewer.adapter

import com.flamyoad.tsukiviewer.core.storage.libraryModified
import com.flamyoad.tsukiviewer.core.storage.libraryUri
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions.withCrossFade
import com.flamyoad.tsukiviewer.R
import com.flamyoad.tsukiviewer.ui.doujinpage.PageThumbnailTile
import com.flamyoad.tsukiviewer.ui.reader.ReaderActivity
import com.flamyoad.tsukiviewer.ui.settings.preferences.MainPreferences
import com.flamyoad.tsukiviewer.utils.TimeUtils
import java.io.File


class DoujinImagesAdapter(
    private val itemType: ItemType,
    private val currentDir: String,
    private val openReader: (Intent) -> Unit
) :
    RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        const val POSITION_BEFORE_OPENING_READER =
            "DoujinImagesAdapter.POSITION_BEFORE_OPENING_READER"
        const val POSITION_AFTER_EXITING_READER =
            "DoujinImagesAdapter.POSITION_AFTER_EXITING_READER"
        const val DIRECTORY_PATH = "DoujinImagesAdapter.DIRECTORY_PATH"
    }

    private var imageList: List<File> = emptyList()
    private var wideImagePaths: Set<String> = emptySet()

    fun isWide(position: Int): Boolean = imageList.getOrNull(position)?.path in wideImagePaths

    fun setWideImagePaths(paths: Set<String>) {
        if (wideImagePaths == paths) return
        wideImagePaths = paths
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val layoutInflater = LayoutInflater.from(parent.context)

        val layout = when (itemType) {
            ItemType.Grid -> layoutInflater.inflate(R.layout.image_grid_item, parent, false)
            ItemType.Scaled -> layoutInflater.inflate(R.layout.image_scaled_item, parent, false)
            ItemType.Row -> layoutInflater.inflate(R.layout.image_row_item, parent, false)
            ItemType.List -> layoutInflater.inflate(R.layout.image_list_item, parent, false)
        }

        if (itemType == ItemType.Scaled) (layout as PageThumbnailTile).heightPerColumnWidth = 1.6f

        val holder = when (itemType) {
            ItemType.List -> DetailedImageViewHolder(layout)
            else -> ImageViewHolder(layout)
        }

        layout.setOnClickListener {
            val position = holder.bindingAdapterPosition
            val image = imageList.getOrNull(position) ?: return@setOnClickListener

            val context = parent.context

            val prefs = PreferenceManager.getDefaultSharedPreferences(context)

            val shouldUseExternalApps =
                prefs.getBoolean(MainPreferences.USE_EXTERNAL_GALLERY, false)

            if (shouldUseExternalApps) {
                launchExternalGallery(context, image)
            } else {
                val intent = Intent(context, ReaderActivity::class.java)
                intent.putExtra(POSITION_BEFORE_OPENING_READER, position)
                intent.putExtra(DIRECTORY_PATH, currentDir)
                intent.putExtra(ReaderActivity.OPENING_PAGE, ReaderActivity.pageTransitionName(image))

                openReader(intent)
            }
        }

        return holder
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val image = imageList[position]
        when (itemType) {
            ItemType.List -> (holder as DetailedImageViewHolder).bind(image)
            else -> (holder as ImageViewHolder).bind(image, isWide(position))
        }
    }

    override fun getItemCount(): Int {
        return imageList.size
    }

    override fun getItemId(position: Int): Long {
        return imageList[position].hashCode().toLong()
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        super.onViewRecycled(holder)
        when (itemType) {
            ItemType.List -> (holder as DetailedImageViewHolder).recycle()
            else -> (holder as ImageViewHolder).recycle()
        }
    }

    fun setList(list: List<File>) {
        imageList = list
        notifyDataSetChanged()
    }

    private fun launchExternalGallery(context: Context, file: File) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val packageName = prefs.getString(MainPreferences.EXTERNAL_GALLERY_PKG_NAME, "")

        try {
            val intent = Intent()
            val uri = file.libraryUri()

            intent.apply {
                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                action = Intent.ACTION_VIEW
                setPackage(packageName)
                setDataAndType(uri, "image/*")
            }

            context.startActivity(intent)

        } catch (e: Exception) {
            Toast.makeText(context, "Can't open the external application", Toast.LENGTH_SHORT)
                .show()
        }
    }

    inner class ImageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val imageView: ImageView = itemView.findViewById(R.id.imageView)

        fun bind(file: File, wide: Boolean) {
            if (itemView is PageThumbnailTile) {
                imageView.scaleType = if (wide) ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP
            }
            imageView.transitionName = ReaderActivity.pageTransitionName(file)
            Glide.with(itemView.context)
                .load(file.libraryUri())
                .skipMemoryCache(true)
                .transition(withCrossFade())
                .into(imageView)
        }

        fun recycle() {
            Glide.with(itemView.context).clear(imageView)
        }
    }

    inner class DetailedImageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val imageView: ImageView = itemView.findViewById(R.id.imageView)
        val txtName: TextView = itemView.findViewById(R.id.txtName)
        val txtDate: TextView = itemView.findViewById(R.id.txtDate)

        fun bind(file: File) {
            imageView.transitionName = ReaderActivity.pageTransitionName(file)
            Glide.with(itemView.context)
                .load(file.libraryUri())
                .transition(withCrossFade())
                .into(imageView)

            txtName.text = file.name
            txtDate.text = TimeUtils.getReadableDate(file.libraryModified())
        }

        fun recycle() {
            Glide.with(itemView.context).clear(imageView)
        }
    }

    enum class ItemType {
        Grid, Scaled, Row, List
    }
}