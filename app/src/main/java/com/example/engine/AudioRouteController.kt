package com.example.engine

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

class AudioRouteController(context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun applyCallAudioRoute(speakerphoneOn: Boolean, inCallMode: Boolean = true) {
        audioManager.mode = if (inCallMode) {
            AudioManager.MODE_IN_COMMUNICATION
        } else {
            AudioManager.MODE_NORMAL
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val targetType = if (speakerphoneOn) {
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
            } else {
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
            }
            val targetDevice = audioManager.availableCommunicationDevices.firstOrNull {
                it.type == targetType
            }
            if (targetDevice != null) {
                audioManager.setCommunicationDevice(targetDevice)
            } else if (!speakerphoneOn) {
                audioManager.clearCommunicationDevice()
            }
        } else {
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = speakerphoneOn
        }
    }

    fun releaseAudioRoute() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.clearCommunicationDevice()
        } else {
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = false
        }
        audioManager.mode = AudioManager.MODE_NORMAL
    }
}
