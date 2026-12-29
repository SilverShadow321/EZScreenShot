package com.silvershadow.ezscreenshot

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Shared app-style outline for every popup action; native dialogs still flow long actions. */
@Composable
internal fun DialogActionButton(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val ink = if (destructive) colors.error else colors.primary
    val outline = if (!enabled) colors.onSurface.copy(alpha = .12f)
        else if (destructive) ink else colors.outline
    // Native AlertDialog action rows can wrap with no cross-axis gap. Keep spacing
    // OUTSIDE the outlined surface so adjacent borders are always at least 8dp apart.
    Box(Modifier.padding(4.dp)) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.heightIn(min = 48.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = ink),
        border = BorderStroke(1.dp, outline),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        // Never strand a final letter on another line. Full text remains in accessibility semantics.
        Text(label, softWrap = false, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    }
}
