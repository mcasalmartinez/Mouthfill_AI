package com.presostatoai.mouthfill

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.sqrt

enum class Estado { SinDatos, Bajo, EnZona, Alto }
enum class Modo { Serie, Libre, Descenso, Visor }
enum class Fase { Parado, Preparando, Aguanta, Descanso, Terminado }

data class Ajustes(
    val zonaMin: Float = 22f,
    val zonaMax: Float = 28f,
    val suavizado: Int = 5,          // nº de lecturas promediadas (~20 lecturas/s)
    val graciaSeg: Int = 2,          // segundos al inicio de cada apnea que no puntúan
    val holdSeg: Int = 20,
    val profundidad: Int = 50,       // m (modo Descenso)
    val velocidad: Float = 1.0f,     // m/s de descenso simulado
    val profRecarga: Int = 12,      // m a la que se recarga el mouthfill (0 = sin recarga)
    val recargaSeg: Int = 6,         // s que dura la recarga (no puntúa)
    val descansoSeg: Int = 20,
    val reps: Int = 5,
    val vibracion: Boolean = true,
    val sonido: Boolean = true,
    val taraAuto: Boolean = true,
    val pantallaEncendida: Boolean = true,
    val demo: Boolean = false,
    val factor: Double? = null,      // mbar por cuenta
    val invertir: Boolean = false,
    val calibInfo: String = "",
    val suavizadoVitales: Int = 4,   // segundos de media para pulso y SpO2
    val spo2Offset: Float = 0f,      // ajuste de SpO2 (puntos %) calibrado contra un oxímetro de referencia
)

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("mouthfill", Context.MODE_PRIVATE)

    fun cargar(): Ajustes {
        val d = Ajustes()
        return Ajustes(
            zonaMin = sp.getFloat("zonaMin", d.zonaMin),
            zonaMax = sp.getFloat("zonaMax", d.zonaMax),
            suavizado = sp.getInt("suavizado", d.suavizado),
            graciaSeg = sp.getInt("graciaSeg", d.graciaSeg),
            holdSeg = sp.getInt("holdSeg", d.holdSeg),
            profundidad = sp.getInt("profundidad", d.profundidad),
            velocidad = sp.getFloat("velocidad", d.velocidad),
            profRecarga = sp.getInt("profRecarga", d.profRecarga),
            recargaSeg = sp.getInt("recargaSeg", d.recargaSeg),
            descansoSeg = sp.getInt("descansoSeg", d.descansoSeg),
            reps = sp.getInt("reps", d.reps),
            vibracion = sp.getBoolean("vibracion", d.vibracion),
            sonido = sp.getBoolean("sonido", d.sonido),
            taraAuto = sp.getBoolean("taraAuto", d.taraAuto),
            pantallaEncendida = sp.getBoolean("pantallaEncendida", d.pantallaEncendida),
            demo = sp.getBoolean("demo", d.demo),
            factor = sp.getString("factor", null)?.toDoubleOrNull(),
            invertir = sp.getBoolean("invertir", d.invertir),
            calibInfo = sp.getString("calibInfo", "") ?: "",
            spo2Offset = sp.getFloat("spo2Offset", d.spo2Offset),
            suavizadoVitales = sp.getInt("suavizadoVitales", d.suavizadoVitales),
        )
    }

    fun guardar(a: Ajustes) {
        sp.edit()
            .putFloat("zonaMin", a.zonaMin)
            .putFloat("zonaMax", a.zonaMax)
            .putInt("suavizado", a.suavizado)
            .putInt("graciaSeg", a.graciaSeg)
            .putInt("holdSeg", a.holdSeg)
            .putInt("profundidad", a.profundidad)
            .putFloat("velocidad", a.velocidad)
            .putInt("profRecarga", a.profRecarga)
            .putInt("recargaSeg", a.recargaSeg)
            .putInt("descansoSeg", a.descansoSeg)
            .putInt("reps", a.reps)
            .putBoolean("vibracion", a.vibracion)
            .putBoolean("sonido", a.sonido)
            .putBoolean("taraAuto", a.taraAuto)
            .putBoolean("pantallaEncendida", a.pantallaEncendida)
            .putBoolean("demo", a.demo)
            .putString("factor", a.factor?.toString())
            .putBoolean("invertir", a.invertir)
            .putString("calibInfo", a.calibInfo)
            .putFloat("spo2Offset", a.spo2Offset)
            .putInt("suavizadoVitales", a.suavizadoVitales)
            .apply()
    }
}

