package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class TelegramDeliveryResult(
    val sent: Boolean,
    val error: String = ""
)

/**
 * Direct HTTPS Telegram Bot API publisher invoked exclusively by authenticated Admins
 * using credentials stored inside the admin-only Firestore document /admin_secrets/telegram.
 */
class TelegramPublisher {

    suspend fun publishTipToChannel(
        botToken: String,
        channelId: String,
        sport: String,
        title: String,
        selectionsText: String,
        combinedOdd: Double,
        confidenceLabel: String,
        note: String,
        publicChannelUrl: String
    ): TelegramDeliveryResult = withContext(Dispatchers.IO) {
        val cleanToken = botToken.trim()
        val cleanChannel = channelId.trim()
        if (cleanToken.isBlank() || cleanChannel.isBlank()) {
            return@withContext TelegramDeliveryResult(
                sent = false,
                error = "Configura o Bot Token e Canal ID no Painel Admin."
            )
        }

        val oddFmt = String.format(Locale.US, "%.2f", combinedOdd)
        val sb = StringBuilder()
        sb.append("🔥 <b>BETQUANT AI • TIP OFICIAL VIP</b>\n")
        sb.append("🏅 <b>").append(escapeHtml(sport)).append("</b> • ").append(escapeHtml(confidenceLabel)).append("\n\n")
        sb.append("📌 <b>").append(escapeHtml(title)).append("</b>\n")
        sb.append(escapeHtml(selectionsText)).append("\n\n")
        sb.append("🎯 <b>Odd Combinada:</b> @").append(oddFmt).append("\n")
        if (note.isNotBlank()) {
            sb.append("🧠 <i>").append(escapeHtml(note)).append("</i>\n")
        }
        if (publicChannelUrl.isNotBlank()) {
            sb.append("\n📲 App BetQuant AI VIP: ").append(escapeHtml(publicChannelUrl))
        }

        val payload = JSONObject().apply {
            put("chat_id", cleanChannel)
            put("text", sb.toString())
            put("parse_mode", "HTML")
            put("disable_web_page_preview", true)
        }

        sendPost("https://api.telegram.org/bot$cleanToken/sendMessage", payload)
    }

    suspend fun verifyBotToken(botToken: String): TelegramDeliveryResult = withContext(Dispatchers.IO) {
        val cleanToken = botToken.trim()
        if (cleanToken.isBlank()) {
            return@withContext TelegramDeliveryResult(false, "Bot Token vazio.")
        }
        try {
            val conn = (URL("https://api.telegram.org/bot$cleanToken/getMe").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { BufferedReader(InputStreamReader(it)).use(BufferedReader::readText) }.orEmpty()
            conn.disconnect()

            val json = runCatching { JSONObject(body) }.getOrNull()
            if (code in 200..299 && json?.optBoolean("ok") == true) {
                val username = json.optJSONObject("result")?.optString("username").orEmpty()
                TelegramDeliveryResult(true, if (username.isNotBlank()) "@$username" else "OK")
            } else {
                TelegramDeliveryResult(false, json?.optString("description").orEmpty().ifBlank { "HTTP $code" })
            }
        } catch (e: Exception) {
            TelegramDeliveryResult(false, e.localizedMessage ?: "Erro de rede Telegram")
        }
    }

    private fun sendPost(endpoint: String, payload: JSONObject): TelegramDeliveryResult {
        return try {
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 12_000
                readTimeout = 12_000
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { BufferedReader(InputStreamReader(it)).use(BufferedReader::readText) }.orEmpty()
            conn.disconnect()

            val json = runCatching { JSONObject(body) }.getOrNull()
            if (code in 200..299 && json?.optBoolean("ok") == true) {
                TelegramDeliveryResult(true)
            } else {
                val desc = json?.optString("description").orEmpty().ifBlank { "HTTP $code" }
                TelegramDeliveryResult(false, desc)
            }
        } catch (e: Exception) {
            TelegramDeliveryResult(false, e.localizedMessage ?: "Falha de ligação ao Telegram")
        }
    }

    private fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}
