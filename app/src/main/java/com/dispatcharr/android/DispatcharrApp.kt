package com.dispatcharr.android

import android.app.Application
import com.dispatcharr.android.data.local.FavoritesStore
import com.dispatcharr.android.data.local.ServerStore
import com.dispatcharr.android.data.remote.SessionManager

/**
 * Very small manual DI container. The app is intentionally dependency-light:
 * single-process, single-user, no Hilt needed at this scale.
 */
class DispatcharrApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(app: Application) {
    val serverStore = ServerStore(app)
    val favoritesStore = FavoritesStore(app)
    val sessionManager = SessionManager(app, serverStore)
}
