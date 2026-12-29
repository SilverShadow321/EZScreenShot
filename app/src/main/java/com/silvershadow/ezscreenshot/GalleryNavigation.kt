package com.silvershadow.ezscreenshot

/** Shared navigation decisions; transient paging emptiness must not discard saved viewer state. */
internal object GalleryNavigation {
    enum class Back { Ignore, CancelSelection, Home }
    fun back(selecting: Boolean, busy: Boolean) = when {
        busy -> Back.Ignore
        selecting -> Back.CancelSelection
        else -> Back.Home
    }
    fun restorePosition(stablePosition: Int?, fallback: Int, count: Int): Int? =
        if(count<=0) null else (stablePosition ?: fallback).coerceIn(0,count-1)
}
