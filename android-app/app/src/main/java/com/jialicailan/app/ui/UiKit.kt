package com.jialicailan.app.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.widget.TextView

object UiKit {

    fun dp(ctx: Context, value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, ctx.resources.displayMetrics).toInt()

    fun setScaledSp(tv: TextView, baseSp: Float, scale: Float) {
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, baseSp * scale)
    }

    fun roundedBox(
        ctx: Context,
        fillColor: Int,
        strokeColor: Int? = null,
        strokeDp: Float = 1.5f,
        radiusDp: Float = 6f
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(ctx, radiusDp).toFloat()
        setColor(fillColor)
        if (strokeColor != null) {
            setStroke(dp(ctx, strokeDp), strokeColor)
        }
    }

    fun stylePillButton(
        tv: TextView,
        active: Boolean,
        activeBgColor: Int = Color.parseColor("#1565C0"),
        inactiveBgColor: Int = Color.parseColor("#F1F5F9")
    ) {
        val ctx = tv.context
        if (active) {
            tv.background = roundedBox(ctx, activeBgColor, activeBgColor, 1.5f, 6f)
            tv.setTextColor(Color.WHITE)
        } else {
            tv.background = roundedBox(ctx, inactiveBgColor, Color.parseColor("#CBD5E1"), 1.5f, 6f)
            tv.setTextColor(Color.parseColor("#1E293B"))
        }
    }
}
