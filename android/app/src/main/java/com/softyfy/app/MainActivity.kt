package com.softyfy.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import com.softyfy.app.player.PlaybackService
import com.softyfy.app.ui.navigation.AppNav
import com.softyfy.app.ui.theme.SoftyFyTheme

class MainActivity : ComponentActivity() {
    companion object {
        private const val REQUEST_NOTIFICATIONS = 1001
    }

    private val nowPlayingRequest = mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Start the playback service as a foreground service while the app is
        // visible so Android 12+ never blocks a foreground restart after the
        // screen locks or the user switches apps.
        ContextCompat.startForegroundService(
            this,
            Intent(this, PlaybackService::class.java),
        )

        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                REQUEST_NOTIFICATIONS,
            )
        }

        if (isNowPlayingIntent(intent)) nowPlayingRequest.value++

        setContent {
            SoftyFyTheme(darkTheme = true) {
                AppNav(nowPlayingRequest = nowPlayingRequest.value)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (isNowPlayingIntent(intent)) nowPlayingRequest.value++
    }

    private fun isNowPlayingIntent(intent: Intent?): Boolean =
        intent?.data?.let { uri ->
            uri.scheme == "softyfy" && uri.host == "now-playing"
        } ?: false
}
