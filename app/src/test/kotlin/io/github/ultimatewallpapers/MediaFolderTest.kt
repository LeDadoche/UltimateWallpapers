// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers

import io.github.ultimatewallpapers.ui.framing.MediaFolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MediaFolderTest {
    private val storage = "content://com.android.externalstorage.documents"

    @Test
    fun `a subfolder is told apart from its parent`() {
        val tree = "$storage/tree/primary%3APictures/document/primary%3APictures"
        val parent = MediaFolder.of("$tree%2Fa.jpg")
        val child = MediaFolder.of("$tree%2FSummer%202026%2Fa.jpg")
        assertEquals("Pictures", parent.encodedName)
        assertEquals("Summer%202026", child.encodedName)
        assertNotEquals(parent.key, child.key)
        assertEquals(child, MediaFolder.of("$tree%2FSummer%202026%2Fb.jpg"))
    }

    @Test
    fun `a folder is the same however its files were added`() {
        val viaTree = MediaFolder.of("$storage/tree/primary%3ADCIM/document/primary%3ADCIM%2FCamera%2Fa.jpg")
        assertEquals(viaTree, MediaFolder.of("$storage/document/primary%3ADCIM%2FCamera%2Fb.jpg"))
        assertNotEquals(viaTree.key, MediaFolder.of("$storage/document/1234-ABCD%3ADCIM%2FCamera%2Fb.jpg").key)
    }

    @Test
    fun `files at the root of the storage share a folder without a name`() {
        val folder = MediaFolder.of("$storage/tree/primary%3A/document/primary%3Aa.jpg")
        assertEquals(folder, MediaFolder.of("$storage/tree/primary%3A/document/primary%3Ab.jpg"))
        assertEquals(null, folder.encodedName)
    }

    @Test
    fun `opaque addresses are grouped by the folder that was added`() {
        val cloud = "content://com.example.cloud/tree"
        val a = MediaFolder.of("$cloud/one/document/x%2Fy")
        assertEquals(a, MediaFolder.of("$cloud/one/document/z%2Fw"))
        assertNotEquals(a, MediaFolder.of("$cloud/two/document/z%2Fw"))
        assertEquals(null, a.encodedName)
    }
}
