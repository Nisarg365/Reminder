package com.example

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
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.BeeperScreen
import com.example.ui.BeeperViewModel
import com.example.ui.theme.PulseFiveTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PulseFiveTheme {
                val context = LocalContext.current
                val viewModel: BeeperViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    viewModel.setNotificationHintVisible(!granted)
                }

                LaunchedEffect(uiState.status.isRunning) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val hasPermission = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!hasPermission && uiState.status.isRunning) {
                            viewModel.setNotificationHintVisible(true)
                        } else if (hasPermission) {
                            viewModel.setNotificationHintVisible(false)
                        }
                    }
                }

                BeeperScreen(
                    uiState = uiState,
                    onToggleBeeper = {
                        val turningOn = !uiState.status.isRunning
                        if (turningOn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val hasPermission = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!hasPermission) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        viewModel.toggleBeeper()
                    },
                    onResetCycle = viewModel::resetCycle,
                    onSelectInterval = viewModel::selectIntervalSeconds,
                    onSelectTone = viewModel::selectTone,
                    onVolumeChange = viewModel::updateVolume,
                    onVibrateChange = viewModel::setVibrateEnabled,
                    onTestBeep = viewModel::testBeepNow,
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onDismissNotificationHint = {
                        viewModel.setNotificationHintVisible(false)
                    },
                )
            }
        }
    }
}
