package az.fiko.assistant

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.content.Context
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
    private val client = OkHttpClient.Builder().callTimeout(java.time.Duration.ofSeconds(90)).build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var chat: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var status: TextView
    private lateinit var input: EditText
    private lateinit var mic: Button
    private lateinit var tts: TextToSpeech
    private var recorder: MediaRecorder? = null
    private var audioFile: File? = null
    private var recording = false
    private var conversationEnded = false
    private val history = JSONArray()

    private fun prefs() = getSharedPreferences("fiko", MODE_PRIVATE)
    private fun apiBase(): String = prefs().getString("api_base", BuildConfig.DEFAULT_API_BASE_URL)!!.trim().trimEnd('/')

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        tts = TextToSpeech(this, this)
        buildUi()
        if (apiBase().contains("YOUR-RENDER-SERVICE")) showServerDialog()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(20, 18, 20, 16); setBackgroundColor(0xFF000000.toInt()) }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val name = TextView(this).apply { text = "FİKO"; textSize = 24f; setTextColor(0xFFF5C400.toInt()); typeface = android.graphics.Typeface.DEFAULT_BOLD }
        val settings = Button(this).apply { text = "⚙"; setOnClickListener { showServerDialog() } }
        top.addView(name, LinearLayout.LayoutParams(0, -2, 1f)); top.addView(settings); root.addView(top)

        val orb = ImageView(this).apply { setImageResource(R.drawable.fiko_orb); scaleType = ImageView.ScaleType.FIT_CENTER; contentDescription = "FİKO loqosu"; setPadding(30, 8, 30, 8) }
        root.addView(orb, LinearLayout.LayoutParams(-1, 0, 2f))
        status = TextView(this).apply { text = "Salam! Mən FİKO. Səni dinləyirəm."; textSize = 16f; gravity = Gravity.CENTER; setTextColor(-1) }
        root.addView(status)
        scroll = ScrollView(this)
        chat = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 10, 0, 10) }
        scroll.addView(chat); root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 2f))
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        input = EditText(this).apply { hint = "FİKO-ya yaz..."; setHintTextColor(0xFF888888.toInt()); setTextColor(-1); setBackgroundColor(0xFF171717.toInt()); textSize = 15f; setPadding(12, 8, 12, 8); singleLine = false; maxLines = 3 }
        val send = Button(this).apply { text = "↑"; setTextColor(0xFF000000.toInt()); setBackgroundColor(0xFFF5C400.toInt()); setOnClickListener { val s=input.text.toString().trim(); if(s.isNotEmpty()){ input.setText(""); askFiko(s) } } }
        mic = Button(this).apply { text = "🎙"; setOnClickListener { toggleRecording() } }
        row.addView(input, LinearLayout.LayoutParams(0, 56, 1f)); row.addView(send); row.addView(mic); root.addView(row)
        setContentView(root)
    }

    private fun addBubble(text: String, user: Boolean) {
        val tv = TextView(this).apply { this.text=text; textSize=15f; setTextColor(-1); setPadding(15,11,15,11); setBackgroundColor(if(user) 0xFF38301A.toInt() else 0xFF191919.toInt()) }
        val wrap = LinearLayout(this).apply { gravity=if(user) Gravity.END else Gravity.START; setPadding(0,5,0,5); addView(tv) }
        chat.addView(wrap); scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun askFiko(userText: String) {
        if (apiBase().contains("YOUR-RENDER-SERVICE")) { showServerDialog(); return }
        conversationEnded = false
        addBubble(userText, true); status.text = "FİKO düşünür..."
        scope.launch(Dispatchers.IO) {
            try {
                val messages = JSONArray()
                for (i in 0 until history.length()) messages.put(history.getJSONObject(i))
                messages.put(JSONObject().put("role", "user").put("content", userText))
                val payload = JSONObject().put("messages", messages)
                val req = Request.Builder().url("${apiBase()}/api/chat").post(payload.toString().toRequestBody("application/json".toMediaType())).build()
                client.newCall(req).execute().use { res ->
                    val raw=res.body?.string().orEmpty()
                    if(!res.isSuccessful) throw Exception("Server xətası (${res.code}): $raw")
                    val answer=JSONObject(raw).getString("reply").trim()
                    history.put(JSONObject().put("role","user").put("content",userText)); history.put(JSONObject().put("role","assistant").put("content",answer))
                    while(history.length()>20) history.remove(0)
                    withContext(Dispatchers.Main) { addBubble(answer,false); status.text="FİKO hazırdır"; speak(answer); if(isStopCommand(userText)) stopConversation() }
                }
            } catch(e:Exception) { withContext(Dispatchers.Main) { status.text="Bağlantı xətası"; addBubble(e.message ?: "Serverə qoşulmaq olmadı",false) } }
        }
    }

    private fun isStopCommand(text:String):Boolean {
        val s=text.lowercase(Locale.ROOT)
        return listOf("özünü bağla","özünü söndür","söhbəti bitir","kendini kapat","konuşmayı bitir","kapat kendini").any { s.contains(it) }
    }

    private fun toggleRecording() { if(recording) stopRecordingAndTranscribe() else startRecording() }
    private fun startRecording() {
        if(ContextCompat.checkSelfPermission(this,Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) { ActivityCompat.requestPermissions(this,arrayOf(Manifest.permission.RECORD_AUDIO),21); return }
        try {
            audioFile=File(cacheDir,"fiko_voice.m4a")
            recorder=MediaRecorder(this).apply { setAudioSource(MediaRecorder.AudioSource.MIC); setOutputFormat(MediaRecorder.OutputFormat.MPEG_4); setAudioEncoder(MediaRecorder.AudioEncoder.AAC); setAudioSamplingRate(16000); setAudioEncodingBitRate(64000); setOutputFile(audioFile!!.absolutePath); prepare(); start() }
            recording=true; mic.text="■"; status.text="Dinləyirəm... Bitirmək üçün düyməyə yenidən toxun."
        } catch(e:Exception) { status.text="Mikrofon açıla bilmədi: ${e.message}"; recorder?.release(); recorder=null }
    }

    private fun stopRecordingAndTranscribe() {
        try { recorder?.stop() } catch(_:Exception) { }
        recorder?.release(); recorder=null; recording=false; mic.text="🎙"; status.text="Səs tanınır..."
        val file=audioFile ?: return
        scope.launch(Dispatchers.IO) {
            try {
                val multipart=MultipartBody.Builder().setType(MultipartBody.FORM)
                    .addFormDataPart("file",file.name,file.asRequestBody("audio/mp4".toMediaType())).build()
                val req=Request.Builder().url("${apiBase()}/api/transcribe").post(multipart).build()
                client.newCall(req).execute().use { res ->
                    val raw=res.body?.string().orEmpty(); if(!res.isSuccessful) throw Exception("Səs tanıma xətası (${res.code}): $raw")
                    val transcript=JSONObject(raw).optString("text").trim()
                    withContext(Dispatchers.Main) { if(transcript.isNotBlank()) askFiko(transcript) else status.text="Səs aydın eşidilmədi." }
                }
            } catch(e:Exception) { withContext(Dispatchers.Main) { status.text="Səs tanınmadı"; addBubble(e.message ?: "Səs emal olunmadı",false) } }
        }
    }

    private fun speak(text:String) {
        val azChars=listOf('ə','ı','ğ','ş','ç','ö','ü')
        val locale=if(text.lowercase().any { it in azChars }) Locale("az","AZ") else Locale("tr","TR")
        val result=tts.setLanguage(locale)
        if(result==TextToSpeech.LANG_MISSING_DATA || result==TextToSpeech.LANG_NOT_SUPPORTED) tts.language=Locale("tr","TR")
        tts.setSpeechRate(0.94f); tts.setPitch(0.92f); tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"fiko_reply")
    }

    private fun stopConversation() { if(recording) { try { recorder?.stop() } catch(_:Exception){}; recorder?.release(); recorder=null; recording=false; mic.text="🎙" }; tts.stop(); conversationEnded=true; status.text="Söhbət bitdi. Yenidən başlamaq üçün mikrofona toxun." }

    private fun showServerDialog() {
        val edit=EditText(this).apply { hint="https://fiko-api.onrender.com"; setText(prefs().getString("api_base",BuildConfig.DEFAULT_API_BASE_URL)); inputType=android.text.InputType.TYPE_TEXT_VARIATION_URI }
        AlertDialog.Builder(this).setTitle("FİKO server ünvanı").setMessage("Render-də Web Service deploy olduqdan sonra onun https://...onrender.com ünvanını daxil et. Groq açarı tətbiqdə deyil, Render-də saxlanılır.").setView(edit)
            .setPositiveButton("Yadda saxla") { _,_ -> prefs().edit().putString("api_base",edit.text.toString().trim().trimEnd('/')).apply(); status.text="Server ünvanı yadda saxlandı" }
            .setNegativeButton("Ləğv et",null).show()
    }

    override fun onInit(code:Int) { if(code==TextToSpeech.SUCCESS) { tts.setSpeechRate(0.94f); tts.setPitch(0.92f) } }
    override fun onDestroy() { if(recording) { try { recorder?.stop() } catch(_:Exception){}; recorder?.release() }; tts.stop(); tts.shutdown(); scope.cancel(); super.onDestroy() }
}
