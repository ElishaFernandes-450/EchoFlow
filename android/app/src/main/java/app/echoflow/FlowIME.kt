package app.echoflow

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The EchoFlow voice keyboard. Tap the mic, talk, tap again.
 * The text is cleaned up and typed into whatever app you are in.
 */
class FlowIME : InputMethodService() {

    private enum class S { IDLE, LISTENING, THINKING }

    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var active = false          // user wants to keep listening
    private var finishing = false       // cleaning up / inserting
    private var useStandard = false     // on-device not available -> normal recognizer
    private var sessionId = 0
    private val buffer = StringBuilder()
    private var partial = ""

    private var statusView: TextView? = null
    private var micView: ImageButton? = null

    // ---------- UI ----------

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun round(color: Int, radiusDp: Int): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }

    private fun key(label: String): TextView = TextView(this).apply {
        text = label
        textSize = 20f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        background = round(0xFF2B2B31.toInt(), 28)
        layoutParams = LinearLayout.LayoutParams(dp(56), dp(56)).apply { setMargins(dp(6), 0, dp(6), 0) }
        isClickable = true
    }

    private val deleteRepeat = object : Runnable {
        override fun run() {
            currentInputConnection?.deleteSurroundingText(1, 0)
            main.postDelayed(this, 60)
        }
    }

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF1B1B1F.toInt())
            setPadding(dp(10), dp(12), dp(10), dp(14))
        }

        val status = TextView(this).apply {
            text = "Tap the mic and speak"
            textSize = 14f
            setTextColor(0xFFB8B8C0.toInt())
            gravity = Gravity.CENTER
            minLines = 2
            maxLines = 2
        }
        statusView = status
        root.addView(
            status,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val globe = key("🌐").apply {
            setOnClickListener {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
            }
        }

        val back = key("⌫").apply {
            setOnTouchListener { _, e ->
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        currentInputConnection?.deleteSurroundingText(1, 0)
                        main.postDelayed(deleteRepeat, 400)
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> main.removeCallbacks(deleteRepeat)
                }
                true
            }
        }

        val mic = ImageButton(this).apply {
            setImageResource(R.drawable.ic_mic)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(22), dp(22), dp(22), dp(22))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF5B5BF0.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(dp(80), dp(80)).apply { setMargins(dp(10), 0, dp(10), 0) }
            setOnClickListener { toggle() }
        }
        micView = mic

        val space = key("␣").apply { setOnClickListener { currentInputConnection?.commitText(" ", 1) } }
        val enter = key("↵").apply { setOnClickListener { pressEnter() } }

        row.addView(globe)
        row.addView(back)
        row.addView(mic)
        row.addView(space)
        row.addView(enter)
        root.addView(row)

        setState(S.IDLE, null)
        return root
    }

    private fun setState(s: S, msg: String?) {
        val color = when (s) {
            S.IDLE -> 0xFF5B5BF0.toInt()
            S.LISTENING -> 0xFFE5484D.toInt()
            S.THINKING -> 0xFFF5A524.toInt()
        }
        (micView?.background as? GradientDrawable)?.setColor(color)
        if (msg != null) statusView?.text = msg
    }

    private fun say(msg: String) {
        statusView?.text = msg
    }

    private fun pressEnter() {
        val ic = currentInputConnection ?: return
        val ei = currentInputEditorInfo
        val action = (ei?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val noEnterAction = ((ei?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        if (!noEnterAction && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(action)
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
    }

    // ---------- Dictation ----------

    private fun hasMic(): Boolean =
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun toggle() {
        if (finishing) return
        if (!hasMic()) {
            say("Allow the microphone in the EchoFlow app first")
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        if (!active) startSession() else stopSession()
    }

    private fun startSession() {
        sessionId++
        val id = sessionId
        active = true
        buffer.setLength(0)
        partial = ""
        setState(S.LISTENING, "Listening… tap the mic when you are done")
        listen()
        // safety: stop by itself after 5 minutes
        main.postDelayed({ if (active && id == sessionId) stopSession() }, 5 * 60 * 1000L)
    }

    private fun stopSession() {
        if (!active) return
        active = false
        val id = sessionId
        setState(S.THINKING, "Finishing…")
        recognizer?.stopListening()
        // safety: if the recognizer never answers, use what we have
        main.postDelayed({ if (id == sessionId && !finishing) finishSession() }, 2500)
    }

    private fun createRecognizer(): SpeechRecognizer? {
        if (Build.VERSION.SDK_INT >= 31 && !useStandard && SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
            return SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
        }
        return if (SpeechRecognizer.isRecognitionAvailable(this)) SpeechRecognizer.createSpeechRecognizer(this) else null
    }

    private fun listen() {
        recognizer?.destroy()
        recognizer = null
        val r = createRecognizer()
        if (r == null) {
            fail("Speech recognition is not available on this phone")
            return
        }
        r.setRecognitionListener(listener)
        recognizer = r
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Prefs.str(this@FlowIME, Prefs.LANG, "en-IN"))
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            putExtra("android.speech.extra.ENABLE_FORMATTING", "quality")
        }
        r.startListening(i)
    }

    private fun relisten() {
        main.post { if (active) listen() }
    }

    private fun fail(msg: String) {
        active = false
        finishing = false
        sessionId++
        recognizer?.destroy()
        recognizer = null
        setState(S.IDLE, msg)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(partialResults: Bundle?) {
            val t = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: return
            if (t.isBlank()) return
            partial = t
            if (active) say("🎙 " + t.takeLast(90))
        }

        override fun onResults(results: Bundle?) {
            val t = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            addToBuffer(if (t.isNotBlank()) t else partial)
            partial = ""
            if (active) relisten() else finishSession()
        }

        override fun onError(error: Int) {
            // 12 / 13: language not supported or not downloaded for the on-device recognizer
            if ((error == 12 || error == 13) && !useStandard) {
                useStandard = true
                if (active) {
                    relisten()
                    return
                }
            }
            when (error) {
                6, 7 -> { // no speech / no match
                    addToBuffer(partial)
                    partial = ""
                    if (active) relisten() else finishSession()
                }
                8 -> { // busy
                    if (active) main.postDelayed({ if (active) listen() }, 500) else finishSession()
                }
                9 -> fail("Allow the microphone in the EchoFlow app")
                5 -> { // client error, usually from our own stop/cancel
                    if (!active && !finishing) finishSession()
                }
                else -> {
                    addToBuffer(partial)
                    partial = ""
                    if (buffer.isNotBlank()) finishSession() else fail("Could not hear you (code $error). Try again")
                }
            }
        }
    }

    private fun addToBuffer(t: String) {
        val s = t.trim()
        if (s.isEmpty()) return
        if (buffer.isNotEmpty()) buffer.append(' ')
        buffer.append(s)
    }

    private fun finishSession() {
        if (finishing) return
        finishing = true
        active = false
        main.post {
            recognizer?.destroy()
            recognizer = null
        }
        val raw = buffer.toString().trim()
        if (raw.isEmpty()) {
            finishing = false
            setState(S.IDLE, "Did not catch anything. Tap the mic and try again")
            return
        }
        setState(S.THINKING, "Polishing…")
        Cleaner.clean(applicationContext, raw) { text ->
            insert(text)
            finishing = false
            setState(S.IDLE, "Done. Tap the mic to talk again")
        }
    }

    private fun insert(text: String) {
        val ic = currentInputConnection
        if (ic == null) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("EchoFlow", text))
            return
        }
        val before = ic.getTextBeforeCursor(1, 0)?.toString().orEmpty()
        val needSpace = before.isNotEmpty() && !before.last().isWhitespace() && !text.startsWith("\n")
        ic.commitText((if (needSpace) " " else "") + text, 1)
    }

    // ---------- lifecycle ----------

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        main.removeCallbacks(deleteRepeat)
        if (active) {
            // keyboard was hidden while listening: cancel
            active = false
            sessionId++
            recognizer?.destroy()
            recognizer = null
            buffer.setLength(0)
            setState(S.IDLE, "Tap the mic and speak")
        }
    }

    override fun onDestroy() {
        recognizer?.destroy()
        recognizer = null
        super.onDestroy()
    }
}
