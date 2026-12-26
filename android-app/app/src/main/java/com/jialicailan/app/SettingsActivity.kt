package com.jialicailan.app

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.jialicailan.app.databinding.ActivitySettingsBinding
import com.jialicailan.app.model.AppConstants
import com.jialicailan.app.model.AppMode
import com.jialicailan.app.ui.UiKit

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private val app: JiaLiApp get() = application as JiaLiApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.etMemberName.setText(app.prefs.memberName)

        binding.btnBack.setOnClickListener { finish() }
        binding.btnOpenSyncConfig.setOnClickListener {
            startActivity(Intent(this, SyncActivity::class.java))
        }

        binding.btnSaveMember.setOnClickListener {
            val name = binding.etMemberName.text.toString().trim()
            if (name.isEmpty()) {
                Toast.makeText(this, "请填写家人称呼", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            app.prefs.memberName = name
            Toast.makeText(this, "本机称呼已设为：$name", Toast.LENGTH_SHORT).show()
            renderSettings()
        }

        binding.btnModeManager.setOnClickListener {
            app.prefs.appMode = AppMode.MANAGER
            Toast.makeText(this, "已切为：全功能模式", Toast.LENGTH_SHORT).show()
            renderSettings()
        }
        binding.btnModeBuyer.setOnClickListener {
            app.prefs.appMode = AppMode.SIMPLE_BUYER
            Toast.makeText(this, "已切为：简洁买菜模式", Toast.LENGTH_SHORT).show()
            renderSettings()
        }

        binding.btnFont0.setOnClickListener { setFont(0) }
        binding.btnFont1.setOnClickListener { setFont(1) }
        binding.btnFont2.setOnClickListener { setFont(2) }
    }

    override fun onResume() {
        super.onResume()
        renderSettings()
    }

    private fun setFont(tier: Int) {
        app.prefs.fontTier = tier
        renderSettings()
    }

    private fun renderSettings() {
        val prefs = app.prefs
        val scale = prefs.fontScale
        UiKit.setScaledSp(binding.tvHeaderTitle, 21f, scale)
        UiKit.setScaledSp(binding.btnBack, 18f, scale)

        binding.memberPresetRow.removeAllViews()
        for (preset in AppConstants.PRESET_MEMBERS) {
            val active = prefs.memberName == preset
            val tv = TextView(this).apply {
                text = preset
                setTypeface(null, Typeface.BOLD)
                UiKit.setScaledSp(this, 15.5f, scale)
                setPadding(UiKit.dp(this@SettingsActivity, 13f), UiKit.dp(this@SettingsActivity, 8f), UiKit.dp(this@SettingsActivity, 13f), UiKit.dp(this@SettingsActivity, 8f))
                UiKit.stylePillButton(this, active, Color.parseColor("#2E7D32"))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    rightMargin = UiKit.dp(this@SettingsActivity, 7f)
                }
                setOnClickListener {
                    prefs.memberName = preset
                    binding.etMemberName.setText(preset)
                    renderSettings()
                }
            }
            binding.memberPresetRow.addView(tv)
        }

        UiKit.stylePillButton(binding.btnModeManager, !prefs.isSimpleBuyer, Color.parseColor("#2E7D32"))
        UiKit.stylePillButton(binding.btnModeBuyer, prefs.isSimpleBuyer, Color.parseColor("#1565C0"))

        UiKit.stylePillButton(binding.btnFont0, prefs.fontTier == 0)
        UiKit.stylePillButton(binding.btnFont1, prefs.fontTier == 1)
        UiKit.stylePillButton(binding.btnFont2, prefs.fontTier == 2)

        binding.tvSyncBrief.text = "4. 家庭共享（口令 ${prefs.familyCode} · ${prefs.lastSyncTimeText}）"
        binding.recentLogsContainer.removeAllViews()
        app.store.getState().logs.take(5).forEach { log ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, UiKit.dp(this@SettingsActivity, 5f), 0, UiKit.dp(this@SettingsActivity, 5f))
            }
            row.addView(TextView(this).apply {
                text = log.text
                setTextColor(Color.parseColor("#111418"))
                UiKit.setScaledSp(this, 14f, scale)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(TextView(this).apply {
                text = log.timeText
                setTextColor(Color.parseColor("#718096"))
                textSize = 12.5f
                setPadding(UiKit.dp(this@SettingsActivity, 8f), 0, 0, 0)
            })
            binding.recentLogsContainer.addView(row)
        }
    }
}
