package com.remotemedia.app.ui.remote

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.remotemedia.app.network.ConnectionState
import com.remotemedia.app.network.SessionInfo
import com.remotemedia.app.ui.components.PillButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemoteControlScreen(viewModel: RemoteControlViewModel, onOpenMouse: () -> Unit) {
    val sessions by viewModel.sessions.collectAsState()
    val selected by viewModel.selectedSession.collectAsState()
    val connectionState by viewModel.connectionState.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Control Remoto") },
                actions = {
                    if (sessions.isNotEmpty()) {
                        TextButton(onClick = onOpenMouse) { Text("Mouse") }
                    }
                },
            )
        },
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
            when {
                sessions.isEmpty() -> IdleView(connectionState)
                selected == null -> SessionPickerView(sessions, onSelect = viewModel::select)
                sessions.size > 1 -> SwipeableSessionsView(sessions, selected!!, viewModel)
                else -> ActiveControlsView(session = selected!!, viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun IdleView(connectionState: ConnectionState) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // A dropped connection also shows an empty session list, so without
        // this the screen would look identical to "connected but nothing
        // playing" -- misleading right when the user most needs to know
        // the app is reconnecting on its own instead of stuck.
        if (connectionState is ConnectionState.Failed || connectionState is ConnectionState.Connecting) {
            Text("Reconectando con la PC...", style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            Text("La conexion se interrumpio, reintentando sola", style = MaterialTheme.typography.bodySmall)
        } else {
            Text("Esperando reproduccion en la PC...", style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            Text("Abre Spotify, VLC, Netflix o un video en el navegador", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun SessionPickerView(sessions: List<SessionInfo>, onSelect: (String) -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Elige que reproducir", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(sessions, key = { it.session_id }) { session ->
                val platform = platformFor(session.app_id, session.title, session.artist)
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onSelect(session.session_id) },
                    colors = CardDefaults.cardColors(containerColor = platform.accent.copy(alpha = 0.12f)),
                ) {
                    ListItem(
                        headlineContent = { Text(session.title.ifBlank { "(sin titulo)" }, maxLines = 1) },
                        supportingContent = { Text(platform.displayName) },
                        leadingContent = {
                            Box(
                                modifier = Modifier.size(12.dp).background(platform.accent, CircleShape),
                            )
                        },
                        colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
            }
        }
    }
}

/** Swipe left/right between active sessions' controls -- the only way to
 * switch players from this screen (no extra button duplicates this; it's
 * a plain horizontal scroll). The pager and the ViewModel's selection stay
 * in sync in both directions: finishing a swipe updates the selection, and
 * a selection change from elsewhere (the full picker, or a session_id being
 * silently reassigned) animates the pager to match -- but only when the
 * user isn't already mid-drag, so a programmatic correction never fights a
 * finger swipe. */
@Composable
private fun SwipeableSessionsView(sessions: List<SessionInfo>, selected: SessionInfo, viewModel: RemoteControlViewModel) {
    val pagerState = rememberPagerState(pageCount = { sessions.size })

    LaunchedEffect(selected.session_id, sessions) {
        val targetPage = sessions.indexOfFirst { it.session_id == selected.session_id }
        if (targetPage >= 0 && targetPage != pagerState.currentPage && !pagerState.isScrollInProgress) {
            pagerState.animateScrollToPage(targetPage)
        }
    }

    LaunchedEffect(pagerState.currentPage, sessions) {
        val page = pagerState.currentPage
        if (page in sessions.indices) {
            viewModel.select(sessions[page].session_id)
        }
    }

    HorizontalPager(state = pagerState, key = { sessions.getOrNull(it)?.session_id ?: it }) { page ->
        val session = sessions.getOrNull(page) ?: return@HorizontalPager
        ActiveControlsView(session = session, viewModel = viewModel)
    }
}

@Composable
private fun ActiveControlsView(session: SessionInfo, viewModel: RemoteControlViewModel) {
    val platform = platformFor(session.app_id, session.title, session.artist)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.padding(24.dp).fillMaxWidth(),
    ) {
        Text(
            platform.displayName.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            color = platform.accent,
            fontWeight = FontWeight.Bold,
        )
        Text(
            session.title.ifBlank { "(sin titulo)" },
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        if (session.artist.isNotBlank()) {
            Text(session.artist, style = MaterialTheme.typography.bodyMedium)
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Skip (previous/next track) and seek (rewind/fast-forward within
        // the track) are independent capabilities -- some platforms report
        // both, some only one, some neither. Only show what this session
        // actually reports supporting, instead of guessing one layout for
        // everyone.
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            if (session.can_previous) {
                PillButton(label = "Anterior", accent = platform.accent, onClick = { viewModel.onPrevious(session) })
            }
            FilledIconButton(
                onClick = { viewModel.onPlayPause(session) },
                enabled = session.can_play_pause,
                modifier = Modifier.size(72.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = platform.accent),
            ) {
                Text(if (session.is_playing) "❙❙" else "▶", color = Color.White, style = MaterialTheme.typography.titleLarge)
            }
            if (session.can_next) {
                PillButton(label = "Siguiente", accent = platform.accent, onClick = { viewModel.onNext(session) })
            }
        }

        if (session.can_rewind || session.can_fast_forward) {
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                if (session.can_rewind) {
                    PillButton(label = "« 10s", accent = platform.accent, onClick = { viewModel.onRewind(session) })
                }
                if (session.can_fast_forward) {
                    PillButton(label = "10s »", accent = platform.accent, onClick = { viewModel.onFastForward(session) })
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton(label = "Vol -", accent = platform.accent, onClick = viewModel::onVolumeDown)
            PillButton(label = "Silencio", accent = platform.accent, onClick = viewModel::onMute)
            PillButton(label = "Vol +", accent = platform.accent, onClick = viewModel::onVolumeUp)
        }
    }
}
