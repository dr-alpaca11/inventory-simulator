package com.jialicailan.app.data

import android.content.Context
import com.jialicailan.app.model.AppMode

class PrefsManager(context: Context) {
    private val sp = context.getSharedPreferences("maishenme_prefs_v3", Context.MODE_PRIVATE)

    var memberName: String
        get() = (sp.getString("member_name", "奶奶") ?: "奶奶").ifBlank { "奶奶" }
        set(value) = sp.edit().putString("member_name", value.trim().ifBlank { "奶奶" }).apply()

    var appMode: AppMode
        get() = AppMode.fromId(sp.getString("app_mode", AppMode.MANAGER.id))
        set(value) = sp.edit().putString("app_mode", value.id).apply()

    val isSimpleBuyer: Boolean get() = appMode == AppMode.SIMPLE_BUYER

    var familyCode: String
        get() = sp.getString("family_code", "863920") ?: "863920"
        set(value) = sp.edit().putString("family_code", value.trim()).apply()

    var cloudSyncUrl: String
        get() = (sp.getString("cloud_sync_url", "") ?: "").trim().trimEnd('/')
        set(value) = sp.edit().putString("cloud_sync_url", value.trim().trimEnd('/')).apply()

    var fontTier: Int
        get() = sp.getInt("font_tier", 1).coerceIn(0, 2)
        set(value) = sp.edit().putInt("font_tier", value.coerceIn(0, 2)).apply()

    val fontScale: Float
        get() = when (fontTier) {
            0 -> 0.90f
            2 -> 1.14f
            else -> 1.0f
        }

    var lastSyncStatus: String
        get() = sp.getString("last_sync_status", "本地已就绪 · 同 Wi-Fi 自动发现家人手机") ?: "本地已就绪"
        set(value) = sp.edit().putString("last_sync_status", value).apply()

    var lastSyncTimeText: String
        get() = sp.getString("last_sync_time", "尚未同步") ?: "尚未同步"
        set(value) = sp.edit().putString("last_sync_time", value).apply()

    var pendingSyncCount: Int
        get() = sp.getInt("pending_sync_count", 0).coerceAtLeast(0)
        set(value) = sp.edit().putInt("pending_sync_count", value.coerceAtLeast(0)).apply()
}
