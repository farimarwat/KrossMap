package com.farimarwat.krossmap.core

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Gap between the bottom of the icon (or the pin tip) and the label. */
private val LABEL_GAP = 2.dp

/**
 * The title shown under a marker. Its top is anchored on the coordinate, so a transparent
 * spacer pushes the visible pill below the icon, which is centered on that coordinate.
 */
@Composable
internal fun MarkerLabel(title: String, iconSize: Dp?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height((iconSize?.let { it / 2 } ?: 0.dp) + LABEL_GAP))
        BasicText(
            text = title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = Color(0xFF1C1C1E), fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            modifier = Modifier
                .widthIn(max = 160.dp)
                .shadow(2.dp, RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = 0.92f), RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
