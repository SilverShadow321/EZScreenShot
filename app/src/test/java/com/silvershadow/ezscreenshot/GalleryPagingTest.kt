package com.silvershadow.ezscreenshot

import org.junit.Assert.*
import org.junit.Test

class GalleryPagingTest {
    @Test fun prependIsAdjacentToLargerInitialRefresh() {
        val middle=GalleryPaging.window(240,96,10000,false)
        val before=GalleryPaging.window(middle.offset,48,10000,true)
        assertEquals(192,before.offset)
        assertEquals(middle.offset,before.offset+before.count)
    }
    @Test fun differentSizedLoadsCoverLibraryWithoutGapsOrDuplicates() {
        val rows=mutableListOf<Int>()
        var next=GalleryPaging.window(500,96,1000,false)
        rows.addAll(next.offset until next.offset+next.count)
        var previous=next.offset
        while(previous>0) {
            val w=GalleryPaging.window(previous,48,1000,true)
            rows.addAll(0,(w.offset until w.offset+w.count).toList());previous=w.offset
        }
        var after=next.offset+next.count
        while(after<1000) {
            val w=GalleryPaging.window(after,48,1000,false)
            rows.addAll(w.offset until w.offset+w.count);after=w.offset+w.count
        }
        assertEquals((0 until 1000).toList(),rows)
    }
    @Test fun emptyAndPartialEndLoadsStayInsideKnownCount() {
        assertEquals(GalleryPaging.Window(0,0),GalleryPaging.window(null,96,0,false))
        assertEquals(GalleryPaging.Window(0,7),GalleryPaging.window(7,48,10,true))
        assertEquals(GalleryPaging.Window(9999,1),GalleryPaging.window(20000,96,10000,false))
    }
}
