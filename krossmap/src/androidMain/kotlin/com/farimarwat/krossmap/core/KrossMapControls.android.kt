package com.farimarwat.krossmap.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Material buttons for [KrossMapControl]s, styled from the app's MaterialTheme. */
@Composable
internal fun KrossMapControls(specs: List<ControlSpec>, modifier: Modifier = Modifier) {
    if (specs.isEmpty()) return
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.End
    ) {
        specs.forEach { spec ->
            key(spec.key) { ControlButton(spec) }
        }
    }
}

@Composable
private fun ControlButton(spec: ControlSpec) {
    val colors = MaterialTheme.colorScheme
    val container = if (spec.isActive) colors.primary else colors.surface
    val content = if (spec.isActive) colors.onPrimary else colors.primary

    SmallFloatingActionButton(
        onClick = spec.onClick,
        modifier = Modifier
            .size(48.dp)
            .semantics { contentDescription = spec.contentDescription },
        containerColor = container,
        contentColor = content,
        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp)
    ) {
        when (val icon = spec.icon) {
            is ControlIcon.Vector -> Icon(
                imageVector = icon.imageVector,
                contentDescription = null,
                modifier = Modifier.size(24.dp)
            )
            is ControlIcon.Label -> Text(
                text = icon.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
