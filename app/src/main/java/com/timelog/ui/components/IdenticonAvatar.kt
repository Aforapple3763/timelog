package com.timelog.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.timelog.domain.Identicon

/** The auto-generated account picture. */
@Composable
fun IdenticonAvatar(seed: Long?, modifier: Modifier = Modifier, size: Dp = 36.dp) {
    val icon = remember(seed) { seed?.let(Identicon::from) }
    val fg = icon?.let { Color.hsv(it.hue, 0.55f, 0.75f) } ?: Color.Gray
    val bg = icon?.let { Color.hsv(it.hue, 0.12f, 0.97f) } ?: Color.LightGray
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .padding(size * 0.18f),
    ) {
        if (icon != null) {
            Canvas(Modifier.size(size * 0.64f)) {
                val cell = this.size.width / Identicon.SIZE
                for (r in 0 until Identicon.SIZE) for (c in 0 until Identicon.SIZE) {
                    if (icon.isFilled(r, c)) {
                        // Slight overlap avoids hairline gaps between cells.
                        drawRect(fg, Offset(c * cell, r * cell), Size(cell + 0.5f, cell + 0.5f))
                    }
                }
            }
        }
    }
}
