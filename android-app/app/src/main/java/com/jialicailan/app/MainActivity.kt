package com.jialicailan.app

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.jialicailan.app.databinding.ActivityMainBinding
import com.jialicailan.app.databinding.ItemMetroTileBinding
import com.jialicailan.app.model.AppConstants
import com.jialicailan.app.ui.UiKit

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val app: JiaLiApp get() = application as JiaLiApp
    private val storeListener: () -> Unit = { renderHome() }
    private val syncListener: () -> Unit = { renderHome() }

    private data class TileSpec(
        val title: String,
        val meta: String,
        val metaStyle: Int,
        val accentColor: Int,
        val iconRes: Int,
        val onClick: () -> Unit
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnTopSync.setOnClickListener {
            Toast.makeText(this, "正在同步家庭清单…", Toast.LENGTH_SHORT).show()
            app.syncManager.triggerImmediateSync { res ->
                Toast.makeText(this, if (res.success) "☁️ ${res.message}" else res.message, Toast.LENGTH_SHORT).show()
                renderHome()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        app.store.addListener(storeListener)
        app.syncManager.addStatusListener(syncListener)
        renderHome()
        app.syncManager.triggerImmediateSync()
    }

    override fun onPause() {
        super.onPause()
        app.store.removeListener(storeListener)
        app.syncManager.removeStatusListener(syncListener)
    }

    private fun renderHome() {
        val prefs = app.prefs
        val scale = prefs.fontScale
        val isBuyer = prefs.isSimpleBuyer
        val activeItems = app.store.getState().activeItems().filter { !it.bought }
        val unboughtCount = activeItems.size

        UiKit.setScaledSp(binding.tvAppTitle, 24f, scale)
        UiKit.setScaledSp(binding.btnTopSync, 15.5f, scale)

        binding.tvRoleBadge.text = if (isBuyer) "${prefs.memberName} · 买菜模式" else "${prefs.memberName} · 全功能"
        binding.tvRoleBadge.background = UiKit.roundedBox(
            this,
            if (isBuyer) Color.parseColor("#E3F2FD") else Color.parseColor("#E8F5E9"),
            if (isBuyer) Color.parseColor("#90CAF9") else Color.parseColor("#A5D6A7"),
            1f, 4f
        )
        binding.tvRoleBadge.setTextColor(Color.parseColor(if (isBuyer) "#0D47A1" else "#1B5E20"))
        binding.tvSyncSub.text = "☁️ 口令 ${prefs.familyCode} · ${prefs.lastSyncTimeText}"

        val offline = !app.syncManager.isNetworkOnline()
        binding.tvOfflineBanner.visibility = if (offline) View.VISIBLE else View.GONE
        if (offline) {
            val pending = prefs.pendingSyncCount
            binding.tvOfflineBanner.text =
                "📵 当前无网络${if (pending > 0) "（待同步 $pending 条）" else ""}：可照常看清单与操作，连网后自动同步"
        }

        val cartSummary = if (unboughtCount == 0) {
            "当前清单是空的 · 点进去记一笔"
        } else {
            "今天要买 $unboughtCount 样"
        }

        val heroHint = if (isBuyer) {
            "超大字看全家清单 · 一键勾选已买好"
        } else {
            "记下想买的东西 · 加减数量 · 全家实时同步"
        }

        val bottomTiles = listOf(
            TileSpec(
                title = "家庭多人同步",
                meta = if (prefs.cloudSyncUrl.isNotBlank()) "云端+Wi-Fi 多人共享" else "口令 ${prefs.familyCode} · 多人共享",
                metaStyle = 1,
                accentColor = Color.parseColor("#00796B"),
                iconRes = R.drawable.ic_tile_sync
            ) {
                startActivity(Intent(this, SyncActivity::class.java))
            },
            TileSpec(
                title = "设置与身份",
                meta = "${prefs.memberName} · 字号/身份",
                metaStyle = 0,
                accentColor = Color.parseColor("#263238"),
                iconRes = R.drawable.ic_tile_settings
            ) {
                startActivity(Intent(this, SettingsActivity::class.java))
            }
        )

        buildFocusedMetroHome(
            heroTitle = if (isBuyer) "今天要买" else "今日购物清单",
            heroBadge = cartSummary,
            heroBadgeGreen = unboughtCount > 0,
            heroHint = heroHint,
            onHeroClick = { startActivity(Intent(this, CartActivity::class.java)) },
            bottomTiles = bottomTiles,
            scale = scale
        )
    }

    private fun buildFocusedMetroHome(
        heroTitle: String,
        heroBadge: String,
        heroBadgeGreen: Boolean,
        heroHint: String,
        onHeroClick: () -> Unit,
        bottomTiles: List<TileSpec>,
        scale: Float
    ) {
        val container = binding.metroContainer
        container.removeAllViews()
        val gap = UiKit.dp(this, 13f)

        val heroCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_metro_tile)
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.35f)
            setOnClickListener { onHeroClick() }
        }
        heroCard.addView(View(this).apply {
            setBackgroundColor(Color.parseColor("#2E7D32"))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this@MainActivity, 7f))
        })

        val heroBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiKit.dp(this@MainActivity, 20f), UiKit.dp(this@MainActivity, 18f), UiKit.dp(this@MainActivity, 20f), UiKit.dp(this@MainActivity, 18f))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        heroBody.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_tile_cart)
            val sz = UiKit.dp(this@MainActivity, 58f)
            layoutParams = LinearLayout.LayoutParams(sz, sz)
        })
        heroBody.addView(TextView(this).apply {
            text = heroTitle
            setTextColor(Color.parseColor("#111418"))
            setTypeface(null, Typeface.BOLD)
            UiKit.setScaledSp(this, 30f, scale)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiKit.dp(this@MainActivity, 14f)
            }
        })
        heroBody.addView(TextView(this).apply {
            text = heroBadge
            setTypeface(null, Typeface.BOLD)
            UiKit.setScaledSp(this, 16.5f, scale)
            setPadding(UiKit.dp(this@MainActivity, 12f), UiKit.dp(this@MainActivity, 6f), UiKit.dp(this@MainActivity, 12f), UiKit.dp(this@MainActivity, 6f))
            if (heroBadgeGreen) {
                background = UiKit.roundedBox(this@MainActivity, Color.parseColor("#E8F5E9"), Color.parseColor("#A5D6A7"), 1f, 5f)
                setTextColor(Color.parseColor("#1B5E20"))
            } else {
                background = UiKit.roundedBox(this@MainActivity, Color.parseColor("#F1F5F9"), null, 0f, 5f)
                setTextColor(Color.parseColor("#4A5568"))
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiKit.dp(this@MainActivity, 12f)
            }
        })
        heroBody.addView(TextView(this).apply {
            text = heroHint
            setTextColor(Color.parseColor("#4A5568"))
            setTypeface(null, Typeface.BOLD)
            UiKit.setScaledSp(this, 14.5f, scale)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiKit.dp(this@MainActivity, 12f)
            }
        })
        heroCard.addView(heroBody)
        container.addView(heroCard)

        val bottomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = gap
            }
        }
        bottomTiles.forEachIndexed { idx, spec ->
            val tileBinding = ItemMetroTileBinding.inflate(LayoutInflater.from(this), bottomRow, false)
            tileBinding.root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                if (idx > 0) leftMargin = gap
            }
            tileBinding.tileAccent.setBackgroundColor(spec.accentColor)
            tileBinding.ivTileIcon.setImageResource(spec.iconRes)
            val iconPx = UiKit.dp(this, 48f)
            tileBinding.ivTileIcon.layoutParams.width = iconPx
            tileBinding.ivTileIcon.layoutParams.height = iconPx

            tileBinding.tvTileTitle.text = spec.title
            UiKit.setScaledSp(tileBinding.tvTileTitle, 23f, scale)

            tileBinding.tvTileMeta.text = spec.meta
            UiKit.setScaledSp(tileBinding.tvTileMeta, 13.5f, scale)
            if (spec.metaStyle == 1) {
                tileBinding.tvTileMeta.background = UiKit.roundedBox(this, Color.parseColor("#E8F5E9"), null, 0f, 4f)
                tileBinding.tvTileMeta.setTextColor(Color.parseColor("#1B5E20"))
            } else {
                tileBinding.tvTileMeta.background = UiKit.roundedBox(this, Color.parseColor("#F1F5F9"), null, 0f, 4f)
                tileBinding.tvTileMeta.setTextColor(Color.parseColor("#4A5568"))
            }
            tileBinding.root.setOnClickListener { spec.onClick() }
            bottomRow.addView(tileBinding.root)
        }
        container.addView(bottomRow)
    }
}
