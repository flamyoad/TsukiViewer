package com.flamyoad.tsukiviewer.ui.home.collections.doujins

import com.flamyoad.tsukiviewer.core.storage.LibraryFiles
import com.flamyoad.tsukiviewer.core.storage.libraryChildren
import com.flamyoad.tsukiviewer.core.storage.libraryModified
import com.flamyoad.tsukiviewer.core.storage.libraryUri
import com.flamyoad.tsukiviewer.core.storage.libraryBooks
import android.app.Application
import android.content.ContentResolver
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContentResolverCompat
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flamyoad.tsukiviewer.MyApplication
import com.flamyoad.tsukiviewer.core.db.dao.DoujinDetailsDao
import com.flamyoad.tsukiviewer.core.db.dao.IncludedPathDao
import com.flamyoad.tsukiviewer.core.model.BookmarkGroup
import com.flamyoad.tsukiviewer.core.model.Doujin
import com.flamyoad.tsukiviewer.core.model.Tag
import com.flamyoad.tsukiviewer.core.repository.BookmarkRepository
import com.flamyoad.tsukiviewer.core.repository.CollectionRepository
import com.flamyoad.tsukiviewer.utils.ImageFileFilter
import com.flamyoad.tsukiviewer.utils.extensions.toDoujin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.*
import javax.inject.Inject

