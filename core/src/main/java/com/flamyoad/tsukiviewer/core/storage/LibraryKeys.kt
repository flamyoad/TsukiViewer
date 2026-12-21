package com.flamyoad.tsukiviewer.core.storage

import java.io.File

internal fun validChild(name: String) =
    name.isNotEmpty() && name != "." && name != ".." && '/' !in name && '\u0000' !in name

// Only the platform external storage provider has this volume:path convention.
// This reconstructs an existing database key, never a path used to open a file.
fun externalLibraryKey(documentId: String, primary: File): File? {
    if (':' !in documentId) return null
    val volume = documentId.substringBefore(':')
    val root = when {
        volume == "primary" -> primary
        volume.matches(Regex("[a-zA-Z0-9-]+")) -> File("/storage", volume)
        else -> return null
    }
    val relative = documentId.substringAfter(':').trimEnd('/')
    if (relative.isEmpty()) return root
    if (!relative.split('/').all(::validChild)) return null
    return File(root, relative)
}
