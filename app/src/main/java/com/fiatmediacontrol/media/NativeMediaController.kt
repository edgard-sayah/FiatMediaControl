package com.fiatmediacontrol.media

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import com.fiatmediacontrol.core.MediaAction
import com.fiatmediacontrol.data.AppState
import com.fiatmediacontrol.data.Diagnostics

class NativeMediaController(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    fun dispatch(action: MediaAction) {
        if (action == MediaAction.NONE) return
        try {
            when (action) {
                MediaAction.VOLUME_UP -> volume(AudioManager.ADJUST_RAISE)
                MediaAction.VOLUME_DOWN -> volume(AudioManager.ADJUST_LOWER)
                MediaAction.MUTE -> volume(AudioManager.ADJUST_TOGGLE_MUTE)
                MediaAction.NEXT -> key(KeyEvent.KEYCODE_MEDIA_NEXT)
                MediaAction.PREVIOUS -> key(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                MediaAction.PLAY_PAUSE -> key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                MediaAction.NONE -> Unit
            }
            val detail = if (action in setOf(MediaAction.VOLUME_UP, MediaAction.VOLUME_DOWN, MediaAction.MUTE))
                "${action.label}: media volume ${audio.getStreamVolume(AudioManager.STREAM_MUSIC)}/${audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)}, muted=${audio.isStreamMute(AudioManager.STREAM_MUSIC)}"
            else "${action.label}: dispatched to Android; player receipt cannot be confirmed"
            Diagnostics.add("MEDIA", detail)
            AppState.update { it.copy(media = detail) }
        } catch (e: RuntimeException) {
            AppState.error("MEDIA", "${action.label}: ${e.message}")
            AppState.update { it.copy(media = "Media dispatch failed: ${e.message}") }
        }
    }
    private fun volume(direction: Int) = audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0)
    private fun key(code: Int) {
        val now = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(now, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, code, 0))
    }
}
