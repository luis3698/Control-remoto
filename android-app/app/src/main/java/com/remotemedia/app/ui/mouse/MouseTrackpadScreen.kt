package com.remotemedia.app.ui.mouse

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import com.remotemedia.app.ui.components.Brand
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val FLUSH_INTERVAL_MS = 30L

/**
 * Fullscreen trackpad: dragging moves the PC's real cursor by the relative
 * finger delta, a double-tap sends a left click. Raw drag callbacks can fire
 * far more often (~60-120Hz) than is sensible to put on the wire one-for-
 * one, so deltas are accumulated in a plain (non-Compose-state) array and
 * flushed by a fixed ~30Hz ticker instead.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MouseTrackpadScreen(viewModel: MouseViewModel, onClose: () -> Unit) {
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
            }
        }

        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .background(Brand.Navy)
                // Both detectors must run inside ONE pointerInput block (as
                // sibling coroutines sharing the same event stream) rather
                // than as two separate .pointerInput() modifiers -- two
                // independent gesture detectors on the same node fight over
                // event consumption (the drag detector consuming movement
                // makes the tap detector's internal drag-cancellation logic
                // abort double-tap recognition), which is what made both
                // gestures unreliable.
                .pointerInput(Unit) {
                    coroutineScope {
                        launch {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                pendingDx[0] += dragAmount.x
                                pendingDy[0] += dragAmount.y
                            }
                        }
                        launch {
                            detectTapGestures(onDoubleTap = { viewModel.onClick() })
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "Arrastra para mover el cursor\nDoble toque = clic",
                color = Color.White.copy(alpha = 0.6f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}
