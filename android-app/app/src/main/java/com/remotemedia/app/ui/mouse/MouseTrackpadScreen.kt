package com.remotemedia.app.ui.mouse

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.remotemedia.app.ui.components.Brand
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val FLUSH_INTERVAL_MS = 16L // ~60Hz, smoother than the previous ~33Hz
private const val SCROLL_PX_PER_UNIT = 28f
private const val DEFAULT_SENSITIVITY = 1.4f

/**
 * Fullscreen trackpad, laid out like a laptop's: a large move/click surface,
 * a scroll strip along the right edge, and dedicated left/right-click bars
 * at the bottom so those actions don't rely purely on gesture recognition.
 *
 * Surface gestures: drag moves the cursor, tap = left click, double-tap =
 * double-click, long-press = right click. Raw callbacks can fire far more
 * often (~60-120Hz) than is sensible to put on the wire one-for-one, so
 * deltas are accumulated in plain (non-Compose-state) arrays and flushed by
 * a fixed ticker instead.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MouseTrackpadScreen(viewModel: MouseViewModel, onClose: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    var sensitivity by remember { mutableFloatStateOf(DEFAULT_SENSITIVITY) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Trackpad") },
                navigationIcon = { TextButton(onClick = onClose) { Text("‹ Volver") } },
            )
        },
    ) { padding ->
        val pendingDx = remember { FloatArray(1) }
        val pendingDy = remember { FloatArray(1) }
        val pendingScroll = remember { FloatArray(1) }

        LaunchedEffect(Unit) {
            while (isActive) {
                delay(FLUSH_INTERVAL_MS)
                val dx = pendingDx[0]
                val dy = pendingDy[0]
                if (dx != 0f || dy != 0f) {
                    val dxInt = dx.toInt()
                    val dyInt = dy.toInt()
                    // Keep the fractional remainder instead of discarding it,
                    // so a slow drag (sub-pixel-per-tick) still accumulates
                    // into real movement instead of being truncated to zero
                    // on every single flush.
                    pendingDx[0] = dx - dxInt
                    pendingDy[0] = dy - dyInt
                    if (dxInt != 0 || dyInt != 0) {
                        viewModel.onMove(dxInt, dyInt)
                    }
                }
                val scroll = pendingScroll[0]
                if (scroll != 0f) {
                    val units = (scroll / SCROLL_PX_PER_UNIT).toInt()
                    if (units != 0) {
                        pendingScroll[0] = scroll - units * SCROLL_PX_PER_UNIT
                        viewModel.onScroll(units)
                    }
                }
            }
        }

        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            SensitivityRow(sensitivity, onChange = { sensitivity = it })

            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                TrackpadSurface(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onDrag = { amount ->
                        pendingDx[0] += amount.x * sensitivity
                        pendingDy[0] += amount.y * sensitivity
                    },
                    onTap = { viewModel.onLeftClick() },
                    onDoubleTap = { viewModel.onDoubleClick() },
                    onLongPress = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.onRightClick()
                    },
                )
                ScrollStrip(
                    modifier = Modifier.width(64.dp).fillMaxHeight(),
                    onScroll = { dy -> pendingScroll[0] += dy },
                )
            }

            ClickButtonsRow(
                onLeftClick = { viewModel.onLeftClick() },
                onRightClick = { viewModel.onRightClick() },
            )
        }
    }
}

@Composable
private fun SensitivityRow(sensitivity: Float, onChange: (Float) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Sensibilidad", style = MaterialTheme.typography.labelMedium)
        Slider(
            value = sensitivity,
            onValueChange = onChange,
            valueRange = 0.5f..3f,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            colors = SliderDefaults.colors(thumbColor = Brand.Blue, activeTrackColor = Brand.Blue),
        )
    }
}

@Composable
private fun TrackpadSurface(
    modifier: Modifier,
    onDrag: (androidx.compose.ui.geometry.Offset) -> Unit,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    Box(
        modifier = modifier
            .background(Brand.Navy)
            // All gestures must run inside ONE pointerInput block (as sibling
            // coroutines sharing the same event stream) rather than as
            // separate .pointerInput() modifiers -- independent gesture
            // detectors on the same node fight over event consumption.
            .pointerInput(Unit) {
                coroutineScope {
                    launch {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onDrag(dragAmount)
                        }
                    }
                    launch {
                        detectTapGestures(
                            onTap = { onTap() },
                            onDoubleTap = { onDoubleTap() },
                            onLongPress = { onLongPress() },
                        )
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "Arrastra para mover\nToque = clic · doble toque = doble clic\nMantener presionado = clic derecho",
            color = Color.White.copy(alpha = 0.6f),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun ScrollStrip(modifier: Modifier, onScroll: (Float) -> Unit) {
    Box(
        modifier = modifier
            .background(Brand.Navy.copy(alpha = 0.6f))
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onScroll(dragAmount.y)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("▲", color = Color.White.copy(alpha = 0.4f), style = MaterialTheme.typography.titleMedium)
            Text(
                "Scroll",
                color = Color.White.copy(alpha = 0.4f),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(vertical = 4.dp),
            )
            Text("▼", color = Color.White.copy(alpha = 0.4f), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun ClickButtonsRow(onLeftClick: () -> Unit, onRightClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().height(56.dp)) {
        ClickBar(text = "Clic izquierdo", modifier = Modifier.weight(1f).fillMaxHeight(), onClick = onLeftClick)
        ClickBar(text = "Clic derecho", modifier = Modifier.weight(1f).fillMaxHeight(), onClick = onRightClick)
    }
}

@Composable
private fun ClickBar(text: String, modifier: Modifier, onClick: () -> Unit) {
    val pressed = remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .background(if (pressed.value) Brand.Blue.copy(alpha = 0.35f) else Brand.Navy.copy(alpha = 0.85f))
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressed.value = true
                        tryAwaitRelease()
                        pressed.value = false
                    },
                    onTap = { onClick() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelLarge)
    }
}
