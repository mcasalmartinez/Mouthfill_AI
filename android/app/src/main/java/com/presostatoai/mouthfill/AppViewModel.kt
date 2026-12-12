package com.presostatoai.mouthfill

import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Random
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

data class Punto(val t: Long, val v: Float, val zmin: Float, val zmax: Float)

/** Muestra de la sesión completa; cuenta=false en la gracia / recarga (no puntúa) */
data class PuntoSes(val t: Long, val v: Float, val zmin: Float, val zmax: Float, val cuenta: Boolean, val hr: Int = 0)

class AppViewModel(app: Application) : AndroidViewModel(app) {

    companion object {
        /** Factor de la demo: ~80 000 cuentas por mbar, parecido al sensor real */
        const val DEMO_FACTOR = 25.0 / 2_000_000.0
        const val DEMO_BASE = 2_294_000
        const val VENTANA_GRAFICA_MS = 60_000L
    }

    private val prefs = Prefs(app)
    private val almacen = Historial(app)

    // ---------------- Ajustes ----------------
    var ajustes by mutableStateOf(prefs.cargar()); private set

    fun actualizar(cambio: (Ajustes) -> Ajustes) {
        val antes = ajustes
        ajustes = cambio(ajustes)
        prefs.guardar(ajustes)
        if (antes.demo != ajustes.demo) aplicarDemo()
        if (antes.invertir != ajustes.invertir) reiniciarMax()
        if (!enCurso) refrescarZona()
    }

    /** mbar por cuenta efectivo (la demo usa uno propio si no hay calibración) */
    val factor: Double? get() = ajustes.factor ?: if (ajustes.demo) DEMO_FACTOR else null
    val calibrado: Boolean get() = factor != null

    // ---------------- Conexión ----------------
    private val ble = Ble(app)
    var estadoBle by mutableStateOf(Ble.Estado.Desconectado); private set
    var nombreDispositivo by mutableStateOf<String?>(null); private set
    val conectado: Boolean get() = ajustes.demo || estadoBle == Ble.Estado.Conectado

    fun bluetoothHabilitado() = ble.habilitado()
    fun conectar() { if (!ajustes.demo) ble.conectar() }
    fun desconectar() = ble.desconectar()

    // ---------------- Lecturas ----------------
    var crudo by mutableIntStateOf(0); private set
    var delta by mutableDoubleStateOf(0.0); private set      // cuentas sobre la tara, suavizado
    var hz by mutableFloatStateOf(0f); private set
    var hayDatos by mutableStateOf(false); private set
    var tarado by mutableStateOf(false); private set
    var tarando by mutableStateOf(false); private set
    var maxDelta by mutableDoubleStateOf(0.0); private set

    private var offset = 0.0
    private val bufTara = mutableListOf<Int>()
    private val ventana = ArrayDeque<Int>()
    private val marcas = ArrayDeque<Long>()
    private var ultimaLectura = 0L

    // ---------------- Pulso y SpO2 (MAX30102) ----------------
    var vitalesDisponible by mutableStateOf(false); private set  // la placa envía pulso/SpO2
    var dedoPuesto by mutableStateOf(false); private set
    var pulso by mutableStateOf<Int?>(null); private set          // lpm
    /** SpO2 sin ajuste de calibración (%) */
    var spo2Sin by mutableStateOf<Float?>(null); private set
    /** SpO2 con el ajuste de calibración aplicado (%) */
    val spo2: Float? get() = spo2Sin?.let { (it + ajustes.spo2Offset).coerceIn(0f, 100f) }
    /** Sube en cada latido detectado: la interfaz hace parpadear el corazón */
    var latidoTick by mutableIntStateOf(0); private set
    private var ultimoLatidoPlaca = -1
    // Medias móviles por tiempo (segundos configurables en Ajustes → Pulso y SpO₂)
    private val ventanaR = ArrayDeque<Pair<Long, Double>>()
    private val ventanaHr = ArrayDeque<Pair<Long, Int>>()
    private var ultimoVital = 0L

    /** Fórmula empírica habitual de los MAX3010x: SpO2 a partir de R = (AC/DC rojo)/(AC/DC infrarrojo) */
    private fun spo2DeR(r: Double) = (-45.060 * r * r + 30.354 * r + 94.845).coerceIn(0.0, 100.0)

