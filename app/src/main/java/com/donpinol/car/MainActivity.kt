package com.donpinol.car

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import com.donpinol.car.datos.Greeting
import com.donpinol.car.datos.GpsContext
import com.donpinol.car.datos.GpsFix
import com.donpinol.car.datos.NominatimClient
import com.donpinol.car.datos.PlaceInfo
import com.donpinol.car.datos.ReverseGeocoder
import com.donpinol.car.datos.SessionGate
import com.donpinol.car.datos.WeatherClient
import org.json.JSONArray
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.util.BoundingBox
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : Activity(), LocationListener {

    private lateinit var prefs: SharedPreferences
    private val ui = Handler(Looper.getMainLooper())

    // Vistas
    private lateinit var gauge: GaugeView
    private lateinit var heading: TextView
    private lateinit var trip: TextView
    private lateinit var date: TextView
    private lateinit var clock: TextView
    /** Corrección del reloj con la hora del GPS (0 = el reloj de la radio está bien). */
    @Volatile private var clockSkewMs = 0L
    private val nicaragua: java.util.TimeZone = java.util.TimeZone.getTimeZone("America/Managua")
    private val clockTick = object : Runnable {
        override fun run() {
            renderClock()
            ui.postDelayed(this, ClockLogic.msToNextMinute(shownNow()))
        }
    }
    private lateinit var wifi: ImageView
    private lateinit var bt: ImageView
    private lateinit var title: TextView
    private lateinit var artist: TextView
    private lateinit var source: TextView
    private lateinit var cover: ImageView
    private lateinit var progress: ProgressBar
    private lateinit var btnPlay: ImageButton

    // Mapa
    private lateinit var map: MapView
    private var carMarker: Marker? = null
    private var arrowIcon: android.graphics.drawable.Drawable? = null
    private var dotIcon: android.graphics.drawable.Drawable? = null
    private val headingTracker = HeadingTracker()
    /** Solo la ultima lectura de GPS (sin historial); lo que se le pasa a Valeria se arma en otro hilo. */
    @Volatile private var lastFix: GpsFix? = null
    private val geocoder = ReverseGeocoder(
        { la, lo -> NominatimClient.fetch(la, lo, "DonPinolCar/" + BuildConfig.VERSION_NAME + " (launcher de radio; Valeria)") },
        { android.os.SystemClock.elapsedRealtime() }
    )
    private var shownHeading: Float? = null      // rumbo con el que esta girado el mapa
    private var headingAnim: android.animation.ValueAnimator? = null
    private lateinit var mapStatus: TextView
    private var mapZoomed = false

    // Valeria (app aparte) y la voz de los avisos de manejo
    private lateinit var voz: CarVoice
    private lateinit var valeriaFoto: ValeriaFotoView
    private lateinit var valeriaChip: TextView
    private lateinit var valeriaNota: TextView
    private lateinit var valeriaFrase: TextView
    private lateinit var weatherView: TextView
    @Volatile private var lastWeather: Greeting.Weather? = null
    /** Calle/barrio/ciudad más reciente (para abrir a Valeria sin esperar internet). */
    @Volatile private var lastPlace: PlaceInfo? = null
    /** Ruta activa, para que Valeria sepa cuánto falta. */
    @Volatile private var routeInfo: JSONObject? = null

    // GPS
    private var locationManager: LocationManager? = null
    private var lastLoc: Location? = null
    private var tripMeters = 0.0
    private val speedWarning = SpeedWarning()

    // Música
    private var sessionManager: MediaSessionManager? = null
    private var controller: MediaController? = null
    private val listenerComponent by lazy { ComponentName(this, MediaListenerService::class.java) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("donpinol", MODE_PRIVATE)
        configureMapStorage()
        setContentView(R.layout.activity_main)
        tripMeters = prefs.getFloat("trip_m", 0f).toDouble()

        gauge = findViewById(R.id.gauge)
        heading = findViewById(R.id.heading)
        trip = findViewById(R.id.trip)
        date = findViewById(R.id.date)
        clock = findViewById(R.id.clock)
        wifi = findViewById(R.id.wifi)
        bt = findViewById(R.id.bt)
        title = findViewById(R.id.title)
        artist = findViewById(R.id.artist)
        source = findViewById(R.id.source)
        cover = findViewById(R.id.cover)
        progress = findViewById(R.id.progress)
        btnPlay = findViewById(R.id.btnPlay)

        val logo = SpannableString("DONPINOL CAR")
        @Suppress("DEPRECATION")
        val orange = resources.getColor(R.color.orange)
        logo.setSpan(ForegroundColorSpan(orange), 9, 12, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        findViewById<TextView>(R.id.logo).text = logo

        voz = CarVoice(this)
        setupMap()
        setupValeria()
        setupButtons()
        showTrip()
        gauge.setSpeed(0f)
        HomeKeeper.startService(this)
        // Primero, que Android la deje como pantalla de inicio (asi no aparece el launcher del fabricante).
        if (!HomeKeeper.askDefaultHomeOnce(this)) HomeKeeper.askOverlayOnce(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        headingAnim?.cancel()
        RutaReceptor.listener = null
        voz.release()
        valeriaExec.shutdownNow()
        map.onDetach()
    }

    /**
     * Barra de estado de la radio oculta (así no se ve la hora dos veces). Aparece solo si se desliza
     * el dedo desde arriba, como en el celular, y se vuelve a ocultar sola. La barra de abajo no se toca.
     */
    private fun hideStatusBar() {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                window.insetsController?.let {
                    it.hide(android.view.WindowInsets.Type.statusBars())
                    it.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            } else {
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            }
        } catch (_: Exception) {}
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideStatusBar()
    }

    override fun onResume() {
        super.onResume()
        hideStatusBar()
        map.onResume()
        ui.removeCallbacks(clockTick)
        ui.post(clockTick)
        updateStatusIcons()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(ConnectivityManager.CONNECTIVITY_ACTION)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(tick, filter, RECEIVER_EXPORTED)
        else registerReceiver(tick, filter)
        startGps()
        if (isOnline()) Thread { try { weatherNow() } catch (_: Exception) {} }.start()
        startMedia()
        ui.post(progressTick)
        valeriaOut = false
        renderValeria()
        takePendingRoute()
        maybeGreet()
    }

    override fun onPause() {
        super.onPause()
        map.onPause()
        try { unregisterReceiver(tick) } catch (_: Exception) {}
        // Con Valeria abierta encima, el GPS sigue: ella sabe dónde van y la ruta sigue diciendo las vueltas.
        if (!valeriaOut) stopGps()
        stopMedia()
        ui.removeCallbacks(progressTick)
        ui.removeCallbacks(clockTick)
        prefs.edit().putFloat("trip_m", tripMeters.toFloat()).apply()
    }

    @Deprecated("Launcher: el botón Atrás no hace nada en la pantalla principal")
    override fun onBackPressed() {
        // Pantalla principal: no salir. Si el mapa está en pantalla completa, Atrás lo achica.
        if (mapFull) setMapFull(false)
    }

    private var mapFull = false

    /** Mapa en toda la pantalla: se ocultan la barra de arriba, la velocidad, Valeria/música y los accesos de abajo. */
    private var copyright: CopyrightOverlay? = null

    /** Medidas originales del mapa para volver del modo pantalla completa tal como estaba. */
    private class MapLayoutBackup(
        val rootPad: IntArray, val rootWeightSum: Float, val rowLp: android.widget.LinearLayout.LayoutParams,
        val panelBg: android.graphics.drawable.Drawable?, val panelPad: IntArray,
        val frameLp: android.widget.LinearLayout.LayoutParams, val frameBg: android.graphics.drawable.Drawable?,
        val btnRowLp: android.view.ViewGroup.LayoutParams, val btnRowIndex: Int,
        val controlsLp: android.widget.FrameLayout.LayoutParams, val controlChildLps: List<android.view.ViewGroup.LayoutParams>
    )
    private var mapBackup: MapLayoutBackup? = null

    /**
     * Mapa en toda la pantalla del carro, de borde a borde: se oculta todo lo demás y los botones
     * (Casa, Trabajo, Abrir mapa, salir, centrar, +, −, brillo) quedan en una fila abajo, encima del mapa.
     */
    private fun setMapFull(full: Boolean) {
        if (full == mapFull) return
        mapFull = full
        val d = resources.displayMetrics.density
        val dp = { x: Int -> (x * d).toInt() }
        val mainRow = findViewById<android.widget.LinearLayout>(R.id.mainRow)
        val root = mainRow.parent as android.widget.LinearLayout
        val panel = findViewById<android.widget.LinearLayout>(R.id.mapPanel)
        val frame = findViewById<android.widget.FrameLayout>(R.id.mapFrame)
        val btnRow = findViewById<android.widget.LinearLayout>(R.id.mapBtnRow)
        val controls = findViewById<android.widget.LinearLayout>(R.id.mapControls)
        val v = if (full) View.GONE else View.VISIBLE
        for (id in intArrayOf(R.id.header, R.id.speedCard, R.id.rightColumn, R.id.dock, R.id.mapTitle)) findViewById<View>(id)?.visibility = v

        if (full) {
            val b = MapLayoutBackup(
                intArrayOf(root.paddingLeft, root.paddingTop, root.paddingRight, root.paddingBottom), root.weightSum,
                android.widget.LinearLayout.LayoutParams(mainRow.layoutParams as android.widget.LinearLayout.LayoutParams),
                panel.background, intArrayOf(panel.paddingLeft, panel.paddingTop, panel.paddingRight, panel.paddingBottom),
                android.widget.LinearLayout.LayoutParams(frame.layoutParams as android.widget.LinearLayout.LayoutParams), frame.background,
                btnRow.layoutParams, panel.indexOfChild(btnRow),
                android.widget.FrameLayout.LayoutParams(controls.layoutParams as android.widget.FrameLayout.LayoutParams),
                (0 until controls.childCount).map { controls.getChildAt(it).layoutParams }
            )
            mapBackup = b
            root.setPadding(0, 0, 0, 0)
            root.weightSum = 0f   // sin header ni barra de abajo, la fila del mapa ocupa todo el alto
            (mainRow.layoutParams as android.widget.LinearLayout.LayoutParams).apply { topMargin = 0; bottomMargin = 0 }
            mainRow.requestLayout()
            panel.background = null
            panel.setPadding(0, 0, 0, 0)
            panel.clipToOutline = false
            (frame.layoutParams as android.widget.LinearLayout.LayoutParams).apply { topMargin = 0; bottomMargin = 0 }
            frame.background = null
            frame.clipToOutline = false
            map.clipToOutline = false
            // Casa / Trabajo / Abrir mapa: abajo a la izquierda, flotando sobre el mapa.
            panel.removeView(btnRow)
            frame.addView(btnRow, android.widget.FrameLayout.LayoutParams(
                (resources.displayMetrics.widthPixels * 0.5f).toInt(), dp(48),
                android.view.Gravity.BOTTOM or android.view.Gravity.START).apply { setMargins(dp(10), 0, 0, dp(10)) })
            // Salir, centrar, +, −, brillo: en fila, abajo a la derecha.
            controls.orientation = android.widget.LinearLayout.HORIZONTAL
            controls.layoutParams = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT, android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.BOTTOM or android.view.Gravity.END).apply { setMargins(0, 0, dp(10), dp(14)) }
            for (i in 0 until controls.childCount) {
                controls.getChildAt(i).layoutParams = android.widget.LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginStart = if (i == 0) 0 else dp(8) }
            }
            // El aviso de OpenStreetMap pasa arriba para que los botones no lo tapen.
            copyright?.setAlignBottom(false)
        } else {
            val b = mapBackup ?: return
            root.setPadding(b.rootPad[0], b.rootPad[1], b.rootPad[2], b.rootPad[3])
            root.weightSum = b.rootWeightSum
            mainRow.layoutParams = b.rowLp
            panel.background = b.panelBg
            panel.setPadding(b.panelPad[0], b.panelPad[1], b.panelPad[2], b.panelPad[3])
            panel.clipToOutline = true
            frame.layoutParams = b.frameLp
            frame.background = b.frameBg
            frame.clipToOutline = true
            map.clipToOutline = true
            frame.removeView(btnRow)
            panel.addView(btnRow, b.btnRowIndex.coerceAtMost(panel.childCount), b.btnRowLp)
            controls.orientation = android.widget.LinearLayout.VERTICAL
            controls.layoutParams = b.controlsLp
            for (i in 0 until controls.childCount) b.controlChildLps.getOrNull(i)?.let { controls.getChildAt(i).layoutParams = it }
            copyright?.setAlignBottom(true)
        }
        findViewById<android.widget.ImageButton>(R.id.mapExpand)?.apply {
            setImageResource(if (full) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen)
            contentDescription = if (full) "Volver al tamaño normal" else "Mapa en pantalla completa"
        }
        map.post { map.invalidate() }
    }


    // ---------------------------------------------------------------- Mapa (OpenStreetMap)

    private fun configureMapStorage() {
        // Los mosaicos se guardan en la memoria de la app: lo que ya viste se ve sin internet.
        val base = File(filesDir, "osmdroid")
        Configuration.getInstance().apply {
            userAgentValue = "DonPinolCar/" + BuildConfig.VERSION_NAME
            osmdroidBasePath = base
            osmdroidTileCache = File(base, "tiles")
            tileFileSystemCacheMaxBytes = 250L * 1024 * 1024
            tileFileSystemCacheTrimBytes = 200L * 1024 * 1024
        }
    }

    private fun setupMap() {
        map = findViewById(R.id.map)
        mapStatus = findViewById(R.id.mapStatus)
        weatherView = findViewById(R.id.weather)
        map.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(v: View, o: android.graphics.Outline) {
                o.setRoundRect(0, 0, v.width, v.height, 16f * resources.displayMetrics.density)
            }
        }
        map.clipToOutline = true
        findViewById<View>(R.id.mapExpand).setOnClickListener { setMapFull(!mapFull) }
        // Un toque corto en el mapa (sin arrastrar) lo pone en pantalla completa; arrastrar sigue moviéndolo.
        map.overlays.add(org.osmdroid.views.overlay.MapEventsOverlay(object : org.osmdroid.events.MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                if (!mapFull) { setMapFull(true); return true }
                return false
            }
            override fun longPressHelper(p: GeoPoint?): Boolean = false
        }))
        findViewById<View>(R.id.mapZoomIn).setOnClickListener { map.controller.zoomIn() }
        findViewById<View>(R.id.mapZoomOut).setOnClickListener { map.controller.zoomOut() }
        findViewById<View>(R.id.mapRecenter).setOnClickListener {
            following = true
            renderFollowButton()
            lastLoc?.let { map.controller.setZoom(17.0); map.controller.animateTo(GeoPoint(it.latitude, it.longitude)) }
        }
        mapBrightness = prefs.getInt("map_brightness", 1).coerceIn(0, 3)
        applyMapBrightness(mapBrightness)
        findViewById<View>(R.id.mapBright).setOnClickListener {
            mapBrightness = (mapBrightness + 1) % 4
            prefs.edit().putInt("map_brightness", mapBrightness).apply()
            applyMapBrightness(mapBrightness)
            android.widget.Toast.makeText(this, "Brillo del mapa: " + brightNames[mapBrightness], android.widget.Toast.LENGTH_SHORT).show()
        }
        // Si mueves o haces zoom con los dedos, el mapa deja de seguirte hasta que toques centrar.
        map.setOnTouchListener { _, ev ->
            if (ev.actionMasked == android.view.MotionEvent.ACTION_MOVE && following) { following = false; renderFollowButton() }
            false
        }
        renderFollowButton()
        mapStatus.setOnClickListener { if (routeDest != null) clearRoute() }
        map.setTileSource(TileSourceFactory.MAPNIK)
        map.setMultiTouchControls(true)
        map.zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        map.minZoomLevel = 5.0
        map.maxZoomLevel = 19.0
        map.isTilesScaledToDpi = true
        map.controller.setZoom(15.0)
        // Antes de tener GPS: León, Nicaragua.
        map.controller.setCenter(GeoPoint(12.4379, -86.8780))

        applyMapBrightness(mapBrightness)

        copyright = CopyrightOverlay(this)
        map.overlays.add(copyright)

        val d = resources.displayMetrics.density
        val dot = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(resources.getColor(R.color.orange))
            setStroke((2 * d).toInt(), 0xFFFFFFFF.toInt())
            setSize((20 * d).toInt(), (20 * d).toInt())
        }
        dotIcon = dot
        arrowIcon = HeadingArrowDrawable((38 * d).toInt(), resources.getColor(R.color.orange), 2 * d)
        carMarker = Marker(map).apply {
            icon = dot   // hasta tener un rumbo valido no se finge una direccion
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            setFlat(false)   // el icono no gira con el mapa: la flecha siempre apunta arriba en pantalla
            setInfoWindow(null)
            isEnabled = false
        }
        map.overlays.add(carMarker)
    }

    /**
     * Mapa orientado segun el rumbo (heading-up). La flecha apunta arriba en pantalla, asi que no hay
     * doble rotacion. Sin rumbo valido el mapa queda con el norte arriba y se muestra el punto, no la flecha.
     */
    private fun applyHeading(target: Float?) {
        if (target == null) {
            carMarker?.icon = dotIcon
            return
        }
        carMarker?.icon = arrowIcon
        val from = shownHeading
        if (from == null) { setMapHeading(target); return }
        val delta = HeadingLogic.delta(from, target)
        if (kotlin.math.abs(delta) < 0.5f) return
        headingAnim?.cancel()
        headingAnim = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 600L
            addUpdateListener { setMapHeading(HeadingLogic.normalize(from + delta * it.animatedFraction)) }
            start()
        }
    }

    private fun setMapHeading(deg: Float) {
        shownHeading = deg
        map.mapOrientation = -deg
        map.invalidate()
    }

    private val brightNames = arrayOf("Oscuro", "Medio", "Claro", "Máximo")
    private var mapBrightness = 1
    private var following = true

    /** Mapa oscuro turquesa con 4 niveles de claridad (se recuerda el último). */
    private fun applyMapBrightness(level: Int) {
        val g = floatArrayOf(1.0f, 1.7f, 2.4f, 3.2f)[level.coerceIn(0, 3)]
        val off = floatArrayOf(0f, 0f, 18f, 40f)[level.coerceIn(0, 3)]
        val m = ColorMatrix(floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f))
        m.postConcat(ColorMatrix(floatArrayOf(
            0.30f * g, 0f, 0f, 0f, off,
            0f, 0.80f * g, 0f, 0f, off,
            0f, 0f, 0.78f * g, 0f, off,
            0f, 0f, 0f, 1f, 0f)))
        map.overlayManager.tilesOverlay.setColorFilter(ColorMatrixColorFilter(m))
        map.invalidate()
    }

    private fun renderFollowButton() {
        findViewById<android.widget.ImageButton>(R.id.mapRecenter)
            .setColorFilter(if (following) 0xFF2FE0D0.toInt() else 0xFFFF9B32.toInt())
    }

    private fun showPositionOnMap(loc: Location) {
        val gp = GeoPoint(loc.latitude, loc.longitude)
        carMarker?.apply { position = gp; isEnabled = true }
        // Sigue tu posición mientras no muevas el mapa; el botón de centrar lo vuelve a seguir.
        if (!mapZoomed) { map.controller.setZoom(17.0); mapZoomed = true }
        if (following) map.controller.setCenter(gp)
        map.invalidate()
    }

    // ---- Estado del GPS sobre el mapa (nunca se finge una ubicación) ----
    private var lastFixAt = 0L
    private val gpsHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val gpsWatch = object : Runnable {
        override fun run() {
            val now = android.os.SystemClock.elapsedRealtime()
            val lm = locationManager
            val provider = try { lm?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true } catch (_: Exception) { false }
            val perm = Build.VERSION.SDK_INT < 23 ||
                checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val age = if (lastFixAt == 0L) Long.MAX_VALUE else now - lastFixAt
            val msg = when {
                !perm -> "GPS no disponible · falta permiso de ubicación"
                !provider -> "GPS no disponible · activa la ubicación"
                age > 5000L -> "Buscando señal GPS…"
                else -> null
            }
            val note = routeNote
            // Con GPS fresco pero sin rumbo valido todavia: se dice, no se inventa una direccion.
            val noHeading = msg == null && note == null &&
                headingTracker.state(now) == HeadingTracker.State.NONE
            mapStatus.visibility = if (msg == null && note == null && !noHeading) View.GONE else View.VISIBLE
            if (noHeading) {
                mapStatus.text = "Sin rumbo todavía · el mapa queda con el norte arriba"
                mapStatus.setTextColor(0xFFFFC857.toInt())
            }
            if (msg != null) {
                mapStatus.text = msg
                mapStatus.setTextColor(0xFFFFC857.toInt())
                gauge.noSignal = true
                if (age > 10000L) { carMarker?.isEnabled = false; map.invalidate() }
            } else if (note != null) {
                mapStatus.text = note
                mapStatus.setTextColor(0xFF2FE0D0.toInt())
            }
            gpsHandler.postDelayed(this, 2000L)
        }
    }

    // ---------------------------------------------------------------- Llamadas por voz

    private var pendingCall: Contact? = null

    private fun contacts(): List<Contact> = ContactBook.parse(prefs.getString("contactos", null))
    private fun saveContacts(list: List<Contact>) { prefs.edit().putString("contactos", ContactBook.serialize(list)).apply() }

    // ---------------------------------------------------------------- Lugares guardados

    private fun places(): List<SavedPlace> = PlaceBook.parse(prefs.getString("lugares", null))
    private fun savePlaces(list: List<SavedPlace>) { prefs.edit().putString("lugares", PlaceBook.serialize(list)).apply() }

    /** Posición reciente y precisa, o null si el GPS no es de fiar ahora mismo. */
    private fun freshLocation(): Location? {
        val l = lastLoc ?: return null
        val age = android.os.SystemClock.elapsedRealtime() - lastFixAt
        return if (age <= 15000L) l else null
    }

    /** "Guárdame esta ubicación como la casa de Dania". Casa y Trabajo actualizan los botones. */
    private fun saveHere(spoken: String) {
        val l = freshLocation()
        if (l == null) { routeProblem("No pude guardar «$spoken»: sin señal GPS en este momento"); return }
        val coords = RouteLogic.coordsText(l.latitude, l.longitude)
        when (PlaceBook.fixedPlace(spoken)) {
            PlaceBook.Fixed.HOME -> prefs.edit().putString("addr_home", coords).apply()
            PlaceBook.Fixed.WORK -> prefs.edit().putString("addr_work", coords).apply()
            null -> savePlaces(PlaceBook.upsert(places(), SavedPlace(spoken, l.latitude, l.longitude)))
        }
        setRouteNote("Guardé «$spoken» aquí", 6000L)
        AppLauncher.toast(this, "Guardé «$spoken» en tu ubicación actual")
    }

    /** "Llévame a la casa de Dania": ruta en el mapa a un lugar guardado. */
    private fun goToSaved(spoken: String) {
        when (PlaceBook.fixedPlace(spoken)) {
            PlaceBook.Fixed.HOME -> { routeToPlace(false); return }
            PlaceBook.Fixed.WORK -> { routeToPlace(true); return }
            null -> {}
        }
        val p = PlaceBook.find(places(), spoken)
        if (p == null) { routeProblem("No tengo guardado «$spoken». Mantén presionado Abrir mapa para ver tus lugares."); return }
        routeToAddress(p.name, RouteLogic.coordsText(p.lat, p.lon))
    }

    private fun showPlaces() {
        val list = places()
        val b = AlertDialog.Builder(this)
            .setTitle("Lugares guardados")
            .setNeutralButton("Guardar aquí") { _, _ -> askPlaceName() }
            .setNegativeButton("Cerrar", null)
        if (list.isEmpty()) b.setMessage("Toca «Guardar aquí» estando en el lugar. Después le puedes decir a Valeria «llévame a…» con ese nombre.")
        else b.setItems(list.map { it.name }.toTypedArray()) { _, i -> routeToAddress(list[i].name, RouteLogic.coordsText(list[i].lat, list[i].lon)) }
        val dlg = b.show()
        dlg.listView?.setOnItemLongClickListener { _, _, i, _ ->
            AlertDialog.Builder(this).setTitle("¿Quitar «${list[i].name}»?")
                .setPositiveButton("Quitar") { _, _ -> savePlaces(list.filterIndexed { j, _ -> j != i }); dlg.dismiss(); showPlaces() }
                .setNegativeButton("No", null).show()
            true
        }
    }

    private fun askPlaceName() {
        val input = EditText(this).apply { hint = "Nombre del lugar (casa de Dania…)"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES }
        AlertDialog.Builder(this).setTitle("Guardar este lugar").setView(input)
            .setPositiveButton("Guardar") { _, _ ->
                val n = ContactBook.sanitizeSpoken(input.text.toString())
                if (n.isEmpty()) AppLauncher.toast(this, "Escribe un nombre") else saveHere(n)
            }
            .setNegativeButton("Cancelar", null).show()
    }

    private fun placeCall(c: Contact) {
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            pendingCall = c
            requestPermissions(arrayOf(Manifest.permission.CALL_PHONE), REQ_CALL)
            return
        }
        dial(c, true)
    }

    /** Marca directo si se puede; si la radio no lo permite, deja el número listo en el marcador. */
    private fun dial(c: Contact, canCall: Boolean) {
        val uri = android.net.Uri.parse("tel:" + android.net.Uri.encode(c.number))
        AppLauncher.toast(this, "Llamando a ${c.name}…")
        if (canCall && AppLauncher.start(this, Intent(Intent.ACTION_CALL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) return
        if (AppLauncher.start(this, Intent(Intent.ACTION_DIAL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) {
            AppLauncher.toast(this, "Esta radio no marca sola: toca llamar en el teléfono")
            return
        }
        AppLauncher.toast(this, "No encontré cómo marcar en esta radio")
    }

    private fun showContacts() {
        val list = contacts()
        val labels = list.map { it.name + "  ·  " + it.number }.toTypedArray()
        val b = AlertDialog.Builder(this)
            .setTitle("Contactos")
            .setNeutralButton("Agregar") { _, _ -> addContact() }
            .setNegativeButton("Cerrar", null)
        if (list.isEmpty()) b.setMessage("Aquí guardas a quién llamar rápido desde la radio. Toca «Agregar».")
        else b.setItems(labels) { _, i -> placeCall(list[i]) }
        val dlg = b.show()
        // Mantén presionado un contacto para quitarlo.
        dlg.listView?.setOnItemLongClickListener { _, _, i, _ ->
            AlertDialog.Builder(this).setTitle("¿Quitar a ${list[i].name}?")
                .setPositiveButton("Quitar") { _, _ -> saveContacts(list.filterIndexed { j, _ -> j != i }); dlg.dismiss(); showContacts() }
                .setNegativeButton("No", null).show()
            true
        }
    }

    private fun addContact() {
        val d = resources.displayMetrics.density
        val name = EditText(this).apply { hint = "Nombre (como lo dirás: mamá, jefe…)"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS }
        val num = EditText(this).apply { hint = "Número"; inputType = InputType.TYPE_CLASS_PHONE }
        val box = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding((20 * d).toInt(), (8 * d).toInt(), (20 * d).toInt(), 0)
            addView(name); addView(num)
        }
        AlertDialog.Builder(this).setTitle("Agregar contacto").setView(box)
            .setPositiveButton("Guardar") { _, _ ->
                val n = name.text.toString().trim()
                val number = ContactBook.cleanNumber(num.text.toString())
                if (n.isEmpty() || number == null) AppLauncher.toast(this, "Escribe el nombre y un número válido")
                else {
                    saveContacts(contacts().filter { ContactBook.normalize(it.name) != ContactBook.normalize(n) } + Contact(n, number))
                    AppLauncher.toast(this, "Guardé a $n")
                }
            }
            .setNegativeButton("Cancelar", null).show()
    }

    // ---------------------------------------------------------------- Ruta dentro del mapa

    private var routeLine: Polyline? = null
    private var destMarker: Marker? = null
    private var routeNote: String? = null
    private var routeDest: GeoPoint? = null
    private var routeName = ""
    private var routeSeq = 0
    private var routePts: List<Pair<Double, Double>> = emptyList()
    private val offRoute = OffRouteTracker()
    private var routeResult: RouteResult? = null
    private var navAlongM = 0.0
    private val navVoice = NavVoice()
    private var rerouting = false
    private val routeExec = java.util.concurrent.Executors.newSingleThreadExecutor()

    private fun setRouteNote(text: String?, clearAfterMs: Long = 0L) {
        routeNote = text
        if (text != null && clearAfterMs > 0) gpsHandler.postDelayed({ if (routeNote == text) { routeNote = null; refreshStatusNow() } }, clearAfterMs)
        refreshStatusNow()
    }

    private fun refreshStatusNow() { gpsHandler.removeCallbacks(gpsWatch); gpsWatch.run() }

    private fun routeProblem(text: String) {
        setRouteNote(text, 9000L)
        AppLauncher.toast(this, text)
    }

    /** Casa/Trabajo: calcula el camino por calles y lo dibuja en este mismo mapa (sin abrir otra app). */
    private fun routeToPlace(work: Boolean) {
        val name = if (work) "Trabajo" else "Casa"
        routeToAddress(name, prefs.getString(if (work) "addr_work" else "addr_home", null)?.trim())
    }

    private fun routeToAddress(name: String, addr: String?) {
        if (addr.isNullOrBlank()) { routeProblem("Falta la dirección de $name"); return }
        val from = lastLoc
        if (from == null) { routeProblem("Sin señal GPS todavía: no puedo trazar la ruta"); return }
        val seq = ++routeSeq
        setRouteNote("Calculando ruta a $name…")
        routeExec.execute {
            try {
                val dest = cachedOrGeocode(addr, from)
                val r = RouteLogic.route(from.latitude, from.longitude, dest.first, dest.second)
                runOnUiThread { if (!isFinishing && seq == routeSeq) showRoute(name, GeoPoint(dest.first, dest.second), r, true) }
            } catch (e: RouteException) {
                runOnUiThread { if (!isFinishing && seq == routeSeq) routeProblem(RouteLogic.messageFor(e)) }
            } catch (e: Exception) {
                runOnUiThread { if (!isFinishing && seq == routeSeq) routeProblem("No pude trazar la ruta") }
            }
        }
    }

    /** La dirección ya buscada se recuerda: la próxima vez no hace falta internet para ubicarla. */
    private fun cachedOrGeocode(addr: String, near: Location): Pair<Double, Double> {
        RouteLogic.parseCoords(addr)?.let { return it }
        val key = "geo_" + addr.lowercase().hashCode()
        prefs.getString(key, null)?.let { c -> RouteLogic.parseCoords(c)?.let { return it } }
        val g = RouteLogic.geocode(addr, near.latitude, near.longitude)
        prefs.edit().putString(key, RouteLogic.coordsText(g.first, g.second)).apply()
        return g
    }

    private fun showRoute(name: String, dest: GeoPoint, r: RouteResult, zoomToRoute: Boolean) {
        removeRouteOverlays()
        val d = resources.displayMetrics.density
        val geo = r.points.map { GeoPoint(it.first, it.second) }
        val line = Polyline(map).apply {
            setPoints(geo)
            outlinePaint.color = 0xFF2FE0D0.toInt()
            outlinePaint.strokeWidth = 6f * d
            outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
            outlinePaint.strokeJoin = android.graphics.Paint.Join.ROUND
        }
        val pin = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0xFFFFC857.toInt())
            setStroke((3 * d).toInt(), 0xFF0B1316.toInt())
            setSize((22 * d).toInt(), (22 * d).toInt())
        }
        val marker = Marker(map).apply {
            icon = pin
            position = dest
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            setInfoWindow(null)
        }
        // Debajo del punto del carro, para que tu posición siempre se vea encima.
        val at = map.overlays.indexOf(carMarker).let { if (it < 0) map.overlays.size else it }
        map.overlays.add(at, line)
        map.overlays.add(at + 1, marker)
        routeLine = line; destMarker = marker; routeDest = dest; routeName = name; routePts = r.points
        routeResult = r; navAlongM = 0.0; navVoice.reset()
        offRoute.reset(android.os.SystemClock.elapsedRealtime())
        if (zoomToRoute) {
            following = false
            renderFollowButton()
            map.zoomToBoundingBox(BoundingBox.fromGeoPoints(geo), true, (48 * d).toInt())
        }
        map.invalidate()
        setRouteNote("$name · ${RouteLogic.summary(r.meters, r.seconds)}  ✕")
        lastFix?.let { updateNavigation(it.lat, it.lon) }
    }

    /**
     * Siguiente maniobra, distancia restante y hora de llegada ESTIMADA (velocidad media de la ruta; sin tráfico
     * en tiempo real), y avisos de voz locales (sin OpenAI) a ~300 m y ~60 m de cada maniobra.
     */
    private fun updateNavigation(lat: Double, lon: Double) {
        val r = routeResult ?: return
        val p = NavGuide.progress(lat, lon, r, navAlongM) ?: return
        navAlongM = NavGuide.alongMeters(lat, lon, r, navAlongM)
        val eta = SimpleDateFormat("h:mm a", Locale("es")).format(Date(System.currentTimeMillis() + (p.remainingS * 1000).toLong()))
        setRouteNote("➤ ${p.nextText} · ${NavGuide.distanceText(p.metersToManeuver)}\n" +
            "$routeName · ${RouteLogic.summary(p.remainingM, p.remainingS)} · llegada ~$eta  ✕")
        navVoice.next(p.stepIndex, p.metersToManeuver, p.nextText, p.stepIndex >= r.steps.size - 2)?.let { voz.say(it) }
        routeInfo = JSONObject().put("destino", routeName).put("falta", RouteLogic.summary(p.remainingM, p.remainingS))
            .put("llegada", eta).put("siguiente", "${p.nextText} en ${NavGuide.distanceText(p.metersToManeuver)}")
    }

    /** Te saliste del camino: se calcula uno nuevo desde donde estás hasta el mismo destino (el mapa no se mueve). */
    private fun rerouteFrom(from: Location) {
        val dest = routeDest ?: return
        if (rerouting) return
        rerouting = true
        val seq = ++routeSeq
        val name = routeName
        setRouteNote("Recalculando ruta a $name…")
        voz.say("Recalculando la ruta")
        routeExec.execute {
            try {
                val r = RouteLogic.route(from.latitude, from.longitude, dest.latitude, dest.longitude)
                runOnUiThread {
                    rerouting = false
                    if (!isFinishing && seq == routeSeq) showRoute(name, dest, r, false)
                }
            } catch (e: Exception) {
                val msg = if (e is RouteException) RouteLogic.messageFor(e) else "No pude recalcular la ruta"
                runOnUiThread {
                    rerouting = false
                    // Se conserva la ruta anterior; se vuelve a intentar en unos segundos.
                    if (!isFinishing && seq == routeSeq) setRouteNote("$name · $msg", 6000L)
                }
            }
        }
    }

    private fun removeRouteOverlays() {
        routeLine?.let { map.overlays.remove(it) }
        destMarker?.let { map.overlays.remove(it) }
        routeLine = null; destMarker = null; routePts = emptyList()
    }

    /** Quita la ruta (al tocar el aviso del mapa o al llegar). */
    private fun clearRoute() {
        routeSeq++
        rerouting = false
        removeRouteOverlays()
        routeDest = null
        routeResult = null; navAlongM = 0.0; navVoice.reset()
        routeInfo = null
        setRouteNote(null)
        map.invalidate()
    }

    // ---------------------------------------------------------------- Valeria (app aparte, 21 dic 2026)

    /** Valeria quedó abierta encima del launcher (llamada o chat): el GPS sigue y se le manda dónde van. */
    private var valeriaOut = false
    private var valeriaInstalled = false
    private var valeriaPhotoSet = false
    private var lastMoving: Boolean? = null
    private var lastValeriaSend = 0L
    private val valeriaExec = java.util.concurrent.Executors.newSingleThreadExecutor()

    private fun setupValeria() {
        valeriaFoto = findViewById(R.id.valeriaFoto)
        valeriaChip = findViewById(R.id.valeriaChip)
        valeriaNota = findViewById(R.id.valeriaNota)
        valeriaFrase = findViewById(R.id.valeriaFrase)
        findViewById<View>(R.id.btnHablar).setOnClickListener { openValeria("voz") }
        findViewById<View>(R.id.btnVideo).setOnClickListener { openValeria("video") }
        // Tocar su foto o el panel abre su chat.
        findViewById<View>(R.id.valeriaPanel).setOnClickListener { openValeria(null) }
        valeriaFoto.setOnClickListener { openValeria(null) }
        // «Valeria, llévame a casa»: ella pide la ruta y se dibuja en este mapa.
        RutaReceptor.listener = { d -> runOnUiThread { if (!isFinishing) routeFromValeria(d) } }
        renderValeria()
    }

    /** Velocidad reciente (menos de 15 s) o null si no se sabe. */
    private fun currentKmh(): Float? {
        val f = lastFix ?: return null
        return if (android.os.SystemClock.elapsedRealtime() - f.atElapsedMs <= 15_000L) f.speedKmh else null
    }

    private fun renderValeria() {
        if (!::valeriaChip.isInitialized) return
        valeriaInstalled = ValeriaLink.installed(this)
        val moving = !ValeriaLink.videoAllowed(currentKmh())
        lastMoving = moving
        valeriaFoto.ready = valeriaInstalled
        // Su foto oficial es el ícono de su app (así la foto no viaja en este repositorio público).
        if (valeriaInstalled && !valeriaPhotoSet) {
            try { valeriaFoto.setImageDrawable(packageManager.getApplicationIcon(ValeriaLink.PKG)); valeriaPhotoSet = true } catch (_: Exception) {}
        }
        val (label, color) = when {
            !valeriaInstalled -> "No está instalada" to 0xFF8FA0BA.toInt()
            moving -> "En marcha: solo voz" to 0xFFFFC857.toInt()
            else -> "Lista para hablar" to 0xFF2FE0D0.toInt()
        }
        valeriaChip.text = label
        valeriaChip.setTextColor(color)
        val d = resources.displayMetrics.density
        valeriaChip.background = GradientDrawable().apply {
            cornerRadius = 14 * d
            setColor(0xCC12181B.toInt())
            setStroke((1.5f * d).toInt(), color)
        }
        valeriaNota.text = when {
            !valeriaInstalled -> "Instálala desde tu Drive, carpeta Valeria Avatar"
            moving -> "La videollamada abre con el carro parado"
            else -> "Toca Hablar para conversar"
        }
        val videoOk = valeriaInstalled && !moving
        findViewById<View>(R.id.btnVideo).alpha = if (videoOk) 1f else 0.45f
        findViewById<View>(R.id.btnHablar).alpha = if (valeriaInstalled) 1f else 0.55f
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        valeriaFrase.text = when {
            h < 5 -> "«¿Todavía despierto, Pinolito? Manejá con cuidado.»"
            h < 12 -> "«Buenos días, Pinolito. ¿A dónde vamos?»"
            h < 18 -> "«¿A dónde vamos hoy, Pinolito?»"
            else -> "«Buenas noches, Pinolito. ¿Te llevo a la casa?»"
        }
    }

    /** accion: "voz", "video" o null (su chat). La videollamada solo con el carro parado. */
    private fun openValeria(accion: String?) {
        if (!ValeriaLink.installed(this)) {
            AlertDialog.Builder(this)
                .setTitle("Valeria no está en la radio")
                .setMessage("Instálala desde tu Drive (DonPinol › Valeria Avatar), la misma de tu teléfono. La primera vez pon tu clave de Gemini en su engranaje. Después toca Hablar.")
                .setPositiveButton("Entendido", null)
                .show()
            renderValeria()
            return
        }
        var a = accion
        if (a == "video" && !ValeriaLink.videoAllowed(currentKmh())) {
            AppLauncher.toast(this, "La videollamada abre con el carro parado. Te abro la llamada de voz.")
            a = "voz"
        }
        val datos = try { valeriaDatos(lookup = false) } catch (_: Exception) { null }
        valeriaOut = ValeriaLink.open(this, a, datos)
        if (!valeriaOut) AppLauncher.toast(this, "No pude abrir a Valeria")
        else { lastValeriaSend = 0L; sendValeriaSoon() }
    }

    /** Lo que Valeria sabe del carro: texto de la calle, velocidad, rumbo, ruta y lugares guardados. */
    private fun valeriaDatos(lookup: Boolean): JSONObject {
        val g = gpsContext(lookup)
        val o = JSONObject().put("ubicacion_estado", g.optString("ubicacion_estado"))
        for (k in listOf("motivo", "calle", "barrio", "ciudad", "rumbo")) g.optString(k).takeIf { it.isNotBlank() }?.let { o.put(k, it) }
        lastFix?.let { f ->
            if (android.os.SystemClock.elapsedRealtime() - f.atElapsedMs <= 30_000L) {
                f.speedKmh?.let { o.put("kmh", CarLogic.displayKmh(it / 3.6f, true).toDouble()) }
                // Solo para buscar lugares cerca (OpenStreetMap); al cerebro de Valeria no le llegan coordenadas.
                o.put("lat", f.lat).put("lon", f.lon)
            }
        }
        routeInfo?.let { o.put("ruta", it) }
        val lugares = JSONArray()
        if (!prefs.getString("addr_home", null).isNullOrBlank()) lugares.put("Casa")
        if (!prefs.getString("addr_work", null).isNullOrBlank()) lugares.put("Trabajo")
        places().forEach { lugares.put(it.name) }
        o.put("lugares", lugares)
        return o
    }

    /** Se manda en otro hilo (puede buscar la calle en internet). Más seguido con Valeria abierta. */
    private fun sendValeriaSoon() {
        if (!valeriaInstalled) return
        val now = android.os.SystemClock.elapsedRealtime()
        val every = if (valeriaOut) 15_000L else 60_000L
        if (lastValeriaSend != 0L && now - lastValeriaSend < every) return
        lastValeriaSend = now
        if (valeriaExec.isShutdown) return
        valeriaExec.execute { try { ValeriaLink.send(this, valeriaDatos(lookup = true)) } catch (_: Exception) {} }
    }

    /** Cada lectura de GPS: actualiza «en marcha / parado» en el panel y le pasa los datos a Valeria. */
    private fun onSpeedForValeria() {
        val moving = !ValeriaLink.videoAllowed(currentKmh())
        if (moving != lastMoving) {
            renderValeria()
            // Cambió: Valeria lo sabe ya (en marcha su videollamada se ve como llamada de voz).
            lastValeriaSend = 0L
        }
        sendValeriaSoon()
    }

    /** Ruta pedida por Valeria: casa, trabajo, un lugar guardado o una dirección. */
    private fun routeFromValeria(dest: String) {
        val d = dest.trim().removePrefix("la ").removePrefix("mi ").trim()
        if (d.isEmpty()) return
        when {
            PlaceBook.fixedPlace(d) != null -> goToSaved(d)
            PlaceBook.find(places(), d) != null -> goToSaved(d)
            else -> routeToAddress(d.replaceFirstChar { it.uppercase() }, d)
        }
        lastValeriaSend = 0L
    }

    /** Si Valeria pidió una ruta mientras la pantalla principal no estaba, se traza al volver (10 minutos). */
    private fun takePendingRoute() {
        val d = prefs.getString("ruta_pedida", null) ?: return
        val t = prefs.getLong("ruta_pedida_t", 0L)
        prefs.edit().remove("ruta_pedida").remove("ruta_pedida_t").apply()
        if (System.currentTimeMillis() - t <= RutaReceptor.VALID_MS) routeFromValeria(d)
    }

    /** Nombre con el que lo saluda (antes «roxy_name»; se conserva lo que ya tenía guardado). */
    private fun ownerName() = prefs.getString("roxy_name", "Pinol") ?: "Pinol"

    /**
     * Saludo al encender al estilo de Valeria (pedido de Pinol en el canal del carro, 21 dic 2026), con la voz de la radio:
     * sin internet, sin servidor y sin gasto. Una vez por encendido; usa el clima solo si ya se conoce.
     */
    private fun maybeGreet() {
        val now = android.os.SystemClock.elapsedRealtime()
        if (!SessionGate.shouldGreet(now, prefs.getLong("roxy_last_greet", -1L))) return
        prefs.edit().putLong("roxy_last_greet", now).apply()
        Thread {
            val w = lastWeather
            val cal = Calendar.getInstance(nicaragua).apply { timeInMillis = shownNow() }
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            val idx = ValeriaGreeting.pick(hour, (System.nanoTime() % 1000).toInt(), prefs.getInt("vale_greet_last", -1))
            prefs.edit().putInt("vale_greet_last", idx).apply()
            val text = ValeriaGreeting.build(ownerName(), hour, cal.get(Calendar.MINUTE), idx, w)
            runOnUiThread { if (!isFinishing) voz.say(text) }
        }.start()
    }

    /** Posicion reciente (menos de 10 min) o null. Nunca se inventa una ciudad por defecto. */
    private fun knownLocation(): Pair<Double, Double>? {
        val maxAgeMs = 10 * 60_000L
        lastFix?.let { if (android.os.SystemClock.elapsedRealtime() - it.atElapsedMs <= maxAgeMs) return Pair(it.lat, it.lon) }
        try {
            val lm = locationManager ?: getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            val l = lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            if (l != null && (android.os.SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos) / 1_000_000L <= maxAgeMs)
                return Pair(l.latitude, l.longitude)
        } catch (_: Exception) {}
        return null
    }

    /** Clima de los últimos 20 minutos, o uno nuevo. Se llama fuera del hilo principal. */
    private fun weatherNow(): Greeting.Weather? {
        val cached = lastWeather
        if (cached != null && System.currentTimeMillis() - cached.fetchedAtMillis < 20 * 60 * 1000) return cached
        val loc = knownLocation() ?: return null   // sin posicion reciente no hay clima (no se usa otra ciudad)
        val fresh = WeatherClient.fetch(loc.first, loc.second)
        if (fresh != null) {
            lastWeather = fresh
            runOnUiThread { weatherView.text = "${fresh.tempC} °C"; weatherView.visibility = View.VISIBLE }
        }
        return fresh
    }

    /** Lo que Valeria sabe de la posicion ahora (estado, hora de fijacion, precision, rumbo, velocidad, calle). */
    private fun gpsContext(lookup: Boolean = true): JSONObject {
        val now = android.os.SystemClock.elapsedRealtime()
        val fix = lastFix
        val perm = Build.VERSION.SDK_INT < 23 ||
            checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val provider = try { locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true } catch (_: Exception) { false }
        // Direccion solo si la lectura es fresca y precisa; consulta bajo demanda con cache (no por cada fijacion).
        val place = if (fix != null && perm && provider && now - fix.atElapsedMs <= GpsContext.FRESH_MS &&
            (fix.accuracyM ?: Float.MAX_VALUE) <= GpsContext.OK_ACCURACY_M)
            (if (lookup) geocoder.lookup(fix.lat, fix.lon)?.also { lastPlace = it } ?: lastPlace else lastPlace) else null
        val m = GpsContext.fields(fix, perm, provider, headingTracker.heading, headingTracker.state(now), place, now)
        val o = JSONObject()
        for ((k, v) in m) o.put(k, v)
        return o
    }

    // ---------------------------------------------------------------- Botones

    private fun setupButtons() {
        findViewById<View>(R.id.btnOpenMap).setOnClickListener { AppLauncher.openMaps(this) }
        findViewById<View>(R.id.btnOpenMap).setOnLongClickListener { showPlaces(); true }
        findViewById<View>(R.id.dockMaps).setOnClickListener { AppLauncher.openMaps(this) }

        setupPlace(R.id.btnHome, "addr_home", "Casa")
        setupPlace(R.id.btnWork, "addr_work", "Trabajo")

        findViewById<View>(R.id.tripBox).setOnLongClickListener {
            AlertDialog.Builder(this)
                .setTitle("Reiniciar viaje")
                .setMessage("¿Poner el contador de kilómetros del viaje en cero?")
                .setPositiveButton("Reiniciar") { _, _ -> tripMeters = 0.0; showTrip() }
                .setNegativeButton("Cancelar", null)
                .show()
            true
        }

        findViewById<View>(R.id.dockMusic).setOnClickListener { openMusicApp() }
        findViewById<View>(R.id.musicCard).setOnClickListener {
            if (BuildConfig.MUSIC_ACCESS && !hasMediaAccess()) askMediaAccess() else openMusicApp()
        }
        findViewById<View>(R.id.dockRadio).setOnClickListener {
            val app = AppLauncher.findByLabel(this, "radio", "fm")
            if (app != null) AppLauncher.open(this, app) else AppLauncher.toast(this, "No encontré la app de radio FM")
        }
        findViewById<View>(R.id.dockPhone).setOnLongClickListener { showContacts(); true }
        findViewById<View>(R.id.dockPhone).setOnClickListener {
            val app = AppLauncher.findByLabel(this, "bluetooth", "teléfono", "telefono", "phone", "bt")
            if (app != null) AppLauncher.open(this, app)
            else if (!AppLauncher.start(this, Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)))
                AppLauncher.toast(this, "No encontré la app de teléfono")
        }
        findViewById<View>(R.id.dockApps).setOnClickListener {
            startActivity(Intent(this, AppsActivity::class.java))
        }
        findViewById<View>(R.id.dockSettings).setOnClickListener {
            AppLauncher.start(this, Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        findViewById<View>(R.id.btnPrev).setOnClickListener { controller?.transportControls?.skipToPrevious() ?: noMusic() }
        findViewById<View>(R.id.btnNext).setOnClickListener { controller?.transportControls?.skipToNext() ?: noMusic() }
        btnPlay.setOnClickListener {
            val c = controller ?: return@setOnClickListener noMusic()
            if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause()
            else c.transportControls.play()
        }
    }

    private fun noMusic() {
        when {
            !BuildConfig.MUSIC_ACCESS -> openMusicApp()
            !hasMediaAccess() -> askMediaAccess()
            else -> AppLauncher.toast(this, "No hay música sonando")
        }
    }

    private fun setupPlace(id: Int, key: String, name: String) {
        val v = findViewById<View>(id)
        v.setOnClickListener {
            val addr = prefs.getString(key, null)
            // La ruta se calcula y se dibuja en este mismo mapa; no se abre Google Maps ni otra app.
            if (addr.isNullOrBlank()) editPlace(key, name) else routeToPlace(key == "addr_work")
        }
        v.setOnLongClickListener { editPlace(key, name); true }
    }

    private fun editPlace(key: String, name: String) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS
            setText(prefs.getString(key, ""))
            hint = "Dirección o lugar"
        }
        AlertDialog.Builder(this)
            .setTitle("Dirección de $name")
            .setMessage("Escribe barrio y ciudad, o toca «Mi ubicación aquí» estando en ese lugar (lo más seguro). La ruta se dibuja en este mapa. Mantén presionado el botón para cambiarla.")
            .setView(input)
            .setPositiveButton("Guardar") { _, _ ->
                prefs.edit().putString(key, input.text.toString().trim()).apply()
            }
            .setNeutralButton("Mi ubicación aquí") { _, _ ->
                val l = lastLoc
                if (l == null) AppLauncher.toast(this, "Sin señal GPS todavía")
                else {
                    prefs.edit().putString(key, RouteLogic.coordsText(l.latitude, l.longitude)).apply()
                    AppLauncher.toast(this, "Guardé tu ubicación actual como $name")
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ---------------------------------------------------------------- Hora y estado

    private val tick = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            renderClock(); updateStatusIcons()
            // Llegó la señal: se completa lo que necesita internet, sin haber frenado lo demás.
            if (i.action == ConnectivityManager.CONNECTIVITY_ACTION && isOnline()) {
                if (lastWeather == null) Thread { try { weatherNow() } catch (_: Exception) {} }.start()
                map.invalidate()
            }
        }
    }

    /** Hora a mostrar: la del sistema, o la del GPS si la radio tiene el reloj corrido (sin internet). */
    private fun shownNow(): Long = ClockLogic.now(System.currentTimeMillis(), clockSkewMs)

    private fun renderClock() {
        val now = Date(shownNow())
        val top = SimpleDateFormat(if (android.text.format.DateFormat.is24HourFormat(this)) "HH:mm" else "h:mm a", Locale("es"))
        top.timeZone = nicaragua
        clock.text = top.format(now)
        updateDate()
    }

    private fun updateDate() {
        val f = SimpleDateFormat("EEEE d MMM", Locale("es"))
        f.timeZone = nicaragua
        date.text = f.format(Date(shownNow())).replaceFirstChar { it.uppercase() }
    }

    /** La lectura GPS trae la hora exacta: sirve para corregir el reloj aunque no haya datos ni WiFi. */
    private fun updateClockFromGps(loc: Location) {
        if (loc.provider != LocationManager.GPS_PROVIDER) return
        val ageMs = if (Build.VERSION.SDK_INT >= 17)
            (android.os.SystemClock.elapsedRealtimeNanos() - loc.elapsedRealtimeNanos) / 1_000_000L else 0L
        val s = ClockLogic.skew(loc.time, ageMs, System.currentTimeMillis()) ?: return
        val before = ClockLogic.now(0L, clockSkewMs)
        clockSkewMs = s
        if (ClockLogic.now(0L, s) != before) { ui.removeCallbacks(clockTick); ui.post(clockTick) }
    }

    @Suppress("DEPRECATION")
    private fun legacyOnline(cm: ConnectivityManager?): Boolean = cm?.activeNetworkInfo?.isConnected == true

    private fun isOnline(): Boolean = try {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (Build.VERSION.SDK_INT >= 23) {
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        } else {
            legacyOnline(cm)
        }
    } catch (_: Exception) { false }

    private fun updateStatusIcons() {
        val online = isOnline()
        wifi.alpha = if (online) 1f else 0.25f
        // Sin internet el mapa no puede bajar calles nuevas: se avisa en vez de dejar la cuadrícula vacía.
        findViewById<View>(R.id.mapOffline)?.visibility = if (online) View.GONE else View.VISIBLE

        val btOn = try {
            if (Build.VERSION.SDK_INT >= 31 &&
                checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) false
            else BluetoothAdapter.getDefaultAdapter()?.isEnabled == true
        } catch (_: SecurityException) { false }
        bt.alpha = if (btOn) 1f else 0.25f
    }

    // ---------------------------------------------------------------- GPS

    private fun startGps() {
        gpsHandler.removeCallbacks(gpsWatch); gpsHandler.post(gpsWatch)
        // Antes de Android 6 el permiso se concede al instalar; después se pide aquí.
        if (Build.VERSION.SDK_INT >= 23 &&
            checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), REQ_LOC)
            return
        }
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        locationManager = lm
        try {
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, this)
            } else {
                gauge.noSignal = true; heading.text = "GPS off"
            }
        } catch (_: SecurityException) {}
    }

    private fun stopGps() {
        gpsHandler.removeCallbacks(gpsWatch)
        try { locationManager?.removeUpdates(this) } catch (_: Exception) {}
        lastLoc = null
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        val granted = results.isNotEmpty() && results[0] == PackageManager.PERMISSION_GRANTED
        if (code == REQ_LOC && granted) startGps()
        if (code == REQ_CALL) { val n = pendingCall; pendingCall = null; if (n != null) dial(n, granted) }
    }

    override fun onLocationChanged(loc: Location) {
        lastFixAt = android.os.SystemClock.elapsedRealtime()
        updateClockFromGps(loc)
        val shownKmh = CarLogic.displayKmh(loc.speed, loc.hasSpeed())
        val bearingErr: Float? = if (Build.VERSION.SDK_INT >= 26 && loc.hasBearingAccuracy()) loc.bearingAccuracyDegrees else null
        // Rumbo solo si el carro avanza y la lectura es fiable; si no, se conserva el ultimo valido.
        headingTracker.update(loc.hasBearing(), loc.bearing, if (loc.hasSpeed()) loc.speed * 3.6f else 0f,
            if (loc.hasAccuracy()) loc.accuracy else null, bearingErr, android.os.SystemClock.elapsedRealtime())
        applyHeading(headingTracker.heading)
        lastFix = GpsFix(loc.latitude, loc.longitude, if (loc.hasAccuracy()) loc.accuracy else null,
            if (loc.hasSpeed()) loc.speed * 3.6f else null, android.os.SystemClock.elapsedRealtime(), System.currentTimeMillis())
        showPositionOnMap(loc)
        gauge.noSignal = false
        gauge.setSpeed(shownKmh)
        speedWarning.observe(loc.speed * 3.6f, loc.hasSpeed() && loc.hasAccuracy() && loc.accuracy <= 30f &&
            android.os.SystemClock.elapsedRealtimeNanos() - loc.elapsedRealtimeNanos in 0L..5_000_000_000L) { phrase ->
            voz.say(phrase)
        }
        onSpeedForValeria()

        if (loc.hasBearing() && shownKmh > CarLogic.MOVING_KMH) {
            heading.text = CarLogic.headingText(loc.bearing)
        }

        val prev = lastLoc
        if (prev != null) {
            val dist = prev.distanceTo(loc)
            if (CarLogic.countsForTrip(loc.accuracy, shownKmh, dist)) { tripMeters += dist; showTrip() }
        }
        if (loc.accuracy < CarLogic.MAX_ACCURACY_M) lastLoc = loc
        routeDest?.also { dest ->
            val out = FloatArray(1)
            Location.distanceBetween(loc.latitude, loc.longitude, dest.latitude, dest.longitude, out)
            if (loc.accuracy < CarLogic.MAX_ACCURACY_M && RouteLogic.arrived(out[0])) {
                val n = routeName
                clearRoute()
                AppLauncher.toast(this, "Llegaste a $n")
                voz.say("Llegaste a $n")
            } else if (!rerouting && routePts.isNotEmpty()) {
                if (loc.accuracy < CarLogic.MAX_ACCURACY_M) updateNavigation(loc.latitude, loc.longitude)
                val away = RouteLogic.distanceToRoute(loc.latitude, loc.longitude, routePts)
                if (offRoute.update(away, loc.accuracy, android.os.SystemClock.elapsedRealtime())) rerouteFrom(loc)
            }
        }
    }

    @Deprecated("Requerido en Android 9 y anteriores")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    override fun onProviderEnabled(provider: String) { startGps() }
    override fun onProviderDisabled(provider: String) { gauge.noSignal = true; heading.text = "GPS off" }

    private fun showTrip() {
        trip.text = CarLogic.tripText(tripMeters)
    }

    // ---------------------------------------------------------------- Música

    private fun hasMediaAccess(): Boolean {
        if (!BuildConfig.MUSIC_ACCESS) return false
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return flat.contains(listenerComponent.flattenToString()) || flat.contains(packageName)
    }

    private fun askMediaAccess() {
        AlertDialog.Builder(this)
            .setTitle("Mostrar la música")
            .setMessage("Para ver la canción y controlarla desde aquí, activa \"DonPinol Car\" en la siguiente pantalla (Acceso a notificaciones). La app no lee ni guarda tus notificaciones.")
            .setPositiveButton("Activar") { _, _ ->
                AppLauncher.start(this, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            .setNegativeButton("Ahora no", null)
            .show()
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        pickController(list)
    }

    private fun startMedia() {
        if (!BuildConfig.MUSIC_ACCESS) {
            title.text = "Tu música"
            artist.text = "Toca para abrir el reproductor"
            return
        }
        if (!hasMediaAccess()) {
            title.text = "Música"
            artist.text = "Toca para activar el control"
            return
        }
        try {
            val sm = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return
            sessionManager = sm
            sm.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent)
            pickController(sm.getActiveSessions(listenerComponent))
        } catch (_: SecurityException) {
            title.text = "Música"
            artist.text = "Toca para activar el control"
        }
    }

    private fun stopMedia() {
        try { sessionManager?.removeOnActiveSessionsChangedListener(sessionsListener) } catch (_: Exception) {}
        controller?.unregisterCallback(mediaCallback)
        controller = null
    }

    private fun pickController(list: List<MediaController>?) {
        val best = list?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list?.firstOrNull()
        if (best?.sessionToken == controller?.sessionToken) return
        controller?.unregisterCallback(mediaCallback)
        controller = best
        best?.registerCallback(mediaCallback, ui)
        if (best != null) prefs.edit().putString("last_music_pkg", best.packageName).apply()
        renderMedia()
    }

    private val mediaCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = renderMedia()
        override fun onPlaybackStateChanged(state: PlaybackState?) = renderMedia()
        override fun onSessionDestroyed() { controller = null; renderMedia() }
    }

    private fun renderMedia() {
        val c = controller
        if (c == null) {
            title.text = "Sin reproducción"
            artist.text = "Toca para elegir música"
            source.visibility = View.GONE
            cover.setImageDrawable(null)
            progress.progress = 0
            btnPlay.setImageResource(R.drawable.ic_play)
            return
        }
        val md = c.metadata
        title.text = md?.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() } ?: "Sin título"
        artist.text = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: ""
        val art: Bitmap? = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        cover.setImageBitmap(art)
        source.text = appLabel(c.packageName)
        source.visibility = View.VISIBLE
        val playing = c.playbackState?.state == PlaybackState.STATE_PLAYING
        btnPlay.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
        updateProgress()
    }

    private val progressTick = object : Runnable {
        override fun run() { updateProgress(); ui.postDelayed(this, 1000) }
    }

    private fun updateProgress() {
        val c = controller ?: return
        val dur = c.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val st = c.playbackState ?: return
        if (dur <= 0) { progress.progress = 0; return }
        var pos = st.position
        if (st.state == PlaybackState.STATE_PLAYING && st.lastPositionUpdateTime > 0) {
            pos += ((android.os.SystemClock.elapsedRealtime() - st.lastPositionUpdateTime) * st.playbackSpeed).toLong()
        }
        progress.progress = CarLogic.progressPermille(pos, dur)
    }

    private fun appLabel(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (_: Exception) { pkg.substringAfterLast('.') }

    private fun openMusicApp() {
        val last = controller?.packageName ?: prefs.getString("last_music_pkg", null)
        if (last != null && AppLauncher.openPackage(this, last)) return
        val sel = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (AppLauncher.start(this, sel)) return
        val app = AppLauncher.findByLabel(this, "música", "musica", "music", "spotify", "youtube music")
        if (app != null) AppLauncher.open(this, app) else AppLauncher.toast(this, "No encontré app de música")
    }

    companion object {
        private const val REQ_LOC = 10
        private const val REQ_CALL = 13
    }
}
