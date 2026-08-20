package com.remotemedia.app.ui.remote

import androidx.compose.ui.graphics.Color

data class PlatformInfo(val displayName: String, val accent: Color)

// Order matters: more specific keys (youtubemusic, plutotv) must be checked
// before substrings they contain or could collide with (youtube).
private val KNOWN_PLATFORMS = listOf(
    "spotify" to PlatformInfo("Spotify", Color(0xFF1DB954)),
    "netflix" to PlatformInfo("Netflix", Color(0xFFE50914)),
    "paramount" to PlatformInfo("Paramount+", Color(0xFF0064FF)),
    "hbomax" to PlatformInfo("HBO Max", Color(0xFF8B5CF6)),
    "hbo" to PlatformInfo("HBO Max", Color(0xFF8B5CF6)),
    "disney" to PlatformInfo("Disney+", Color(0xFF113CCF)),
    "starplus" to PlatformInfo("Star+", Color(0xFF7209B7)),
    "primevideo" to PlatformInfo("Prime Video", Color(0xFF00A8E1)),
    "amazonmusic" to PlatformInfo("Amazon Music", Color(0xFF25D0D9)),
    "youtubemusic" to PlatformInfo("YouTube Music", Color(0xFFFF0000)),
    "youtube" to PlatformInfo("YouTube", Color(0xFFFF0000)),
    "crunchyroll" to PlatformInfo("Crunchyroll", Color(0xFFF47521)),
    "plutotv" to PlatformInfo("Pluto TV", Color(0xFFFFC72C)),
    "twitch" to PlatformInfo("Twitch", Color(0xFF9146FF)),
    "peacock" to PlatformInfo("Peacock", Color(0xFF5A189A)),
    "appletvplus" to PlatformInfo("Apple TV+", Color(0xFF000000)),
    "applemusic" to PlatformInfo("Apple Music", Color(0xFFFA243C)),
    "soundcloud" to PlatformInfo("SoundCloud", Color(0xFFFF5500)),
    "deezer" to PlatformInfo("Deezer", Color(0xFFA238FF)),
    "tidal" to PlatformInfo("Tidal", Color(0xFF000000)),
    "plex" to PlatformInfo("Plex", Color(0xFFE5A00D)),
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
