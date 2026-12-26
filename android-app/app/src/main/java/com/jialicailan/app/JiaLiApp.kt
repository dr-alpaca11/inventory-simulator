package com.jialicailan.app

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.jialicailan.app.data.FamilyStore
import com.jialicailan.app.data.PrefsManager
import com.jialicailan.app.sync.FamilySyncManager
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class JiaLiApp : Application() {

    lateinit var httpClient: OkHttpClient
        private set
    lateinit var prefs: PrefsManager
        private set
    lateinit var store: FamilyStore
        private set
    lateinit var syncManager: FamilySyncManager
        private set

    private var startedActivities = 0

    override fun onCreate() {
        super.onCreate()
        httpClient = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .connectionPool(ConnectionPool(4, 30, TimeUnit.SECONDS))
            .followRedirects(true)
            .build()

        prefs = PrefsManager(this)
        store = FamilyStore(this, prefs)
        syncManager = FamilySyncManager(this, httpClient, prefs, store)

        // 仅在 App 处于前台时开启同步，切到后台自动释放端口与内存（专为 4GB 老手机优化）
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                if (startedActivities == 0) {
                    syncManager.startForegroundSync()
                }
                startedActivities++
            }

            override fun onActivityStopped(activity: Activity) {
                startedActivities = (startedActivities - 1).coerceAtLeast(0)
                if (startedActivities == 0) {
                    syncManager.stopForegroundSync()
                }
            }

            override fun onActivityCreated(a: Activity, s: Bundle?) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, out: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }
}
