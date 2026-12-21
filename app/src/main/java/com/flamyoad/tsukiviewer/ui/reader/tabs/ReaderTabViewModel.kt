package com.flamyoad.tsukiviewer.ui.reader.tabs

import com.flamyoad.tsukiviewer.core.storage.libraryChildren
import android.app.Application
import androidx.lifecycle.*
import com.flamyoad.tsukiviewer.MyAppPreference
import com.flamyoad.tsukiviewer.core.db.dao.RecentTabDao
import com.flamyoad.tsukiviewer.core.model.RecentTab
import com.flamyoad.tsukiviewer.ui.reader.ReaderMode
import com.flamyoad.tsukiviewer.ui.reader.VolumeButtonScrollDirection
import com.flamyoad.tsukiviewer.ui.reader.VolumeButtonScrollMode
import com.flamyoad.tsukiviewer.utils.ImageFileFilter
import com.flamyoad.tsukiviewer.utils.WindowsExplorerComparator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.*
import javax.inject.Inject

class ReaderTabViewModel @Inject constructor(
    private val application: Application,
    private val recentTabDao: RecentTabDao
) : ViewModel() {

    private val appPreference = MyAppPreference.getInstance(application.applicationContext)
    private val readingPages = application.getSharedPreferences("reader_pages", Application.MODE_PRIVATE)

    fun savedPage(path: String): Int = readingPages.getInt(path, 0)

    fun savePage(path: String) {
        if (path.isNotEmpty() && currentScrolledPosition >= 0) {
            readingPages.edit().putInt(path, currentScrolledPosition).apply()
        }
    }

    private val imageList = MutableLiveData<List<File>>()
    fun imageList(): LiveData<List<File>> = imageList

    private val bottomThumbnailSelectedItem = MutableLiveData(-1)
    fun bottomThumbnailSelectedItem(): LiveData<Int> = bottomThumbnailSelectedItem

    private val directoryNoLongerExists = MutableLiveData<Boolean>(false)
    fun directoryNoLongerExists(): LiveData<Boolean> = directoryNoLongerExists

    val recentTabs: LiveData<List<RecentTab>>

    var currentScrolledPosition: Int = -1

    var currentPath: String = ""

    var shouldScrollWithVolumeButton: Boolean
        private set

    var scrollingMode: VolumeButtonScrollMode = VolumeButtonScrollMode.Nothing
        private set

    var volumeUpAction: VolumeButtonScrollDirection = VolumeButtonScrollDirection.Nothing
        private set

    var volumeDownAction: VolumeButtonScrollDirection = VolumeButtonScrollDirection.Nothing
        private set

    var scrollDistance: Int = 0
        private set

    init {
        recentTabs = recentTabDao.getAll()

        shouldScrollWithVolumeButton = appPreference.shouldScrollWithVolumeButton()

        if (shouldScrollWithVolumeButton) {
            scrollingMode = appPreference.getVolumeButtonScrollMode()
            volumeUpAction = appPreference.getVolumeUpAction()
            volumeDownAction = appPreference.getVolumeDownAction()
            scrollDistance = appPreference.getVolumeButtonScrollDistance()
        }
    }

    fun scanForImages(dirPath: String) {
        if (dirPath == currentPath) {
            return
        }
        val dir = File(dirPath)

        viewModelScope.launch {
            withContext(Dispatchers.Default) {
                // If fetchedImages is null means directory has been renamed or deleted
                val fetchedImages = dir.libraryChildren(ImageFileFilter())
                if (fetchedImages.isNullOrEmpty()) {
                    directoryNoLongerExists.postValue(true)
                    return@withContext
                }

                Arrays.sort(fetchedImages, object : Comparator<File> {
                    private val NATURAL_SORT: Comparator<String> =
                        WindowsExplorerComparator()

                    override fun compare(o1: File, o2: File): Int {
                        return NATURAL_SORT.compare(o1.name, o2.name)
                    }
                })

                withContext(Dispatchers.Main) {
                    imageList.value = fetchedImages.toList()
                }
            }
        }
    }

    fun onThumbnailClick(position: Int) {
//        currentImagePosition = position
        bottomThumbnailSelectedItem.value = position
    }

    fun getTotalImagesCount(): Int {
        return imageList.value?.size ?: 0
    }

    fun resetBottomThumbnailState() {
        bottomThumbnailSelectedItem.value = -1
    }
}