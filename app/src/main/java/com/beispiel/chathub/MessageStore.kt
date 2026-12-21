package com.beispiel.chathub

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class ChatEntry(
    val text: String,
    val timestamp: Long
)

data class HubMessage(
    val id: String,
    val sourcePackage: String,
    val appLabel: String,
    val sender: String,
    val text: String,
    val timestamp: Long,
    val isChannel: Boolean = false,
    val avatar: Bitmap? = null,
    val replyAction: Notification.Action? = null,
    val contentIntent: PendingIntent? = null,
    val history: List<ChatEntry> = emptyList()
)

object MessageStore {
    private const val PREFS_NAME = "lmail_messages_store"
    private const val KEY_MESSAGES = "saved_messages_json"

    private val _messages = MutableStateFlow<List<HubMessage>>(emptyList())
    val messages: StateFlow<List<HubMessage>> = _messages.asStateFlow()
    private var loaded = false

    fun loadFromStorage(context: Context) {
        if (loaded) return
        loaded = true
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_MESSAGES, null) ?: return
        try {
            val arr = JSONArray(raw)
            val list = mutableListOf<HubMessage>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val histArr = o.optJSONArray("history") ?: JSONArray()
                val hist = mutableListOf<ChatEntry>()
                for (j in 0 until histArr.length()) {
                    val h = histArr.getJSONObject(j)
                    hist.add(ChatEntry(h.getString("text"), h.getLong("timestamp")))
                }
                list.add(
                    HubMessage(
                        id = o.getString("id"),
                        sourcePackage = o.getString("sourcePackage"),
                        appLabel = o.getString("appLabel"),
                        sender = o.getString("sender"),
                        text = o.getString("text"),
                        timestamp = o.getLong("timestamp"),
                        isChannel = o.optBoolean("isChannel", false),
                        history = hist
                    )
                )
            }
            _messages.value = list
        } catch (_: Exception) {}
    }

    private fun saveToStorage(context: Context) {
        val arr = JSONArray()
        _messages.value.take(100).forEach { msg ->
            val histArr = JSONArray()
            msg.history.takeLast(50).forEach { entry ->
                histArr.put(JSONObject().apply {
                    put("text", entry.text)
                    put("timestamp", entry.timestamp)
                })
            }
            arr.put(JSONObject().apply {
                put("id", msg.id)
                put("sourcePackage", msg.sourcePackage)
                put("appLabel", msg.appLabel)
                put("sender", msg.sender)
                put("text", msg.text)
                put("timestamp", msg.timestamp)
                put("isChannel", msg.isChannel)
                put("history", histArr)
            })
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MESSAGES, arr.toString())
            .apply()
    }

    fun addOrUpdate(context: Context, msg: HubMessage) {
        loadFromStorage(context)
        val threadId = "${msg.sourcePackage}|${msg.sender}"
        val current = _messages.value.toMutableList()
        val existingIndex = current.indexOfFirst { it.id == threadId }

        val updated = if (existingIndex >= 0) {
            val old = current.removeAt(existingIndex)
            val newHistory = old.history.toMutableList()
            if (newHistory.lastOrNull()?.text != msg.text) {
                newHistory.add(ChatEntry(msg.text, msg.timestamp))
            }
            old.copy(
                text = msg.text,
                timestamp = msg.timestamp,
                isChannel = msg.isChannel,
                avatar = msg.avatar ?: old.avatar,
                replyAction = msg.replyAction ?: old.replyAction,
                contentIntent = msg.contentIntent ?: old.contentIntent,
                history = newHistory
            )
        } else {
            msg.copy(
                id = threadId,
                history = listOf(ChatEntry(msg.text, msg.timestamp))
            )
        }

        current.add(0, updated)
        _messages.value = current.take(100)
        saveToStorage(context)
    }

    fun openChat(context: Context, msg: HubMessage) {
        val pending = msg.contentIntent
        if (pending != null) {
            try {
                pending.send()
                return
            } catch (_: PendingIntent.CanceledException) {}
        }
        val fallback = context.packageManager.getLaunchIntentForPackage(msg.sourcePackage)
        if (fallback != null) context.startActivity(fallback)
    }

    fun sendReply(context: Context, msg: HubMessage, replyText: String): Boolean {
        val action = msg.replyAction ?: return false
        val remoteInputs = action.remoteInputs ?: return false
        val intent = Intent()
        val bundle = Bundle()
        for (input in remoteInputs) {
            bundle.putCharSequence(input.resultKey, replyText)
        }
        RemoteInput.addResultsToIntent(remoteInputs, intent, bundle)
        return try {
            action.actionIntent.send(context, 0, intent)
            true
        } catch (_: PendingIntent.CanceledException) {
            false
        }
    }

    fun clearAll(context: Context) {
        _messages.value = emptyList()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_MESSAGES)
            .apply()
    }

    fun importWhatsAppTxt(context: Context, chatName: String, content: String): Int {
        loadFromStorage(context)
        val regex = Regex("^\\d{2}\\.\\d{2}\\.\\d{2,4},?\\s+\\d{2}:\\d{2}\\s*-\\s*([^:]+):\\s*(.*)$")
        val entries = mutableListOf<ChatEntry>()
        val now = System.currentTimeMillis()

        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val match = regex.find(line)
            if (match != null) {
                val sender = match.groupValues[1].trim()
                val text = match.groupValues[2].trim()
                entries.add(ChatEntry("$sender: $text", now))
            } else if (entries.isNotEmpty()) {
                val last = entries.removeAt(entries.lastIndex)
                entries.add(last.copy(text = last.text + "\n" + line))
            }
        }

        if (entries.isEmpty()) return 0

        val threadId = "com.whatsapp|$chatName"
        val current = _messages.value.toMutableList()
        current.removeAll { it.id == threadId }
        current.add(
            0,
            HubMessage(
                id = threadId,
                sourcePackage = "com.whatsapp",
                appLabel = "WhatsApp",
                sender = chatName,
                text = entries.last().text,
                timestamp = now,
                isChannel = false,
                history = entries.takeLast(100)
            )
        )
        _messages.value = current.take(100)
        saveToStorage(context)
        return entries.size
    }


    fun addOutgoingMessage(context: Context, msg: HubMessage, text: String) {
        loadFromStorage(context)
        val now = System.currentTimeMillis()
        val current = _messages.value.toMutableList()
        val idx = current.indexOfFirst { it.id == msg.id }
        if (idx >= 0) {
            val old = current.removeAt(idx)
            val newHist = old.history.toMutableList()
            newHist.add(ChatEntry("Du: $text", now))
            current.add(0, old.copy(text = "Du: $text", timestamp = now, history = newHist))
            _messages.value = current.take(100)
            saveToStorage(context)
        }
    }

}
