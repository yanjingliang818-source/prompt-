package com.workflowai.gemora

import android.app.Application
import com.workflowai.gemora.core.data.GemoraDatabase
import com.workflowai.gemora.core.data.GemoraRepository
import com.workflowai.gemora.core.data.MoraMediaStore
import com.workflowai.gemora.core.data.security.AndroidKeystoreApiKeyStore
import com.workflowai.gemora.core.data.security.ApiKeyStore
import com.workflowai.gemora.core.data.settings.AppSettingsStore
import com.workflowai.gemora.core.network.DeepSeekApi
import com.workflowai.gemora.core.network.DeepSeekClient

class GemoraApplication : Application() {
    lateinit var container: GemoraContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = GemoraContainer(this)
    }
}

class GemoraContainer(application: Application) {
    val database: GemoraDatabase = GemoraDatabase.create(application)
    val repository: GemoraRepository = GemoraRepository(database)
    val mediaStore: MoraMediaStore = MoraMediaStore(application)
    val settings: AppSettingsStore = AppSettingsStore(application)
    val apiKeyStore: ApiKeyStore = AndroidKeystoreApiKeyStore(application)
    val deepSeek: DeepSeekApi = DeepSeekClient()
}
