package com.jialicailan.app.ui

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.jialicailan.app.JiaLiApp
import com.jialicailan.app.model.AppConstants
import com.jialicailan.app.model.ShoppingItem
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * 极致纯粹的适老化「记一个要买的东西」弹窗：
 * 只有 3 样：输入名称 + 数量加减器 + 常用单位（零品类、零花费、零备注干扰）
 */
object ItemEditorDialog {

    fun show(
        ctx: Context,
        app: JiaLiApp,
        existingItem: ShoppingItem? = null,
        onSaved: () -> Unit = {}
    ) {
        val scale = app.prefs.fontScale
        var qty = existingItem?.qty ?: 1.0
        var unit = existingItem?.unit ?: "斤"

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiKit.dp(ctx, 16f), UiKit.dp(ctx, 16f), UiKit.dp(ctx, 16f), UiKit.dp(ctx, 14f))
            setBackgroundColor(Color.WHITE)
        }

        root.addView(TextView(ctx).apply {
            text = if (existingItem != null) "修改「${existingItem.name}」" else "记一个要买的东西"
            setTextColor(Color.parseColor("#111418"))
            setTypeface(null, Typeface.BOLD)
            UiKit.setScaledSp(this, 21f, scale)
        })

        val etName = EditText(ctx).apply {
            hint = "输入名称，如：西红柿、抽纸、牛奶"
            setText(existingItem?.name ?: "")
            setTextColor(Color.parseColor("#111418"))
            setHintTextColor(Color.parseColor("#64748B"))
            setTypeface(null, Typeface.BOLD)
            UiKit.setScaledSp(this, 18f, scale)
            background = UiKit.roundedBox(ctx, Color.parseColor("#F8FAFC"), Color.parseColor("#94A3B8"), 2f, 6f)
            setPadding(UiKit.dp(ctx, 12f), UiKit.dp(ctx, 10f), UiKit.dp(ctx, 12f), UiKit.dp(ctx, 10f))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiKit.dp(ctx, 12f)
            }
        }
        root.addView(etName)

        // 超大数量加减器
        root.addView(makeSectionLabel(ctx, "要买多少：", scale))
        val stepperRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = UiKit.roundedBox(ctx, Color.parseColor("#F1F5F9"), Color.parseColor("#CBD5E1"), 1.5f, 8f)
            setPadding(UiKit.dp(ctx, 8f), UiKit.dp(ctx, 8f), UiKit.dp(ctx, 8f), UiKit.dp(ctx, 8f))
        }
        val tvReadout = TextView(ctx).apply {
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#1B5E20"))
            setTypeface(null, Typeface.BOLD)
            UiKit.setScaledSp(this, 26f, scale)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val quickRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiKit.dp(ctx, 8f)
            }
        }

        fun refreshQtyUi() {
            tvReadout.text = "${AppConstants.formatQty(qty)} $unit"
            quickRow.removeAllViews()
            val nums = if (unit in AppConstants.WEIGHT_UNITS) listOf(0.5, 1.0, 1.5, 2.0, 3.0) else listOf(1.0, 2.0, 3.0, 4.0, 5.0)
            nums.forEachIndexed { idx, n ->
                val btn = TextView(ctx).apply {
                    text = AppConstants.formatQty(n)
                    gravity = Gravity.CENTER
                    setTypeface(null, Typeface.BOLD)
                    UiKit.setScaledSp(this, 16f, scale)
                    UiKit.stylePillButton(this, abs(qty - n) < 0.01, Color.parseColor("#2E7D32"))
                    layoutParams = LinearLayout.LayoutParams(0, UiKit.dp(ctx, 42f), 1f).apply {
                        if (idx > 0) leftMargin = UiKit.dp(ctx, 6f)
                    }
                    setOnClickListener {
                        qty = n
                        refreshQtyUi()
                    }
                }
                quickRow.addView(btn)
            }
        }

        fun makeStepBtn(label: String, dir: Int): TextView = TextView(ctx).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            textSize = 26f
            background = UiKit.roundedBox(ctx, Color.parseColor("#111418"), null, 0f, 6f)
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(ctx, 56f), UiKit.dp(ctx, 50f))
            setOnClickListener {
                val isWeight = unit in AppConstants.WEIGHT_UNITS
                val step = if (isWeight) 0.5 else 1.0
                val minVal = if (isWeight) 0.5 else 1.0
                qty = (((qty + dir * step).coerceAtLeast(minVal)) * 10.0).roundToLong() / 10.0
                refreshQtyUi()
            }
        }
        stepperRow.addView(makeStepBtn("－", -1))
        stepperRow.addView(tvReadout)
        stepperRow.addView(makeStepBtn("＋", 1))
        root.addView(stepperRow)
        root.addView(quickRow)

        // 15 常用单位 5×3 网格
        root.addView(makeSectionLabel(ctx, "选择单位：", scale))
        val unitViews = mutableListOf<Pair<String, TextView>>()
        fun refreshUnits() {
            for ((u, tv) in unitViews) {
                UiKit.stylePillButton(tv, u == unit, Color.parseColor("#1565C0"))
            }
        }
        AppConstants.UNITS.chunked(5).forEachIndexed { rowIdx, rowUnits ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    if (rowIdx > 0) topMargin = UiKit.dp(ctx, 6f)
                }
            }
            rowUnits.forEachIndexed { colIdx, u ->
                val tv = TextView(ctx).apply {
                    text = u
                    gravity = Gravity.CENTER
                    setTypeface(null, Typeface.BOLD)
                    UiKit.setScaledSp(this, 16f, scale)
                    layoutParams = LinearLayout.LayoutParams(0, UiKit.dp(ctx, 42f), 1f).apply {
                        if (colIdx > 0) leftMargin = UiKit.dp(ctx, 6f)
                    }
                    setOnClickListener {
                        unit = u
                        if (u !in AppConstants.WEIGHT_UNITS && abs(qty - qty.roundToInt()) > 0.01) {
                            qty = qty.roundToInt().coerceAtLeast(1).toDouble()
                        }
                        refreshUnits()
                        refreshQtyUi()
                    }
                }
                unitViews.add(u to tv)
                row.addView(tv)
            }
            root.addView(row)
        }
        refreshUnits()
        refreshQtyUi()

        val btnRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiKit.dp(ctx, 16f)
            }
        }

        val scroll = ScrollView(ctx).apply { addView(root) }
        val dialog = AlertDialog.Builder(ctx).setView(scroll).create()

        btnRow.addView(TextView(ctx).apply {
            text = "取消"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#111418"))
            setTypeface(null, Typeface.BOLD)
            UiKit.setScaledSp(this, 17f, scale)
            background = UiKit.roundedBox(ctx, Color.parseColor("#F1F5F9"), Color.parseColor("#CBD5E1"), 1.5f, 6f)
            layoutParams = LinearLayout.LayoutParams(0, UiKit.dp(ctx, 50f), 0.9f)
            setOnClickListener { dialog.dismiss() }
        })

        if (existingItem != null) {
            btnRow.addView(TextView(ctx).apply {
                text = "移出"
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTypeface(null, Typeface.BOLD)
                UiKit.setScaledSp(this, 17f, scale)
                background = UiKit.roundedBox(ctx, Color.parseColor("#C62828"), null, 0f, 6f)
                layoutParams = LinearLayout.LayoutParams(0, UiKit.dp(ctx, 50f), 0.75f).apply {
                    leftMargin = UiKit.dp(ctx, 8f)
                }
                setOnClickListener {
                    app.store.removeItem(existingItem.id)
                    app.syncManager.triggerImmediateSync()
                    dialog.dismiss()
                    onSaved()
                }
            })
        }

        btnRow.addView(TextView(ctx).apply {
            text = if (existingItem != null) "✓ 保存修改" else "✓ 记进购物清单"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            UiKit.setScaledSp(this, 17.5f, scale)
            background = UiKit.roundedBox(ctx, Color.parseColor("#2E7D32"), null, 0f, 6f)
            layoutParams = LinearLayout.LayoutParams(0, UiKit.dp(ctx, 50f), 1.3f).apply {
                leftMargin = UiKit.dp(ctx, 8f)
            }
            setOnClickListener {
                val finalName = etName.text.toString().trim()
                if (finalName.isEmpty()) {
                    Toast.makeText(ctx, "请先填写物品名称", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                app.store.upsertItem(
                    existingId = existingItem?.id,
                    name = finalName,
                    qty = qty,
                    unit = unit
                )
                app.syncManager.triggerImmediateSync()
                Toast.makeText(ctx, "已记下：$finalName ${AppConstants.formatQty(qty)}$unit", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                onSaved()
            }
        })
        root.addView(btnRow)
        dialog.show()
    }

    private fun makeSectionLabel(ctx: Context, textStr: String, scale: Float): TextView = TextView(ctx).apply {
        text = textStr
        setTextColor(Color.parseColor("#4A5568"))
        setTypeface(null, Typeface.BOLD)
        UiKit.setScaledSp(this, 15f, scale)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = UiKit.dp(ctx, 14f)
            bottomMargin = UiKit.dp(ctx, 6f)
        }
    }
}
