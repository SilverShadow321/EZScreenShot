package com.silvershadow.ezscreenshot

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class GalleryNavigationTest {
    private val source=File("src/main/java/com/silvershadow/ezscreenshot")
    @Test fun bothBackControlsCancelSelectionBeforeLeaving() {
        assertEquals(GalleryNavigation.Back.Home,GalleryNavigation.back(false,false))
        assertEquals(GalleryNavigation.Back.CancelSelection,GalleryNavigation.back(true,false))
        assertEquals(GalleryNavigation.Back.Ignore,GalleryNavigation.back(true,true))
        assertEquals(GalleryNavigation.Back.Ignore,GalleryNavigation.back(false,true))
        val gallery=File(source,"GalleryScreen.kt").readText()
        assertTrue(gallery.contains("BackHandler(enabled = !viewing) { backFromGrid() }"))
        assertTrue(gallery.contains("IconButton(onClick=::backFromGrid,enabled=!busy)"))
    }
    @Test fun restorationWaitsForRowsAndPrefersTheStableMediaId() {
        assertNull(GalleryNavigation.restorePosition(9,3,0))
        assertEquals(9,GalleryNavigation.restorePosition(9,3,28))
        assertEquals(3,GalleryNavigation.restorePosition(null,3,28))
        assertEquals(4,GalleryNavigation.restorePosition(99,3,5))
        assertEquals(0,GalleryNavigation.restorePosition(null,-1,5))
    }
    @Test fun transientEmptyPagingDoesNotCloseViewerAndSettledPageIsSaved() {
        val gallery=File(source,"GalleryScreen.kt").readText()
        assertTrue(gallery.contains("val viewing = viewerStart != null"))
        assertFalse(gallery.contains("if(captures.itemCount == 0) viewerStart = null"))
        assertTrue(gallery.contains("viewerUri=uri;viewerStart=position"))
        val viewer=File(source,"MainActivity.kt").readText().substringAfter("internal fun CaptureViewer(")
        assertTrue(viewer.contains("index.positionOf(android.net.Uri.parse(it))"))
        assertTrue(viewer.contains("onLocationChanged(item.uri.toString(),pager.settledPage)"))
        assertTrue(viewer.contains("pager.settledPage in 0 until captures.itemCount"))
    }
    @Test fun nonDestructiveActionsDoNotUseTheViewerDismissCallback() {
        val viewer=File(source,"MainActivity.kt").readText().substringAfter("internal fun CaptureViewer(").substringBefore("private fun ZoomableCapture(")
        assertFalse(viewer.contains("current, onDeleted"))
        assertTrue(viewer.contains("current, onChanged={updated,message ->"))
        assertTrue(viewer.contains("minimumRevision=revision+1"))
        val actions=File(source,"PrivateCaptureActions.kt").readText()
        assertTrue(actions.contains("onChanged(renamed,context.getString(R.string.rename_done))"))
        assertTrue(actions.contains("onChanged(item,context.getString(R.string.export_done))"))
    }
}