    private fun onVitales(hr: Int, r1000: Int, flags: Int, latidos: Int = -1) {
        if (latidos >= 0) {
            if (ultimoLatidoPlaca >= 0 && latidos != ultimoLatidoPlaca) latidoTick++
            ultimoLatidoPlaca = latidos
        }
        ultimoVital = SystemClock.elapsedRealtime()
        vitalesDisponible = true
        dedoPuesto = flags and 1 != 0
        val ahora = ultimoVital
        val ms = ajustes.suavizadoVitales.coerceIn(1, 20) * 1000L
        if (flags and 2 != 0 && hr in 30..220) ventanaHr.addLast(ahora to hr) else ventanaHr.clear()
        while (ventanaHr.isNotEmpty() && ahora - ventanaHr.first().first > ms) ventanaHr.removeFirst()
        pulso = if (ventanaHr.isEmpty()) null else ventanaHr.map { it.second }.average().roundToInt()
        if (flags and 4 != 0 && r1000 > 0) ventanaR.addLast(ahora to r1000 / 1000.0) else ventanaR.clear()
        while (ventanaR.isNotEmpty() && ahora - ventanaR.first().first > ms) ventanaR.removeFirst()
        spo2Sin = if (ventanaR.isEmpty()) null else spo2DeR(ventanaR.map { it.second }.average()).toFloat()
    }

    private fun limpiarVitales() {
        dedoPuesto = false; pulso = null; spo2Sin = null; ventanaR.clear(); ventanaHr.clear(); ultimoLatidoPlaca = -1
    }

    /** Ajusta el SpO2 para que coincida con el valor de un oxímetro de referencia */
    fun calibrarSpO2(referencia: Float): Boolean {
        val medido = spo2Sin ?: return false
        if (referencia !in 50f..100f) return false
        actualizar { it.copy(spo2Offset = referencia - medido) }
        return true
    }

    fun restablecerSpO2() = actualizar { it.copy(spo2Offset = 0f) }

    val grafica = ArrayDeque<Punto>()
    var versionGrafica by mutableIntStateOf(0); private set

    private val signo get() = if (ajustes.invertir) -1.0 else 1.0

    /** Presión actual en mbar, o null si no hay calibración / tara / datos recientes */
    val mbar: Float?
        get() {
            val f = factor ?: return null
            if (!tarado || !hayDatos) return null
            return (delta * f).toFloat()
        }

    fun estado(p: Float? = mbar): Estado = when {
        p == null -> Estado.SinDatos
        p < zonaMinEf -> Estado.Bajo
        p > zonaMaxEf -> Estado.Alto
        else -> Estado.EnZona
    }

    /** Fondo de escala del manómetro y la gráfica */
    val escalaMax: Float get() {
        val tope = if (modo == Modo.Descenso) ajustes.zonaMax * 1.3f else ajustes.zonaMax
        return max(40f, ceil(tope * 1.5f / 10f) * 10f)
    }

    fun tarar() {
        bufTara.clear()
        tarando = true
    }

    fun reiniciarMax() { maxDelta = 0.0 }

    private fun onLectura(raw: Int) {
        val ahora = SystemClock.elapsedRealtime()
        ultimaLectura = ahora
        crudo = raw
        hayDatos = true

        marcas.addLast(ahora)
        while (marcas.size > 2 && ahora - marcas.first() > 2000) marcas.removeFirst()
        hz = if (marcas.size > 1) (marcas.size - 1) * 1000f / (marcas.last() - marcas.first()).coerceAtLeast(1) else 0f

        if (tarando) {
            bufTara.add(raw)
            if (bufTara.size >= 15) {             // ~0,75 s de promedio
                offset = bufTara.average()
                bufTara.clear()
                tarando = false
                tarado = true
                ventana.clear()
                reiniciarMax()
            }
        }
        if (!tarado) return

        ventana.addLast(raw)
        while (ventana.size > ajustes.suavizado.coerceAtLeast(1)) ventana.removeFirst()
        delta = signo * (ventana.average() - offset)
        if (delta > maxDelta) maxDelta = delta

        val p = mbar ?: return
        grafica.addLast(Punto(ahora, p, zonaMinEf, zonaMaxEf))
        while (grafica.isNotEmpty() && ahora - grafica.first().t > VENTANA_GRAFICA_MS) grafica.removeFirst()
        versionGrafica++
        muestraEntrenamiento(p, ahora)
    }

