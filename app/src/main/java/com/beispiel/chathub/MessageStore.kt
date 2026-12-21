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

data class HubMessage(
    val id: String,
    val sourcePackage: String,
    val appLabel: String,
    val sender: String,
    val text: String,
    val timestamp: Long,
    val isChannel: Boolean = false,
    val avatar: Bitmap? = null,
    val replyAction: Notification.Action? = null
)

object MessageStore {
    private val _messages = MutableStateFlow<List<HubMessage>>(emptyList())
    val messages: StateFlow<List<HubMessage>> = _messages.asStateFlow()

    fun addOrUpdate(msg: HubMessage) {
        val current = _messages.value.toMutableList()
        current.removeAll {
            it.sourcePackage == msg.sourcePackage &&
                it.sender == msg.sender &&
                it.text == msg.text
        }
        current.add(0, msg)
        _messages.value = current.take(100)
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

    fun clearAll() {
        _messages.value = emptyList()
    }
}
