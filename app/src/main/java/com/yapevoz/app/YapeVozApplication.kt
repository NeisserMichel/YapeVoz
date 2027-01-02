package com.yapevoz.app

import android.app.Application
import com.yapevoz.app.cloud.CloudSyncManager
import com.yapevoz.app.data.YapeRepository
import com.yapevoz.app.tts.YapeVoiceAnnouncer

class YapeVozApplication : Application() {

    lateinit var repository: YapeRepository
        private set

    lateinit var voiceAnnouncer: YapeVoiceAnnouncer
        private set

    lateinit var cloudSyncManager: CloudSyncManager
        private set

    override fun onCreate() {
        super.onCreate()
        repository = YapeRepository(this)
        voiceAnnouncer = YapeVoiceAnnouncer(this)
        cloudSyncManager = CloudSyncManager(this, repository, voiceAnnouncer)
    }
}
