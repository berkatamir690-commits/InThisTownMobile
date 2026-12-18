package com.shadowbyte.inthistown

import android.app.Activity
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.content.ContentValues
import android.provider.MediaStore
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.Executors

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var tts: TextToSpeech
    private var ttsReady = false
    private lateinit var status: TextView
    private lateinit var preview: TextView
    private lateinit var generate: Button
    private lateinit var progress: ProgressBar
    private val worker = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 24)
            setBackgroundColor(0xFF101322.toInt())
        }
        val title = TextView(this).apply {
            text = "IN THIS TOWN"
            textSize = 28f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val subtitle = TextView(this).apply {
            text = "MOBILE STORY FACTORY  •  OFFLINE RENDERING"
            textSize = 11f
            setTextColor(0xFFAAA6C8.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 24)
        }
        preview = TextView(this).apply {
            text = "Your next town story is waiting...\n\nStories get 6–9 scenes depending on their plot. Videos are vertical and capped at 30 seconds."
            textSize = 16f
            setTextColor(0xFFECEBFA.toInt())
            setPadding(18, 20, 18, 20)
            setBackgroundColor(0xFF20243A.toInt())
        }
        status = TextView(this).apply {
            text = "Ready. No PC or account required."
            textSize = 13f
            setTextColor(0xFFBDB9D8.toInt())
            setPadding(4, 18, 4, 12)
        }
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { visibility = ProgressBar.GONE }
        generate = Button(this).apply {
            text = "GENERATE A VIDEO"
            isAllCaps = false
            textSize = 17f
            setOnClickListener { startGeneration() }
        }
        val note = TextView(this).apply {
            text = "Tip: Keep the screen on while rendering. Video creation can take a few minutes on entry-level phones."
            textSize = 12f
            setTextColor(0xFF9693AE.toInt())
            setPadding(4, 18, 4, 0)
        }
        root.addView(title)
        root.addView(subtitle)
        root.addView(preview, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(status)
        root.addView(progress)
        root.addView(generate, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(note)
        setContentView(root)
    }

    override fun onInit(statusCode: Int) {
        ttsReady = statusCode == TextToSpeech.SUCCESS
        if (ttsReady) tts.language = Locale.US
    }

    private fun startGeneration() {
        if (!ttsReady) {
            status.text = "Preparing Android voice engine... try again in a moment."
            return
        }
        generate.isEnabled = false
        progress.visibility = ProgressBar.VISIBLE
        status.text = "Writing a new story..."
        worker.execute {
            try {
                val story = StoryMaker.make()
                runOnUiThread { preview.text = story.title + "\n\n" + story.scenes.joinToString("\n\n") { "• ${it.caption}" } }
                val wav = File(cacheDir, "voice_${UUID.randomUUID()}.wav")
                val latch = CountDownLatch(1)
                val utteranceId = UUID.randomUUID().toString()
                runOnUiThread {
                    tts.setSpeechRate(1.04f)
                    tts.setPitch(1.02f)
                    tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) { }
                        override fun onDone(id: String?) { if (id == utteranceId) latch.countDown() }
                        @Deprecated("Deprecated in Java") override fun onError(id: String?) { if (id == utteranceId) latch.countDown() }
                        override fun onError(id: String?, errorCode: Int) { if (id == utteranceId) latch.countDown() }
                    })
                    tts.synthesizeToFile(story.narration, Bundle(), wav, utteranceId)
                }
                if (!latch.await(90, TimeUnit.SECONDS) || !wav.exists() || wav.length() < 1000) throw IllegalStateException("Android voice generation timed out. Check that a speech voice is installed in phone settings.")
                runOnUiThread { status.text = "Rendering ${story.scenes.size} scenes... keep the app open." }
                val output = File(cacheDir, "story_${System.currentTimeMillis()}.mp4")
                VideoMaker.render(this, story, wav, output) { msg -> runOnUiThread { status.text = msg } }
                val saved = saveToGallery(output, "InThisTown_${System.currentTimeMillis()}.mp4")
                wav.delete(); output.delete()
                runOnUiThread {
                    status.text = if (saved) "Finished! Saved to Movies/In This Town." else "Finished, but could not save to gallery."
                    Toast.makeText(this, status.text, Toast.LENGTH_LONG).show()
                    generate.isEnabled = true
                    progress.visibility = ProgressBar.GONE
                }
            } catch (e: Exception) {
                runOnUiThread {
                    status.text = "Could not create video: ${e.message ?: "unknown error"}"
                    generate.isEnabled = true
                    progress.visibility = ProgressBar.GONE
                }
            }
        }
    }

    private fun saveToGallery(source: File, name: String): Boolean {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/In This Town")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        return try {
            contentResolver.openOutputStream(uri)?.use { out -> source.inputStream().use { it.copyTo(out) } }
            values.clear(); values.put(MediaStore.Video.Media.IS_PENDING, 0)
            contentResolver.update(uri, values, null, null)
            true
        } catch (_: Exception) { contentResolver.delete(uri, null, null); false }
    }

    override fun onDestroy() {
        worker.shutdownNow()
        if (::tts.isInitialized) { tts.stop(); tts.shutdown() }
        super.onDestroy()
    }
}
