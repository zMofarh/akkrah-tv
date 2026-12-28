package com.ultratv.tv.nativeapp.data.config

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import com.google.firebase.Firebase
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.google.firebase.remoteconfig.remoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import com.ultratv.tv.nativeapp.R
import kotlinx.coroutines.tasks.await

data class AkkrahTvRemoteConfig(
    val serverUrl: String,
    val storeUrl: String,
    val whatsappSupport: String,
    val announcementText: String,
    val announcementActive: Boolean = false,
    val updateRepo: String = "",
)

object AkkrahRemoteConfig {
    private const val DEFAULT_SERVER_URL = "http://rampro.online:8080"

    suspend fun fetch(): AkkrahTvRemoteConfig = runCatching {
        val rc = Firebase.remoteConfig
        rc.setConfigSettingsAsync(remoteConfigSettings { minimumFetchIntervalInSeconds = 300 }).await()
        rc.setDefaultsAsync(
            mapOf(
                "serverUrl" to DEFAULT_SERVER_URL,
                "storeUrl" to "https://salla.sa",
                "whatsappSupport" to "",
                "announcementText" to "",
                "announcementActive" to false,
                "updateRepo" to "",
            ),
        ).await()
        rc.fetchAndActivate().await()
        AkkrahTvRemoteConfig(
            serverUrl = rc.getString("serverUrl").trim().trimEnd('/').ifEmpty { DEFAULT_SERVER_URL },
            storeUrl = rc.getString("storeUrl").trim(),
            whatsappSupport = rc.getString("whatsappSupport").trim(),
            announcementText = rc.getString("announcementText").trim(),
            announcementActive = rc.getBoolean("announcementActive"),
            updateRepo = rc.getString("updateRepo").trim().removePrefix("https://github.com/").trim('/'),
        )
    }.getOrElse {
        AkkrahTvRemoteConfig(
            serverUrl = DEFAULT_SERVER_URL,
            storeUrl = "https://salla.sa",
            whatsappSupport = "",
            announcementText = "",
            announcementActive = false,
        )
    }
}

object AkkrahTopicSubscriber {
    fun subscribeDefaultTopics() {
        runCatching {
            val fcm = FirebaseMessaging.getInstance()
            fcm.subscribeToTopic("all_users")
            fcm.subscribeToTopic("tv_users")
        }
    }
}

class AkkrahMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        AkkrahTopicSubscriber.subscribeDefaultTopics()
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val title = message.notification?.title ?: message.data["title"] ?: getString(R.string.app_name)
        val body = message.notification?.body ?: message.data["body"] ?: return
        showNotification(title, body)
    }

    private fun showNotification(title: String, body: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "akkrah_marketing"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(channelId, "عكره TV", NotificationManager.IMPORTANCE_DEFAULT)
            nm.createNotificationChannel(ch)
        }
        val notif = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .build()
        nm.notify((System.currentTimeMillis() and 0x7FFFFFFF).toInt(), notif)
    }
}


@androidx.compose.runtime.Composable
fun AkkrahAnnouncementBanner() {
    var text by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    var dismissed by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        val cfg = AkkrahRemoteConfig.fetch()
        if (cfg.announcementActive && cfg.announcementText.isNotBlank()) {
            text = cfg.announcementText
        }
    }

    if (dismissed || text.isBlank()) return

    androidx.compose.foundation.layout.Box(
        modifier = androidx.compose.ui.Modifier
            .fillMaxSize()
            .padding(28.dp),
        contentAlignment = androidx.compose.ui.Alignment.BottomEnd,
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = androidx.compose.ui.Modifier
                .widthIn(max = 520.dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                .background(androidx.compose.ui.graphics.Color(0xF20D1628))
                .border(1.dp, androidx.compose.ui.graphics.Color(0xFF38BDF8), androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp),
        ) {
            com.ultratv.tv.nativeapp.ui.design.Text(
                text = text,
                color = androidx.compose.ui.graphics.Color.White,
                fontSize = 15.sp,
                modifier = androidx.compose.ui.Modifier.weight(1f),
            )
            com.ultratv.tv.nativeapp.ui.design.FocusSurface(
                onClick = { dismissed = true },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                bg = com.ultratv.tv.nativeapp.ui.design.Ux.Accent,
                focusedBg = androidx.compose.ui.graphics.Color(0xFF38BDF8),
            ) { _ ->
                com.ultratv.tv.nativeapp.ui.design.Text(
                    text = "إغلاق",
                    color = androidx.compose.ui.graphics.Color.White,
                    fontSize = 13.sp,
                    modifier = androidx.compose.ui.Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}
