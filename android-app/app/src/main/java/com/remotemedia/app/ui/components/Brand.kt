package com.remotemedia.app.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Fixed brand palette (from the app's icon) -- used instead of per-device
 * dynamic color so both screens keep a consistent identity. */
object Brand {
    val Blue = Color(0xFF147BFF)
    val Purple = Color(0xFF7B2CFF)
    val Navy = Color(0xFF0D1B33)
}

/** The pill-shaped outlined button used throughout both the pairing and
 * remote-control screens. */
@Composable
fun PillButton(
    label: String,
    accent: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
    ) {
        Text(label)
    }
}
