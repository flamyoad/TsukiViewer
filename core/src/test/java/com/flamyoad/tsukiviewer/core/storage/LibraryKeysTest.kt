package com.flamyoad.tsukiviewer.core.storage

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class LibraryKeysTest {
    private val primary = File("/storage/emulated/0")

    @Test fun matchingUsesFullRelativePaths() {
        val manga = externalLibraryKey("primary:Download/Manga", primary)!!
        val comics = externalLibraryKey("primary:Download/Comics", primary)!!
        assertEquals(File(primary, "Download/Manga/Book A"), File(manga, "Book A"))
        assertNotEquals(File(manga, "Book A"), File(comics, "Book A"))
        assertFalse(File(primary, "Download/Manga2").startsWith(manga))
        assertEquals(manga, externalLibraryKey("primary:Download/Manga/", primary))
    }

    @Test fun removableStorageKeepsItsVolumeId() {
        assertEquals(File("/storage/AB12-34CD/Artist/Book"),
            externalLibraryKey("AB12-34CD:Artist/Book", primary))
    }

    @Test fun invalidNamesNeverBecomeLegacyKeys() {
        for (id in listOf("opaque", "primary:/Book", "primary:../Book", "../bad:Book", "primary:Foo//Book")) {
            assertNull(id, externalLibraryKey(id, primary))
        }
        for (name in listOf("", ".", "..", "../Book", "a/b", "a\u0000b")) assertFalse(validChild(name))
    }
}
