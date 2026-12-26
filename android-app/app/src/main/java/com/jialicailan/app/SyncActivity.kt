package com.jialicailan.app

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.jialicailan.app.databinding.ActivitySyncBinding
import com.jialicailan.app.ui.UiKit

/**
 * 「家庭多人数据共享」页：
 * - 不限人数：奶奶、爷爷、爸妈、孩子所有手机填入同一个 6 位口令即可实时共享
 * - 双通道：家里同 Wi-Fi 免服务器自动直连 + 轻量云端 HTTPS 地址（出门 4G/5G 实时同步）
 */
class SyncActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySyncBinding
    private val app: JiaLiApp get() = application as JiaLiApp
    private val storeListener: () -> Unit = { renderSync() }
    private val syncListener: () -> Unit = { renderSync() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySyncBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.etFamilyCode.setText(app.prefs.familyCode)
        binding.etCloudUrl.setText(app.prefs.cloudSyncUrl)

        binding.btnBack.setOnClickListener { finish() }

        binding.btnSaveCode.setOnClickListener {
            val code = binding.etFamilyCode.text.toString().trim()
            if (code.length < 4) {
                Toast.makeText(this, "请至少输入 4–6 位数字口令", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            app.prefs.familyCode = code
            Toast.makeText(this, "已保存家庭口令：$code，正在同步…", Toast.LENGTH_SHORT).show()
            doSync()
        }

        binding.btnSaveCloudUrl.setOnClickListener {
            val url = binding.etCloudUrl.text.toString().trim().trimEnd('/')
            if (url.isNotEmpty() && !url.startsWith("http://") && !url.startsWith("https://")) {
                Toast.makeText(this, "地址请以 https:// 或 http:// 开头", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            app.prefs.cloudSyncUrl = url
            Toast.makeText(this, if (url.isEmpty()) "已切回纯家里 Wi-Fi 直连模式" else "已保存云端地址，正在测试连接…", Toast.LENGTH_SHORT).show()
            doSync()
        }

        binding.btnTopSyncNow.setOnClickListener { doSync() }
        binding.btnSyncBottom.setOnClickListener { doSync() }
    }

    override fun onResume() {
        super.onResume()
        app.store.addListener(storeListener)
        app.syncManager.addStatusListener(syncListener)
        renderSync()
    }

    override fun onPause() {
        super.onPause()
        app.store.removeListener(storeListener)
        app.syncManager.removeStatusListener(syncListener)
    }

    private fun doSync() {
        app.syncManager.triggerImmediateSync { res ->
            Toast.makeText(this, if (res.success) "☁️ ${res.message}" else res.message, Toast.LENGTH_SHORT).show()
            renderSync()
        }
    }

    private fun renderSync() {
        val prefs = app.prefs
        val scale = prefs.fontScale
        binding.tvFamilyCode.text = prefs.familyCode
        binding.tvSyncStatusDetail.text = "当前状态：${prefs.lastSyncStatus}\n上次同步：${prefs.lastSyncTimeText}"
        UiKit.setScaledSp(binding.tvSyncStatusDetail, 14.5f, scale)

        val logs = app.store.getState().logs
        binding.syncLogsContainer.removeAllViews()
        if (logs.isEmpty()) {
            binding.syncLogsContainer.addView(TextView(this).apply {
                text = "暂无同步记录"
                setTextColor(Color.parseColor("#718096"))
                UiKit.setScaledSp(this, 14.5f, scale)
            })
        } else {
            logs.take(12).forEachIndexed { idx, log ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, UiKit.dp(this@SyncActivity, 8f), 0, UiKit.dp(this@SyncActivity, 8f))
                }
                row.addView(TextView(this).apply {
                    text = log.text
                    setTextColor(Color.parseColor("#111418"))
                    setTypeface(null, Typeface.BOLD)
                    UiKit.setScaledSp(this, 14.5f, scale)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                row.addView(TextView(this).apply {
                    text = log.timeText
                    setTextColor(Color.parseColor("#718096"))
                    textSize = 12.5f
                    setPadding(UiKit.dp(this@SyncActivity, 8f), 0, 0, 0)
                })
                binding.syncLogsContainer.addView(row)
                if (idx < logs.take(12).size - 1) {
                    binding.syncLogsContainer.addView(View(this).apply {
                        setBackgroundColor(Color.parseColor("#EDF2F7"))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this@SyncActivity, 1f))
                    })
                }
            }
        }
    }
}