    fun calibrar(deltaRef: Double, mbarRef: Double): Boolean {
        if (deltaRef <= 0 || mbarRef <= 0) return false
        val fecha = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        actualizar {
            it.copy(
                factor = mbarRef / deltaRef,
                calibInfo = "${"%,.0f".format(deltaRef)} cuentas = ${"%.1f".format(mbarRef)} mbar · $fecha",
            )
        }
        return true
    }

    fun borrarCalibracion() = actualizar { it.copy(factor = null, calibInfo = "") }

    // ---------------- Zona efectiva (puede variar durante un ejercicio) ----------------
    var zonaMinEf by mutableFloatStateOf(ajustes.zonaMin); private set
    var zonaMaxEf by mutableFloatStateOf(ajustes.zonaMax); private set
    var profundidadActual by mutableFloatStateOf(0f); private set
    var pulsoActivo by mutableStateOf(false); private set
    var proximaComp by mutableIntStateOf(0); private set      // m de la recarga pendiente; 0 = ninguna
    var recargaEn by mutableFloatStateOf(0f); private set     // s que faltan para la recarga (0 = no pendiente)
    private var ventanaRecarga = false                         // recarga + gracia posterior (no puntúa)
    private var ultimoAvisoRecarga = -1

    val duracionDescensoSeg: Float get() = ajustes.profundidad / ajustes.velocidad + 10f

    /**
     * Descenso: la zona es CONSTANTE (la válvula ya simula la compresión). A la profundidad de recarga
     * hay una ventana en la que se rellena el mouthfill; no puntúa y después vuelve la gracia.
     * pulsoActivo = "recargando ahora".
     */
    private fun refrescarZona() {
        zonaMinEf = ajustes.zonaMin
        zonaMaxEf = ajustes.zonaMax
        if (fase == Fase.Aguanta && modo == Modo.Descenso) {
            val t = transcurridoMs / 1000f
            val vel = ajustes.velocidad
            profundidadActual = (t * vel).coerceAtMost(ajustes.profundidad.toFloat())
            val hayRecarga = ajustes.profRecarga in 1 until ajustes.profundidad
            val tr = ajustes.profRecarga / vel
            val dur = ajustes.recargaSeg.toFloat()
            val recargando = hayRecarga && t >= tr && t < tr + dur
            ventanaRecarga = hayRecarga && t >= tr && t < tr + dur + ajustes.graciaSeg
            recargaEn = if (hayRecarga && t < tr) tr - t else 0f
            proximaComp = if (hayRecarga && t < tr + dur) ajustes.profRecarga else 0
            // avisos: cuenta atrás 3-2-1 y pitido largo al empezar la recarga
            if (recargaEn > 0f && recargaEn <= 3f) {
                val s = ceil(recargaEn).toInt()
                if (s != ultimoAvisoRecarga) { ultimoAvisoRecarga = s; pitido(corto = true) }
            }
            if (recargando && !pulsoActivo) { pitido(corto = false); if (ajustes.vibracion) vibrar() }
            pulsoActivo = recargando
        } else {
            profundidadActual = 0f
            pulsoActivo = false
            ventanaRecarga = false
            recargaEn = 0f
            proximaComp = 0
            ultimoAvisoRecarga = -1
        }
    }

    // ---------------- Entrenamiento ----------------
    var modo by mutableStateOf(Modo.Serie)
    var fase by mutableStateOf(Fase.Parado); private set
    var repActual by mutableIntStateOf(0); private set
    var transcurridoMs by mutableLongStateOf(0L); private set
    var restanteMs by mutableLongStateOf(0L); private set
    var faseDuracionMs by mutableLongStateOf(0L); private set
    var pctActual by mutableFloatStateOf(0f); private set
    var rachaMs by mutableLongStateOf(0L); private set
    var mejorRachaMs by mutableLongStateOf(0L); private set
    val repsHechas = mutableStateListOf<RepStats>()
    var ultimaSesion by mutableStateOf<Sesion?>(null); private set
    private val serieEnCurso = ArrayList<PuntoSes>()
    var serieUltima by mutableStateOf<List<PuntoSes>>(emptyList()); private set

    private var faseInicio = 0L
    private var acum = Acumulador()
    private var rachaInicio: Long? = null
    private var ultimaVibracion = 0L
    private var ultimoPitido = -1L
    private var reloj: Job? = null

