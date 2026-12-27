package com.example.one

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.example.one.ui.theme.OneTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ReportWorker.schedule(this)
        setContent {
            OneTheme {
                val service = Intent(this, RecordingService::class.java)
                val launcher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) { result ->
                    if (result[Manifest.permission.RECORD_AUDIO] == true) {
                        ContextCompat.startForegroundService(this, service)
                    }
                }

                AppScreen {
                    if (RecordingService.isRecording) {
                        stopService(service)
                    } else {
                        launcher.launch(
                            arrayOf(
                                Manifest.permission.RECORD_AUDIO,
                                Manifest.permission.POST_NOTIFICATIONS
                            )
                        )
                    }
                }
            }
        }
    }
}