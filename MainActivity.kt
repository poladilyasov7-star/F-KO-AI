package az.fiko.assistant

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {
    private val client = OkHttpClient()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var chat: LinearLayout
    private lateinit var status: TextView
    private lateinit var input: EditText
    private lateinit var mic: Button
    private lateinit var tts: TextToSpeech
    private var recorder: MediaRecorder? = null
    private var audioFile: File? = null
    private var recording = false
    private var language = "auto"
    private val history = JSONArray()

    private fun prefs() = getSharedPreferences("fiko", MODE_PRIVATE)
    private fun apiKey() = prefs().getString("groq_key", "") ?: ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        tts = TextToSpeech(this, this)
        buildUi()
        if (apiKey().isBlank()) showApiKeyDialog()
    }

    private fun buildUi() {
        val bg = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 24, 22, 18)
            setBackgroundColor(0xFF000000.toInt())
        }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val name = TextView(this).apply {
            text = "FİKO"; textSize = 23f; setTextColor(0xFFF5C400.toInt())
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val settings = Button(this).apply {
            text = "⚙"; setOnClickListener { showApiKeyDialog() }
        }
        top.addView(name, LinearLayout.LayoutParams(0, -2, 1f)); top.addView(settings)
        bg.addView(top)

        val orb = ImageView(this).apply {
            setImageResource(az.fiko.assistant.R.drawable.fiko_orb)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "FİKO süni intellekt loqosu"
            setPadding(24, 12, 24, 12)
        }
        bg.addView(orb, LinearLayout.LayoutParams(-1, 0, 2f))
        status = TextView(this).apply {
            text = "Salam! Mən FİKO. Səni dinləyirəm."
            textSize = 17f; gravity = Gravity.CENTER; setTextColor(0xFFFFFFFF.toInt())
        }
        bg.addView(status)

        val scroll = ScrollView(this)
        chat = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 12, 0, 12) }
        scroll.addView(chat)
        bg.addView(scroll, LinearLayout.LayoutParams(-1, 0, 2f))

        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        input = EditText(this).apply {
            hint = "FİKO-ya yaz..."; setHintTextColor(0xFF888888.toInt())
            setTextColor(-1); setBackgroundColor(0xFF171717.toInt()); textSize = 15f
            setPadding(14, 10, 14, 10)
        }
        val send = Button(this).apply {
            text = "↑"; setTextColor(0xFF000000.toInt()); setBackgroundColor(0xFFF5C400.toInt())
            setOnClickListener { val s = input.text.toString().trim(); if (s.isNotEmpty()) { input.setText(""); askFiko(s) } }
        }
        mic = Button(this).apply {
            text = "🎙"; setOnClickListener { toggleRecording() }
        }
        row.addView(input, LinearLayout.LayoutParams(0, 58, 1f))
        row.addView(send); row.addView(mic)
        bg.addView(row)
        setContentView(bg)
    }

    private fun addBubble(text: String, user: Boolean) {
        val tv = TextView(this).apply {
            this.text = text; textSize = 15f; setTextColor(-1)
            setPadding(16, 12, 16, 12)
            setBackgroundColor(if (user) 0xFF333024.toInt() else 0xFF191919.toInt())
        }
        val wrap = LinearLayout(this).apply {
            gravity = if (user) Gravity.END else Gravity.START
            setPadding(0, 5, 0, 5); addView(tv)
        }
        chat.addView(wrap)
    }

    private fun askFiko(userText: String) {
        addBubble(userText, true)
        status.text = "FİKO düşünür..."
        scope.launch(Dispatchers.IO) {
            try {
                val msgs = JSONArray()
                msgs.put(JSONObject().put("role", "system").put("content",
                    "Sənin adın FİKO-dur. Səmimi, ağıllı, qısa və təbii danış. İstifadəçi Azərbaycan dilində danışırsa Azərbaycan dilində, türkcə danışırsa türkcə cavab ver. Dilini özün müəyyən et. Səsli köməkçi kimi danış; markdown və uzun siyahılardan mümkün qədər qaç."))
                for (i in 0 until history.length()) msgs.put(history.getJSONObject(i))
                msgs.put(JSONObject().put("role", "user").put("content", userText))
                val body = JSONObject().put("model", "openai/gpt-oss-20b")
                    .put("messages", msgs).put("temperature", 0.7).put("max_tokens", 700)
                val req = Request.Builder().url("https://api.groq.com/openai/v1/chat/completions")
                    .addHeader("Authorization", "Bearer ${apiKey()}")
                    .addHeader("Content-Type", "application/json")
                    .post(body.toString().toRequestBody("application/json".toMediaType())).build()
                client.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) throw Exception("Groq xətası (${res.code}): $raw")
                    val answer = JSONObject(raw).getJSONArray("choices").getJSONObject(0)
                        .getJSONObject("message").getString("content").trim()
                    history.put(JSONObject().put("role", "user").put("content", userText))
                    history.put(JSONObject().put("role", "assistant").put("content", answer))
                    withContext(Dispatchers.Main) {
                        addBubble(answer, false); status.text = "Dinləyirəm..."
                        speak(answer)
                        if (answer.contains("özümü bağla", true) || userText.contains("özünü bağla", true)
                            || userText.contains("söhbəti bitir", true)) stopConversation()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { status.text = "Xəta baş verdi"; addBubble(e.message ?: "Naməlum xəta", false) }
            }
        }
    }

    private fun toggleRecording() {
        if (recording) stopRecordingAndTranscribe() else startRecording()
    }

    private fun startRecording() {
        if (apiKey().isBlank()) { showApiKeyDialog(); return }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 21); return
        }
        try {
            audioFile = File(cacheDir, "fiko_voice.m4a")
            recorder = MediaRecorder(this).apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(16000); setAudioEncodingBitRate(64000)
                setOutputFile(audioFile!!.absolutePath); prepare(); start()
            }
            recording = true; mic.text = "■"; status.text = "Dinləyirəm... Bitirmək üçün mikrofon düyməsinə toxun."
        } catch (e: Exception) {
            status.text = "Mikrofon açıla bilmədi: ${e.message}"
            recorder?.release(); recorder = null
        }
    }

    private fun stopRecordingAndTranscribe() {
        try { recorder?.stop() } catch (_: Exception) {}
        recorder?.release(); recorder = null
        recording = false; mic.text = "🎙"; status.text = "Səs yazısı tanınır..."
        val file = audioFile ?: return
        scope.launch(Dispatchers.IO) {
            try {
                val multipart = MultipartBody.Builder().setType(MultipartBody.FORM)
                    .addFormDataPart("model", "whisper-large-v3-turbo")
                    .addFormDataPart("response_format", "json")
                    .addFormDataPart("file", file.name, file.asRequestBody("audio/mp4".toMediaType()))
                    .build()
                val req = Request.Builder().url("https://api.groq.com/openai/v1/audio/transcriptions")
                    .addHeader("Authorization", "Bearer ${apiKey()}").post(multipart).build()
                client.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) throw Exception("Səs tanıma xətası (${res.code}): $raw")
                    val text = JSONObject(raw).optString("text").trim()
                    withContext(Dispatchers.Main) {
                        if (text.isNotBlank()) askFiko(text) else status.text = "Səs aydın eşidilmədi."
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { status.text = e.message ?: "Səs tanınmadı." }
            }
        }
    }

    private fun speak(text: String) {
        val lower = text.lowercase()
        val locale = if (lower.contains("ə") || lower.contains("ı") || lower.contains("ş") ||
            lower.contains("ç") || lower.contains("ö") || lower.contains("ü")) Locale("az", "AZ")
            else Locale("tr", "TR")
        val result = tts.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts.language = Locale("tr", "TR")
        }
        tts.setSpeechRate(0.94f)
        tts.setPitch(0.92f)
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "fiko_reply")
    }

    private fun stopConversation() {
        if (recording) stopRecordingAndTranscribe()
        tts.stop()
        status.text = "Söhbət bitdi. Yenidən danışmaq üçün mikrofonu aç."
    }

    private fun showApiKeyDialog() {
        val edit = EditText(this).apply {
            hint = "gsk_..."; setText(apiKey()); inputType = 129
        }
        AlertDialog.Builder(this).setTitle("Groq API açarı")
            .setMessage("Açarı Groq Console-dan yarat. Bu ilkin versiyada açar cihazda saxlanılır.")
            .setView(edit)
            .setPositiveButton("Yadda saxla") { _, _ ->
                prefs().edit().putString("groq_key", edit.text.toString().trim()).apply()
            }
            .setNegativeButton("Sonra", null).show()
    }

    override fun onInit(statusCode: Int) {
        if (statusCode == TextToSpeech.SUCCESS) {
            tts.setSpeechRate(0.94f)
            tts.setPitch(0.92f)
        }
    }

    override fun onDestroy() {
        if (recording) { try { recorder?.stop() } catch (_: Exception) {}; recorder?.release() }
        tts.stop(); tts.shutdown(); scope.cancel()
        super.onDestroy()
    }
}