    val enCurso: Boolean get() = fase == Fase.Preparando || fase == Fase.Aguanta || fase == Fase.Descanso
    val enGracia: Boolean get() = fase == Fase.Aguanta && (transcurridoMs < ajustes.graciaSeg * 1000L || ventanaRecarga)

    fun iniciar() {
        if (!calibrado || enCurso) return
        repsHechas.clear()
        serieEnCurso.clear()
        serieUltima = emptyList()
        repActual = 0
        mejorRachaMs = 0
        ultimaSesion = null
        cambiarFase(Fase.Preparando, 3_000)
        reloj?.cancel()
        reloj = viewModelScope.launch {
            while (isActive) {
                tick()
                delay(50)
            }
        }
    }

    fun detener() {
        if (fase == Fase.Aguanta) cerrarRep()
        terminar()
    }

    fun nuevo() {
        fase = Fase.Parado
        ultimaSesion = null
        serieUltima = emptyList()
        refrescarZona()
    }

    private fun cambiarFase(f: Fase, duracionMs: Long) {
        fase = f
        faseInicio = SystemClock.elapsedRealtime()
        faseDuracionMs = duracionMs
        transcurridoMs = 0
        restanteMs = duracionMs
        ultimoPitido = -1
    }

    private fun tick() {
        val ahora = SystemClock.elapsedRealtime()
        transcurridoMs = ahora - faseInicio
        restanteMs = (faseDuracionMs - transcurridoMs).coerceAtLeast(0)
        refrescarZona()
        when (fase) {
            Fase.Preparando, Fase.Descanso -> {
                val s = ceil(restanteMs / 1000.0).toLong()
                if (s in 1..3 && s != ultimoPitido) { ultimoPitido = s; pitido(corto = true) }
                if (restanteMs == 0L) empezarRep()
            }
            Fase.Aguanta -> {
                if (modo != Modo.Libre && restanteMs == 0L) {
                    cerrarRep()
                    if (modo == Modo.Descenso || repActual >= ajustes.reps) terminar()
                    else { cambiarFase(Fase.Descanso, ajustes.descansoSeg * 1000L); pitido(corto = false) }
                }
            }
            else -> {}
        }
    }

    private fun empezarRep() {
        repActual++
        acum = Acumulador()
        rachaInicio = null
        rachaMs = 0
        pctActual = 0f
        cambiarFase(
            Fase.Aguanta,
            when (modo) {
                Modo.Serie -> ajustes.holdSeg * 1000L
                Modo.Descenso -> (duracionDescensoSeg * 1000).toLong()
                Modo.Libre, Modo.Visor -> Long.MAX_VALUE / 4
            },
        )
        pitido(corto = false)
    }

    private fun cerrarRep() {
        val segundos = (transcurridoMs - ajustes.graciaSeg * 1000L).coerceAtLeast(0) / 1000f
        if (acum.n > 0 && segundos >= 1f) repsHechas.add(acum.stats(segundos))
    }

    private fun terminar() {
        reloj?.cancel()
        reloj = null
        fase = Fase.Terminado
        refrescarZona()
        if (repsHechas.isNotEmpty()) {
            val s = Sesion(System.currentTimeMillis(), modo, ajustes.zonaMin, ajustes.zonaMax, repsHechas.toList())
            ultimaSesion = s
            serieUltima = serieEnCurso.toList()
            historial.add(0, s)
            almacen.guardar(historial)
        }
        pitido(corto = false)
    }

    private fun muestraEntrenamiento(p: Float, ahora: Long) {
        if (fase == Fase.Aguanta && modo != Modo.Visor &&
            (serieEnCurso.isEmpty() || ahora - serieEnCurso.last().t >= 200) && serieEnCurso.size < 20_000
        ) serieEnCurso.add(PuntoSes(ahora, p, zonaMinEf, zonaMaxEf, !enGracia, pulso ?: 0))
        if (fase != Fase.Aguanta || enGracia) return
        val dentro = estado(p) == Estado.EnZona
        acum.add(p, dentro)
        pctActual = acum.pct
        if (dentro) {
            val ini = rachaInicio ?: ahora.also { rachaInicio = it }
            rachaMs = ahora - ini
            if (rachaMs > mejorRachaMs) mejorRachaMs = rachaMs
        } else {
            rachaInicio = null
            rachaMs = 0
            if (ajustes.vibracion && ahora - ultimaVibracion > 1200) {
                ultimaVibracion = ahora
                vibrar()
            }
        }
    }

