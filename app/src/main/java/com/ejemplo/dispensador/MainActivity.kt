package com.ejemplo.dispensador

import android.Manifest
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.snackbar.Snackbar
import com.ejemplo.dispensador.historial.HistorialLocal
import com.ejemplo.dispensador.historial.OrdenLocal
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private val ink = Color.rgb(24, 49, 40)
    private val muted = Color.rgb(82, 106, 96)
    private val green = Color.rgb(22, 107, 83)
    private val pale = Color.rgb(231, 244, 236)
    private val bg = Color.rgb(243, 246, 242)
    private val red = Color.rgb(168, 48, 51)
    private val white = Color.WHITE
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseDatabase.getInstance("https://dispensador-inteligente-fcc28-default-rtdb.firebaseio.com") }
    private val dispenser by lazy { db.getReference("dispensador") }
    private val listeners = mutableListOf<Pair<DatabaseReference, ValueEventListener>>()
    private val timer = Handler(Looper.getMainLooper())
    private var profileOk = false
    private var profileLoaded = false
    private var online = false
    private var offset: Long? = null
    private var state: DataSnapshot? = null
    private var pendingId: String? = null
    private var submitting = false
    private var sentAt = 0L
    private var lastAttempt = 0L
    private var lastResult = "Sin órdenes enviadas en esta sesión"
    private var dataError: String? = null
    private var selected = 1
    private var generation = 0
    private var screen = ""
    private lateinit var status: TextView
    private lateinit var cup: TextView
    private lateinit var distance: TextView
    private lateinit var phase: TextView
    private lateinit var phaseSteps: List<TextView>
    private lateinit var message: TextView
    private lateinit var pumpLabels: List<TextView>
    private lateinit var choices: List<MaterialButton>
    private lateinit var start: MaterialButton
    private lateinit var stop: MaterialButton
    private lateinit var profileText: TextView
    private lateinit var review: MaterialButton
    private lateinit var history: TextView
    private var pendingDescription = ""
    private val local by lazy { HistorialLocal(applicationContext) }
    private val alertas by lazy { Alertas(applicationContext) }
    private lateinit var rootView: View
    private lateinit var alertBanner: TextView
    private lateinit var notificationButton: MaterialButton
    private var snackbar: Snackbar? = null
    private var foreground = false
    private var previousPhase: String? = null
    private var previousCup: Boolean? = null
    private var observedHealthy = false
    private var connectionKnown = false
    private var subscribeStartedAt = 0L
    private var healthAlert: String? = null
    private var timeoutAlertId: String? = null
    private val pedirNotificaciones = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (screen == "home") {
            refreshNotificationButton()
            showAlert(if (it) "Notificaciones habilitadas" else "Sin permiso: los avisos visuales siguen disponibles",
                false, false)
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            if (screen == "home") {
                if (pendingId != null && System.currentTimeMillis() - sentAt > 20000L) {
                    lastResult = "Sin confirmación todavía. Verifica el dispensador; no se reenviará la orden."
                    if (timeoutAlertId != pendingId) {
                        timeoutAlertId = pendingId
                        showAlert(lastResult, true, true)
                    }
                }
                render()
            }
            timer.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        alertas.configurar()
        if (auth.currentUser == null) login() else home()
    }
    override fun onStart() {
        super.onStart()
        foreground = true
        if (screen == "home") {
            refreshNotificationButton()
            updateHistory()
        }
        timer.removeCallbacks(tick)
        timer.post(tick)
        if (auth.currentUser != null && screen == "login") home()
        if (auth.currentUser != null && screen == "home") subscribe()
    }
    override fun onStop() {
        foreground = false
        connectionKnown = false
        snackbar?.dismiss()
        timer.removeCallbacks(tick)
        clearListeners()
        online = false
        state = null
        super.onStop()
    }
    override fun onDestroy() {
        screen = "destroyed"
        foreground = false
        clearListeners()
        timer.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun dp(n: Int) = (n * resources.displayMetrics.density + .5f).toInt()
    private fun round(color: Int, radius: Int = 24, stroke: Int? = null) =
        GradientDrawable().apply {
            setColor(color); cornerRadius = dp(radius).toFloat()
            if (stroke != null) setStroke(dp(1), stroke)
        }
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun row() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
    }
    private fun label(value: String, size: Int = 15, color: Int = ink, bold: Boolean = false) =
        TextView(this).apply {
            text = value; textSize = size.toFloat(); setTextColor(color)
            if (bold) setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        }
    private fun add(parent: LinearLayout, view: View, top: Int = 0) {
        parent.addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) })
    }
    private fun panel(parent: LinearLayout, top: Int = 14, fill: Int = white): LinearLayout {
        val p = column().apply {
            background = round(fill); setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        add(parent, p, top)
        return p
    }
    private fun button(title: String, fill: Int = green, textColor: Int = white): MaterialButton =
        MaterialButton(this).apply {
            text = title; isAllCaps = false; textSize = 15f; minHeight = dp(52)
            cornerRadius = dp(16); backgroundTintList = ColorStateList.valueOf(fill)
            setTextColor(textColor); setPadding(dp(12), dp(10), dp(12), dp(10))
        }
    private fun base(): LinearLayout {
        val scroll = ScrollView(this).apply {
            isFillViewport = true; setBackgroundColor(bg); clipToPadding = false
        }
        val page = column().apply { setPadding(dp(20), dp(18), dp(20), dp(26)) }
        scroll.addView(page, ViewGroup.LayoutParams(-1, -2))
        rootView = scroll
        setContentView(scroll)
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { v, ins ->
            val bars = ins.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            ins
        }
        ViewCompat.requestApplyInsets(scroll)
        return page
    }
    private fun login() {
        clearListeners()
        screen = "login"
        snackbar?.dismiss()
        val p = base()
        add(p, label("DI  /  CONTROL INTELIGENTE", 12, green, true), 24)
        add(p, label("Tu bebida,\na tu manera.", 36, ink, true), 18)
        add(p, label("Accede a tu cuenta para preparar mezclas y consultar el dispensador en tiempo real.", 16, muted), 10)
        val form = panel(p, 28)
        add(form, label("Iniciar sesión", 23, ink, true))
        add(form, label("Correo electrónico", 13, muted, true), 18)
        val email = EditText(this).apply {
            hint = "usuario@correo.com"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            setSingleLine(); setTextColor(ink)
        }
        add(form, email)
        add(form, label("Contraseña", 13, muted, true), 12)
        val password = EditText(this).apply {
            hint = "Tu contraseña"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(); setTextColor(ink)
        }
        add(form, password)
        val info = label("", 14, red)
        add(form, info, 8)
        val loginButton = button("Entrar")
        add(form, loginButton, 12)
        loginButton.setOnClickListener {
            val e = email.text.toString().trim()
            val pass = password.text.toString()
            if (e.isEmpty() || pass.isEmpty()) { info.text = "Completa ambos campos."; return@setOnClickListener }
            loginButton.isEnabled = false
            info.text = "Conectando…"
            auth.signInWithEmailAndPassword(e, pass).addOnCompleteListener(this) { task ->
                loginButton.isEnabled = true
                if (task.isSuccessful) { password.text.clear(); home(); subscribe() }
                else info.text = "No se pudo iniciar sesión. Verifica los datos y la conexión."
            }
        }
        add(p, label("Acceso administrado · Firebase Authentication\nSolicita una cuenta habilitada al administrador.", 13, muted), 20)
    }
    private fun home() {
        clearListeners()
        screen = "home"
        profileOk = false; profileLoaded = false; state = null; online = false; offset = null
        pendingId = null; submitting = false; lastResult = "Sin órdenes enviadas en esta sesión"; dataError = null
        previousPhase = null; previousCup = null; observedHealthy = false; healthAlert = null; timeoutAlertId = null
        connectionKnown = false
        snackbar?.dismiss()
        val p = base()
        val heading = row()
        val brand = column()
        add(brand, label("DI  /  CONTROL INTELIGENTE", 11, green, true))
        add(brand, label("Tu dispensador", 28, ink, true), 3)
        heading.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        val exit = button("Salir", pale, green)
        exit.textSize = 13f
        heading.addView(exit, LinearLayout.LayoutParams(-2, -2))
        exit.setOnClickListener {
            if (submitting) return@setOnClickListener
            clearListeners(); auth.signOut(); login()
        }
        add(p, heading)
        profileText = label(auth.currentUser?.email ?: "", 13, muted)
        add(p, profileText, 4)
        notificationButton = button("Activar avisos sonoros", pale, green)
        add(p, notificationButton, 8)
        notificationButton.setOnClickListener {
            if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                pedirNotificaciones.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }
        }
        refreshNotificationButton()
        alertBanner = label("", 14, red, true).apply {
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = round(Color.rgb(253, 234, 233), 12)
            visibility = View.GONE
        }
        add(p, alertBanner, 8)
        val hero = panel(p, 18, green)
        add(hero, label("ESTADO EN VIVO", 12, Color.rgb(204, 239, 220), true))
        status = label("Conectando…", 25, white, true)
        add(hero, status, 7)
        phase = label("Esperando datos del equipo", 15, white)
        add(hero, phase, 6)
        val steps = row().apply { gravity = Gravity.TOP }
        phaseSteps = listOf("1 · Mezcla", "2 · Salida", "3 · Lista").map { title ->
            label(title, 12, white, true).apply {
                gravity = Gravity.CENTER
                setPadding(dp(3), dp(8), dp(3), dp(8))
                steps.addView(this, LinearLayout.LayoutParams(0, -2, 1f).apply {
                    marginEnd = dp(4)
                })
            }
        }
        add(hero, steps, 13)
        val sensor = panel(p)
        add(sensor, label("01  /  SENSOR DE VASO", 11, muted, true))
        val r = row()
        cup = label("Sin datos", 19, ink, true)
        distance = label("— cm", 22, green, true)
        r.addView(cup, LinearLayout.LayoutParams(0, -2, 1f)); r.addView(distance)
        add(sensor, r, 10)
        add(sensor, label("Rango de detección: 2–12 cm", 13, muted), 6)
        val abrirHistorial = button("Ver historial local", pale, green)
        add(p, abrirHistorial, 12)
        abrirHistorial.setOnClickListener { mostrarHistorial() }
        add(p, label("Elige tu mezcla", 22, ink, true), 24)
        add(p, label("100 ml objetivo · Dos sabores al 50/50", 13, muted), 4)
        choices = Protocolo.bebidas.mapIndexed { i, name ->
            button("${i+1}   $name", white, ink).apply {
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
                strokeWidth = dp(1)
                setOnClickListener { send("SELECT", i+1) }
                add(p, this, 8)
            }
        }
        start = button("Preparar bebida")
        add(p, start, 16)
        start.setOnClickListener {
            val drink = selected
            if (canStart()) androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Preparar ${Protocolo.bebidas[drink-1]}")
                .setMessage("Se iniciará el ciclo físico. Mantén el vaso colocado y supervisa el dispensador.")
                .setNegativeButton("Volver", null)
                .setPositiveButton("Preparar") { _, _ -> send("START", drink) }.show()
        }
        stop = button("Cancelar preparación", Color.rgb(253, 234, 233), red)
        add(p, stop, 4)
        stop.setOnClickListener { send("STOP", 0) }
        message = label(lastResult, 14, muted)
        add(p, message, 8)
        review = button("He verificado el equipo", pale, green)
        add(p, review, 4)
        review.setOnClickListener {
            if (!submitting && fresh() && !flag("control/ejecutar") &&
                state?.child("control/ejecutar")?.value == false) {
                pendingId = null
                lastResult = "Confirmación no disponible. Revisión física realizada."
                render()
            }
        }
        val pumps = panel(p, 22)
        add(pumps, label("02  /  ACTUADORES", 11, muted, true))
        add(pumps, label("Estado de bombas", 19, ink, true), 6)
        pumpLabels = listOf("Naranja", "Pepino", "Mango", "Salida").map { name ->
            label("$name  ·  Sin datos", 15, muted).also { add(pumps, it, 10) }
        }
        val activity = panel(p, 18)
        add(activity, label("03  /  ACTIVIDAD", 11, muted, true))
        add(activity, label("Historial local · Room", 19, ink, true), 6)
        history = label("", 13, muted)
        add(activity, history, 10)
        add(activity, label("Hasta 100 órdenes confirmadas por cuenta, guardadas en este teléfono y disponibles sin Internet. No equivalen a bebidas servidas.", 12, muted), 8)
        updateHistory()
        add(p, label("El control local mantiene las protecciones del Arduino. Si la conexión falla, usa la cancelación física.", 12, muted), 18)
        render()
    }

    private fun clearListeners() {
        generation++
        listeners.forEach { (r, l) -> r.removeEventListener(l) }
        listeners.clear()
    }
    private fun watch(ref: DatabaseReference, error: (String) -> Unit = {}, value: (DataSnapshot) -> Unit) {
        val g = generation
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (g == generation && screen == "home") value(snapshot)
            }
            override fun onCancelled(e: DatabaseError) {
                if (g == generation && screen == "home") {
                    listeners.removeAll { it.first == ref && it.second === this }
                    error(e.message)
                }
            }
        }
        listeners.add(ref to listener)
        ref.addValueEventListener(listener)
    }
    private fun subscribe() {
        clearListeners()
        val uid = auth.currentUser?.uid ?: return
        online = false; offset = null; profileOk = false; profileLoaded = false
        state = null; dataError = null
        connectionKnown = false; subscribeStartedAt = android.os.SystemClock.elapsedRealtime()
        watch(db.getReference(".info/connected")) { connectionKnown = true; online = it.value == true; render() }
        watch(db.getReference(".info/serverTimeOffset")) { offset = (it.value as? Number)?.toLong(); render() }
        watch(db.getReference("usuarios").child(uid), { err ->
            profileOk = false; profileLoaded = true; dataError = "Perfil: $err"; render()
        }) {
            profileLoaded = true
            val role = it.child("rol").value as? String
            profileOk = it.child("activo").value == true && (role == "usuario" || role == "admin")
            profileText.text = (auth.currentUser?.email ?: "") + if (profileOk) " · $role" else " · Sin autorización"
            if (profileOk && listeners.none { pair -> pair.first == dispenser }) {
                watch(dispenser, { err -> state = null; dataError = "Firebase: $err"; render() }) { s ->
                    if (!profileOk) return@watch
                    state = s; dataError = null
                    val n = (s.child("estado/bebidaSeleccionada").value as? Number)?.toInt()
                    if (n != null && n in 1..3) selected = n
                    val c = s.child("control")
                    val id = pendingId
                    if (id != null && c.child("idConfirmado").value == id && c.child("ejecutar").value == false) {
                        lastResult = Protocolo.resultado(c.child("resultado").value as? String ?: "Sin resultado")
                        val resultado = c.child("resultado").value as? String ?: "Sin resultado"
                        recordHistory(id, pendingDescription, lastResult)
                        pendingId = null
                        showAlert(lastResult, resultado != "ACEPTADO", resultado != "ACEPTADO")
                    } else if (id != null && c.child("ejecutar").value == false &&
                        c.child("idComando").value != id && !submitting && System.currentTimeMillis()-sentAt > 2000L) {
                        lastResult = "Orden no confirmada; verifica el equipo antes de repetir."
                        pendingId = null
                        showAlert(lastResult, true, true)
                    }
                    render()
                }
            } else if (!profileOk) {
                val old = listeners.filter { pair -> pair.first == dispenser }
                old.forEach { (r, l) -> r.removeEventListener(l) }
                listeners.removeAll(old.toSet()); state = null
            }
            render()
        }
        render()
    }
    private fun formatHistory(filas: List<OrdenLocal>): String {
        val fmt = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
        return filas.joinToString("\n\n") { orden ->
            if (orden.textoAnterior.isNotBlank()) orden.textoAnterior
            else "${fmt.format(java.util.Date(orden.fecha))} · ${orden.descripcion}\n${orden.resultado}"
        }.ifBlank { "Aún no hay órdenes confirmadas." }
    }

    private fun mostrarHistorial() {
        val uid = auth.currentUser?.uid ?: return
        local.consultar(uid) { filas, error ->
            if (!foreground || screen != "home" || auth.currentUser?.uid != uid) return@consultar
            val contenido = label(error ?: formatHistory(filas), 15, ink).apply {
                setPadding(dp(20), dp(14), dp(20), dp(14))
            }
            val scroll = ScrollView(this).apply { addView(contenido) }
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Historial local · Room")
                .setView(scroll)
                .setPositiveButton("Cerrar", null)
                .show()
        }
    }

    private fun updateHistory() {
        val uid = auth.currentUser?.uid ?: return
        local.consultar(uid) { filas, error ->
            if (screen == "home" && auth.currentUser?.uid == uid && ::history.isInitialized) {
                history.text = error ?: formatHistory(filas.take(8))
            }
        }
    }

    private fun recordHistory(id: String, description: String, result: String) {
        val uid = auth.currentUser?.uid ?: return
        val orden = OrdenLocal(uid, id, id.toLongOrNull() ?: System.currentTimeMillis(), description, result, "")
        local.registrar(orden) { filas, error ->
            if (screen == "home" && auth.currentUser?.uid == uid && ::history.isInitialized) {
                history.text = error ?: formatHistory(filas.take(8))
                if (error != null) showAlert(error, true, false)
            }
        }
    }

    private fun refreshNotificationButton() {
        if (::notificationButton.isInitialized) notificationButton.text =
            if (alertas.habilitadas()) "Configurar notificaciones" else "Activar avisos sonoros"
    }

    private fun showAlert(text: String, critica: Boolean, notificar: Boolean) {
        if (screen != "home" || !foreground || isFinishing || isDestroyed || !::alertBanner.isInitialized) return
        alertBanner.text = text
        alertBanner.setTextColor(if (critica) red else green)
        alertBanner.background = round(if (critica) Color.rgb(253,234,233) else pale, 12)
        alertBanner.visibility = View.VISIBLE
        snackbar?.dismiss()
        snackbar = Snackbar.make(rootView, text, if (critica) Snackbar.LENGTH_LONG else Snackbar.LENGTH_SHORT)
            .setAction("Cerrar") { }
        snackbar?.show()
        if (notificar) alertas.notificar(if (critica) "Alarma de BlendIoT" else "BlendIoT", text, critica)
    }

    // Sólo alerta por transiciones, no por cada lectura de Firebase.
    private fun observeAlerts(f: Boolean) {
        if (!foreground) return
        val settled = connectionKnown && android.os.SystemClock.elapsedRealtime() - subscribeStartedAt > 3500L
        val health = when {
            profileLoaded && !profileOk -> "Acceso restringido por el administrador"
            observedHealthy && settled && !online -> "Sin conexión a Firebase. Usa el control físico si es necesario."
            observedHealthy && settled && online && profileOk && !f -> "Equipo sin señal reciente. Verifica el dispensador."
            f && !flag("estado/activo") -> "Control remoto deshabilitado"
            else -> null
        }
        if (health != null && health != healthAlert) showAlert(health, true, true)
        if (health == null && healthAlert != null && f && flag("estado/activo") && alertBanner.text.toString() == healthAlert) {
            alertBanner.visibility = View.GONE
        }
        if (health != null || f) healthAlert = health
        if (!f) return

        observedHealthy = true
        val actual = str("estado/fase") ?: return
        val vaso = flag("sensores/vasoDetectado")
        val fasesActivas = listOf("VERIFICANDO", "PREPARANDO", "MEZCLANDO", "SIRVIENDO")
        val enProceso = (previousPhase?.let { it in fasesActivas } == true) || actual in fasesActivas
        when {
            previousPhase != null && previousPhase != actual && actual == "CANCELADO" ->
                showAlert("Preparación cancelada. Vacía y confirma en el dispensador.", true, true)
            previousPhase != null && previousPhase != actual && actual == "FINALIZADO" ->
                showAlert("Bebida lista. Retira tu vaso.", false, true)
            previousCup == true && !vaso && enProceso ->
                showAlert("Vaso retirado durante la preparación. Verifica el equipo.", true, true)
            (previousCup == null || previousCup == true) && !vaso && actual == "MENU" ->
                showAlert("Coloca tu vaso antes de preparar.", false, false)
        }
        previousPhase = actual
        previousCup = vaso
    }

    private fun flag(path: String) = state?.child(path)?.value == true
    private fun num(path: String) = state?.child(path)?.value as? Number
    private fun str(path: String) = state?.child(path)?.value as? String
    private fun now() = System.currentTimeMillis() + (offset ?: 0L)
    private fun fresh() = online && profileOk && offset != null && flag("estado/conectado") &&
        Protocolo.fresca(now(), num("estado/ultimaConexion")?.toLong() ?: 0L)
    private fun free() = !submitting && pendingId == null && state?.child("control/ejecutar")?.value == false
    private fun canSelect() = fresh() && flag("estado/activo") && free() && str("estado/fase") == "MENU"
    private fun canStart() = canSelect() && flag("sensores/vasoDetectado")
    private fun canStop() = fresh() && free() && listOf("VERIFICANDO","PREPARANDO","MEZCLANDO","SIRVIENDO").any { it == str("estado/fase") }
    private fun render() {
        if (screen != "home") return
        val f = fresh()
        status.text = when {
            !online -> "Sin conexión a Firebase"
            !profileLoaded -> "Comprobando acceso…"
            !profileOk -> "Acceso restringido"
            !f -> "Equipo sin señal reciente"
            !flag("estado/activo") -> "Control remoto deshabilitado"
            else -> "Dispensador conectado"
        }
        phase.text = if (f) Protocolo.fase(str("estado/fase") ?: "") else "No se puede confirmar el estado físico"
        val step = if (f) when (str("estado/fase")) {
            "PREPARANDO", "MEZCLANDO" -> 0
            "SIRVIENDO" -> 1
            "FINALIZADO" -> 2
            else -> -1
        } else -1
        phaseSteps.forEachIndexed { i, v ->
            v.background = round(if (i <= step) white else Color.rgb(47,130,103), 10)
            v.setTextColor(if (i <= step) green else white)
        }
        cup.text = if (!f) "Sin datos" else if (flag("sensores/vasoDetectado")) "Vaso detectado" else "Coloca tu vaso"
        val d = num("sensores/distancia")?.toDouble()
        distance.text = if (f && d != null && d >= 0.0) String.format(Locale.US, "%.1f cm", d) else "— cm"
        choices.forEachIndexed { i, b ->
            val active = f && i+1 == selected
            b.text = "${if (active) "✓" else (i+1).toString()}   ${Protocolo.bebidas[i]}"
            b.backgroundTintList = ColorStateList.valueOf(if (active) pale else white)
            b.strokeColor = ColorStateList.valueOf(if (active) green else Color.rgb(215,226,219))
            b.isEnabled = canSelect(); b.alpha = if (b.isEnabled) 1f else .55f
        }
        start.isEnabled = canStart(); stop.isEnabled = canStop()
        start.alpha = if (start.isEnabled) 1f else .48f
        stop.alpha = if (stop.isEnabled) 1f else .48f
        message.text = dataError ?: when {
            submitting -> "Enviando orden a Firebase…"
            pendingId != null -> if (System.currentTimeMillis()-sentAt > 20000) lastResult else "Esperando confirmación del Arduino…"
            flag("control/ejecutar") -> "Hay una orden pendiente en el servidor."
            else -> lastResult
        }
        review.visibility = if (pendingId != null && !submitting && f && state?.child("control/ejecutar")?.value == false && System.currentTimeMillis()-sentAt > 20000L) View.VISIBLE else View.GONE
        listOf("naranja","pepino","mango","salida").forEachIndexed { i, k ->
            val value = state?.child("bombas/$k")?.value as? Boolean
            val active = f && value == true
            pumpLabels[i].text = "${k.replaceFirstChar { it.uppercase() }}  ·  " +
                if (!f || value == null) "Sin datos" else if (active) "EN MARCHA" else "Apagada"
            pumpLabels[i].setTextColor(if (active) green else muted)
        }
        observeAlerts(f)
    }

    private fun send(command: String, drink: Int) {
        val allowed = when(command) { "SELECT" -> canSelect(); "START" -> canStart(); "STOP" -> canStop(); else -> false }
        if (!allowed) { Toast.makeText(this,"Orden no disponible en este momento",Toast.LENGTH_SHORT).show(); return }
        val timestamp = now()
        if (timestamp <= lastAttempt) { Toast.makeText(this,"Espera un instante",Toast.LENGTH_SHORT).show(); return }
        val uid = auth.currentUser?.uid ?: return
        val payload = try { Protocolo.orden(command, drink, timestamp) + mapOf("fechaEnvio" to timestamp, "solicitadoPor" to uid) } catch (_: IllegalArgumentException) {
            lastResult = "Reloj no sincronizado"; render(); return
        }
        // Sincronización con el buzón: no sustituir una orden concurrente.
        val baseline = str("control/idComando") ?: ""
        val id = timestamp.toString()
        lastAttempt = timestamp
        pendingDescription = command + if (drink in 1..3) " · " + Protocolo.bebidas[drink - 1] else ""
        pendingId = id; submitting = true; sentAt = System.currentTimeMillis()
        render()
        val deadline = android.os.SystemClock.elapsedRealtime() + 5000L
        dispenser.child("control").runTransaction(object : Transaction.Handler {
            override fun doTransaction(current: MutableData): Transaction.Result {
                // No enviar una orden vieja después de una reconexión o un conflicto.
                if (android.os.SystemClock.elapsedRealtime() > deadline) return Transaction.abort()
                if (current.child("ejecutar").value != false ||
                    (current.child("idComando").value as? String ?: "") != baseline) return Transaction.abort()
                payload.forEach { (key, value) -> current.child(key).value = value }
                return Transaction.success(current)
            }
            override fun onComplete(error: DatabaseError?, committed: Boolean, snapshot: DataSnapshot?) {
                if (screen != "home" || auth.currentUser?.uid != uid || pendingId != id) {
                    if (screen == "home" && auth.currentUser?.uid == uid && pendingId == null) { submitting = false; render() }
                    return
                }
                submitting = false
                if (error != null || !committed) {
                    pendingId = null
                    lastResult = if (error != null) "No se confirmó el envío: ${error.message}. Verifica el equipo." else "Buzón ocupado o datos cambiaron. Actualiza antes de intentar."
                    showAlert(lastResult, true, false)
                } else if (pendingId == id) {
                    lastResult = "Orden enviada; esperando confirmación física."
                }
                render()
            }
        }, false)
    }
}
