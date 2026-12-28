package com.silvershadow.ezscreenshot

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Opaque pastel pills remain legible over light/dark photos, independent of wallpaper accents. */
@Composable
internal fun StorageBadge(isPublic: Boolean, modifier: Modifier = Modifier) {
    val description = stringResource(if (isPublic) R.string.storage_public_badge else R.string.storage_private_badge)
    val background = Color(if (isPublic) 0xFFDDEFE3 else 0xFFF6DFDF)
    val ink = Color(if (isPublic) 0xFF205638 else 0xFF793333)
    Surface(
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        color = background,
        contentColor = ink,
        border = BorderStroke(1.dp, ink),
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(
            stringResource(if (isPublic) R.string.storage_public_compact else R.string.storage_private_compact),
            Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