    // ---------------- Historial ----------------
    val historial = mutableStateListOf<Sesion>().apply { addAll(almacen.cargar()) }

    fun borrarHistorial() {
        historial.clear()
        almacen.guardar(historial)
    }

    fun borrarSesion(s: Sesion) {
        historial.remove(s)
        almacen.guardar(historial)
    }

    // ---------------- Feedback ----------------
    private val tono: ToneGenerator? = try { ToneGenerator(AudioManager.STREAM_MUSIC, 80) } catch (_: Exception) { null }

    private fun pitido(corto: Boolean) {
        if (!ajustes.sonido) return
        tono?.startTone(
            if (corto) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_ACK,
            if (corto) 120 else 250,
        )
    }

    private fun vibrar() {
        val ctx = getApplication<Application>()
        val v: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
            (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        v?.vibrate(VibrationEffect.createOneShot(70, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    // ---------------- Demo ----------------
    private var demo: Job? = null
    private val azar = Random()

    private fun aplicarDemo() {
        demo?.cancel()
        demo = null
        hayDatos = false
        tarado = false
        grafica.clear()
        vitalesDisponible = ajustes.demo
        limpiarVitales()
        if (ajustes.demo) {
            ble.desconectar()
            demo = viewModelScope.launch {
                var t = 0.0
                var n = 0
                var proximoLatido = 0.0
                tarar()
                while (isActive) {
                    delay(50)
                    t += 0.05
                    n++
                    val p = presionDemo(t)
                    val hrDemo = (66 + 4 * sin(t * 0.3) + azar.nextGaussian()).toInt()
                    if (n % 10 == 0) onVitales(hrDemo, (560 + azar.nextGaussian() * 15).toInt(), 7)
                    if (t >= proximoLatido) { latidoTick++; proximoLatido = t + 60.0 / hrDemo }
                    onLectura((DEMO_BASE + p / DEMO_FACTOR + azar.nextGaussian() * 60).toInt())
                }
            }
        }
    }

    private fun presionDemo(t: Double): Double {
        val centro = (zonaMinEf + zonaMaxEf) / 2.0
        val ruido = sin(t * 0.9) * 2.4 + sin(t * 2.7) * 1.1 + sin(t * 0.23) * 1.6
        return when (fase) {
            Fase.Aguanta -> if (pulsoActivo) {
                // al recargar la presión cae y se vuelve a subir
                val k = ((transcurridoMs / 1000.0) - ajustes.profRecarga / ajustes.velocidad) / ajustes.recargaSeg
                centro * (if (k < 0.5) 0.25 else 0.25 + 1.5 * (k - 0.5))
            } else {
                val subida = (transcurridoMs / 1500.0).coerceIn(0.0, 1.0)
                (centro + ruido) * subida
            }
            Fase.Parado, Fase.Terminado -> {
                val c = t % 14.0
                if (c in 3.0..10.0) centro + ruido else 0.0
            }
            else -> 0.0
        }
    }

    init {
        ble.onEstado = { e, nombre ->
            val antes = estadoBle
            estadoBle = e
            if (nombre != null) nombreDispositivo = nombre
            if (e == Ble.Estado.Conectado && antes != Ble.Estado.Conectado) {
                hayDatos = false
                if (ajustes.taraAuto || !tarado) tarar()
            }
            if (e == Ble.Estado.Desconectado) { hayDatos = false; vitalesDisponible = false; limpiarVitales() }
        }
        ble.onLectura = { raw -> if (!ajustes.demo) onLectura(raw) }
        ble.onVitales = { hr, r, f, l -> if (!ajustes.demo) onVitales(hr, r, f, l) }
        if (ajustes.demo) aplicarDemo()
        // Si la placa deja de enviar pulso/SpO2, vaciar los valores
        viewModelScope.launch {
            while (isActive) {
                delay(1000)
                if (!ajustes.demo && vitalesDisponible && SystemClock.elapsedRealtime() - ultimoVital > 3000) {
                    limpiarVitales()
                }
            }
        }

        // Vigilante: si dejan de llegar datos, se marca "sin datos"
        viewModelScope.launch {
            while (isActive) {
                delay(500)
                if (hayDatos && SystemClock.elapsedRealtime() - ultimaLectura > 1500) hayDatos = false
            }
        }
    }

    override fun onCleared() {
        ble.desconectar()
        tono?.release()
        super.onCleared()
    }
}
