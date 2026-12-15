package com.espresso.lab

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private enum class Screen { SIMULATOR, COMMUNITY, PROFILE }

    private val state = EspressoState().apply { calculate() }
    private val repository = SupabaseRepository()
    private val worker = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val preferences by lazy { getSharedPreferences("espresso-lab", Context.MODE_PRIVATE) }

    private lateinit var screenHolder: FrameLayout
    private lateinit var simulatorNav: LinearLayout
    private lateinit var communityNav: LinearLayout
    private lateinit var profileNav: LinearLayout
    private var currentScreen = Screen.SIMULATOR

    private lateinit var eyValue: TextView
    private lateinit var tdsValue: TextView
    private lateinit var flowValue: TextView
    private lateinit var eyGauge: MiniGaugeView
    private lateinit var tdsGauge: MiniGaugeView
    private lateinit var flowGauge: MiniGaugeView
    private lateinit var sensoryValue: TextView
    private lateinit var warningValue: TextView
    private lateinit var statusChip: TextView
    private lateinit var shotTimerValue: TextView
    private lateinit var shotButton: Button
    private lateinit var shotAnimation: ShotAnimationView
    private lateinit var extractionSteps: ExtractionStepsView
    private lateinit var chart: EspressoChartView

    private lateinit var libraryStatus: TextView
    private lateinit var libraryCards: LinearLayout
    private lateinit var comparePanel: LinearLayout
    private lateinit var searchField: EditText
    private var libraryProfiles: List<CoffeeProfile> = emptyList()
    private val compareKeys = linkedSetOf<String>()
    private var searchText = ""
    private var roastFilter = ""
    private var libraryLoadGeneration = 0
    private var libraryOnline = false
    private var searchRunnable: Runnable? = null
    private var shotTicker: Runnable? = null
    private var shotStartedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = AppColors.background
        window.navigationBarColor = AppColors.background
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        buildShell()
        showScreen(Screen.SIMULATOR)
    }

    override fun onDestroy() {
        shotTicker?.let(mainHandler::removeCallbacks)
        searchRunnable?.let(mainHandler::removeCallbacks)
        worker.shutdownNow()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Android but retained for the platform file picker")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_IMPORT || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        importJson(uri)
    }

    @Deprecated("Deprecated in Android; back behavior remains explicit for this single-activity app")
    override fun onBackPressed() {
        if (currentScreen != Screen.SIMULATOR) showScreen(Screen.SIMULATOR)
        else super.onBackPressed()
    }

    private fun buildShell() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF1B1009.toInt(), AppColors.background, 0xFF0D0907.toInt())
            )
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(13) + statusBarHeight(), dp(16), dp(12))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF2A1A10.toInt(), 0xFF150E09.toInt())
            )
        }
        header.addView(iconPill("☰", 36))
        val brandBlock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        brandBlock.addView(serifText("Espresso Lab", 19f, AppColors.cream, bold = true))
        brandBlock.addView(makeText("COFFEE STUDIO", 8f, AppColors.amberLight, bold = true).apply {
            letterSpacing = 0.24f
        }, top = 1)
        header.addView(brandBlock, LinearLayout.LayoutParams(0, WRAP, 1f))
        header.addView(iconPill("🔔", 36))
        root.addView(header, LinearLayout.LayoutParams(MATCH, WRAP))

        screenHolder = FrameLayout(this)
        root.addView(screenHolder, LinearLayout.LayoutParams(MATCH, 0, 1f))

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(18), dp(6), dp(18), dp(8) + navigationBarInset())
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF231610.toInt(), 0xFF120C08.toInt())
            )
        }
        val navRule = View(this).apply { setBackgroundColor(0xFF2E2018.toInt()) }
        root.addView(navRule, LinearLayout.LayoutParams(MATCH, dp(1)))
        simulatorNav = navItem("⌂", "Studio") { showScreen(Screen.SIMULATOR) }
        communityNav = navItem("▦", "Bibliothek") { showScreen(Screen.COMMUNITY) }
        profileNav = navItem("◉", "Profil") { showScreen(Screen.PROFILE) }
        nav.addView(simulatorNav, LinearLayout.LayoutParams(0, WRAP, 1f))
        nav.addView(communityNav, LinearLayout.LayoutParams(0, WRAP, 1f))
        nav.addView(profileNav, LinearLayout.LayoutParams(0, WRAP, 1f))
        root.addView(nav, LinearLayout.LayoutParams(MATCH, WRAP))
        setContentView(root)
    }

    private fun showScreen(screen: Screen) {
        currentScreen = screen
        styleNavItem(simulatorNav, screen == Screen.SIMULATOR)
        styleNavItem(communityNav, screen == Screen.COMMUNITY)
        styleNavItem(profileNav, screen == Screen.PROFILE)
        screenHolder.removeAllViews()
        val view = when (screen) {
            Screen.SIMULATOR -> buildSimulator()
            Screen.COMMUNITY -> buildCommunity()
            Screen.PROFILE -> buildProfileScreen()
        }
        screenHolder.addView(view, FrameLayout.LayoutParams(MATCH, MATCH))
        if (screen == Screen.COMMUNITY) loadLibrary()
    }

    private fun buildSimulator(): View {
        val scroll = ScrollView(this).apply {
            clipToPadding = false
            setPadding(dp(14), dp(14), dp(14), dp(18))
        }
        val page = vertical()
        scroll.addView(page)

        val greeting = vertical().apply { setPadding(dp(4), dp(2), dp(4), dp(2)) }
        greeting.addView(makeText("ESPRESSO LAB", 9f, AppColors.amberLight, bold = true).apply {
            letterSpacing = 0.2f
        })
        greeting.addView(serifText("Guter Kaffee.\nGroße Momente.", 26f, AppColors.cream), top = 7)
        greeting.addView(makeText("Woran arbeitest du heute?", 13f, AppColors.muted), top = 7)
        val greetingRule = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(AppColors.amber, 0x00E97817)
            )
        }
        greeting.addView(greetingRule, LinearLayout.LayoutParams(dp(64), dp(2)).apply { topMargin = dp(11) })
        statusChip = makeText("", 11f, AppColors.green, bold = true).apply {
            letterSpacing = 0.04f
            setPadding(dp(12), dp(7), dp(12), dp(7))
        }
        greeting.addView(statusChip, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(11) })
        addSection(page, greeting, bottom = 14)

        addSection(page, sectionHeader("Top 5"), bottom = 9)
        val presetsList = listOf(
            Preset("Sweet spot", "93 °C · 28 s", "ausgewogen", "sweet"),
            Preset("Sauer", "88.5 °C · 20 s", "fruchtig, feiner", "sour"),
            Preset("Bitter", "96.5 °C · 38 s", "kräftig, gröber", "bitter"),
            Preset("Turbo", "94 °C · 17 s", "schnell, 6 bar", "turbo"),
            Preset("Lungo", "93.5 °C · 34 s", "lang, 1:3", "lungo")
        )
        presetsList.forEachIndexed { index, preset ->
            if (index > 0) addSpace(page, 8)
            addSection(page, listRow(preset.title, preset.value, preset.note, "${index + 1}") {
                state.applyPreset(preset.key)
                showScreen(Screen.SIMULATOR)
            })
        }
        addSpace(page, 14)

        val controls = sectionCard()
        val controlsHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        controlsHeader.addView(serifText("Brühparameter", 18f, AppColors.cream, bold = true),
            LinearLayout.LayoutParams(0, WRAP, 1f))
        controlsHeader.addView(makeText("LIVE", 9f, AppColors.amberLight, bold = true).apply {
            letterSpacing = 0.14f
            setPadding(dp(8), dp(4), dp(8), dp(4))
            background = rounded(0xFF362115.toInt(), 0xFF70451F.toInt())
        })
        controls.addView(controlsHeader, bottom = 7)
        addSlider(controls, "Dosis", 5.0, 30.0, 50, state.dose, "%.1f g") { state.dose = it }
        addSlider(controls, "Mahlgrad", 150.0, 400.0, 50, state.grind.toDouble(), "%.0f µm") { state.grind = it.roundToInt() }
        addSlider(controls, "Wassertemperatur", 86.0, 98.0, 24, state.temp, "%.1f °C") { state.temp = it }
        addSlider(controls, "Brühdruck", 3.0, 12.0, 18, state.pressure, "%.1f bar") { state.pressure = it }
        addSlider(controls, "Bezugszeit", 15.0, 45.0, 30, state.shotTime.toDouble(), "%.0f s") { state.shotTime = it.roundToInt() }
        addSection(page, controls, bottom = 10)

        val output = sectionCard()
        val outputHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        outputHeader.addView(serifText("Dein Shot-Profil", 18f, AppColors.cream, bold = true),
            LinearLayout.LayoutParams(0, WRAP, 1f))
        outputHeader.addView(makeText("MODELL", 9f, AppColors.amberLight, bold = true).apply {
            letterSpacing = 0.14f
            gravity = Gravity.CENTER
            background = rounded(0xFF362115.toInt(), 0xFF70451F.toInt())
            setPadding(dp(8), dp(4), dp(8), dp(4))
        })
        output.addView(outputHeader, bottom = 9)
        val metrics = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        eyValue = metricTile(metrics, "EY", "—") { eyGauge = it }
        tdsValue = metricTile(metrics, "TDS", "—") { tdsGauge = it }
        flowValue = metricTile(metrics, "Durchfluss", "—") { flowGauge = it }
        output.addView(metrics)
        sensoryValue = makeText("", 13f, AppColors.cream, bold = true)
        output.addView(sensoryValue, top = 12)
        warningValue = makeText("", 11.5f, AppColors.muted).apply {
            setPadding(dp(11), dp(9), dp(11), dp(9))
            background = rounded(0x1AFFFFFF, 0xFF3A2A1E.toInt())
        }
        output.addView(warningValue, top = 9)

        shotAnimation = ShotAnimationView(this)
        output.addView(shotAnimation, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })
        extractionSteps = ExtractionStepsView(this)
        output.addView(extractionSteps, LinearLayout.LayoutParams(MATCH, dp(46)).apply { topMargin = dp(2) })
        shotTimerValue = makeText("Bereit für die Shot-Simulation", 12f, AppColors.muted).apply {
            gravity = Gravity.CENTER
        }
        output.addView(shotTimerValue, top = 6)
        shotButton = ctaButton("☕   Bezug starten") { startShot() }
        output.addView(shotButton, top = 10)
        addSection(page, output, bottom = 10)

        val chartCard = sectionCard()
        chartCard.addView(serifText("Extraktionskarte", 18f, AppColors.cream, bold = true), bottom = 8)
        val chartTabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val controlTab = makeButton("EY / TDS", accent = true) {
            chart.mode = 0
            chart.invalidate()
        }
        val flowTab = makeButton("Flow / Zeit", accent = false) {
            chart.mode = 1
            chart.invalidate()
        }
        chartTabs.addView(controlTab, LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(5) })
        chartTabs.addView(flowTab, LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginStart = dp(5) })
        chartCard.addView(chartTabs)
        chart = EspressoChartView(this).apply { state = this@MainActivity.state }
        chartCard.addView(chart, LinearLayout.LayoutParams(MATCH, dp(250)).apply { topMargin = dp(8) })
        chartCard.addView(makeText("Grün: SCA-Zielbereich 18–22 % EY und 8–12 % TDS. Punkt = deine Modellprognose.", 11f, AppColors.muted), top = 7)
        addSection(page, chartCard, bottom = 10)

        val shareCard = sectionCard()
        shareCard.addView(serifText("Rezept teilen", 18f, AppColors.cream, bold = true), bottom = 5)
        shareCard.addView(makeText("Speichere dein Rezept in der Community-Bibliothek. Ergebnisse bleiben als Simulatorwerte gekennzeichnet.", 12f, AppColors.muted), bottom = 9)
        shareCard.addView(ctaButton("＋   Bohnenprofil hinzufügen") { showCreateProfileDialog() })
        addSection(page, shareCard)

        refreshSimulation()
        scroll.isFocusableInTouchMode = true
        scroll.post { scroll.scrollTo(0, 0); scroll.requestFocus() }
        return scroll
    }

    private fun addSlider(
        parent: LinearLayout,
        title: String,
        minimum: Double,
        maximum: Double,
        steps: Int,
        initial: Double,
        valueFormat: String,
        update: (Double) -> Unit
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(2))
        }
        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        heading.addView(makeText(title, 13f, AppColors.text), LinearLayout.LayoutParams(0, WRAP, 1f))
        val value = makeText(String.format(valueFormat, initial), 12f, AppColors.amberLight, bold = true)
        heading.addView(value)
        row.addView(heading)

        val slider = SeekBar(this).apply {
            max = steps
            progress = (((initial - minimum) / (maximum - minimum)) * steps).roundToInt().coerceIn(0, steps)
            splitTrack = false
            maxHeight = dp(4)
            minimumHeight = dp(4)
            progressDrawable = sliderTrack()
            thumb = sliderThumb()
            thumbOffset = 0
        }
        slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val next = minimum + (maximum - minimum) * progress / steps
                value.text = String.format(valueFormat, next)
                if (fromUser) {
                    update(next)
                    refreshSimulation()
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
        row.addView(slider, LinearLayout.LayoutParams(MATCH, dp(38)))
        parent.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    private fun sliderTrack(): android.graphics.drawable.LayerDrawable {
        val background = GradientDrawable().apply {
            setColor(0xFF3A2A1E.toInt())
            cornerRadius = dp(3).toFloat()
        }
        val progress = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(0xFFF2A03C.toInt(), AppColors.amber)
        ).apply { cornerRadius = dp(3).toFloat() }
        return android.graphics.drawable.LayerDrawable(arrayOf(background, progress)).apply {
            setId(0, android.R.id.background)
            setId(1, android.R.id.progress)
            setLayerHeight(0, dp(4))
            setLayerHeight(1, dp(4))
            setLayerGravity(0, Gravity.CENTER_VERTICAL)
            setLayerGravity(1, Gravity.CENTER_VERTICAL)
        }
    }

    private fun sliderThumb(): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(AppColors.amberLight)
        setStroke(dp(4), 0xFF40240F.toInt())
        setSize(dp(20), dp(20))
    }

    private fun metricTile(
        parent: LinearLayout,
        title: String,
        initial: String,
        onGauge: (MiniGaugeView) -> Unit
    ): TextView {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11), dp(10), dp(11), dp(10))
            background = rounded(0xFF342015.toInt(), 0xFF694020.toInt())
            elevation = dp(2).toFloat()
        }
        tile.addView(makeText(title.uppercase(), 9f, AppColors.muted, bold = true).apply {
            letterSpacing = 0.1f
        })
        val value = makeText(initial, 17f, AppColors.amberLight, bold = true)
        tile.addView(value, top = 4)
        val gauge = MiniGaugeView(this)
        onGauge(gauge)
        tile.addView(gauge, LinearLayout.LayoutParams(MATCH, dp(8)).apply { topMargin = dp(7) })
        parent.addView(tile, LinearLayout.LayoutParams(0, WRAP, 1f).apply {
            marginEnd = dp(6)
        })
        return value
    }

    private fun refreshSimulation() {
        state.calculate()
        if (!::eyValue.isInitialized) return
        eyValue.text = "${state.extractionYield.fmt(1)}%"
        tdsValue.text = "${state.tds.fmt(1)}%"
        flowValue.text = "${state.flowRate.fmt(2)} g/s"
        eyGauge.fraction = ((state.extractionYield - 10.0) / 20.0).toFloat()
        tdsGauge.fraction = ((state.tds - 2.0) / 16.0).toFloat()
        flowGauge.fraction = (state.flowRate / 3.0).toFloat()
        sensoryValue.text =
            "Süße ${state.sweetness.fmt(1)}/10  ·  Säure ${state.acidity.fmt(1)}/10  ·  Bitter ${state.bitterness.fmt(1)}/10"
        val (warning, tone) = when {
            state.channelingIndex > 0.25 ->
                "⚠ Erhöhtes Channeling-Risiko bei dieser Kombination aus Druck und Mahlgrad." to 0xFFE0A063.toInt()
            state.extractionYield < 18.0 ->
                "▼ Unterextrahiert: feiner mahlen, heißer brühen oder länger beziehen." to AppColors.amberLight
            state.extractionYield > 22.0 ->
                "▲ Überextrahiert: gröber mahlen, Temperatur senken oder früher stoppen." to 0xFFE0A063.toInt()
            else ->
                "✓ Ausgewogene Modellprognose. Passe die Werte an deine Mühle und Bohnen an." to AppColors.green
        }
        warningValue.text = warning
        warningValue.setTextColor(tone)
        warningValue.background = GradientDrawable().apply {
            setColor(0x14FFFFFF)
            cornerRadius = dp(14).toFloat()
            setStroke(dp(1), (tone and 0x00FFFFFF) or 0x4D000000)
        }
        chart.state = state
        chart.invalidate()
        updateStatusChip()
        if (::extractionSteps.isInitialized) extractionSteps.progress = 0f
    }

    private fun updateStatusChip() {
        if (!::statusChip.isInitialized) return
        val (label, color) = when {
            state.extractionYield < 18.0 -> "● Unterextrahiert" to AppColors.amberLight
            state.extractionYield > 22.0 -> "● Überextrahiert" to 0xFFE0A063.toInt()
            else -> "● Im SCA-Zielbereich" to AppColors.green
        }
        statusChip.text = label
        statusChip.setTextColor(color)
        statusChip.background = GradientDrawable().apply {
            setColor(0x332A1B13)
            cornerRadius = dp(20).toFloat()
            setStroke(dp(1), color)
        }
    }

    private fun startShot() {
        shotTicker?.let(mainHandler::removeCallbacks)
        shotStartedAt = SystemClock.elapsedRealtime()
        shotAnimation.progress = 0f
        extractionSteps.progress = 0f
        shotAnimation.active = true
        shotButton.text = "Bezug läuft …"
        val ticker = object : Runnable {
            override fun run() {
                if (isFinishing || currentScreen != Screen.SIMULATOR) return
                val elapsed = (SystemClock.elapsedRealtime() - shotStartedAt) / 1000.0
                val progress = (elapsed / state.shotTime).toFloat().coerceIn(0f, 1f)
                shotAnimation.progress = progress
                extractionSteps.progress = progress
                shotTimerValue.text = "${elapsed.coerceAtMost(state.shotTime.toDouble()).fmt(1)} s  ·  ${((state.beverageWeight * progress)).fmt(1)} g"
                if (progress >= 1f) {
                    shotAnimation.active = false
                    shotButton.text = "Noch einmal simulieren"
                    preferences.edit().putInt(KEY_SHOT_COUNT, shotsSimulated() + 1).apply()
                    showToast("Shot-Simulation abgeschlossen")
                } else {
                    mainHandler.postDelayed(this, 80)
                }
            }
        }
        shotTicker = ticker
        mainHandler.post(ticker)
    }

    private fun buildCommunity(): View {
        val scroll = ScrollView(this).apply {
            clipToPadding = false
            setPadding(dp(14), dp(14), dp(14), dp(18))
        }
        val page = vertical()
        scroll.addView(page)

        val heading = vertical().apply { setPadding(dp(4), dp(2), dp(4), dp(2)) }
        heading.addView(makeText("COMMUNITY  /  02", 9f, AppColors.amberLight, bold = true).apply {
            letterSpacing = 0.2f
        })
        heading.addView(serifText("Kaffee-Bibliothek", 26f, AppColors.cream), top = 7)
        heading.addView(makeText("Entdecken, vergleichen und eigene Rezepte teilen.", 13f, AppColors.muted), top = 7)
        val headingRule = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(AppColors.amber, 0x00E97817)
            )
        }
        heading.addView(headingRule, LinearLayout.LayoutParams(dp(64), dp(2)).apply { topMargin = dp(11) })
        addSection(page, heading, bottom = 14)

        val filters = sectionCard()
        val searchPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(2), dp(12), dp(2))
            background = rounded(0xFF120C08.toInt(), 0xFF4A3425.toInt())
        }
        searchPill.addView(makeText("🔍", 13f, AppColors.muted), LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = dp(8) })
        searchField = EditText(this).apply {
            hint = "Marke, Kaffee, Herkunft …"
            setSingleLine(true)
            textSize = 14f
            setTextColor(AppColors.text)
            setHintTextColor(AppColors.muted)
            setPadding(0, dp(11), 0, dp(11))
            background = null
        }
        searchPill.addView(searchField, LinearLayout.LayoutParams(0, WRAP, 1f))
        filters.addView(searchPill, LinearLayout.LayoutParams(MATCH, WRAP))

        val roastNames = listOf("Alle", "Hell", "Mittel-hell", "Mittel", "Mittel-dunkel", "Dunkel")
        val roastValues = listOf("", "hell", "mittel-hell", "mittel", "mittel-dunkel", "dunkel")
        val chipScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val chipViews = mutableListOf<TextView>()
        val refreshChips = {
            chipViews.forEachIndexed { index, chip -> styleChip(chip, roastValues[index] == roastFilter) }
            Unit
        }
        roastNames.forEachIndexed { index, name ->
            val chip = makeText(name, 12f, AppColors.muted, bold = true).apply {
                setPadding(dp(13), dp(7), dp(13), dp(7))
                isClickable = true
                setOnClickListener {
                    roastFilter = roastValues[index]
                    refreshChips()
                    scheduleLibraryReload()
                }
            }
            chipViews.add(chip)
            chipRow.addView(chip, LinearLayout.LayoutParams(WRAP, WRAP).apply {
                if (index > 0) marginStart = dp(7)
            })
        }
        chipScroll.addView(chipRow)
        filters.addView(chipScroll, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(10) })
        refreshChips()

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(makeButton("Profil hinzufügen", accent = true) { showCreateProfileDialog() },
            LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(5) })
        actions.addView(makeButton("Import", accent = false) { pickJsonFile() },
            LinearLayout.LayoutParams(0, dp(44), 0.62f).apply { marginStart = dp(5) })
        actions.addView(makeButton("↻", accent = false) { loadLibrary() },
            LinearLayout.LayoutParams(dp(48), dp(44)).apply { marginStart = dp(5) })
        filters.addView(actions, top = 10)
        libraryStatus = makeText("Bibliothek noch nicht geladen.", 12f, AppColors.muted)
        filters.addView(libraryStatus, top = 8)
        addSection(page, filters, bottom = 10)

        comparePanel = sectionCard()
        page.addView(comparePanel, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(10) })

        val list = sectionCard()
        list.addView(serifText("Profile", 18f, AppColors.cream, bold = true), bottom = 9)
        libraryCards = vertical()
        list.addView(libraryCards)
        addSection(page, list)

        searchField.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchText = s?.toString().orEmpty()
                scheduleLibraryReload()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        renderComparePanel()
        searchField.clearFocus()
        scroll.isFocusableInTouchMode = true
        scroll.post { scroll.scrollTo(0, 0); scroll.requestFocus() }
        return scroll
    }

    private fun buildProfileScreen(): View {
        val scroll = ScrollView(this).apply {
            clipToPadding = false
            setPadding(dp(14), dp(14), dp(14), dp(18))
        }
        val page = vertical()
        scroll.addView(page)

        val heading = vertical().apply { setPadding(dp(4), dp(2), dp(4), dp(2)) }
        heading.addView(makeText("PROFIL  /  03", 9f, AppColors.amberLight, bold = true).apply {
            letterSpacing = 0.2f
        })
        heading.addView(serifText("Dein Profil", 26f, AppColors.cream), top = 7)
        heading.addView(makeText("Simulationen und lokale Daten auf diesem Gerät.", 13f, AppColors.muted), top = 7)
        val rule = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(AppColors.amber, 0x00E97817)
            )
        }
        heading.addView(rule, LinearLayout.LayoutParams(dp(64), dp(2)).apply { topMargin = dp(11) })
        addSection(page, heading, bottom = 14)

        val identity = sectionCard()
        val idRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        idRow.addView(circleTile("☕", 56), LinearLayout.LayoutParams(dp(56), dp(56)).apply { marginEnd = dp(13) })
        val idText = vertical()
        idText.addView(serifText("Lokales Konto", 18f, AppColors.cream, bold = true))
        idText.addView(makeText("Kein Login · Werte nur auf diesem Gerät", 11f, AppColors.muted), top = 3)
        idRow.addView(idText, LinearLayout.LayoutParams(0, WRAP, 1f))
        identity.addView(idRow)

        val metrics = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        metricTile(metrics, "Shots", shotsSimulated().toString()) { }
        metricTile(metrics, "Lokal", readLocalProfiles().size.toString()) { }
        metricTile(metrics, "Community", libraryProfiles.size.takeIf { it > 0 }?.toString() ?: "—") { }
        identity.addView(metrics, top = 13)
        addSection(page, identity, bottom = 10)

        val info = sectionCard()
        info.addView(sectionHeader("System"), bottom = 2)
        infoRow(info, "Backend", if (libraryOnline) "Supabase verbunden" else "nicht geprüft")
        infoRow(info, "App-Version", "1.0")
        infoRow(info, "Android", android.os.Build.VERSION.RELEASE ?: "—")
        infoRow(info, "Gerät", android.os.Build.MODEL ?: "—")
        addSection(page, info, bottom = 10)

        val about = sectionCard()
        about.addView(serifText("Über Espresso Lab", 18f, AppColors.cream, bold = true), bottom = 6)
        about.addView(makeText(
            "Modellbasierte Espresso-Simulation mit Community-Rezepten. Alle Ausgaben sind " +
                "Modellwerte und keine Messung deines tatsächlichen Bezugs.",
            12f,
            AppColors.muted
        ))
        about.addView(ctaButton("↻   Bibliothek aktualisieren") { showScreen(Screen.COMMUNITY) }, top = 11)
        addSection(page, about)

        scroll.isFocusableInTouchMode = true
        scroll.post { scroll.scrollTo(0, 0); scroll.requestFocus() }
        return scroll
    }

    private fun infoRow(parent: LinearLayout, label: String, value: String) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, dp(10))
        }
        row.addView(makeText(label, 13f, AppColors.muted), LinearLayout.LayoutParams(0, WRAP, 1f))
        row.addView(makeText(value, 13f, AppColors.text, bold = true))
        parent.addView(row)
        parent.addView(View(this).apply { setBackgroundColor(0xFF2E2018.toInt()) },
            LinearLayout.LayoutParams(MATCH, dp(1)))
    }

    private fun shotsSimulated(): Int = preferences.getInt(KEY_SHOT_COUNT, 0)

    private fun scheduleLibraryReload() {
        searchRunnable?.let(mainHandler::removeCallbacks)
        val task = Runnable { loadLibrary() }
        searchRunnable = task
        mainHandler.postDelayed(task, 300)
    }

    private fun loadLibrary() {
        if (currentScreen != Screen.COMMUNITY || !::libraryStatus.isInitialized) return
        val generation = ++libraryLoadGeneration
        val requestedSearch = searchText
        val requestedRoast = roastFilter
        libraryStatus.text = "Lade Community-Profile …"
        worker.execute {
            var remoteError: String? = null
            val remote = try {
                repository.loadProfiles(requestedSearch, requestedRoast)
            } catch (error: Exception) {
                remoteError = error.message ?: "Supabase ist nicht erreichbar."
                emptyList()
            }
            val locals = readLocalProfiles().filter { profileMatches(it, requestedSearch, requestedRoast) }
            val combined = (remote + locals)
                .sortedByDescending { it.createdAt }
                .distinctBy { it.id ?: "local:${it.createdAt}:${it.brand}:${it.coffeeName}" }
            mainHandler.post {
                if (generation != libraryLoadGeneration || currentScreen != Screen.COMMUNITY) return@post
                libraryOnline = remoteError == null
                libraryProfiles = combined
                libraryStatus.text = when {
                    remoteError != null && locals.isNotEmpty() -> "Offline: lokale Profile werden angezeigt. ($remoteError)"
                    remoteError != null -> "Community nicht erreichbar; lokale Profile bleiben verfügbar."
                    combined.isEmpty() -> "Noch keine passenden Profile. Teile als Erste:r dein Rezept!"
                    else -> "${combined.size} Profile geladen"
                }
                renderLibraryCards()
                renderComparePanel()
            }
        }
    }

    private fun profileMatches(profile: CoffeeProfile, query: String, roast: String): Boolean {
        if (roast.isNotBlank() && profile.roastLevel != roast) return false
        val safeQuery = query.trim().replace(Regex("[%_\\\\]"), "").lowercase()
        if (safeQuery.length < 2) return true
        val haystack = "${profile.brand} ${profile.coffeeName} ${profile.origin} ${profile.notes}".lowercase()
        return haystack.contains(safeQuery)
    }

    private fun renderLibraryCards() {
        if (!::libraryCards.isInitialized) return
        libraryCards.removeAllViews()
        if (libraryProfiles.isEmpty()) {
            libraryCards.addView(makeText("Keine Profile zum Anzeigen.", 12f, AppColors.muted))
            return
        }
        groupProfiles(libraryProfiles).forEachIndexed { index, group ->
            if (index > 0) addSpace(libraryCards, 8)
            libraryCards.addView(buildProfileCard(group))
        }
    }

    private fun buildProfileCard(group: List<CoffeeProfile>): View {
        val profile = group.first()
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(11), dp(12), dp(11))
            background = cardSurface()
            elevation = dp(2).toFloat()
        }
        val title = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val initials = profile.brand.trim().take(1).uppercase().ifBlank { "☕" }
        title.addView(circleTile(initials, 46), LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginEnd = dp(11) })
        val textBlock = vertical()
        textBlock.addView(makeText(profile.brand.uppercase(), 9f, AppColors.amberLight, bold = true).apply {
            letterSpacing = 0.08f
        })
        textBlock.addView(serifText(profile.coffeeName, 16f, AppColors.cream, bold = true), top = 2)
        title.addView(textBlock, LinearLayout.LayoutParams(0, WRAP, 1f))
        title.addView(roastBadge(roastLabel(profile.roastLevel)))
        card.addView(title)

        val originLine = listOf(profile.origin, profile.process).filter { it.isNotBlank() }.joinToString(" · ")
        if (originLine.isNotBlank()) card.addView(makeText(originLine, 11f, AppColors.muted), top = 5)

        val shotCount = group.size
        val settings = "Mahlgrad ${profile.grindMicrons} µm  ·  ${profile.tempC.fmt(1)} °C  ·  " +
            "${profile.pressureBar.fmt(1)} bar  ·  ${profile.shotTimeS} s  ·  ${profile.dose.fmt(1)} g"
        card.addView(makeText((if (shotCount > 1) "Neuster Shot · " else "") + settings, 11f, AppColors.text), top = 8)

        val averages = listOf(
            "EY" to average(group) { it.eyPercent }?.let { "${it.fmt(1)}%" },
            "TDS" to average(group) { it.tdsPercent }?.let { "${it.fmt(1)}%" },
            "Süße" to average(group) { it.sweetness }?.let { "${it.fmt(1)}/10" },
            "Säure" to average(group) { it.acidity }?.let { "${it.fmt(1)}/10" },
            "Bitter" to average(group) { it.bitterness }?.let { "${it.fmt(1)}/10" }
        ).filter { it.second != null }
        val resultText = buildString {
            if (shotCount > 1) append("$shotCount Shots  ·  ")
            append(averages.joinToString("  ·  ") { "${it.first} ${it.second}" })
        }
        if (resultText.isNotBlank()) card.addView(makeText(resultText, 11f, AppColors.muted), top = 5)
        if (profile.notes.isNotBlank()) card.addView(makeText("„${profile.notes}“", 11f, AppColors.muted), top = 5)
        val metadata = listOf(profile.authorName.takeIf { it.isNotBlank() }?.let { "☕ $it" },
            profile.createdAt.take(10), if (profile.localOnly) "nur auf diesem Gerät" else null)
            .filterNotNull().joinToString(" · ")
        if (metadata.isNotBlank()) card.addView(makeText(metadata, 10f, AppColors.muted), top = 5)

        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        buttons.addView(makeButton("Laden", accent = true) { applyProfile(profile) },
            LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(4) })
        buttons.addView(makeButton("Teilen", accent = false) { shareProfile(profile) },
            LinearLayout.LayoutParams(0, dp(40), 0.9f).apply { marginStart = dp(4); marginEnd = dp(4) })
        buttons.addView(makeButton("⚖", accent = compareKeys.contains(profileKey(profile))) {
            toggleCompare(profile)
        }, LinearLayout.LayoutParams(dp(48), dp(40)).apply { marginStart = dp(4) })
        if (!profile.localOnly && profile.id != null) {
            buttons.addView(makeButton("👍 ${group.sumOf { it.votes }}", accent = hasVoted(profile.id)) {
                voteFor(profile)
            }, LinearLayout.LayoutParams(0, dp(40), 1.1f).apply { marginStart = dp(4) })
        } else if (profile.localOnly) {
            buttons.addView(makeButton("Löschen", accent = false) { confirmDeleteLocal(profile) },
                LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginStart = dp(4) })
        }
        card.addView(buttons, top = 9)
        return card
    }

    private fun renderComparePanel() {
        if (!::comparePanel.isInitialized) return
        comparePanel.removeAllViews()
        if (compareKeys.isEmpty()) {
            comparePanel.visibility = View.GONE
            return
        }
        comparePanel.visibility = View.VISIBLE
        val selected = libraryProfiles.filter { compareKeys.contains(profileKey(it)) }.distinctBy { profileKey(it) }.take(3)
        comparePanel.addView(serifText("Vergleich (${selected.size}/3)", 17f, AppColors.cream, bold = true))
        selected.forEach { profile ->
            comparePanel.addView(
                makeText(
                    "${profile.brand} — ${profile.coffeeName}\n${profile.grindMicrons} µm · ${profile.tempC.fmt(1)} °C · " +
                        "${profile.pressureBar.fmt(1)} bar · ${profile.shotTimeS} s · EY ${profile.eyPercent?.fmt(1) ?: "—"}%",
                    11f,
                    AppColors.text
                ),
                top = 7
            )
        }
        comparePanel.addView(makeButton("Vergleich leeren", accent = false) {
            compareKeys.clear()
            renderComparePanel()
            renderLibraryCards()
        }, top = 8)
    }

    private fun groupProfiles(profiles: List<CoffeeProfile>): List<List<CoffeeProfile>> {
        return profiles.groupBy {
            "${it.brand.trim().lowercase().replace(Regex("\\s+"), " ")}||" +
                it.coffeeName.trim().lowercase().replace(Regex("\\s+"), " ")
        }.values.toList()
    }

    private fun average(group: List<CoffeeProfile>, value: (CoffeeProfile) -> Double?): Double? {
        val values = group.mapNotNull(value).filter { it.isFinite() }
        return values.takeIf { it.isNotEmpty() }?.average()
    }

    private fun profileKey(profile: CoffeeProfile): String =
        profile.id ?: "local:${profile.createdAt}:${profile.brand}:${profile.coffeeName}"

    private fun toggleCompare(profile: CoffeeProfile) {
        val key = profileKey(profile)
        if (compareKeys.contains(key)) compareKeys.remove(key)
        else if (compareKeys.size < 3) compareKeys.add(key)
        else {
            showToast("Maximal drei Profile gleichzeitig vergleichen.")
            return
        }
        renderComparePanel()
        renderLibraryCards()
    }

    private fun applyProfile(profile: CoffeeProfile) {
        state.applyProfile(profile)
        showScreen(Screen.SIMULATOR)
        refreshSimulation()
        showToast("Profil „${profile.coffeeName.take(50)}“ geladen")
    }

    private fun showCreateProfileDialog() {
        state.calculate()
        val form = vertical().apply { setPadding(dp(4), dp(3), dp(4), dp(3)) }
        val brand = formField(form, "Röster / Marke", 80)
        val coffeeName = formField(form, "Name des Kaffees", 120)
        val origin = formField(form, "Herkunft (optional)", 120)
        val process = formField(form, "Aufbereitung (optional)", 60)
        form.addView(makeText("Röstgrad", 12f, AppColors.muted), top = 6)
        val roastSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf("Hell", "Mittel-Hell", "Mittel", "Mittel-Dunkel", "Dunkel")
            )
            setSelection(2)
        }
        roastSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                selectedRoastForDialog = ROAST_LEVELS.getOrElse(position) { "mittel" }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        form.addView(roastSpinner, LinearLayout.LayoutParams(MATCH, dp(48)).apply { topMargin = dp(3) })
        val author = formField(form, "Dein Spitzname (optional)", 40)
        val notes = formField(form, "Notiz (optional)", 500, multiline = true)
        form.addView(makeText(
            "Aktuelle Empfehlung: ${state.grind} µm · ${state.temp.fmt(1)} °C · ${state.pressure.fmt(1)} bar · ${state.shotTime} s",
            11f,
            AppColors.muted
        ), top = 8)
        form.addView(makeText(
            "EY ${state.extractionYield.fmt(1)}% · TDS ${state.tds.fmt(1)}% · Modellwerte, nicht gemessen",
            11f,
            AppColors.cream
        ), top = 4)

        val scroll = ScrollView(this).apply {
            setPadding(dp(10), dp(3), dp(10), dp(3))
            addView(form)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Kaffeeprofil teilen")
            .setView(scroll)
            .setNegativeButton("Abbrechen", null)
            .setPositiveButton("Veröffentlichen", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val cleanBrand = brand.text.toString().trim()
                val cleanName = coffeeName.text.toString().trim()
                if (cleanBrand.length < 2 || cleanName.length < 2) {
                    showToast("Bitte Röster und Kaffeenamen (je mindestens 2 Zeichen) eingeben.")
                    return@setOnClickListener
                }
                val profile = CoffeeProfile(
                    brand = cleanBrand.take(80),
                    coffeeName = cleanName.take(120),
                    origin = origin.text.toString().trim().take(120),
                    process = process.text.toString().trim().take(60),
                    authorName = author.text.toString().trim().take(40),
                    notes = notes.text.toString().trim().take(500),
                    roastLevel = selectedRoastForDialog,
                    dose = state.dose,
                    grindMicrons = state.grind,
                    tempC = state.temp,
                    pressureBar = state.pressure,
                    shotTimeS = state.shotTime,
                    eyPercent = state.extractionYield,
                    tdsPercent = state.tds,
                    acidity = state.acidity,
                    sweetness = state.sweetness,
                    bitterness = state.bitterness
                )
                dialog.dismiss()
                saveProfile(profile)
            }
        }
        dialog.show()
    }

    private var selectedRoastForDialog = "mittel"

    private fun formField(
        parent: LinearLayout,
        label: String,
        maxLength: Int,
        multiline: Boolean = false
    ): EditText {
        parent.addView(makeText(label, 12f, AppColors.muted), top = 6)
        val input = EditText(this).apply {
            setTextColor(AppColors.text)
            setHintTextColor(AppColors.muted)
            textSize = 14f
            setSingleLine(!multiline)
            if (multiline) minLines = 2
            filters = arrayOf(android.text.InputFilter.LengthFilter(maxLength))
            background = rounded(AppColors.panelAlt, AppColors.border)
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        parent.addView(input, LinearLayout.LayoutParams(MATCH, if (multiline) dp(80) else dp(44)).apply {
            topMargin = dp(3)
        })
        return input
    }

    private fun saveProfile(profile: CoffeeProfile) {
        showToast("Profil wird gespeichert …")
        worker.execute {
            var errorMessage: String? = null
            try {
                repository.insertProfile(profile)
            } catch (error: Exception) {
                errorMessage = error.message ?: "Veröffentlichung fehlgeschlagen."
            }
            mainHandler.post {
                if (errorMessage == null) {
                    showToast("Profil in der Community veröffentlicht.")
                    showScreen(Screen.COMMUNITY)
                } else {
                    val local = profile.copy(id = null, localOnly = true)
                    saveLocalProfile(local)
                    showToast("Offline gespeichert; nur auf diesem Gerät sichtbar.")
                    if (currentScreen == Screen.COMMUNITY) loadLibrary()
                    else showScreen(Screen.COMMUNITY)
                }
            }
        }
    }

    private fun voteFor(profile: CoffeeProfile) {
        val id = profile.id ?: return
        if (hasVoted(id)) {
            showToast("Du hast dieses Profil bereits bewertet.")
            return
        }
        worker.execute {
            var error: Exception? = null
            try {
                repository.insertVote(id, voterToken())
            } catch (exception: Exception) {
                error = exception
            }
            mainHandler.post {
                val isDuplicate = (error as? SupabaseException)?.statusCode == 409
                if (error == null || isDuplicate) {
                    rememberVote(id)
                    showToast(if (isDuplicate) "Deine Stimme wurde bereits gezählt." else "Danke für deine Stimme! 👍")
                    loadLibrary()
                } else {
                    showToast("Bewertung fehlgeschlagen: ${error.message?.take(100)}")
                }
            }
        }
    }

    private fun hasVoted(id: String): Boolean = preferences.getStringSet(KEY_MY_VOTES, emptySet())?.contains(id) == true

    private fun rememberVote(id: String) {
        val votes = preferences.getStringSet(KEY_MY_VOTES, emptySet())?.toMutableSet() ?: mutableSetOf()
        votes.add(id)
        preferences.edit().putStringSet(KEY_MY_VOTES, votes).apply()
    }

    private fun voterToken(): String {
        val current = preferences.getString(KEY_VOTER_TOKEN, null)
        if (current != null) return current
        val created = UUID.randomUUID().toString().replace("-", "")
        preferences.edit().putString(KEY_VOTER_TOKEN, created).apply()
        return created
    }

    private fun shareProfile(profile: CoffeeProfile) {
        val content = buildString {
            append("${profile.brand} — ${profile.coffeeName}\n")
            append("${profile.grindMicrons} µm · ${profile.tempC.fmt(1)} °C · ${profile.pressureBar.fmt(1)} bar · ${profile.shotTimeS} s\n")
            append("Simulator-EY ${profile.eyPercent?.fmt(1) ?: "—"}% · TDS ${profile.tdsPercent?.fmt(1) ?: "—"}%\n\n")
            append(profile.toJson(includeId = false).toString(2))
        }
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "${profile.brand} — ${profile.coffeeName}")
            putExtra(Intent.EXTRA_TEXT, content)
        }, "Profil teilen"))
    }

    private fun pickJsonFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
        }
        try {
            startActivityForResult(intent, REQUEST_IMPORT)
        } catch (_: Exception) {
            showToast("Dateiauswahl ist auf diesem Gerät nicht verfügbar.")
        }
    }

    private fun importJson(uri: Uri) {
        worker.execute {
            var imported = 0
            var local = 0
            var skipped = 0
            try {
                val input = contentResolver.openInputStream(uri) ?: throw IOException("Datei konnte nicht geöffnet werden.")
                val text = input.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val parsed = JSONTokener(text).nextValue()
                val rows = when (parsed) {
                    is JSONArray -> (0 until parsed.length()).mapNotNull { parsed.optJSONObject(it) }
                    is JSONObject -> listOf(parsed)
                    else -> emptyList()
                }
                rows.forEach { row ->
                    val profile = CoffeeProfile.fromJson(row)
                    if (profile.brand.length < 2 || profile.coffeeName.length < 2) {
                        skipped++
                    } else {
                        try {
                            repository.insertProfile(profile)
                            imported++
                        } catch (_: Exception) {
                            saveLocalProfile(profile.copy(id = null, localOnly = true))
                            local++
                        }
                    }
                }
            } catch (error: Exception) {
                mainHandler.post { showToast("Import fehlgeschlagen: ${error.message?.take(100)}") }
                return@execute
            }
            val result = "Import: $imported veröffentlicht, $local lokal, $skipped übersprungen."
            mainHandler.post {
                showScreen(Screen.COMMUNITY)
                libraryStatus.text = result
            }
        }
    }

    private fun confirmDeleteLocal(profile: CoffeeProfile) {
        AlertDialog.Builder(this)
            .setTitle("Lokales Profil löschen?")
            .setMessage("${profile.brand} — ${profile.coffeeName}")
            .setNegativeButton("Abbrechen", null)
            .setPositiveButton("Löschen") { _, _ ->
                val key = profile.createdAt
                val updated = readLocalProfiles().filterNot { it.createdAt == key }
                writeLocalProfiles(updated)
                loadLibrary()
            }
            .show()
    }

    private fun readLocalProfiles(): List<CoffeeProfile> {
        return try {
            val source = preferences.getString(KEY_LOCAL_PROFILES, "[]") ?: "[]"
            val rows = JSONArray(source)
            (0 until rows.length()).mapNotNull { index ->
                rows.optJSONObject(index)?.let { CoffeeProfile.fromJson(it, localOnly = true) }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveLocalProfile(profile: CoffeeProfile) {
        val updated = (listOf(profile.copy(localOnly = true)) + readLocalProfiles())
            .distinctBy { it.createdAt }
            .take(100)
        writeLocalProfiles(updated)
    }

    private fun writeLocalProfiles(profiles: List<CoffeeProfile>) {
        val rows = JSONArray()
        profiles.forEach { rows.put(it.copy(localOnly = true).toJson()) }
        preferences.edit().putString(KEY_LOCAL_PROFILES, rows.toString()).apply()
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun roastLabel(value: String): String = when (value) {
        "hell" -> "Hell"
        "mittel-hell" -> "Mittel-hell"
        "mittel-dunkel" -> "Mittel-dunkel"
        "dunkel" -> "Dunkel"
        else -> "Mittel"
    }

    private fun sectionCard(): LinearLayout = vertical().apply {
        setPadding(dp(13), dp(13), dp(13), dp(13))
        background = cardSurface()
        elevation = dp(2).toFloat()
    }

    private fun cardSurface(): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF271A12.toInt(), 0xFF1A120D.toInt())
        ).apply {
            cornerRadius = dp(18).toFloat()
            setStroke(dp(1), 0xFF493323.toInt())
        }

    private fun vertical(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
    }

    private fun makeText(
        value: CharSequence,
        size: Float,
        color: Int,
        bold: Boolean = false
    ): TextView = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun serifText(
        value: CharSequence,
        size: Float,
        color: Int,
        bold: Boolean = false
    ): TextView = makeText(value, size, color, bold).apply {
        typeface = Typeface.create("serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun makeButton(value: String, accent: Boolean, onClick: () -> Unit): Button =
        Button(this).apply {
            text = value
            textSize = 12f
            isAllCaps = false
            minHeight = dp(38)
            minimumHeight = dp(38)
            setPadding(dp(8), dp(3), dp(8), dp(3))
            setTextColor(if (accent) AppColors.background else AppColors.text)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            letterSpacing = 0.01f
            background = if (accent) accentButtonSurface() else rounded(AppColors.panelAlt, 0xFF493323.toInt())
            elevation = if (accent) dp(2).toFloat() else 0f
            setOnClickListener { onClick() }
        }

    private fun rounded(fill: Int, stroke: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(15).toFloat()
            if (stroke != null) setStroke(dp(1), stroke)
        }

    private fun accentButtonSurface(): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(0xFFF28A27.toInt(), 0xFFE36A12.toInt())
        ).apply {
            cornerRadius = dp(15).toFloat()
            setStroke(dp(1), 0xFFF6A348.toInt())
        }

    private fun styleChip(chip: TextView, active: Boolean) {
        chip.background = if (active) accentButtonSurface() else rounded(0xFF1F1510.toInt(), 0xFF4A3425.toInt())
        chip.setTextColor(if (active) 0xFF2A1206.toInt() else AppColors.muted)
    }

    private fun roastBadge(label: String): TextView = makeText(label, 9f, AppColors.amberLight, bold = true).apply {
        letterSpacing = 0.1f
        setPadding(dp(8), dp(4), dp(8), dp(4))
        background = rounded(0xFF362115.toInt(), 0xFF70451F.toInt())
    }

    private fun styleNavItem(item: LinearLayout, active: Boolean) {
        val color = if (active) AppColors.amberLight else AppColors.muted
        for (index in 0 until item.childCount) {
            (item.getChildAt(index) as? TextView)?.setTextColor(color)
        }
    }

    private fun navItem(icon: String, label: String, onClick: () -> Unit): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            isClickable = true
            setPadding(dp(4), dp(5), dp(4), dp(4))
            setOnClickListener { onClick() }
        }.also { item ->
            item.addView(makeText(icon, 16f, AppColors.muted).apply { gravity = Gravity.CENTER })
            item.addView(makeText(label, 10f, AppColors.muted, bold = true).apply {
                letterSpacing = 0.03f
                gravity = Gravity.CENTER
            }, top = 1)
        }

    private fun sectionHeader(title: String, action: String? = null, onAction: (() -> Unit)? = null): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(4), 0)
        }
        row.addView(makeText(title, 16f, AppColors.text, bold = true).apply {
            typeface = Typeface.create("serif", Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, WRAP, 1f))
        if (action != null) {
            row.addView(makeText("$action  ›", 12f, AppColors.amberLight, bold = true).apply {
                setPadding(dp(6), dp(4), 0, dp(4))
                setOnClickListener { onAction?.invoke() }
            })
        }
        return row
    }

    private fun listRow(title: String, value: String, note: String, rank: String, onClick: () -> Unit): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(11), dp(10), dp(11), dp(10))
            background = cardSurface()
            elevation = dp(1).toFloat()
            isClickable = true
            setOnClickListener { onClick() }
        }
        val badge = makeText(rank, 17f, AppColors.amberLight, bold = true).apply {
            gravity = Gravity.CENTER
            typeface = Typeface.create("serif", Typeface.BOLD)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF4A2C17.toInt(), 0xFF271610.toInt())
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(1), 0xFF8A5C34.toInt())
            }
        }
        card.addView(badge, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(11) })
        val textBlock = vertical().apply { gravity = Gravity.CENTER_VERTICAL }
        textBlock.addView(serifText(title, 16f, AppColors.cream, bold = true))
        textBlock.addView(makeText(styledValue(value, note), 11f, AppColors.muted), top = 2)
        card.addView(textBlock, LinearLayout.LayoutParams(0, WRAP, 1f))
        val action = makeText("›", 17f, 0xFF2A1206.toInt(), bold = true).apply {
            gravity = Gravity.CENTER
            background = accentButtonSurface()
        }
        card.addView(action, LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginStart = dp(10) })
        return card
    }

    private fun styledValue(value: String, note: String): CharSequence {
        val text = "$value   $note"
        val span = android.text.SpannableString(text)
        span.setSpan(
            android.text.style.ForegroundColorSpan(AppColors.amberLight),
            0,
            value.length,
            android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        span.setSpan(
            android.text.style.StyleSpan(Typeface.BOLD),
            0,
            value.length,
            android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        return span
    }

    private fun circleTile(icon: String, size: Int): TextView = makeText(icon, 17f, AppColors.cream).apply {
        gravity = Gravity.CENTER
        background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF4A2C17.toInt(), 0xFF2A1710.toInt())
        ).apply {
            shape = GradientDrawable.OVAL
            setStroke(dp(1), 0xFF6B4523.toInt())
        }
    }

    private fun iconPill(icon: String, size: Int): TextView = makeText(icon, 15f, AppColors.muted).apply {
        gravity = Gravity.CENTER
        background = rounded(0xFF2A1B13.toInt(), 0xFF4A3425.toInt())
    }.also {
        it.layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
    }

    private fun ctaButton(value: String, onClick: () -> Unit): Button = Button(this).apply {
        text = value
        textSize = 14f
        isAllCaps = false
        gravity = Gravity.CENTER
        minHeight = dp(52)
        minimumHeight = dp(52)
        setPadding(dp(12), dp(6), dp(12), dp(6))
        setTextColor(0xFF2A1206.toInt())
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        letterSpacing = 0.02f
        background = accentButtonSurface()
        elevation = dp(4).toFloat()
        setOnClickListener { onClick() }
    }

    private fun addSection(parent: LinearLayout, child: View, top: Int = 0, bottom: Int = 0) {
        parent.addView(child, LinearLayout.LayoutParams(MATCH, WRAP).apply {
            topMargin = dp(top)
            bottomMargin = dp(bottom)
        })
    }

    private fun LinearLayout.addView(view: View, top: Int = 0, bottom: Int = 0) {
        addView(view, LinearLayout.LayoutParams(MATCH, WRAP).apply {
            topMargin = dp(top)
            bottomMargin = dp(bottom)
        })
    }

    private fun addSpace(parent: LinearLayout, height: Int) {
        parent.addView(View(this), LinearLayout.LayoutParams(MATCH, dp(height)))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(24)
    }

    private fun navigationBarInset(): Int {
        val id = resources.getIdentifier("navigation_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) / 2 else dp(16)
    }

    private fun Double.fmt(digits: Int): String = "%.${digits}f".format(this)

    companion object {
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        private const val REQUEST_IMPORT = 4107
        private const val KEY_LOCAL_PROFILES = "local_profiles"
        private const val KEY_MY_VOTES = "my_votes"
        private const val KEY_VOTER_TOKEN = "voter_token"
        private const val KEY_SHOT_COUNT = "shot_count"
    }
}

private data class Preset(val title: String, val value: String, val note: String, val key: String)
