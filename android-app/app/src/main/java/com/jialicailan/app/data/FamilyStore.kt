package com.jialicailan.app.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.jialicailan.app.model.AppConstants
import com.jialicailan.app.model.FamilyState
import com.jialicailan.app.model.ShoppingItem
import com.jialicailan.app.model.SyncLogEntry
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.roundToLong

class FamilyStore(
    private val context: Context,
    private val prefs: PrefsManager
) {
    private val lock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val stateFile = File(context.filesDir, "maishenme_list_v4.json")

    @Volatile
    private var state: FamilyState = loadOrCreateInitial()

    fun getState(): FamilyState = state

    fun addListener(listener: () -> Unit) {
        listeners.addIfAbsent(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    private fun notifyChanged() {
        mainHandler.post {
            for (l in listeners) l.invoke()
        }
    }

    private fun nowHHMM(ts: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(ts))

    private fun who(): String = prefs.memberName

    private fun commitLocal(transform: (FamilyState, Long) -> Pair<FamilyState, String?>): FamilyState {
        val next = synchronized(lock) {
            val now = System.currentTimeMillis()
            val (updated, logMsg) = transform(state, now)
            val logs = if (!logMsg.isNullOrBlank()) {
                (listOf(SyncLogEntry(now, nowHHMM(now), logMsg)) + updated.logs).take(40)
            } else {
                updated.logs
            }
            val finalState = updated.copy(
                version = updated.version + 1,
                updatedAt = now,
                logs = logs
            )
            state = finalState
            persistLocked(finalState)
            prefs.pendingSyncCount = prefs.pendingSyncCount + 1
            finalState
        }
        notifyChanged()
        return next
    }

    fun upsertItem(
        existingId: String?,
        name: String,
        qty: Double,
        unit: String
    ) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val safeQty = ((qty.coerceAtLeast(0.1)) * 10.0).roundToLong() / 10.0

        commitLocal { cur, now ->
            val target = if (!existingId.isNullOrBlank()) {
                cur.activeItems().firstOrNull { it.id == existingId }
            } else {
                cur.activeItems().firstOrNull { it.name == cleanName }
            }

            if (target != null) {
                val updated = target.copy(
                    name = cleanName,
                    qty = safeQty,
                    unit = unit,
                    bought = if (existingId == null && target.bought) false else target.bought,
                    deleted = false,
                    updatedAt = now,
                    boughtUpdatedAt = if (existingId == null && target.bought) now else target.boughtUpdatedAt
                )
                val list = cur.items.map { if (it.id == target.id) updated else it }
                Pair(cur.copy(items = list), "${who()}修改「$cleanName」为 ${AppConstants.formatQty(safeQty)}$unit")
            } else {
                val entry = ShoppingItem(
                    id = "s_${now}_${(100..999).random()}",
                    name = cleanName,
                    qty = safeQty,
                    unit = unit,
                    bought = false,
                    addedBy = who(),
                    boughtBy = "",
                    updatedAt = now,
                    boughtUpdatedAt = now,
                    deleted = false
                )
                Pair(
                    cur.copy(items = listOf(entry) + cur.items),
                    "${who()}记下：$cleanName ${AppConstants.formatQty(safeQty)}$unit"
                )
            }
        }
    }

    fun stepItemQty(itemId: String, direction: Int) {
        commitLocal { cur, now ->
            val target = cur.activeItems().firstOrNull { it.id == itemId } ?: return@commitLocal Pair(cur, null)
            val isWeight = target.unit in AppConstants.WEIGHT_UNITS
            val step = if (isWeight) 0.5 else 1.0
            val minVal = if (isWeight) 0.5 else 1.0
            val nextQty = (((target.qty + direction * step).coerceAtLeast(minVal)) * 10.0).roundToLong() / 10.0
            if (nextQty == target.qty) return@commitLocal Pair(cur, null)
            val list = cur.items.map {
                if (it.id == itemId) it.copy(qty = nextQty, updatedAt = now) else it
            }
            Pair(cur.copy(items = list), "${who()}把「${target.name}」调为 ${AppConstants.formatQty(nextQty)}${target.unit}")
        }
    }

    fun toggleBought(itemId: String): ShoppingItem? {
        var result: ShoppingItem? = null
        commitLocal { cur, now ->
            val target = cur.activeItems().firstOrNull { it.id == itemId } ?: return@commitLocal Pair(cur, null)
            val nowBought = !target.bought
            val updated = target.copy(
                bought = nowBought,
                boughtBy = if (nowBought) who() else "",
                boughtUpdatedAt = now
            )
            result = updated
            val list = cur.items.map { if (it.id == itemId) updated else it }
            val msg = if (nowBought) "${who()}买好了「${target.name}」" else "${who()}将「${target.name}」改回待买"
            Pair(cur.copy(items = list), msg)
        }
        return result
    }

    fun markBoughtAndRemove(itemId: String) {
        commitLocal { cur, now ->
            val target = cur.activeItems().firstOrNull { it.id == itemId } ?: return@commitLocal Pair(cur, null)
            val list = cur.items.map {
                if (it.id == itemId) it.copy(bought = true, boughtBy = who(), deleted = true, updatedAt = now, boughtUpdatedAt = now) else it
            }
            Pair(cur.copy(items = list), "${who()}买好了「${target.name}」")
        }
    }

    fun removeItem(itemId: String) {
        commitLocal { cur, now ->
            val target = cur.activeItems().firstOrNull { it.id == itemId } ?: return@commitLocal Pair(cur, null)
            val list = cur.items.map {
                if (it.id == itemId) it.copy(deleted = true, updatedAt = now) else it
            }
            Pair(cur.copy(items = list), "${who()}移出了「${target.name}」")
        }
    }

    fun clearBought() {
        commitLocal { cur, now ->
            val targetIds = cur.activeItems().filter { it.bought }.map { it.id }.toSet()
            if (targetIds.isEmpty()) return@commitLocal Pair(cur, null)
            val list = cur.items.map {
                if (it.id in targetIds) it.copy(deleted = true, updatedAt = now) else it
            }
            Pair(cur.copy(items = list), "${who()}清理了 ${targetIds.size} 样已买好的物品")
        }
    }

    fun clearAll() {
        commitLocal { cur, now ->
            val list = cur.items.map { it.copy(deleted = true, updatedAt = now) }
            Pair(cur.copy(items = list, clearedAt = now), "${who()}清空了今日购物清单")
        }
    }

    fun mergeRemote(remote: FamilyState): FamilyState {
        val merged = synchronized(lock) {
            val res = mergeStates(state, remote)
            state = res
            persistLocked(res)
            res
        }
        notifyChanged()
        return merged
    }

    fun toJsonString(s: FamilyState = state): String = stateToJson(s).toString()

    fun fromJsonString(raw: String): FamilyState = jsonToState(JSONObject(raw))

    private fun persistLocked(s: FamilyState) {
        try {
            val tmp = File(context.filesDir, "maishenme_list_v4.json.tmp")
            tmp.writeText(stateToJson(s).toString(), Charsets.UTF_8)
            tmp.renameTo(stateFile)
        } catch (_: Exception) {
        }
    }

    private fun loadOrCreateInitial(): FamilyState {
        if (stateFile.exists()) {
            try {
                return jsonToState(JSONObject(stateFile.readText(Charsets.UTF_8)))
            } catch (_: Exception) {
            }
        }
        val init = createInitialState()
        persistLocked(init)
        return init
    }

    private fun createInitialState(): FamilyState {
        val baseTs = System.currentTimeMillis() - 60_000L
        val items = listOf(
            ShoppingItem("s1", "上海青", 2.0, "把", false, "奶奶", "", baseTs, baseTs),
            ShoppingItem("s2", "西红柿", 2.0, "斤", false, "奶奶", "", baseTs - 10, baseTs - 10),
            ShoppingItem("s3", "猪肋排", 1.5, "斤", false, "奶奶", "", baseTs - 20, baseTs - 20),
            ShoppingItem("s4", "抽纸", 1.0, "提", false, "奶奶", "", baseTs - 30, baseTs - 30),
        )
        val hhmm = nowHHMM(baseTs)
        val logs = listOf(
            SyncLogEntry(baseTs, hhmm, "奶奶新建了今日购物清单示例，家人填同一口令即可同步")
        )
        return FamilyState(version = 1, updatedAt = baseTs, clearedAt = 0L, items = items, logs = logs)
    }

    companion object {
        fun mergeStates(local: FamilyState, remote: FamilyState): FamilyState {
            val clearedAt = maxOf(local.clearedAt, remote.clearedAt)
            val itemMap = LinkedHashMap<String, ShoppingItem>()
            for (list in listOf(local.items, remote.items)) {
                for (it in list) {
                    val upd = maxOf(it.updatedAt, it.boughtUpdatedAt)
                    if (upd < clearedAt) continue
                    val prev = itemMap[it.id]
                    if (prev == null) {
                        itemMap[it.id] = it
                    } else {
                        val useCore = it.updatedAt >= prev.updatedAt
                        val useBought = it.boughtUpdatedAt >= prev.boughtUpdatedAt
                        itemMap[it.id] = prev.copy(
                            name = if (useCore) it.name else prev.name,
                            qty = if (useCore) it.qty else prev.qty,
                            unit = if (useCore) it.unit else prev.unit,
                            addedBy = if (useCore) it.addedBy else prev.addedBy,
                            deleted = if (useCore) it.deleted else prev.deleted,
                            updatedAt = maxOf(prev.updatedAt, it.updatedAt),
                            bought = if (useBought) it.bought else prev.bought,
                            boughtBy = if (useBought) it.boughtBy else prev.boughtBy,
                            boughtUpdatedAt = maxOf(prev.boughtUpdatedAt, it.boughtUpdatedAt)
                        )
                    }
                }
            }

            val seenLogs = HashSet<String>()
            val mergedLogs = ArrayList<SyncLogEntry>()
            for (l in (local.logs + remote.logs).sortedByDescending { it.ts }) {
                val sig = "${l.ts}|${l.text}"
                if (seenLogs.add(sig) && l.text.isNotBlank()) mergedLogs.add(l)
                if (mergedLogs.size >= 40) break
            }

            return FamilyState(
                version = maxOf(local.version, remote.version),
                updatedAt = maxOf(local.updatedAt, remote.updatedAt),
                clearedAt = clearedAt,
                items = itemMap.values.toList(),
                logs = mergedLogs
            )
        }

        fun stateToJson(s: FamilyState): JSONObject {
            val obj = JSONObject()
            obj.put("version", s.version)
            obj.put("updatedAt", s.updatedAt)
            obj.put("clearedAt", s.clearedAt)

            val itemArr = JSONArray()
            for (it in s.items) {
                itemArr.put(JSONObject().apply {
                    put("id", it.id)
                    put("name", it.name)
                    put("qty", it.qty)
                    put("unit", it.unit)
                    put("bought", it.bought)
                    put("addedBy", it.addedBy)
                    put("boughtBy", it.boughtBy)
                    put("updatedAt", it.updatedAt)
                    put("boughtUpdatedAt", it.boughtUpdatedAt)
                    put("deleted", it.deleted)
                })
            }
            obj.put("items", itemArr)

            val logsArr = JSONArray()
            for (l in s.logs) {
                logsArr.put(JSONObject().apply {
                    put("ts", l.ts)
                    put("time", l.timeText)
                    put("text", l.text)
                })
            }
            obj.put("logs", logsArr)
            return obj
        }

        fun jsonToState(obj: JSONObject): FamilyState {
            val items = ArrayList<ShoppingItem>()
            val itemArr = obj.optJSONArray("items")
            if (itemArr != null) {
                for (i in 0 until itemArr.length()) {
                    val o = itemArr.getJSONObject(i)
                    items.add(
                        ShoppingItem(
                            id = o.optString("id", "s_$i"),
                            name = o.optString("name", ""),
                            qty = o.optDouble("qty", 1.0),
                            unit = o.optString("unit", "个"),
                            bought = o.optBoolean("bought", false),
                            addedBy = o.optString("addedBy", "家人"),
                            boughtBy = o.optString("boughtBy", ""),
                            updatedAt = o.optLong("updatedAt", 0L),
                            boughtUpdatedAt = o.optLong("boughtUpdatedAt", o.optLong("updatedAt", 0L)),
                            deleted = o.optBoolean("deleted", false)
                        )
                    )
                }
            }

            val logs = ArrayList<SyncLogEntry>()
            val logsArr = obj.optJSONArray("logs")
            if (logsArr != null) {
                for (i in 0 until logsArr.length()) {
                    val o = logsArr.getJSONObject(i)
                    val ts = o.optLong("ts", 0L)
                    val tm = o.optString("time", SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(ts)))
                    logs.add(SyncLogEntry(ts = ts, timeText = tm, text = o.optString("text", "")))
                }
            }

            return FamilyState(
                version = obj.optInt("version", 1),
                updatedAt = obj.optLong("updatedAt", 0L),
                clearedAt = obj.optLong("clearedAt", 0L),
                items = items,
                logs = logs
            )
        }
    }
}
