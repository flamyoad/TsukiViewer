package com.flamyoad.tsukiviewer.core.storage

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.flamyoad.tsukiviewer.core.db.dao.IncludedPathDao
import java.io.File
import java.io.FileFilter
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * File values in the existing database are stable library keys. Only the personal
 * backend may use those keys for filesystem I/O. Play always opens provider URIs.
 */
object LibraryFiles {
    @Volatile internal var trees: TreeLibrary? = null
    val generation: Long get() = trees?.generation ?: 0L
    val usesTrees get() = trees != null

    fun useTrees(resolver: ContentResolver, dao: IncludedPathDao) {
        trees = TreeLibrary(resolver, dao)
    }

    /** Discard the old index atomically so in-flight queries cannot repopulate it. */
    fun refresh() {
        trees?.let { trees = TreeLibrary(it.resolver, it.dao, it.generation + 1) }
    }
}

fun File.libraryChildren(filter: FileFilter? = null): Array<File>? {
    val trees = LibraryFiles.trees ?: return listFiles(filter)
    val children = trees.children(this) ?: return null
    if (filter == null) return children.toTypedArray()
    return children.filter { it.libraryFile && filter.accept(it) }.toTypedArray()
}

val File.libraryDirectory get() = LibraryFiles.trees?.let { it.node(this)?.directory == true } ?: isDirectory
val File.libraryFile get() = LibraryFiles.trees?.let { it.node(this)?.directory == false } ?: isFile
fun File.libraryModified() = LibraryFiles.trees?.let { it.node(this)?.modified ?: 0L } ?: lastModified()
fun File.librarySize() = LibraryFiles.trees?.let { it.node(this)?.size ?: 0L } ?: length()

fun File.libraryUri(): Uri {
    val trees = LibraryFiles.trees ?: return Uri.fromFile(this)
    return trees.node(this)?.uri ?: Uri.EMPTY
}

fun File.libraryStream(): InputStream {
    val trees = LibraryFiles.trees ?: return inputStream()
    val uri = trees.node(this)?.uri ?: throw IOException("Folder needs reconnection")
    try {
        return trees.resolver.openInputStream(uri) ?: throw IOException("Document unavailable")
    } catch (e: RuntimeException) {
        throw IOException("Document unavailable", e)
    }
}

fun File.decodeLibraryBitmap(options: BitmapFactory.Options): Bitmap? {
    if (!LibraryFiles.usesTrees) return BitmapFactory.decodeFile(path, options)
    return try {
        libraryStream().use { BitmapFactory.decodeStream(it, null, options) }
    } catch (_: IOException) {
        null
    }
}

internal data class TreeNode(
    val tree: Uri, val id: String, val directory: Boolean, val modified: Long, val size: Long
) {
    val uri: Uri get() = DocumentsContract.buildDocumentUriUsingTree(tree, id)
}

internal class TreeLibrary(val resolver: ContentResolver, val dao: IncludedPathDao, val generation: Long = 1L) {
    private val roots = lazy {
        val grants = resolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri.toString() }
        dao.connectedRoots().filter { it.treeUri in grants }.associate { path ->
            val tree = Uri.parse(path.treeUri!!)
            path.dir to TreeNode(tree, DocumentsContract.getTreeDocumentId(tree), true, 0, 0)
        }
    }
    private val listings = ConcurrentHashMap<File, Map<String, TreeNode>>()

    fun node(key: File): TreeNode? {
        if (roots.isInitialized()) roots.value[key]?.let { return it }
        val parent = key.parentFile ?: return null
        listings[parent]?.get(key.name)?.let { return it }
        // Views bind already indexed items. Never query a provider or Room on the UI thread.
        if (Looper.myLooper() == Looper.getMainLooper()) return null
        roots.value[key]?.let { return it }
        if (roots.value.keys.none { key.startsWith(it) }) return null
        return listing(parent)?.get(key.name)
    }

    fun children(key: File): List<File>? = listing(key)?.keys?.map { File(key, it) }

    private fun listing(key: File): Map<String, TreeNode>? {
        listings[key]?.let { return it }
        val dir = node(key)?.takeIf { it.directory } ?: return null
        if (Looper.myLooper() == Looper.getMainLooper()) return null
        // A provider may expose the same document through several parents.
        val ancestors = mutableSetOf(dir.id)
        var parent = key.parentFile
        while (parent != null) {
            val ancestor = node(parent) ?: break
            if (ancestor.tree != dir.tree || !ancestors.add(ancestor.id)) break
            parent = parent.parentFile
        }
        val query = DocumentsContract.buildChildDocumentsUriUsingTree(dir.tree, dir.id)
        val result = linkedMapOf<String, TreeNode>()
        val ambiguous = mutableSetOf<String>()
        try {
            resolver.query(query, columns, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val name = cursor.getString(1) ?: continue
                    if (!validChild(name)) continue
                    val id = cursor.getString(0) ?: continue
                    if (id in ancestors) continue
                    if (name in result) ambiguous.add(name)
                    result[name] = TreeNode(dir.tree, id, cursor.getString(2) == Document.MIME_TYPE_DIR,
                        cursor.getLong(3), cursor.getLong(4))
                }
            } ?: return null
        } catch (_: RuntimeException) {
            // Revoked grants, missing volumes and unavailable providers are not deletions.
            return null
        }
        ambiguous.forEach(result::remove)
        return listings.putIfAbsent(key, result) ?: result
    }

    private companion object {
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_SIZE)
    }
}

suspend fun libraryBooks(roots: List<File>) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    com.flamyoad.tsukiviewer.core.repository.discoverLibraryCovers(roots).keys.mapNotNull { dir ->
        com.flamyoad.tsukiviewer.core.model.Doujin.fromFile(dir, roots.first { dir.startsWith(it) })
    }
}
