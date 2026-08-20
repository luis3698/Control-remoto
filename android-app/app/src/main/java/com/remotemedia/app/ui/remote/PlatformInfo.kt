package com.remotemedia.app.ui.remote

import androidx.compose.ui.graphics.Color

data class PlatformInfo(val displayName: String, val accent: Color)

// Order matters: more specific keys (youtubemusic) must be checked before
// substrings they contain (youtube).
private val KNOWN_PLATFORMS = listOf(
    "spotify" to PlatformInfo("Spotify", Color(0xFF1DB954)),
    "netflix" to PlatformInfo("Netflix", Color(0xFFE50914)),
    "paramount" to PlatformInfo("Paramount+", Color(0xFF0064FF)),
    "hbomax" to PlatformInfo("HBO Max", Color(0xFF8B5CF6)),
    "hbo" to PlatformInfo("HBO Max", Color(0xFF8B5CF6)),
    "disney" to PlatformInfo("Disney+", Color(0xFF113CCF)),
    "primevideo" to PlatformInfo("Prime Video", Color(0xFF00A8E1)),
    "youtubemusic" to PlatformInfo("YouTube Music", Color(0xFFFF0000)),
    "youtube" to PlatformInfo("YouTube", Color(0xFFFF0000)),
    "vlc" to PlatformInfo("VLC", Color(0xFFFF8800)),
    "wmplayer" to PlatformInfo("Windows Media Player", Color(0xFF707070)),
    "msedge" to PlatformInfo("Microsoft Edge", Color(0xFF0078D7)),
    "chrome" to PlatformInfo("Google Chrome", Color(0xFF4285F4)),
    "firefox" to PlatformInfo("Firefox", Color(0xFFFF7139)),
)

private val DEFAULT_PLATFORM = PlatformInfo("Reproductor", Color(0xFF6750A4))

fun platformFor(appId: String, title: String, artist: String): PlatformInfo {
    val haystack = "$appId $title $artist".lowercase()
    return KNOWN_PLATFORMS.firstOrNull { (key, _) -> haystack.contains(key) }?.second ?: DEFAULT_PLATFORM
}
