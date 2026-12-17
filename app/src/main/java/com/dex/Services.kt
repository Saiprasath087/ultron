package com.dex

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.*
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

class DexService : VoiceInteractionService()

class DexSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = DexSession(this)
}

class DexSession(context: Context) : VoiceInteractionSession(context) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        startAssistantActivity(Intent(context, MainActivity::class.java))
        hide()
    }
}

// Android requires a recognizer to list an assistant. This one is a placeholder.
class DexRecognition : RecognitionService() {
    override fun onStartListening(intent: Intent?, callback: Callback) {
        callback.error(SpeechRecognizer.ERROR_CLIENT)
    }
    override fun onCancel(callback: Callback) {}
    override fun onStopListening(callback: Callback) {}
}
