package com.jialicailan.app.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.jialicailan.app.data.FamilyStore
import com.jialicailan.app.data.PrefsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedInputStream
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 双通道家庭同步引擎（零后台常驻，仅 App 前台运行，适配 4GB 内存老手机）：
 * 1. 云端 HTTPS 通道（出门 4G/5G 流量也能实时同步，支持自部署 server.py / Cloudflare Worker / 阿里云腾讯云函数）
 * 2. 家里同 Wi-Fi 局域网免服务器直连通道（UDP 广播发现 + 轻量内嵌 HTTP 互传合并，无需任何服务器）
 */
class FamilySyncManager(
    private val context: Context,
    private val httpClient: OkHttpClient,
    private val prefs: PrefsManager,
    private val store: FamilyStore
) {
    companion object {
        private const val TAG = "FamilySyncManager"
        private const val LAN_UDP_PORT = 45678
        private const val LAN_HTTP_PORT = 45679
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }

    data class SyncResult(val success: Boolean, val channel: String, val message: String)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val statusListeners = CopyOnWriteArrayList<() -> Unit>()
    private val localDeviceId = java.util.UUID.randomUUID().toString().take(8)

    @Volatile
    private var foregroundRunning = false
    private var pollJob: Job? = null
    private var udpJob: Job? = null
    private var httpServerJob: Job? = null
    private var serverSocket: ServerSocket? = null
    private var udpSocket: DatagramSocket? = null

    @Volatile
    var lastLanPeerIp: String? = null
        private set

    fun addStatusListener(listener: () -> Unit) {
        statusListeners.addIfAbsent(listener)
    }

    fun removeStatusListener(listener: () -> Unit) {
        statusListeners.remove(listener)
    }

    private fun notifyStatus() {
        mainHandler.post {
            for (l in statusListeners) l()
        }
    }

    fun isNetworkOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun computeRoomKey(familyCode: String = prefs.familyCode): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("jiali-cailan:$familyCode".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }

    fun startForegroundSync() {
        if (foregroundRunning) return
        foregroundRunning = true
        startLanHttpServer()
        startLanUdpListener()

        pollJob?.cancel()
        pollJob = scope.launch {
            // 启动立即同步一次，之后每 15 秒轻量同步一次
            syncNowInternal()
            while (isActive && foregroundRunning) {
                delay(15_000L)
                if (foregroundRunning) {
                    syncNowInternal()
                }
            }
        }
    }

    fun stopForegroundSync() {
        foregroundRunning = false
        pollJob?.cancel()
        pollJob = null
        udpJob?.cancel()
        udpJob = null
        httpServerJob?.cancel()
        httpServerJob = null
        try { serverSocket?.close() } catch (_: Exception) {}
        serverSocket = null
        try { udpSocket?.close() } catch (_: Exception) {}
        udpSocket = null
    }

    fun triggerImmediateSync(onResult: ((SyncResult) -> Unit)? = null) {
        scope.launch {
            val res = syncNowInternal()
            if (onResult != null) {
                withContext(Dispatchers.Main) { onResult(res) }
            }
        }
    }

    private suspend fun syncNowInternal(): SyncResult {
        val hhmm = SimpleDateFormat("HH:mm", Locale.CHINA).format(Date())
        val roomKey = computeRoomKey()
        val cloudUrl = prefs.cloudSyncUrl

        // 1. 优先尝试云端 HTTPS 同步（适合出门 4G/5G 流量 + 家里 Wi-Fi 通用）
        if (cloudUrl.isNotBlank()) {
            val cloudRes = syncWithHttpEndpoint("$cloudUrl/room/$roomKey", "云端同步")
            if (cloudRes.success) {
                prefs.pendingSyncCount = 0
                prefs.lastSyncTimeText = "$hhmm 已云端同步"
                prefs.lastSyncStatus = "☁️ 云端已连通 · 出门流量可用"
                notifyStatus()
                return cloudRes
            }
        }

        // 2. 尝试家里同 Wi-Fi 局域网直连发现与同步（零服务器开箱即用）
        sendUdpProbe(roomKey)
        val peerIp = lastLanPeerIp
        if (!peerIp.isNullOrBlank()) {
            val lanRes = syncWithHttpEndpoint("http://$peerIp:$LAN_HTTP_PORT/room/$roomKey", "Wi-Fi直连")
            if (lanRes.success) {
                prefs.pendingSyncCount = 0
                prefs.lastSyncTimeText = "$hhmm Wi-Fi直连"
                prefs.lastSyncStatus = "📶 家里 Wi-Fi 已连上另一台手机"
                notifyStatus()
                return lanRes
            }
        }

        val status = when {
            !isNetworkOnline() -> "📵 当前无网络 · 已暂存本地（待同步 ${prefs.pendingSyncCount} 条）"
            cloudUrl.isNotBlank() -> "⚠️ 云端暂时连不上 · 已保存在本机，连上后自动回传"
            else -> "📶 家里同 Wi-Fi 自动寻找另一台手机中（出门同步可在「家庭同步」配云端地址）"
        }
        prefs.lastSyncStatus = status
        notifyStatus()
        return SyncResult(false, "local", status)
    }

    private fun syncWithHttpEndpoint(endpointUrl: String, channelName: String): SyncResult {
        return try {
            val payload = store.toJsonString().toRequestBody(JSON_MEDIA)
            val req = Request.Builder()
                .url(endpointUrl)
                .put(payload)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return SyncResult(false, channelName, "$channelName 返回 ${resp.code}")
                }
                val body = resp.body?.string() ?: return SyncResult(false, channelName, "空响应")
                val remoteState = store.fromJsonString(body)
                store.mergeRemote(remoteState)
                SyncResult(true, channelName, "$channelName 成功")
            }
        } catch (e: Exception) {
            Log.d(TAG, "$channelName failed ($endpointUrl): ${e.message}")
            SyncResult(false, channelName, "${e.message ?: "连接失败"}")
        }
    }

    private fun sendUdpProbe(roomKey: String) {
        try {
            DatagramSocket().use { sock ->
                sock.broadcast = true
                val msg = "JIALI_HELLO|$roomKey|$localDeviceId|$LAN_HTTP_PORT".toByteArray(Charsets.UTF_8)
                val pkt = DatagramPacket(msg, msg.size, InetAddress.getByName("255.255.255.255"), LAN_UDP_PORT)
                sock.send(pkt)
            }
        } catch (_: Exception) {
        }
    }

    private fun startLanUdpListener() {
        udpJob?.cancel()
        udpJob = scope.launch {
            try {
                val sock = DatagramSocket(LAN_UDP_PORT).apply {
                    reuseAddress = true
                    broadcast = true
                }
                udpSocket = sock
                val buf = ByteArray(256)
                while (isActive && foregroundRunning) {
                    val pkt = DatagramPacket(buf, buf.size)
                    sock.receive(pkt)
                    val msg = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                    val parts = msg.split("|")
                    if (parts.size < 4) continue
                    val tag = parts[0]
                    val key = parts[1]
                    val peerDevId = parts[2]
                    val myKey = computeRoomKey()
                    if (key != myKey || peerDevId == localDeviceId) continue
                    val senderIp = pkt.address?.hostAddress ?: continue
                    if (senderIp == "127.0.0.1") continue
                    if (tag == "JIALI_HELLO") {
                        lastLanPeerIp = senderIp
                        val reply = "JIALI_ACK|$myKey|$localDeviceId|$LAN_HTTP_PORT".toByteArray(Charsets.UTF_8)
                        sock.send(DatagramPacket(reply, reply.size, pkt.address, pkt.port))
                    } else if (tag == "JIALI_ACK") {
                        lastLanPeerIp = senderIp
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "UDP listener stopped: ${e.message}")
            }
        }
    }

    private fun startLanHttpServer() {
        httpServerJob?.cancel()
        httpServerJob = scope.launch {
            try {
                val srv = ServerSocket(LAN_HTTP_PORT)
                serverSocket = srv
                while (isActive && foregroundRunning) {
                    val sock = srv.accept()
                    launch { handleLanClient(sock) }
                }
            } catch (e: Exception) {
                Log.d(TAG, "LAN HTTP server stopped: ${e.message}")
            }
        }
    }

    private fun handleLanClient(sock: Socket) {
        sock.use { client ->
            try {
                client.soTimeout = 5000
                val inp = BufferedInputStream(client.getInputStream())
                val headerBytes = ByteArray(4096)
                var total = 0
                var headerEnd = -1
                while (total < headerBytes.size) {
                    val b = inp.read()
                    if (b == -1) break
                    headerBytes[total++] = b.toByte()
                    if (total >= 4 &&
                        headerBytes[total - 4] == '\r'.code.toByte() &&
                        headerBytes[total - 3] == '\n'.code.toByte() &&
                        headerBytes[total - 2] == '\r'.code.toByte() &&
                        headerBytes[total - 1] == '\n'.code.toByte()
                    ) {
                        headerEnd = total
                        break
                    }
                }
                if (headerEnd == -1) return
                val headerText = String(headerBytes, 0, headerEnd, Charsets.UTF_8)
                val lines = headerText.split("\r\n")
                val reqLine = lines.firstOrNull() ?: return
                val parts = reqLine.split(" ")
                val method = parts.getOrNull(0) ?: return
                val path = parts.getOrNull(1) ?: return
                val expectedPath = "/room/${computeRoomKey()}"

                val out = OutputStreamWriter(client.getOutputStream(), Charsets.UTF_8)
                if (path != expectedPath) {
                    val err = """{"error":"room_mismatch"}"""
                    out.write("HTTP/1.1 403 Forbidden\r\nContent-Type: application/json\r\nContent-Length: ${err.toByteArray().size}\r\nConnection: close\r\n\r\n$err")
                    out.flush()
                    return
                }

                if (method == "PUT") {
                    val clHeader = lines.firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
                    val contentLen = clHeader?.substringAfter(":")?.trim()?.toIntOrNull() ?: 0
                    if (contentLen in 1..(2 * 1024 * 1024)) {
                        val bodyBuf = ByteArray(contentLen)
                        var readSoFar = 0
                        while (readSoFar < contentLen) {
                            val n = inp.read(bodyBuf, readSoFar, contentLen - readSoFar)
                            if (n <= 0) break
                            readSoFar += n
                        }
                        val incoming = store.fromJsonString(String(bodyBuf, 0, readSoFar, Charsets.UTF_8))
                        store.mergeRemote(incoming)
                        val hhmm = SimpleDateFormat("HH:mm", Locale.CHINA).format(Date())
                        prefs.lastSyncTimeText = "$hhmm Wi-Fi直连"
                        prefs.lastSyncStatus = "📶 收到另一台手机 Wi-Fi 同步"
                        notifyStatus()
                    }
                }

                val respJson = store.toJsonString()
                val respBytes = respJson.toByteArray(Charsets.UTF_8)
                out.write("HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: ${respBytes.size}\r\nConnection: close\r\n\r\n")
                out.flush()
                client.getOutputStream().write(respBytes)
                client.getOutputStream().flush()
            } catch (_: Exception) {
            }
        }
    }
}
