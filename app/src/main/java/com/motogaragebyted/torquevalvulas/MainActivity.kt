package com.motogaragebyted.torquevalvulas

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.WindowManager
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private val bgDark = Color.parseColor("#0B0F19")
    private val cardBg = Color.parseColor("#131A2A")
    private val cardBg2 = Color.parseColor("#1A2438")
    private val borderCol = Color.parseColor("#26344F")
    private val neonGreen = Color.parseColor("#39FF14")
    private val cyanCol = Color.parseColor("#38BDF8")
    private val amberCol = Color.parseColor("#FBBF24")
    private val purpleCol = Color.parseColor("#A855F7")
    private val textWhite = Color.parseColor("#F1F5F9")
    private val textMuted = Color.parseColor("#94A3B8")

    private lateinit var prefs: android.content.SharedPreferences
    private var bikes = JSONArray()
    private var currentUnit = "Nm"
    private var selectedBikeIndex = -1
    private var wakeOn = false
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var currentTab = 0

    private lateinit var contentContainer: LinearLayout
    private lateinit var unitBtns: List<Button>
    private lateinit var wakeBtn: Button
    private lateinit var navBtns: List<Button>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("TorqueValvulasPrefs", Context.MODE_PRIVATE)
        tts = TextToSpeech(this, this)
        loadBikes()
        buildRootUI()
        showTab(0)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val res = tts?.setLanguage(Locale("es", "MX"))
            ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun roundedBg(fill: Int, stroke: Int = borderCol, radius: Int = 12): GradientDrawable {
        return GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radius).toFloat()
            setStroke(dp(1), stroke)
        }
    }

    private fun styledBtn(label: String, fill: Int = cardBg2, textColor: Int = textWhite, stroke: Int = borderCol): Button {
        return Button(this).apply {
            text = label
            setTextColor(textColor)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            background = roundedBg(fill, stroke, 10)
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
    }

    private fun buildRootUI() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgDark)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0D1322"))
            setPadding(dp(14), dp(12), dp(14), dp(10))
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(this).apply {
            text = "TORQUE & VÁLVULAS IA"
            setTextColor(neonGreen)
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
        })
        titleCol.addView(TextView(this).apply {
            text = "Moto Garage by Ted • Offline + IA"
            setTextColor(textMuted)
            textSize = 11f
        })
        topRow.addView(titleCol)

        wakeBtn = styledBtn("☀️ Pantalla").apply {
            setOnClickListener {
                wakeOn = !wakeOn
                if (wakeOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    text = "☀️ Activa"
                    setTextColor(neonGreen)
                    background = roundedBg(Color.parseColor("#143318"), neonGreen, 10)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    text = "☀️ Pantalla"
                    setTextColor(textWhite)
                    background = roundedBg(cardBg2, borderCol, 10)
                }
            }
        }
        topRow.addView(wakeBtn)
        header.addView(topRow)

        val ctrlRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, 0)
            gravity = Gravity.CENTER_VERTICAL
        }

        val units = listOf("Nm", "lb-ft", "kg-m")
        unitBtns = units.map { u ->
            styledBtn(u).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    dp(38)
                ).apply { rightMargin = dp(6) }
                setOnClickListener {
                    currentUnit = u
                    updateUnitStyles()
                    if (currentTab == 0 && selectedBikeIndex >= 0) renderBikeDetail(selectedBikeIndex)
                }
            }
        }
        unitBtns.forEach { ctrlRow.addView(it) }
        updateUnitStyles()

        val speakBtn = styledBtn("🔊 Dictar", Color.parseColor("#0F293A"), cyanCol, cyanCol).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(38)
            ).apply { rightMargin = dp(6) }
            setOnClickListener { speakSelectedBike() }
        }
        val stopBtn = styledBtn("⏹️").apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(38))
            setOnClickListener { tts?.stop() }
        }
        ctrlRow.addView(speakBtn)
        ctrlRow.addView(stopBtn)
        header.addView(ctrlRow)
        root.addView(header)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
            isFillViewport = true
        }
        contentContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(20))
        }
        scroll.addView(contentContainer)
        root.addView(scroll)

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#0D1322"))
            setPadding(dp(4), dp(6), dp(4), dp(6))
        }
        val tabLabels = listOf("🏍️ Motos", "🤖 Buscar IA", "💬 Chat IA", "⚙️ Ajustes")
        navBtns = tabLabels.mapIndexed { idx, label ->
            Button(this).apply {
                text = label
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                isAllCaps = false
                setBackgroundColor(Color.TRANSPARENT)
                layoutParams = LinearLayout.LayoutParams(0, dp(46), 1f)
                setOnClickListener { showTab(idx) }
            }
        }
        navBtns.forEach { nav.addView(it) }
        root.addView(nav)

        setContentView(root)
    }

    private fun updateUnitStyles() {
        unitBtns.forEach { b ->
            val active = b.text.toString() == currentUnit
            b.background = roundedBg(if (active) neonGreen else cardBg2, if (active) neonGreen else borderCol, 8)
            b.setTextColor(if (active) Color.BLACK else textMuted)
        }
    }

    private fun showTab(idx: Int) {
        currentTab = idx
        navBtns.forEachIndexed { i, b ->
            b.setTextColor(if (i == idx) neonGreen else textMuted)
        }
        when (idx) {
            0 -> if (selectedBikeIndex >= 0) renderBikeDetail(selectedBikeIndex) else renderBikesList()
            1 -> renderAiSearchTab()
            2 -> renderChatTab()
            3 -> renderSettingsTab()
        }
    }

    private fun formatTorque(nm: Double): String {
        return when (currentUnit) {
            "lb-ft" -> String.format(Locale.US, "%.1f lb-ft", nm * 0.737562)
            "kg-m" -> String.format(Locale.US, "%.2f kg-m", nm * 0.101972)
            else -> String.format(Locale.US, "%.1f Nm", nm).replace(".0 Nm", " Nm")
        }
    }

    private fun renderBikesList(filter: String = "") {
        selectedBikeIndex = -1
        contentContainer.removeAllViews()

        val searchBox = EditText(this).apply {
            hint = "🔍 Buscar moto (ej. FT 150, RX, GY6, Pulsar)..."
            setHintTextColor(textMuted)
            setTextColor(textWhite)
            setText(filter)
            background = roundedBg(cardBg, borderCol, 10)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }

        val listWrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        fun populate(q: String) {
            listWrap.removeAllViews()
            val query = q.trim().lowercase(Locale.getDefault())
            var count = 0
            for (i in 0 until bikes.length()) {
                val b = bikes.getJSONObject(i)
                val name = b.optString("name")
                val type = b.optString("type")
                if (query.isEmpty() || name.lowercase().contains(query) || type.lowercase().contains(query)) {
                    count++
                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        background = roundedBg(cardBg, borderCol, 12)
                        setPadding(dp(14), dp(12), dp(14), dp(12))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dp(10) }
                        setOnClickListener { renderBikeDetail(i) }
                    }
                    card.addView(TextView(this).apply {
                        text = "$name  [$type]"
                        setTextColor(textWhite)
                        textSize = 16f
                        typeface = Typeface.DEFAULT_BOLD
                    })
                    card.addView(TextView(this).apply {
                        text = "Adm: ${b.optString("intake")}  •  Esc: ${b.optString("exhaust")}"
                        setTextColor(cyanCol)
                        textSize = 13f
                        setPadding(0, dp(4), 0, 0)
                    })
                    listWrap.addView(card)
                }
            }
            if (count == 0) {
                listWrap.addView(TextView(this).apply {
                    text = "No se encontró \"$q\" offline. Usa la pestaña 🤖 Buscar IA para agregarla."
                    setTextColor(amberCol)
                    textSize = 14f
                    setPadding(dp(8), dp(16), dp(8), dp(16))
                })
            }
        }

        searchBox.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { populate(s?.toString() ?: "") }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        contentContainer.addView(searchBox)
        contentContainer.addView(listWrap)
        populate(filter)
    }

    private fun renderBikeDetail(index: Int) {
        selectedBikeIndex = index
        val b = bikes.getJSONObject(index)
        contentContainer.removeAllViews()

        contentContainer.addView(styledBtn("⬅ Volver a lista").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
            setOnClickListener { renderBikesList() }
        })

        val topCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(cardBg, borderCol, 12)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        topCard.addView(TextView(this).apply {
            text = "${b.optString("name")} (${b.optString("type")})"
            setTextColor(textWhite)
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
        })

        val vRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, 0)
        }
        fun valveBox(title: String, value: String, color: Int): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBg(cardBg2, borderCol, 10)
                setPadding(dp(10), dp(10), dp(10), dp(10))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    rightMargin = dp(6)
                }
                addView(TextView(this@MainActivity).apply {
                    text = title; setTextColor(textMuted); textSize = 11f
                })
                addView(TextView(this@MainActivity).apply {
                    text = value; setTextColor(color); textSize = 17f; typeface = Typeface.DEFAULT_BOLD
                })
            }
        }
        vRow.addView(valveBox("ADMISIÓN", b.optString("intake"), neonGreen))
        vRow.addView(valveBox("ESCAPE", b.optString("exhaust"), cyanCol))
        topCard.addView(vRow)
        contentContainer.addView(topCard)

        val tCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(cardBg, borderCol, 12)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        tCard.addView(TextView(this).apply {
            text = "🔩 TORQUES DE APRIETE ($currentUnit)"
            setTextColor(cyanCol); textSize = 13f; typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(8))
        })
        val torques = b.optJSONArray("torques") ?: JSONArray()
        for (i in 0 until torques.length()) {
            val t = torques.getJSONObject(i)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(7), 0, dp(7))
            }
            row.addView(TextView(this).apply {
                text = t.optString("part"); setTextColor(textWhite); textSize = 15f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(TextView(this).apply {
                text = formatTorque(t.optDouble("nm", 0.0))
                setTextColor(amberCol); textSize = 16f; typeface = Typeface.DEFAULT_BOLD
            })
            tCard.addView(row)
        }
        contentContainer.addView(tCard)

        val fCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(cardBg, borderCol, 12)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        fCard.addView(TextView(this).apply {
            text = "🛢️ AFINACIÓN Y CONSUMIBLES"
            setTextColor(cyanCol); textSize = 13f; typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(6))
        })
        fCard.addView(TextView(this).apply {
            text = "Aceite: ${b.optString("oil")}\nBujía: ${b.optString("spark")}\nFiltro: ${b.optString("filter")}"
            setTextColor(textWhite); textSize = 14f; setLineSpacing(dp(4).toFloat(), 1f)
        })
        contentContainer.addView(fCard)

        val nCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(cardBg, borderCol, 12)
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        nCard.addView(TextView(this).apply {
            text = "📝 NOTAS DE TALLER (EDITABLES)"
            setTextColor(cyanCol); textSize = 13f; typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(6))
        })
        val noteInput = EditText(this).apply {
            setText(b.optString("notes")); setTextColor(textWhite)
            background = roundedBg(cardBg2, borderCol, 8)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            minLines = 3; gravity = Gravity.TOP
        }
        nCard.addView(noteInput)
        nCard.addView(styledBtn("💾 Guardar Nota", Color.parseColor("#143318"), neonGreen, neonGreen).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            setOnClickListener {
                b.put("notes", noteInput.text.toString())
                saveBikes()
                Toast.makeText(this@MainActivity, "Nota guardada offline", Toast.LENGTH_SHORT).show()
            }
        })
        contentContainer.addView(nCard)
    }

    private fun speakSelectedBike() {
        if (selectedBikeIndex < 0) {
            speak("Selecciona una motocicleta primero para dictarte sus torques.")
            return
        }
        val b = bikes.getJSONObject(selectedBikeIndex)
        val sb = StringBuilder()
        sb.append("${b.optString("name")}. Admisión ${b.optString("intake")}. Escape ${b.optString("exhaust")}. Torques en $currentUnit: ")
        val torques = b.optJSONArray("torques") ?: JSONArray()
        for (i in 0 until torques.length()) {
            val t = torques.getJSONObject(i)
            sb.append("${t.optString("part")}, ${formatTorque(t.optDouble("nm"))}. ")
        }
        speak(sb.toString())
    }

    private fun speak(text: String) {
        if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "torque_tts")
        else Toast.makeText(this, "Voz no disponible", Toast.LENGTH_SHORT).show()
    }

    private fun renderAiSearchTab() {
        contentContainer.removeAllViews()
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(cardBg, borderCol, 12)
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        card.addView(TextView(this).apply {
            text = "🤖 CONSULTAR MOTO RARA CON GEMINI IA"
            setTextColor(purpleCol); textSize = 14f; typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(8))
        })
        val queryInput = EditText(this).apply {
            hint = "Ej. Vento Nitrox 250 T2 o Suzuki DR 650"
            setHintTextColor(textMuted); setTextColor(textWhite)
            background = roundedBg(cardBg2, borderCol, 10)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        card.addView(queryInput)

        val statusTxt = TextView(this).apply {
            setTextColor(amberCol); textSize = 13f; setPadding(0, dp(10), 0, dp(6))
        }
        val resultWrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        card.addView(styledBtn("⚡ Buscar Ficha con IA", Color.parseColor("#2E1065"), Color.parseColor("#E9D5FF"), purpleCol).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            setOnClickListener {
                val q = queryInput.text.toString().trim()
                if (q.isEmpty()) return@setOnClickListener
                statusTxt.text = "⏳ Consultando a Gemini IA..."
                resultWrap.removeAllViews()
                val prompt = """Devuelve EXCLUSIVAMENTE un objeto JSON válido (sin markdown, sin texto extra) con la ficha técnica de la moto "$q" usando estas llaves exactas:
{"name":"Modelo","type":"4T/2T","intake":"0.05 mm","exhaust":"0.08 mm","oil":"1.0 L 10W-40","spark":"NGK y gap","filter":"filtro","notes":"nota práctica","torques":[{"part":"Cabeza","nm":30},{"part":"Clutch","nm":50},{"part":"Eje trasero","nm":85}]}"""
                callGemini(prompt) { ok, resp ->
                    if (!ok) {
                        statusTxt.text = "❌ $resp"
                    } else {
                        try {
                            val clean = resp.replace("```json", "").replace("```", "").trim()
                            val obj = JSONObject(clean)
                            statusTxt.text = "✅ Ficha generada:"
                            resultWrap.addView(TextView(this@MainActivity).apply {
                                text = "${obj.optString("name")}\nAdm: ${obj.optString("intake")} | Esc: ${obj.optString("exhaust")}\nAceite: ${obj.optString("oil")}\nBujía: ${obj.optString("spark")}\nNotas: ${obj.optString("notes")}"
                                setTextColor(textWhite); textSize = 14f; setPadding(0, dp(6), 0, dp(10))
                            })
                            resultWrap.addView(styledBtn("💾 Guardar en Base Offline", Color.parseColor("#143318"), neonGreen, neonGreen).apply {
                                setOnClickListener {
                                    val updated = JSONArray()
                                    updated.put(obj)
                                    for (i in 0 until bikes.length()) updated.put(bikes.getJSONObject(i))
                                    bikes = updated
                                    saveBikes()
                                    Toast.makeText(this@MainActivity, "✅ Guardada offline", Toast.LENGTH_SHORT).show()
                                    selectedBikeIndex = 0
                                    showTab(0)
                                }
                            })
                        } catch (e: Exception) {
                            statusTxt.text = "❌ No se pudo leer el JSON: ${e.message}"
                        }
                    }
                }
            }
        })
        card.addView(statusTxt)
        card.addView(resultWrap)
        contentContainer.addView(card)
    }

    private fun renderChatTab() {
        contentContainer.removeAllViews()
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(cardBg, borderCol, 12)
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        card.addView(TextView(this).apply {
            text = "💬 ASISTENTE DE ARMADO Y EQUIVALENCIAS"
            setTextColor(cyanCol); textSize = 14f; typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(8))
        })
        val chatLog = TextView(this).apply {
            text = "IA: ¿Qué moto tienes en el banco, Ted? Pregúntame marcas de tiempo, cruces de bujías o dudas de armado."
            setTextColor(textWhite); textSize = 14f
            background = roundedBg(cardBg2, borderCol, 10)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        val input = EditText(this).apply {
            hint = "Escribe tu duda mecánica..."
            setHintTextColor(textMuted); setTextColor(textWhite)
            background = roundedBg(cardBg2, borderCol, 10)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        card.addView(chatLog)
        card.addView(input)
        card.addView(styledBtn("Enviar a IA", Color.parseColor("#143318"), neonGreen, neonGreen).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            setOnClickListener {
                val q = input.text.toString().trim()
                if (q.isEmpty()) return@setOnClickListener
                input.setText("")
                chatLog.append("\n\nTed: $q\n⏳ Pensando...")
                callGemini("Eres un maestro mecánico ayudando a Ted en Moto Garage by Ted. Responde claro y técnico en español: $q") { ok, resp ->
                    val current = chatLog.text.toString().replace("\n⏳ Pensando...", "")
                    chatLog.text = "$current\nIA: ${if (ok) resp else "❌ $resp"}"
                }
            }
        })
        contentContainer.addView(card)
    }

    private fun renderSettingsTab() {
        contentContainer.removeAllViews()
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(cardBg, borderCol, 12)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        card.addView(TextView(this).apply {
            text = "🔑 GEMINI API KEY"
            setTextColor(neonGreen); textSize = 14f; typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(8))
        })
        val keyInput = EditText(this).apply {
            hint = "Pega tu API Key de Gemini aquí..."
            setHintTextColor(textMuted); setTextColor(textWhite)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(prefs.getString("gemini_key", ""))
            background = roundedBg(cardBg2, borderCol, 10)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        card.addView(keyInput)
        card.addView(styledBtn("Guardar API Key", Color.parseColor("#143318"), neonGreen, neonGreen).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            setOnClickListener {
                prefs.edit().putString("gemini_key", keyInput.text.toString().trim()).apply()
                Toast.makeText(this@MainActivity, "✅ API Key guardada", Toast.LENGTH_SHORT).show()
            }
        })
        contentContainer.addView(card)

        val bCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(cardBg, borderCol, 12)
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        bCard.addView(TextView(this).apply {
            text = "💾 RESPALDO DE BASE OFFLINE"
            setTextColor(amberCol); textSize = 14f; typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(8))
        })
        bCard.addView(styledBtn("📋 Copiar Respaldo JSON", cardBg2, amberCol, amberCol).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("TorqueValvulasJSON", bikes.toString(2)))
                Toast.makeText(this@MainActivity, "JSON copiado al portapapeles", Toast.LENGTH_SHORT).show()
            }
        })
        bCard.addView(styledBtn("♻️ Restaurar 11 Motos Originales").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                bikes = JSONArray(DEFAULT_BIKES_JSON)
                saveBikes()
                Toast.makeText(this@MainActivity, "Base restaurada", Toast.LENGTH_SHORT).show()
            }
        })
        contentContainer.addView(bCard)
    }

    private fun callGemini(prompt: String, callback: (Boolean, String) -> Unit) {
        val key = prefs.getString("gemini_key", "") ?: ""
        if (key.isEmpty()) {
            callback(false, "Primero guarda tu API Key en Ajustes.")
            return
        }
        thread {
            try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$key")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    doOutput = true
                    connectTimeout = 15000
                    readTimeout = 20000
                }
                val body = JSONObject().put(
                    "contents", JSONArray().put(
                        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                    )
                )
                OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val respText = BufferedReader(InputStreamReader(stream)).use { it.readText() }
                if (code in 200..299) {
                    val json = JSONObject(respText)
                    val ans = json.getJSONArray("candidates").getJSONObject(0)
                        .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
                    runOnUiThread { callback(true, ans) }
                } else {
                    runOnUiThread { callback(false, "Error $code: ${respText.take(120)}") }
                }
            } catch (e: Exception) {
                runOnUiThread { callback(false, e.message ?: "Error de red") }
            }
        }
    }

    private fun loadBikes() {
        val saved = prefs.getString("bikes_json", null)
        bikes = try {
            if (saved != null) JSONArray(saved) else JSONArray(DEFAULT_BIKES_JSON)
        } catch (e: Exception) {
            JSONArray(DEFAULT_BIKES_JSON)
        }
    }

    private fun saveBikes() {
        prefs.edit().putString("bikes_json", bikes.toString()).apply()
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    companion object {
        const val DEFAULT_BIKES_JSON = """[
          {"name":"Yamaha RX 115 / RX-Z","type":"2T","intake":"N/A (2T)","exhaust":"N/A (2T)","oil":"Transmisión 650 ml 10W-40 • 2T Motul 710 / Ipone","spark":"NGK B8ES / BR8ES • 0.7-0.8 mm","filter":"Sin filtro (2T)","notes":"Torque cabeza en cruz en 2 pasos (12 -> 22 Nm).","torques":[{"part":"Tuercas Cabeza","nm":22},{"part":"Base Cilindro","nm":25},{"part":"Campana Clutch","nm":60},{"part":"Volante Magnético","nm":55},{"part":"Eje Trasero","nm":80}]},
          {"name":"Italika FT 150 / DT 150","type":"4T Varillas","intake":"0.05 mm","exhaust":"0.08 mm","oil":"1.0 L (Motul 7100 10W-40)","spark":"NGK D8EA • 0.6-0.7 mm","filter":"Cedazo + centrífugo","notes":"Calibrar en frío en PMS de compresión.","torques":[{"part":"Cabeza (4 birlos)","nm":30},{"part":"Balancines","nm":24},{"part":"Torreta Clutch","nm":45},{"part":"Tapón Drenado","nm":22},{"part":"Eje Trasero","nm":85}]},
          {"name":"Italika GS 150 / GY6 150","type":"4T Scooter","intake":"0.08 mm","exhaust":"0.10 mm","oil":"Motor 800 ml • Transmisión 120 ml 80W-90","spark":"NGK C7HSA / CR7HSA • 0.7 mm","filter":"Cedazo inferior","notes":"Revisar retén de árbol y baleros de transmisión final.","torques":[{"part":"Cabeza (4 birlos)","nm":22},{"part":"Variador","nm":55},{"part":"Campana Clutch","nm":50},{"part":"Eje Rueda Trasera","nm":110}]},
          {"name":"Italika 250Z / RT 250","type":"4T Cadena","intake":"0.06 mm","exhaust":"0.08 mm","oil":"1.1-1.2 L 10W-40","spark":"NGK D8EA / DR8EA • 0.7 mm","filter":"Cedazo metálico","notes":"Revisar tensor de cadena al cerrar tapa.","torques":[{"part":"Birlos Cabeza","nm":32},{"part":"Clutch Central","nm":55},{"part":"Eje Trasero","nm":90}]},
          {"name":"Yamaha FZ16 / FZ 2.0","type":"4T SOHC","intake":"0.08-0.12 mm","exhaust":"0.12-0.16 mm","oil":"1.0 L con filtro","spark":"NGK CPR8EA-9 • 0.8-0.9 mm","filter":"Hiflofiltro HF141","notes":"No apretar de más tornillos laterales M6 (10 Nm).","torques":[{"part":"Tuercas Cabeza","nm":22},{"part":"Clutch","nm":60},{"part":"Tapón Drenado","nm":20},{"part":"Eje Trasero","nm":90}]},
          {"name":"Yamaha YBR 125","type":"4T SOHC","intake":"0.08-0.12 mm","exhaust":"0.10-0.14 mm","oil":"1.0 L 10W-40","spark":"NGK CR6HSA • 0.6-0.7 mm","filter":"Cedazo interno","notes":"Tapas de punterías máximo 10 Nm.","torques":[{"part":"Tuercas Cabeza","nm":22},{"part":"Clutch","nm":50},{"part":"Tapón Drenado","nm":20},{"part":"Eje Trasero","nm":85}]},
          {"name":"Honda Cargo 150 / GL 150","type":"4T OHC","intake":"0.08 mm","exhaust":"0.12 mm","oil":"1.0 L 10W-30/10W-40","spark":"NGK CPR8EA-9 • 0.8-0.9 mm","filter":"Cedazo metálico","notes":"Limpiar filtro centrífugo cada 12,000 km.","torques":[{"part":"Tuercas Cabeza","nm":32},{"part":"Clutch","nm":64},{"part":"Tapón Drenado","nm":24},{"part":"Eje Trasero","nm":88}]},
          {"name":"Honda CB 190R","type":"4T FI","intake":"0.08 mm","exhaust":"0.24 mm","oil":"1.0 L 10W-30/10W-40","spark":"NGK CPR8EA-9 • 0.8-0.9 mm","filter":"Cedazo metálico","notes":"¡Ojo! Escape va mucho más abierto (0.24 mm).","torques":[{"part":"Tuercas Cabeza","nm":34},{"part":"Tapa Punterías","nm":10},{"part":"Tapón Drenado","nm":24},{"part":"Eje Trasero","nm":88}]},
          {"name":"Bajaj Pulsar NS 200","type":"4T 4V","intake":"0.05 mm","exhaust":"0.08 mm","oil":"1.2 L (1.4 L armado) 20W-50","spark":"NGK LKAR8A-9 + CR8E • 0.7-0.8 mm","filter":"Papel JG571014","notes":"Triple bujía. Purgar anticongelante tras abrir cabeza.","torques":[{"part":"Tornillos Cabeza","nm":42},{"part":"Clutch","nm":65},{"part":"Eje Trasero","nm":95}]},
          {"name":"Suzuki GN 125","type":"4T SOHC","intake":"0.04-0.07 mm","exhaust":"0.13-0.18 mm","oil":"0.95 L con filtro","spark":"NGK DR8EA • 0.6-0.7 mm","filter":"Hiflofiltro HF131","notes":"Cambiar O-ring de tapa de filtro para evitar fugas.","torques":[{"part":"Tuercas Cabeza","nm":25},{"part":"Clutch","nm":50},{"part":"Tapón Drenado","nm":23},{"part":"Eje Trasero","nm":70}]},
          {"name":"BMW G 310 GS / R","type":"4T DOHC","intake":"0.11-0.18 mm","exhaust":"0.24-0.31 mm","oil":"1.65 L con filtro 15W-50","spark":"NGK LMAR9D-J • 0.8 mm","filter":"Hiflofiltro HF204 / WIX 51365","notes":"Filtro de aceite a 11 Nm exactos.","torques":[{"part":"Tornillos Cabeza","nm":45},{"part":"Tapón Drenado","nm":28},{"part":"Filtro Aceite","nm":11},{"part":"Eje Trasero","nm":100}]}
        ]"""
    }
}
