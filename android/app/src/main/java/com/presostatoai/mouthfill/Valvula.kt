package com.presostatoai.mouthfill

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Cálculos para ajustar la válvula de aguja que simula la compresión del aire en el descenso.
 *
 * Idea: al bajar, el volumen de aire pasa de V0 a V0/(1 + d/10). En seco, el circuito conserva su
 * volumen, así que la válvula debe sacar justo el aire que el agua "comprimiría".
 * Todos los caudales se expresan en mL/s medidos a presión ambiente.
 */
object Fuga {
    const val P_ATM = 1013.0 // mbar

    enum class Veredicto { MuyCerrada, Correcta, MuyAbierta }

    data class Resultado(
        val modelo: String,        // "orificio" (turbulento) o "laminar"
        val r2: Double,            // calidad del ajuste (1 = perfecto)
        val qRef: Double,          // mL/s a la presión de referencia
        val dpdtRef: Double,       // mbar/s a la presión de referencia (negativo)
        val pIni: Double,
        val pFin: Double,
        val duracionSeg: Double,
    )

    /**
     * El aire del mouthfill (volumen v0 en el momento de la recarga, a profundidad dr) se comprime al seguir
     * bajando: V(d) = v0·(10+dr)/(10+d). El circuito seco conserva su volumen, así que la válvula debe
     * sacar justo lo que se comprimiría: caudal(d) = v0·vel·(10+dr)/(10+d)²  (mL/s)
     */
    fun qIdeal(v0: Double, vel: Double, prof: Double, dr: Double = 0.0) =
        v0 * vel * (10.0 + dr) / (10.0 + prof).pow(2)

    /** Fuga constante que pierde el mismo aire total que la compresión entre dr y profMax: v0·vel/(10+profMax) */
    fun qMedio(v0: Double, vel: Double, profMax: Double) = v0 * vel / (10.0 + profMax)

    /** Profundidad final que simula una fuga constante q (la compresión media coincide con la de bajar hasta ahí) */
    fun profEquivalente(v0: Double, vel: Double, q: Double): Double = v0 * vel / q - 10.0

    fun veredicto(ratio: Double) = when {
        ratio < 0.8 -> Veredicto.MuyCerrada
        ratio > 1.25 -> Veredicto.MuyAbierta
        else -> Veredicto.Correcta
    }

    /** Volumen del circuito inyectando un volumen conocido (válvula cerrada): V = ΔV·P0/ΔP */
    fun volumenPorInyeccion(deltaVMl: Double, deltaPmbar: Double): Double? =
        if (deltaVMl > 0 && deltaPmbar > 1.0) deltaVMl * P_ATM / deltaPmbar else null

    private class Ajuste(val pendiente: Double, val r2: Double)

    private fun regresion(x: List<Double>, y: List<Double>): Ajuste? {
        val n = x.size
        if (n < 3) return null
        val mx = x.average()
        val my = y.average()
        var sxx = 0.0; var sxy = 0.0; var syy = 0.0
        for (i in 0 until n) {
            sxx += (x[i] - mx) * (x[i] - mx)
            sxy += (x[i] - mx) * (y[i] - my)
            syy += (y[i] - my) * (y[i] - my)
        }
        if (sxx <= 0.0 || syy <= 0.0) return null
        val b = sxy / sxx
        val r2 = (sxy * sxy) / (sxx * syy)
        return Ajuste(b, r2)
    }

    /**
     * Analiza una caída de presión con la válvula como única fuga.
     * t en segundos, p en mbar (sobrepresión), volMl = volumen de aire del circuito.
     * Prueba dos modelos y se queda con el que mejor ajusta:
     *  - orificio/turbulento:  dP/dt = -c·√P   (√P es lineal en el tiempo)
     *  - laminar:              dP/dt = -k·P    (ln P es lineal en el tiempo)
     */
    fun analizar(t: List<Double>, p: List<Double>, volMl: Double, pRef: Double): Resultado? {
        val idx = p.indices.filter { p[it] >= 2.0 }
        if (idx.size < 8) return null
        val tt = idx.map { t[it] }
        val pp = idx.map { p[it] }
        val dur = tt.last() - tt.first()
        if (dur < 3.0) return null

        val a = regresion(tt, pp.map { sqrt(it) })
        val b = regresion(tt, pp.map { ln(it) })
        val cA = a?.let { -2.0 * it.pendiente }
        val kB = b?.let { -it.pendiente }
        val okA = a != null && cA != null && cA > 0
        val okB = b != null && kB != null && kB > 0
        if (!okA && !okB) return null

        val usaA = okA && (!okB || a!!.r2 >= b!!.r2)
        val dpdt: Double
        val modelo: String
        val r2: Double
        if (usaA) {
            dpdt = -cA!! * sqrt(pRef); modelo = "orificio"; r2 = a!!.r2
        } else {
            dpdt = -kB!! * pRef; modelo = "laminar"; r2 = b!!.r2
        }
        return Resultado(
            modelo = modelo,
            r2 = r2,
            qRef = volMl / P_ATM * abs(dpdt),
            dpdtRef = dpdt,
            pIni = pp.first(),
            pFin = pp.last(),
            duracionSeg = dur,
        )
    }

    @Suppress("unused")
    fun presionDemoCaida(t: Double, p0: Double, c: Double): Double {
        val s = sqrt(p0) - c / 2.0 * t
        return if (s <= 0) 0.0 else s * s
    }

    @Suppress("unused")
    private fun silenciaExp() = exp(0.0)
}
