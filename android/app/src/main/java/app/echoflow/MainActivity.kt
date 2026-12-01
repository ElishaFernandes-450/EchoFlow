package app.echoflow

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView

class MainActivity : Activity() {

    private val languages = listOf(
        "English (India)" to "en-IN",
        "English (US)" to "en-US",
        "English (UK)" to "en-GB",
        "English (Australia)" to "en-AU",
        "Hindi" to "hi-IN",
        "Marathi" to "mr-IN",
        "Tamil" to "ta-IN",
        "Telugu" to "te-IN",
        "Gujarati" to "gu-IN",
        "Bengali" to "bn-IN",
        "Spanish" to "es-ES",
        "French" to "fr-FR",
        "German" to "de-DE",
        "Arabic" to "ar-AE"
    )
    private val tones = listOf("Natural" to "natural", "Professional" to "formal", "Casual" to "casual")
    private val modes = listOf(
        "Free basic cleanup (works offline, no key)" to "local",
        "Free Gemini AI polish (smarter, needs a free key)" to "gemini"
    )

    private lateinit var micButton: Button
    private lateinit var testResult: TextView

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun label(text: String, size: Float = 15f, bold: Boolean = false, color: Int = 0xFF222222.toInt()): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(10), 0, dp(4))
        }

    private fun button(text: String, onClick: () -> Unit): Button = Button(this).apply {
        this.text = text
        isAllCaps = false
        setOnClickListener { onClick() }
    }

    private fun spinner(items: List<Pair<String, String>>, current: String, onPick: (String) -> Unit): Spinner =
        Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, items.map { it.first })
            setSelection(items.indexOfFirst { it.second == current }.coerceAtLeast(0))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    onPick(items[position].second)
                }

                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }

    private fun edit(hint: String, current: String, secret: Boolean, multi: Boolean, onChange: (String) -> Unit): EditText =
        EditText(this).apply {
            this.hint = hint
            setText(current)
            inputType = when {
                secret -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                multi -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                else -> InputType.TYPE_CLASS_TEXT
            }
            if (multi) minLines = 2
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    onChange(s?.toString() ?: "")
                }
            })
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(40))
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.WHITE)
            addView(root)
        }
        setContentView(scroll)

        root.addView(label("EchoFlow", 28f, true, 0xFF5B5BF0.toInt()))
        root.addView(label("Talk instead of type, in any app. Free, and your voice stays on your phone.", 15f))

        root.addView(label("Set up (3 taps)", 18f, true))
        root.addView(button("1. Turn on the EchoFlow keyboard") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
        micButton = button("2. Allow the microphone") {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }
        root.addView(micButton)
        root.addView(button("3. Switch to the EchoFlow keyboard") {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        })
        root.addView(
            label(
                "Tip: for offline use, download the offline speech pack for your language in your phone's voice or speech settings. " +
                    "Use the globe key on the keyboard to switch back to your normal keyboard.",
                13f, false, 0xFF666666.toInt()
            )
        )

        root.addView(label("Try it here", 18f, true))
        root.addView(EditText(this).apply { hint = "Tap here, switch to EchoFlow, then tap the mic" })

        root.addView(label("Settings", 18f, true))
        root.addView(label("Speech language"))
        root.addView(spinner(languages, Prefs.str(this, Prefs.LANG, "en-IN")) { Prefs.put(this, Prefs.LANG, it) })
        root.addView(label("Tone (used by Gemini polish)"))
        root.addView(spinner(tones, Prefs.str(this, Prefs.TONE, "natural")) { Prefs.put(this, Prefs.TONE, it) })
        root.addView(label("Cleanup"))
        root.addView(spinner(modes, Prefs.str(this, Prefs.CLEANUP, "local")) { Prefs.put(this, Prefs.CLEANUP, it) })

        root.addView(label("Free Gemini key (optional)"))
        root.addView(
            label(
                "Get a free key at aistudio.google.com (Get API key). The free key has daily limits, and Google may use free-tier text to improve its products. " +
                    "If the key fails or the limit is reached, EchoFlow automatically uses the free basic cleanup.",
                13f, false, 0xFF666666.toInt()
            )
        )
        root.addView(edit("Paste your Gemini API key", Prefs.str(this, Prefs.KEY, ""), true, false) { Prefs.put(this, Prefs.KEY, it) })
        root.addView(label("Gemini model name"))
        root.addView(edit(Prefs.DEFAULT_MODEL, Prefs.str(this, Prefs.MODEL, Prefs.DEFAULT_MODEL), false, false) {
            Prefs.put(this, Prefs.MODEL, it)
        })
        root.addView(button("Test Gemini key") { testGemini() })
        testResult = label("", 13f, false, 0xFF444444.toInt())
        root.addView(testResult)

        root.addView(label("My words (names and special spellings)"))
        root.addView(
            edit("One per line, e.g. RYLA, Fernandes, WorshipFlow", Prefs.str(this, Prefs.WORDS, ""), false, true) {
                Prefs.put(this, Prefs.WORDS, it)
            }
        )

        updateMicButton()
    }

    private fun testGemini() {
        val key = Prefs.str(this, Prefs.KEY, "").trim()
        if (key.isEmpty()) {
            testResult.text = "Paste a key first."
            return
        }
        testResult.text = "Testing…"
        Thread {
            val r = Cleaner.gemini(applicationContext, "um so this is is a test of the the free AI cleanup", key)
            runOnUiThread {
                testResult.text = if (r.first != null) "Works: " + r.first else "Did not work: " + r.second
            }
        }.start()
    }

    private fun updateMicButton() {
        val ok = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        micButton.text = if (ok) "2. Microphone allowed ✓" else "2. Allow the microphone"
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        updateMicButton()
    }

    override fun onResume() {
        super.onResume()
        updateMicButton()
    }
}
