package com.silvershadow.ezscreenshot

/** Offset keys are starts for refresh/append and exclusive ends for prepend.
 * Initial refresh and later page sizes need not match. */
internal object GalleryPaging {
    data class Window(val offset: Int, val count: Int)
    fun window(key: Int?, requested: Int, total: Int, prepend: Boolean): Window {
        require(requested > 0 && total >= 0)
        if(prepend) {
            val end=(key ?: 0).coerceIn(0,total)
            val start=maxOf(0,end-requested)
            return Window(start,end-start)
        }
        val start=(key ?: 0).coerceIn(0,maxOf(0,total-1))
        return Window(start,minOf(requested,total-start))
    }
}
