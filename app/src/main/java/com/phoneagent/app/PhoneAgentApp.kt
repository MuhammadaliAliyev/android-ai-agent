package com.phoneagent.app

import android.app.Application
import com.phoneagent.app.data.PhoneAgentDatabase
import com.phoneagent.app.data.StorageHygieneManager
import com.phoneagent.app.system.InAppApkInstaller
import com.phoneagent.app.system.LiveWebTools
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltAndroidApp
class PhoneAgentApp : Application() {

    @Inject lateinit var database: PhoneAgentDatabase
    @Inject lateinit var okHttpClient: OkHttpClient

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        LiveWebTools.httpClient = okHttpClient
        InAppApkInstaller.httpClient = okHttpClient
        // Automatic background storage hygiene so app data never grows unbounded
        appScope.launch {
            StorageHygieneManager.cleanStaleTempFiles(this@PhoneAgentApp)
            StorageHygieneManager.pruneDatabaseIfNeeded(database)
        }
    }
}
