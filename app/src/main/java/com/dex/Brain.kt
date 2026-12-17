package com.dex

import android.content.Context
import com.google.ai.edge.litertlm.*
import java.io.File

object Brain {
    private var engine: Engine? = null

    private const val RULES = """You are Ultron, an assistant on an Android phone.
If the request is a phone action, reply with ONLY commands, joined by " then ".
Commands: open APP, search QUERY, find my aadhaar, back, home, notifications, scroll down, scroll up, tap LABEL, type TEXT.
Otherwise reply with "say: " followed by a short answer."""

    private fun start(path: String, cache: String, backend: Backend): Engine {
        val e = Engine(EngineConfig(modelPath = path, backend = backend, cacheDir = cache))
        try { e.initialize() } catch (t: Throwable) { e.close(); throw t }
        return e
    }

    @Synchronized
    fun ask(context: Context, request: String): String {
        val model = File(context.getExternalFilesDir(null), "model.litertlm")
        if (!model.exists()) return "say: The AI model isn't on the phone yet."
        val ready = engine ?: run {
            val cache = context.cacheDir.path
            try { start(model.path, cache, Backend.GPU()) }
            catch (t: Throwable) { start(model.path, cache, Backend.CPU()) }
        }.also { engine = it }
        val config = ConversationConfig(systemInstruction = Contents.of(RULES))
        return ready.createConversation(config).use { it.sendMessage(request).toString().trim() }
    }
}