class CollectionDoujinsViewModel @Inject constructor(
    private val application: Application,
    private val doujinDetailsDao: DoujinDetailsDao,
    private val pathDao: IncludedPathDao,
    private val bookmarkRepo: BookmarkRepository,
    private val collectionRepo: CollectionRepository
) : ViewModel() {
    private val contentResolver: ContentResolver = application.contentResolver

    private val doujinList = mutableListOf<Doujin>()

    private val selectedDoujins = mutableListOf<Doujin>()

    private val searchResult = MutableLiveData<List<Doujin>>()
    fun searchedResult(): LiveData<List<Doujin>> = searchResult

    private val isLoading = MutableLiveData<Boolean>(false)
    fun isLoading(): LiveData<Boolean> = isLoading

    private val selectedDoujinsCount = MutableLiveData<Int>()
    fun selectionCountText(): LiveData<Int> = selectedDoujinsCount

    val snackbarText = MutableLiveData<String>("")

    private var loadingJob: Job? = null

    private var filterJob: Job? = null

    private var shouldResetSelections: Boolean = false

    private var shouldTickAllSelections: Boolean = false

    private var titleKeywords: List<String> = emptyList()
    private var mustHaveDirs: List<File> = emptyList()
    private var minNumberPages: Int = Int.MIN_VALUE
    private var maxNumberPages: Int = Int.MAX_VALUE

    val bookmarkGroupList = MutableLiveData<List<BookmarkGroup>>()

    val bookmarkGroupTickStatus = hashMapOf<String, Boolean>()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            bookmarkGroupList.postValue(bookmarkRepo.getAllGroupsBlocking())
        }
    }

    fun submitQuery(collectionId: Long) {
        if (loadingJob != null) return

        isLoading.value = true

        loadingJob = viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val collection = collectionRepo.get(collectionId)

                minNumberPages = collection.minNumPages
                maxNumberPages = collection.maxNumPages

                val includedTags = collectionRepo.getIncludedTags(collectionId)
                val excludedTags = collectionRepo.getExcludedTags(collectionId)

                titleKeywords = collectionRepo.getTitles(collectionId)
                    .map { title -> title.toLowerCase(Locale.ROOT) }
                mustHaveDirs = collectionRepo.getDirectories(collectionId)

                // If tags are not specified in the query, then we have to search from file explorer too
                if (includedTags.isEmpty() && excludedTags.isEmpty()) {
                    val existingList = (application as MyApplication).fullDoujinList
                    if (existingList != null) {
                        searchFromExistingList(existingList.toList())
                    } else {
                        searchFromFileExplorer(titleKeywords)
                    }
                } else {
                    searchFromDatabase(
                        includedTags, collection.mustHaveAllIncludedTags,
                        excludedTags, collection.mustHaveAllExcludedTags
                    )
                }

                withContext(Dispatchers.Main) {
                    isLoading.value = false
                }
            }
        }
    }

    private suspend fun searchFromFileExplorer(titleFilters: List<String>) {
        val includedDirs = pathDao.getAllBlocking()
        if (LibraryFiles.usesTrees) {
            searchFromExistingList(libraryBooks(includedDirs))
            return
        }
        for (dir in includedDirs) {
            val pathName = dir.toString()

            val uri = MediaStore.Files.getContentUri("external")

            val projection = arrayOf(
                MediaStore.Files.FileColumns.DATA,
                MediaStore.Files.FileColumns.PARENT
            )

            var selection = "${MediaStore.Files.FileColumns.DATA} LIKE ?"

            for (title in titleFilters) {
                selection += " AND " + "${MediaStore.Files.FileColumns.TITLE} LIKE ?"
            }

            val keywordArray = titleFilters.map { title -> "%" + title + "%" }
                .toTypedArray()

            val params = arrayOf("%" + pathName + "%", *keywordArray)

            val cursor = ContentResolverCompat.query(
                contentResolver,
                uri,
                projection,
                selection,
                params,
                null,
                null as android.os.CancellationSignal?
            )

            while (cursor?.moveToNext() == true) {
                val idSet = mutableSetOf<String>()

                val fullPath =
                    cursor.getString(cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA))
                val parentId =
                    cursor.getString(cursor.getColumnIndex(MediaStore.Files.FileColumns.PARENT))

                if (idSet.add(parentId)) {
                    val doujinDir = File(fullPath)

                    val imageList = doujinDir.libraryChildren(ImageFileFilter())

                    if (!imageList.isNullOrEmpty()) {
                        val doujin = Doujin(
                            pic = imageList.first().libraryUri(),
                            title = doujinDir.name,
                            path = doujinDir,
                            lastModified = doujinDir.libraryModified(),
                            numberOfItems = imageList.size
                        )
                        postResult(doujin)
                    }
                }
                Log.d("cursor", "Full Path: ${fullPath}, Parent index: ${parentId}")
            }
        }
    }

    private suspend fun searchFromDatabase(
        includedTags: List<Tag>, mustHaveAllIncludedTags: Boolean,
        excludedTags: List<Tag>, mustHaveAllExcludedTags: Boolean
    ) {
        val doujinList = when {
            mustHaveAllIncludedTags && mustHaveAllExcludedTags -> collectionRepo.searchIncludedAndExcludedAnd(
                includedTags,
                excludedTags
            )

            !mustHaveAllIncludedTags && mustHaveAllExcludedTags -> collectionRepo.searchIncludedOrExcludedAnd(
                includedTags,
                excludedTags
            )

            mustHaveAllIncludedTags && !mustHaveAllExcludedTags -> collectionRepo.searchIncludedAndExcludedOr(
                includedTags,
                excludedTags
            )

            else -> collectionRepo.searchIncludedOrExcludedOr(includedTags, excludedTags)
        }

        for (doujin in doujinList) {
            postResult(doujin.absolutePath)
        }
    }

    private suspend fun searchFromExistingList(doujinList: List<Doujin>) {
        for (doujin in doujinList) {
            if (doujin.hasFulfilledCriteria()) {
                postResult(doujin)
            }
        }
    }

    fun filterList(keyword: String) {
        // Resets search result to full list if query is blank
        if (keyword.isBlank()) {
            searchResult.value = doujinList
        }

        filterJob?.cancel() // Cancels the job triggered by previous keyword
        filterJob = viewModelScope.launch {
            val filteredList = doujinList
                .filter { doujin -> doujin.title.toLowerCase(Locale.ROOT).contains(keyword) }
            searchResult.value = filteredList
        }
    }

    private suspend fun checkItemSelections() {
        if (shouldResetSelections) {
            doujinList.forEach { item -> item.isSelected = false }

        } else if (shouldTickAllSelections) {
            doujinList.forEach { item -> item.isSelected = true }
            selectedDoujins.clear()
            selectedDoujins.addAll(doujinList)

            selectedDoujinsCount.value = selectedDoujins.size
            shouldTickAllSelections = false

        } else {
            // Had to move this to background thread.
            // It will hog UI if selectedDoujins has too many items
            withContext(Dispatchers.Default) {
                doujinList.forEach { item -> item.isSelected = (item in selectedDoujins) }
            }
        }

        searchResult.value = doujinList
        shouldResetSelections = false
    }

    fun tickSelectedDoujinsAll() {
        if (loadingJob?.isCompleted == true) {
            doujinList.forEach { item -> item.isSelected = true }
            searchResult.value = doujinList

            selectedDoujins.clear()
            selectedDoujins.addAll(doujinList)

            selectedDoujinsCount.value = selectedDoujins.size
        } else {
            shouldTickAllSelections = true
        }
    }

    fun tickSelectedDoujin(doujin: Doujin) {
        val hasBeenSelected = selectedDoujins.contains(doujin)
        when (hasBeenSelected) {
            true -> selectedDoujins.remove(doujin)
            false -> selectedDoujins.add(doujin)
        }
        selectedDoujinsCount.value = selectedDoujins.size

        if (loadingJob?.isCompleted == true) {
            val index = doujinList.indexOf(doujin)

            val doujin = doujinList[index]
            doujin.isSelected = !hasBeenSelected

            searchResult.value = doujinList // ??
        }
    }

    private suspend fun postResult(doujin: Doujin) {
        if (!doujinList.contains(doujin)) {
            if (doujin.hasFulfilledCriteria()) {
                doujinList.add(doujin)
            }
        }

        withContext(Dispatchers.Main) {
            checkItemSelections()
            searchResult.value = doujinList
        }
    }

    private suspend fun postResult(dir: File) {
        val isDuplicate = doujinList.any { doujin -> doujin.title == dir.name }
        if (!isDuplicate) {
            val doujin = dir.toDoujin() ?: return
            if (doujin.hasFulfilledCriteria()) {
                doujinList.add(doujin)
            }

            withContext(Dispatchers.Main) {
                checkItemSelections()
                searchResult.value = doujinList
            }
        }
    }

    // Used to check whether it contains title or path specified by criteria
    private fun Doujin.hasFulfilledCriteria(): Boolean {
        if (this.numberOfItems < minNumberPages || this.numberOfItems > maxNumberPages) {
            return false
        }

        for (keyword in titleKeywords) {
            val loweredCaseTitle = this.title.toLowerCase(Locale.ROOT)
            if (!loweredCaseTitle.contains(keyword)) {
                return false
            }
        }

        val mustHaveParentDirs = mustHaveDirs
        if (mustHaveParentDirs.isNotEmpty()) {
            for (parent in mustHaveParentDirs) {
                if (path.startsWith(parent)) {
                    return true
                }
            }
            return false
        }

        return true
    }

    fun clearSelectedDoujins() {
        selectedDoujins.clear()

        if (loadingJob?.isCompleted == true) {
            for (doujin in doujinList) {
                doujin.isSelected = false
            }
            searchResult.value = doujinList

        } else {
            shouldResetSelections = true
        }
    }

    fun selectedCount(): Int {
        return selectedDoujins.size
    }

    fun getSelectedDoujins(): List<Doujin> {
        return selectedDoujins.toList()
    }

    fun insertItemIntoTickedCollections() {
        val tickedItems = bookmarkGroupTickStatus
            .filter { x -> x.value == true }
            .map { x -> x.key }

        val untickedItems = bookmarkGroupTickStatus
            .filter { x -> x.value == false }
            .map { x -> x.key }

        val bookmarkGroupsToBeAdded = tickedItems.minus(untickedItems)

        viewModelScope.launch(Dispatchers.IO) {
            val status: String
            if (selectedDoujins.size == 1) {
                val doujinPath = selectedDoujins.first().path
                status = bookmarkRepo.wipeAndInsertNew(doujinPath, bookmarkGroupTickStatus)
            } else {
                status = bookmarkRepo.insertAllItems(selectedDoujins.toList(), bookmarkGroupsToBeAdded)
            }

            withContext(Dispatchers.Main) {
                snackbarText.value = status
            }
        }
    }

    fun fetchBookmarkGroup() {
        bookmarkGroupTickStatus.clear()

        if (selectedDoujins.size == 1) {
            val doujinPath = selectedDoujins.first().path

            viewModelScope.launch(Dispatchers.IO) {
                val tickedBookmarkGroups = bookmarkRepo.getAllGroupsFrom(doujinPath)
                withContext(Dispatchers.Main) {
                    for (group in tickedBookmarkGroups) {
                        if (group.isTicked) {
                            bookmarkGroupTickStatus.put(group.name, true)
                        }
                    }
                    bookmarkGroupList.value = tickedBookmarkGroups
                }
            }
        } else {
            viewModelScope.launch(Dispatchers.IO) {
                val allBookmarkGroups = bookmarkRepo.getAllGroupsBlocking()
                withContext(Dispatchers.Main) {
                    bookmarkGroupList.value = allBookmarkGroups
                }
            }
        }
    }
}