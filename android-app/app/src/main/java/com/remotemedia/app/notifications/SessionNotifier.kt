package com.remotemedia.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.remotemedia.app.network.SessionInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

private const val CHANNEL_ID = "now_playing"
private const val NOTIFICATION_ID = 1

/**
 * Fires a local notification when the session list goes from empty to
 * non-empty while the app is backgrounded. Purely local -- no push service
 * involved.
 */
class SessionNotifier(
    private val context: Context,
    private val sessions: StateFlow<List<SessionInfo>>,
    private val scope: CoroutineScope,
) {
    private var appInForeground = true

    fun start() {
        createChannel()
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) { appInForeground = true }
            override fun onStop(owner: LifecycleOwner) { appInForeground = false }
        })
        scope.launch {
            var wasActive = false
            sessions.collect { list ->
                val active = list.isNotEmpty()
                if (active && !wasActive && !appInForeground) {
                    notify(list.first())
                }
                wasActive = active
            }
        }
    }

    private fun notify(session: SessionInfo) {
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("Control remoto disponible")
            .setContentText(session.title.ifBlank { "Reproduccion activa en tu PC" })
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setAutoCancel(true)
            .build()
        val manager = NotificationManagerCompat.from(context)
        if (manager.areNotificationsEnabled()) {
            try {
                manager.notify(NOTIFICATION_ID, notification)
            } catch (e: SecurityException) {
                // POST_NOTIFICATIONS not granted; nothing to do.
            }
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Reproduccion activa", NotificationManager.IMPORTANCE_DEFAULT)
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
}
