package com.example.server

import com.example.core.security.AuthResult
import com.example.core.security.PinAuthManager
import com.example.data.local.DetectionEvent
import com.example.data.repository.DetectionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicInteger

interface ServerControlDelegate {
    fun getStatusJson(connectedClients: Int): JSONObject
    suspend fun handleControl(action: String, value: String): Pair<Boolean, String>
}

class LocalHttpServer(
    private val authManager: PinAuthManager,
    private val repository: DetectionRepository,
    private val controlDelegate: ServerControlDelegate,
    private val onClientCountChanged: (Int) -> Unit
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    private val streamClientsCount = AtomicInteger(0)
    private val sseClients = CopyOnWriteArraySet<SseClient>()
    private val frameFlow = MutableSharedFlow<ByteArray>(replay = 1, extraBufferCapacity = 2)

    @Volatile
    private var isRunning: Boolean = false

    @Volatile
    private var boundPort: Int = -1

    fun start(port: Int): Result<Int> {
        stop()
        return try {
            val socket = ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress("0.0.0.0", port))
            }
            serverSocket = socket
            boundPort = port
            isRunning = true

            acceptJob = scope.launch {
                while (isActive && isRunning) {
                    val client = try {
                        socket.accept()
                    } catch (_: Exception) {
                        break
                    }
                    launch { handleClient(client) }
                }
            }
            Result.success(port)
        } catch (e: Exception) {
            isRunning = false
            serverSocket = null
            Result.failure(e)
        }
    }

    fun stop() {
        isRunning = false
        acceptJob?.cancel()
        acceptJob = null
        try {
            serverSocket?.close()
        } catch (_: Exception) {
            // Safe close
        }
        serverSocket = null
        sseClients.forEach { it.close() }
        sseClients.clear()
        streamClientsCount.set(0)
        onClientCountChanged(0)
    }

    fun release() {
        stop()
        scope.cancel()
    }

    fun publishFrame(jpegBytes: ByteArray) {
        if (!isRunning) return
        frameFlow.tryEmit(jpegBytes)
    }

    fun broadcastFaceAlert(event: DetectionEvent) {
        if (!isRunning || sseClients.isEmpty()) return
        val json = JSONObject().apply {
            put("id", event.id)
            put("timestampMs", event.timestampMs)
            put("faceCount", event.faceCount)
            put("cameraFacing", event.cameraFacing)
            put("triggerType", event.triggerType)
            put("imageFileName", event.imageFileName)
        }.toString()
        broadcastSseEvent("face_alert", json)
    }

    fun broadcastStatus() {
        if (!isRunning || sseClients.isEmpty()) return
        val status = controlDelegate.getStatusJson(computeConnectedClients()).toString()
        broadcastSseEvent("status", status)
    }

    fun broadcastSnapshotsChanged() {
        if (!isRunning || sseClients.isEmpty()) return
        broadcastSseEvent("snapshots_changed", "{}")
    }

    private fun broadcastSseEvent(eventName: String, jsonPayload: String) {
        val message = "event: $eventName\ndata: $jsonPayload\n\n".toByteArray(Charsets.UTF_8)
        sseClients.forEach { client ->
            if (!client.send(message)) {
                sseClients.remove(client)
                client.close()
                notifyClientCount()
            }
        }
    }

    private fun computeConnectedClients(): Int {
        // Count unique active viewer channels (prefer max of SSE or MJPEG viewers)
        return maxOf(streamClientsCount.get(), sseClients.size)
    }

    private fun notifyClientCount() {
        onClientCountChanged(computeConnectedClients())
    }

    private suspend fun handleClient(socket: Socket) {
        val clientIp = socket.inetAddress?.hostAddress ?: "unknown"
        try {
            socket.soTimeout = 15_000
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) {
                sendText(socket.getOutputStream(), 400, "Bad Request", "text/plain", "Bad Request")
                return
            }

            val method = parts[0].uppercase()
            val fullTarget = parts[1]
            val path = fullTarget.substringBefore("?")
            val queryParams = parseQueryParams(fullTarget.substringAfter("?", ""))

            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val key = line.substring(0, colon).trim().lowercase()
                    val value = line.substring(colon + 1).trim()
                    headers[key] = value
                }
            }

            val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, MAX_BODY_BYTES) ?: 0
            val body = if (contentLength > 0) {
                val buf = CharArray(contentLength)
                var readTotal = 0
                while (readTotal < contentLength) {
                    val read = reader.read(buf, readTotal, contentLength - readTotal)
                    if (read <= 0) break
                    readTotal += read
                }
                String(buf, 0, readTotal)
            } else {
                ""
            }

            val sessionToken = authManager.extractTokenFromCookie(headers["cookie"])
            val isAuthed = authManager.isValidSession(sessionToken)
            val output = socket.getOutputStream()

            when {
                method == "GET" && path == "/" -> {
                    val html = if (isAuthed) WebDashboardHtml.dashboardPage else WebDashboardHtml.loginPage
                    sendText(output, 200, "OK", "text/html; charset=utf-8", html)
                }

                method == "POST" && path == "/api/login" -> {
                    val pin = try {
                        JSONObject(body).optString("pin", "")
                    } catch (_: Exception) {
                        ""
                    }
                    when (val result = authManager.authenticate(pin, clientIp)) {
                        is AuthResult.Success -> {
                            val cookie = "${PinAuthManager.SESSION_COOKIE_NAME}=${result.token}; Path=/; HttpOnly; SameSite=Strict; Max-Age=86400"
                            val payload = JSONObject().put("ok", true).toString()
                            sendText(
                                output = output,
                                code = 200,
                                status = "OK",
                                contentType = "application/json; charset=utf-8",
                                body = payload,
                                extraHeaders = listOf("Set-Cookie: $cookie")
                            )
                        }

                        is AuthResult.InvalidPin -> {
                            val payload = JSONObject()
                                .put("ok", false)
                                .put("message", "PIN salah. Sisa percobaan: ${result.remainingAttempts}.")
                                .toString()
                            sendText(output, 401, "Unauthorized", "application/json; charset=utf-8", payload)
                        }

                        is AuthResult.LockedOut -> {
                            val payload = JSONObject()
                                .put("ok", false)
                                .put("message", "Terlalu banyak percobaan gagal. Coba lagi dalam ${result.retryAfterSeconds} detik.")
                                .toString()
                            sendText(output, 429, "Too Many Requests", "application/json; charset=utf-8", payload)
                        }
                    }
                }

                method == "POST" && path == "/api/logout" -> {
                    authManager.revokeSession(sessionToken)
                    val clearCookie = "${PinAuthManager.SESSION_COOKIE_NAME}=; Path=/; HttpOnly; SameSite=Strict; Max-Age=0"
                    sendText(
                        output = output,
                        code = 200,
                        status = "OK",
                        contentType = "application/json; charset=utf-8",
                        body = "{\"ok\":true}",
                        extraHeaders = listOf("Set-Cookie: $clearCookie")
                    )
                }

                path == "/favicon.ico" -> {
                    sendText(output, 204, "No Content", "text/plain", "")
                }

                // All remaining routes require valid PIN session
                !isAuthed -> {
                    sendText(output, 401, "Unauthorized", "application/json; charset=utf-8", "{\"error\":\"unauthorized\"}")
                }

                method == "GET" && path == "/stream" -> {
                    handleMjpegStream(socket, output)
                }

                method == "GET" && path == "/events" -> {
                    handleSseStream(socket, output)
                }

                method == "GET" && path == "/api/status" -> {
                    val json = controlDelegate.getStatusJson(computeConnectedClients()).toString()
                    sendText(output, 200, "OK", "application/json; charset=utf-8", json)
                }

                method == "POST" && path == "/api/control" -> {
                    val jsonObj = try {
                        JSONObject(body)
                    } catch (_: Exception) {
                        JSONObject()
                    }
                    val action = jsonObj.optString("action", "")
                    val value = jsonObj.optString("value", "")
                    val (ok, message) = controlDelegate.handleControl(action, value)
                    val response = JSONObject()
                        .put("ok", ok)
                        .put("message", message)
                        .put("status", controlDelegate.getStatusJson(computeConnectedClients()))
                        .toString()
                    sendText(output, if (ok) 200 else 400, if (ok) "OK" else "Bad Request", "application/json; charset=utf-8", response)
                    broadcastStatus()
                }

                method == "GET" && path == "/api/snapshots" -> {
                    val events = repository.getRecentEvents(limit = 60)
                    val arr = JSONArray()
                    events.forEach { ev ->
                        arr.put(
                            JSONObject()
                                .put("id", ev.id)
                                .put("timestampMs", ev.timestampMs)
                                .put("faceCount", ev.faceCount)
                                .put("cameraFacing", ev.cameraFacing)
                                .put("triggerType", ev.triggerType)
                                .put("imageFileName", ev.imageFileName)
                                .put("fileSizeBytes", ev.fileSizeBytes)
                        )
                    }
                    val bodyJson = JSONObject().put("items", arr).toString()
                    sendText(output, 200, "OK", "application/json; charset=utf-8", bodyJson)
                }

                method == "GET" && path == "/api/snapshots/file" -> {
                    val name = queryParams["name"].orEmpty()
                    val file = repository.resolveSnapshotFile(name)
                    if (file == null) {
                        sendText(output, 404, "Not Found", "text/plain", "Snapshot not found")
                    } else {
                        val bytes = file.readBytes()
                        sendBinary(output, 200, "OK", "image/jpeg", bytes)
                    }
                }

                method == "DELETE" && path == "/api/snapshots" -> {
                    val id = queryParams["id"]?.toLongOrNull()
                    if (id == null) {
                        sendText(output, 400, "Bad Request", "application/json; charset=utf-8", "{\"ok\":false}")
                    } else {
                        val deleted = repository.deleteEvent(id)
                        sendText(
                            output,
                            if (deleted) 200 else 404,
                            if (deleted) "OK" else "Not Found",
                            "application/json; charset=utf-8",
                            JSONObject().put("ok", deleted).toString()
                        )
                        if (deleted) broadcastSnapshotsChanged()
                    }
                }

                method == "POST" && path == "/api/snapshots/clear" -> {
                    repository.clearAll()
                    sendText(output, 200, "OK", "application/json; charset=utf-8", "{\"ok\":true}")
                    broadcastSnapshotsChanged()
                }

                else -> {
                    sendText(output, 404, "Not Found", "text/plain", "Not Found")
                }
            }
        } catch (_: Exception) {
            // Client disconnected or malformed request; safely ignored
        } finally {
            try {
                socket.close()
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun handleMjpegStream(socket: Socket, rawOutput: OutputStream) {
        socket.soTimeout = 0
        val out = BufferedOutputStream(rawOutput)
        val headers = (
            "HTTP/1.1 200 OK\r\n" +
                "Content-Type: multipart/x-mixed-replace; boundary=$MJPEG_BOUNDARY\r\n" +
                "Cache-Control: no-store, no-cache, must-revalidate, max-age=0\r\n" +
                "Pragma: no-cache\r\n" +
                "Connection: close\r\n" +
                "X-Content-Type-Options: nosniff\r\n\r\n"
            ).toByteArray(Charsets.US_ASCII)

        streamClientsCount.incrementAndGet()
        notifyClientCount()
        try {
            out.write(headers)
            out.flush()

            // Wait for first frame briefly if camera is warming up
            val firstFrame = frameFlow.replayCache.lastOrNull() ?: frameFlow.first()
            writeMjpegPart(out, firstFrame)

            frameFlow.collect { frame ->
                if (!currentCoroutineContext().isActive || !isRunning || socket.isClosed) {
                    throw IllegalStateException("Stream closed")
                }
                writeMjpegPart(out, frame)
            }
        } catch (_: Exception) {
            // Client disconnected
        } finally {
            streamClientsCount.decrementAndGet().coerceAtLeast(0)
            notifyClientCount()
        }
    }

    private fun writeMjpegPart(out: BufferedOutputStream, jpeg: ByteArray) {
        val partHeader = (
            "--$MJPEG_BOUNDARY\r\n" +
                "Content-Type: image/jpeg\r\n" +
                "Content-Length: ${jpeg.size}\r\n\r\n"
            ).toByteArray(Charsets.US_ASCII)
        out.write(partHeader)
        out.write(jpeg)
        out.write("\r\n".toByteArray(Charsets.US_ASCII))
        out.flush()
    }

    private suspend fun handleSseStream(socket: Socket, rawOutput: OutputStream) {
        socket.soTimeout = 0
        val headers = (
            "HTTP/1.1 200 OK\r\n" +
                "Content-Type: text/event-stream; charset=utf-8\r\n" +
                "Cache-Control: no-cache\r\n" +
                "Connection: keep-alive\r\n" +
                "X-Content-Type-Options: nosniff\r\n\r\n"
            ).toByteArray(Charsets.US_ASCII)
        val client = SseClient(socket, rawOutput)
        if (!client.send(headers)) {
            client.close()
            return
        }
        sseClients.add(client)
        notifyClientCount()
        try {
            // Send initial telemetry snapshot immediately
            val initStatus = controlDelegate.getStatusJson(computeConnectedClients()).toString()
            client.send("event: status\ndata: $initStatus\n\n".toByteArray(Charsets.UTF_8))

            val heartbeat = ": keep-alive\n\n".toByteArray(Charsets.UTF_8)
            while (currentCoroutineContext().isActive && isRunning && !socket.isClosed) {
                delay(15_000L)
                if (!client.send(heartbeat)) break
            }
        } catch (_: Exception) {
            // Closed
        } finally {
            sseClients.remove(client)
            client.close()
            notifyClientCount()
        }
    }

    private fun sendText(
        output: OutputStream,
        code: Int,
        status: String,
        contentType: String,
        body: String,
        extraHeaders: List<String> = emptyList()
    ) {
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        val extra = if (extraHeaders.isEmpty()) "" else extraHeaders.joinToString("\r\n") + "\r\n"
        val head = (
            "HTTP/1.1 $code $status\r\n" +
                "Content-Type: $contentType\r\n" +
                "Content-Length: ${bodyBytes.size}\r\n" +
                "Cache-Control: no-store\r\n" +
                "X-Content-Type-Options: nosniff\r\n" +
                "X-Frame-Options: DENY\r\n" +
                "Connection: close\r\n" +
                extra +
                "\r\n"
            ).toByteArray(Charsets.US_ASCII)
        output.write(head)
        if (bodyBytes.isNotEmpty()) output.write(bodyBytes)
        output.flush()
    }

    private fun sendBinary(
        output: OutputStream,
        code: Int,
        status: String,
        contentType: String,
        data: ByteArray
    ) {
        val head = (
            "HTTP/1.1 $code $status\r\n" +
                "Content-Type: $contentType\r\n" +
                "Content-Length: ${data.size}\r\n" +
                "Cache-Control: private, max-age=3600\r\n" +
                "X-Content-Type-Options: nosniff\r\n" +
                "Connection: close\r\n\r\n"
            ).toByteArray(Charsets.US_ASCII)
        output.write(head)
        output.write(data)
        output.flush()
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        return query.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            val key = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
            val value = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
            key to value
        }.toMap()
    }

    private class SseClient(
        private val socket: Socket,
        private val output: OutputStream
    ) {
        @Synchronized
        fun send(bytes: ByteArray): Boolean {
            return try {
                if (socket.isClosed) return false
                output.write(bytes)
                output.flush()
                true
            } catch (_: Exception) {
                false
            }
        }

        fun close() {
            try {
                socket.close()
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        private const val MJPEG_BOUNDARY = "watchnodeframe"
        private const val MAX_BODY_BYTES = 16_384
    }
}
