package com.yapevoz.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.yapevoz.app.ui.YapeVozScreen
import com.yapevoz.app.ui.theme.YapeVozTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as YapeVozApplication

        setContent {
            YapeVozTheme {
                YapeVozScreen(
                    repository = app.repository,
                    voiceAnnouncer = app.voiceAnnouncer,
                    cloudSyncManager = app.cloudSyncManager
                )
            }
        }
    }
}
