package com.dex

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.speech.RecognizerIntent
import android.widget.*
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var out: TextView
    private val permission =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES
        else Manifest.permission.READ_EXTERNAL_STORAGE
    @Volatile private var scanning = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val input = EditText(this).apply { hint = "open youtube then tap search" }
        out = TextView(this).apply { textSize = 18f; text = "Ultron is ready." }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 120, 48, 48)
        }
        box.addView(out)
        box.addView(input)
        fun button(label: String, action: () -> Unit) =
            box.addView(Button(this).apply { text = label; setOnClickListener { action() } })
        button("Run") { chain(input.text.toString()) }
        button("Speak") { listen() }
        button("Enable phone control") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        button("Make Ultron my assistant") { startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) }
        setContentView(box)
    }

    private fun listen() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        try { startActivityForResult(i, 1) } catch (e: Exception) { out.text = "No speech app found. Type instead." }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        super.onActivityResult(code, result, data)
        if (code == 1) data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { chain(it) }
    }

    private fun chain(text: String) {
        text.lowercase().split(" then ").forEachIndexed { i, step ->
            out.postDelayed({ run(step) }, i * 2500L)
        }
    }

    private fun control(cmd: String) {
        val c = Control.instance
        if (c == null) { out.text = "Enable phone control first."; return }
        if (!c.act(cmd)) out.text = "Couldn't do \"$cmd\"."
    }

    private fun run(raw: String, fromAi: Boolean = false) {
        val cmd = raw.lowercase().trim().removePrefix("hey ").removePrefix("ultron ").trim()
        when {
            cmd.contains("aadhaar") || cmd.contains("aadhar") || cmd.contains("adhar") -> findAadhaar()
            cmd in listOf("back", "home", "notifications", "scroll down", "scroll up") ||
                cmd.startsWith("tap ") || cmd.startsWith("type ") -> control(cmd)
            cmd.startsWith("open ") -> openApp(cmd.removePrefix("open ").trim())
            cmd.startsWith("search ") -> startActivity(Intent(Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/search?q=" + Uri.encode(cmd.removePrefix("search ")))))
            fromAi -> out.text = raw.removePrefix("say:").trim()
            else -> think(raw)
        }
    }

    private fun think(request: String) {
        out.text = "Thinking..."
        thread {
            try {
                val reply = Brain.ask(this, request)
                runOnUiThread {
                    out.text = reply
                    if (reply.startsWith("say:", true)) out.text = reply.drop(4).trim()
                    else reply.lowercase().split(" then ").forEachIndexed { i, step ->
                        out.postDelayed({ run(step, true) }, i * 2500L)
                    }
                }
            } catch (e: Throwable) {
                runOnUiThread { out.text = "AI error: ${e.message}" }
            }
        }
    }

    private fun openApp(name: String) {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(launcher, 0)
        fun label(i: Int) = apps[i].loadLabel(packageManager).toString().lowercase()
        val i = apps.indices.firstOrNull { label(it) == name }
            ?: apps.indices.firstOrNull { name.isNotEmpty() && label(it).contains(name) }
        val target = i?.let { packageManager.getLaunchIntentForPackage(apps[it].activityInfo.packageName) }
        if (target != null) startActivity(target) else out.text = "No app called $name."
    }

    private fun findAadhaar() {
        if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(permission), 2)
            out.text = "Allow photo access, then ask again."
            return
        }
        if (scanning) return
        scanning = true
        out.text = "Scanning photos on this phone..."
        thread {
            val reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val number = Regex("\\b\\d{4} \\d{4} \\d{4}\\b")
            val words = Regex("aadhaar|unique identification|government of india", RegexOption.IGNORE_CASE)
            var found: Uri? = null
            var count = 0
            try {
                val base = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                contentResolver.query(base, arrayOf(MediaStore.Images.Media._ID), null, null,
                    MediaStore.Images.Media.DATE_ADDED + " DESC")?.use { c ->
                    while (found == null && c.moveToNext() && !isDestroyed) {
                        val uri = ContentUris.withAppendedId(base, c.getLong(0))
                        try {
                            val text = Tasks.await(reader.process(InputImage.fromFilePath(this, uri))).text
                            if (number.containsMatchIn(text) && words.containsMatchIn(text)) found = uri
                        } catch (e: Exception) { }
                        count++
                        if (count % 20 == 0) runOnUiThread { out.text = "Checked $count photos..." }
                    }
                }
            } finally {
                reader.close()
                scanning = false
            }
            runOnUiThread {
                val hit = found
                if (hit == null) out.text = "No Aadhaar image found in $count photos."
                else {
                    out.text = "Found it."
                    startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(hit, "image/*")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                }
            }
        }
    }
}