/** Resultado de una apnea / repetición */
data class RepStats(
    val duracionSeg: Float,
    val enZonaPct: Float,
    val media: Float,
    val desv: Float,
    val min: Float,
    val max: Float,
)

data class Sesion(
    val fecha: Long,
    val modo: Modo,
    val zonaMin: Float,
    val zonaMax: Float,
    val reps: List<RepStats>,
) {
    val duracionTotal: Float get() = reps.sumOf { it.duracionSeg.toDouble() }.toFloat()
    val enZonaPct: Float
        get() = if (duracionTotal <= 0f) 0f
        else (reps.sumOf { (it.enZonaPct * it.duracionSeg).toDouble() } / duracionTotal).toFloat()
    val media: Float
        get() = if (duracionTotal <= 0f) 0f
        else (reps.sumOf { (it.media * it.duracionSeg).toDouble() } / duracionTotal).toFloat()
    val desv: Float
        get() = if (reps.isEmpty()) 0f else reps.map { it.desv }.average().toFloat()
}

/** Acumula estadísticas de una repetición muestra a muestra */
class Acumulador {
    var n = 0; private set
    private var dentro = 0
    private var suma = 0.0
    private var suma2 = 0.0
    private var mn = Float.MAX_VALUE
    private var mx = -Float.MAX_VALUE

    fun add(v: Float, enZona: Boolean) {
        n++
        if (enZona) dentro++
        suma += v
        suma2 += v.toDouble() * v
        if (v < mn) mn = v
        if (v > mx) mx = v
    }

    val pct: Float get() = if (n == 0) 0f else dentro * 100f / n
    val media: Float get() = if (n == 0) 0f else (suma / n).toFloat()
    val desv: Float
        get() {
            if (n < 2) return 0f
            val m = suma / n
            return sqrt(((suma2 / n) - m * m).coerceAtLeast(0.0)).toFloat()
        }

    fun stats(duracionSeg: Float) = RepStats(
        duracionSeg = duracionSeg,
        enZonaPct = pct,
        media = media,
        desv = desv,
        min = if (n == 0) 0f else mn,
        max = if (n == 0) 0f else mx,
    )
}

class Historial(ctx: Context) {
    private val fichero = File(ctx.filesDir, "historial.json")

    fun cargar(): List<Sesion> = try {
        if (!fichero.exists()) emptyList() else {
            val arr = JSONArray(fichero.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val rs = o.getJSONArray("reps")
                Sesion(
                    fecha = o.getLong("fecha"),
                    modo = Modo.valueOf(o.getString("modo")),
                    zonaMin = o.getDouble("zonaMin").toFloat(),
                    zonaMax = o.getDouble("zonaMax").toFloat(),
                    reps = (0 until rs.length()).map { j ->
                        val r = rs.getJSONObject(j)
                        RepStats(
                            r.getDouble("dur").toFloat(), r.getDouble("pct").toFloat(),
                            r.getDouble("media").toFloat(), r.getDouble("desv").toFloat(),
                            r.getDouble("min").toFloat(), r.getDouble("max").toFloat(),
                        )
                    },
                )
            }
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun guardar(lista: List<Sesion>) {
        val arr = JSONArray()
        lista.forEach { s ->
            val rs = JSONArray()
            s.reps.forEach { r ->
                rs.put(
                    JSONObject().put("dur", r.duracionSeg.toDouble()).put("pct", r.enZonaPct.toDouble())
                        .put("media", r.media.toDouble()).put("desv", r.desv.toDouble())
                        .put("min", r.min.toDouble()).put("max", r.max.toDouble())
                )
            }
            arr.put(
                JSONObject().put("fecha", s.fecha).put("modo", s.modo.name)
                    .put("zonaMin", s.zonaMin.toDouble()).put("zonaMax", s.zonaMax.toDouble())
                    .put("reps", rs)
            )
        }
        fichero.writeText(arr.toString())
    }
}
