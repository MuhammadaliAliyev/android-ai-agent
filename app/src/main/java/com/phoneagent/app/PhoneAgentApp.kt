package com.phoneagent.app

import android.app.Application
import com.phoneagent.app.data.PhoneAgentDatabase
import com.phoneagent.app.data.StorageHygieneManager
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class PhoneAgentApp : Application() {

    @Inject lateinit var database: PhoneAgentDatabase

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Automatic background storage hygiene so app data never grows unbounded
        appScope.launch {
            StorageHygieneManager.cleanStaleTempFiles(this@PhoneAgentApp)
            StorageHygieneManager.pruneDatabaseIfNeeded(database)
        }
    }
}
