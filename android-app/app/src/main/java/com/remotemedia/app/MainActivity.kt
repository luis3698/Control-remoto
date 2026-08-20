package com.remotemedia.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.remotemedia.app.network.ConnectionState
import com.remotemedia.app.notifications.SessionNotifier
import com.remotemedia.app.ui.AppViewModelFactory
import com.remotemedia.app.ui.mouse.MouseTrackpadScreen
import com.remotemedia.app.ui.mouse.MouseViewModel
import com.remotemedia.app.ui.pairing.PairingScreen
import com.remotemedia.app.ui.pairing.PairingViewModel
import com.remotemedia.app.ui.remote.RemoteControlScreen
import com.remotemedia.app.ui.remote.RemoteControlViewModel
import com.remotemedia.app.ui.theme.ControlRemotoTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as RemoteMediaApp
        SessionNotifier(this, app.connectionRepository.sessions, lifecycleScope).start()

        // Give a pending auto-reconnect (started in RemoteMediaApp.onCreate)
        // a bounded window to resolve before showing any UI, so a
        // successful reconnect never flashes the pairing screen first.
        var keepSplashOnScreen = true
        splashScreen.setKeepOnScreenCondition { keepSplashOnScreen }
        lifecycleScope.launch {
            withTimeoutOrNull(1800) {
                app.connectionRepository.connectionState.first {
                    it != ConnectionState.Idle && it != ConnectionState.Connecting
                }
            }
            keepSplashOnScreen = false
        }

        val factory = AppViewModelFactory(app)
        setContent {
            ControlRemotoTheme {
                RequestNotificationPermission()

                val navController = rememberNavController()
                val pairingViewModel: PairingViewModel = viewModel(factory = factory)
                val remoteViewModel: RemoteControlViewModel = viewModel(factory = factory)
                val mouseViewModel: MouseViewModel = viewModel(factory = factory)
                val connectionState by pairingViewModel.connectionState.collectAsState()

                LaunchedEffect(connectionState) {
                    val current = navController.currentDestination?.route
                    if (connectionState is ConnectionState.Connected && current != "remote" && current != "mouse") {
                        navController.navigate("remote") {
                            popUpTo("pairing") { inclusive = true }
                        }
                    }
                }

                NavHost(navController = navController, startDestination = "pairing") {
                    composable("pairing") { PairingScreen(pairingViewModel) }
                    composable("remote") {
                        RemoteControlScreen(remoteViewModel, onOpenMouse = { navController.navigate("mouse") })
                    }
                    composable("mouse") {
                        MouseTrackpadScreen(mouseViewModel, onClose = { navController.popBackStack() })
                    }
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun RequestNotificationPermission() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
