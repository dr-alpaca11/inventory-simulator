package com.jialicailan.app.model

import kotlin.math.abs
import kotlin.math.roundToLong

enum class AppMode(val id: String, val label: String) {
    MANAGER("manager", "全功能模式"),
    SIMPLE_BUYER("buyer", "简洁买菜模式");

    companion object {
        fun fromId(id: String?): AppMode = if (id == SIMPLE_BUYER.id) SIMPLE_BUYER else MANAGER
    }
}

data class ShoppingItem(
    val id: String,
    val name: String,
    val qty: Double,
    val unit: String,
    val bought: Boolean = false,
    val addedBy: String = "奶奶",
    val boughtBy: String = "",
    val updatedAt: Long = 0L,
    val boughtUpdatedAt: Long = 0L,
    val deleted: Boolean = false
)

data class SyncLogEntry(
    val ts: Long,
    val timeText: String,
    val text: String
)

data class FamilyState(
    val version: Int = 1,
    val updatedAt: Long = System.currentTimeMillis(),
    val clearedAt: Long = 0L,
    val items: List<ShoppingItem> = emptyList(),
    val logs: List<SyncLogEntry> = emptyList()
) {
    fun activeItems(): List<ShoppingItem> =
        items.filter { !it.deleted && maxOf(it.updatedAt, it.boughtUpdatedAt) >= clearedAt }
            .sortedWith(compareBy<ShoppingItem> { it.bought }.thenByDescending { it.updatedAt })
}

object AppConstants {
    val UNITS = listOf("斤", "两", "个", "把", "袋", "瓶", "盒", "包", "提", "箱", "卷", "条", "块", "支", "双")
    val WEIGHT_UNITS = setOf("斤", "两")
    val PRESET_MEMBERS = listOf("奶奶", "爷爷", "妈妈", "爸爸", "儿子", "女儿", "孙辈")

    fun formatQty(qty: Double): String {
        val rounded = (qty * 10.0).roundToLong() / 10.0
        return if (abs(rounded - rounded.toLong()) < 0.001) {
            rounded.toLong().toString()
        } else {
            rounded.toString()
        }
    }
}
