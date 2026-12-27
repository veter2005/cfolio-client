package cc.vmukha.cfolio

import android.app.Application
import cc.vmukha.cfolio.auth.AuthRepository
import cc.vmukha.cfolio.data.SettingsStore

class CfolioApp : Application() {
    lateinit var settings: SettingsStore
        private set
    lateinit var auth: AuthRepository
        private set

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
        auth = AuthRepository(settings)
    }
}
