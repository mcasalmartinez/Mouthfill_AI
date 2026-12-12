package com.presostatoai.mouthfill.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.presostatoai.mouthfill.AppViewModel
import com.presostatoai.mouthfill.Fuga
import kotlinx.coroutines.delay

/** Calibración de la válvula de aguja que simula la compresión del aire en el descenso. */
@Composable
fun TarjetaValvula(vm: AppViewModel) {
    var volTxt by rememberSaveable { mutableStateOf("150") }
    var midiendo by remember { mutableStateOf(false) }
    var resultado by remember { mutableStateOf<Fuga.Resultado?>(null) }
    var aviso by remember { mutableStateOf<String?>(null) }
    var transcurrido by remember { mutableStateOf(0.0) }
    var pActual by remember { mutableStateOf(0.0) }
    val ts = remember { mutableListOf<Double>() }
    val ps = remember { mutableListOf<Double>() }

    val vol = volTxt.replace(",", ".").toDoubleOrNull() ?: 0.0
    val prof = vm.ajustes.profundidad.toDouble()
    val vel = vm.ajustes.velocidad.toDouble()
    val pRef = (vm.ajustes.zonaMin + vm.ajustes.zonaMax) / 2.0
    val dr = vm.ajustes.profRecarga.toDouble()
    val qObjetivo = if (vol > 0) Fuga.qMedio(vol, vel, prof) else 0.0

    LaunchedEffect(midiendo) {
        if (!midiendo) return@LaunchedEffect
        ts.clear(); ps.clear()
        val ini = System.nanoTime()
        while (midiendo) {
            val p = vm.mbar?.toDouble()
            val t = (System.nanoTime() - ini) / 1e9
            transcurrido = t
            if (p != null) {
                pActual = p
                ts.add(t); ps.add(p)
                // Termina solo cuando la presión ya casi se ha ido
                if (t > 3 && p < 2.0) { midiendo = false }
            }
            if (t > 180) midiendo = false
            delay(100)
        }
        resultado = Fuga.analizar(ts, ps, vol, pRef)
        aviso = if (resultado == null) "Datos insuficientes: parte de unos 25-30 mbar y deja caer la presión al menos 3 s." else null
    }

    Tarjeta {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Etiqueta("Válvula de simulación (aguja SMC)")
            Text(
                "Mide cuánto aire pierde tu válvula y lo compara con el que se comprimiría el aire de las mejillas " +
                    "al bajar de ${dr.toInt()} m (recarga) a ${prof.toInt()} m a ${"%.1f".format(vel)} m/s.",
                color = C.Tenue, style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedTextField(
                value = volTxt,
                onValueChange = { n -> volTxt = n.filter { it.isDigit() || it == '.' || it == ',' } },
                label = { Text("Volumen del circuito = mouthfill recargado (mL)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = C.Acento, unfocusedBorderColor = C.Linea,
                    focusedLabelColor = C.Acento, unfocusedLabelColor = C.Tenue,
                    focusedTextColor = C.Texto, unfocusedTextColor = C.Texto, cursorColor = C.Acento,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            if (vol > 0) {
                Text(
                    "Fuga objetivo: %.1f mL/s constante durante %.0f s. Te debe quedar el %.0f %% del aire de la recarga al llegar al fondo."
                        .format(qObjetivo, (prof - dr) / vel, 100 * (10 + dr) / (10 + prof)),
                    color = C.Texto, style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                "Cómo medir: tara a 0, infla el circuito a ~25-30 mbar, cierra la entrada y pulsa Medir. " +
                    "La válvula debe ser la única fuga. Se para sola al llegar a 0.",
                color = C.Tenue, style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                onClick = { resultado = null; aviso = null; midiendo = !midiendo },
                enabled = vm.tarado && vm.calibrado && vol > 0,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = if (midiendo) C.Alto else C.Acento, contentColor = C.Fondo),
            ) { Text(if (midiendo) "Parar y analizar" else "Medir fuga", style = MaterialTheme.typography.titleMedium) }
            if (!(vm.tarado && vm.calibrado)) {
                Text("Antes necesitas tara y calibración.", color = C.Bajo, style = MaterialTheme.typography.bodyMedium)
            }
            if (midiendo) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("%.1f mbar".format(pActual), color = C.Acento, style = MaterialTheme.typography.titleMedium)
                    Text("%.0f s".format(transcurrido), color = C.Tenue, style = MaterialTheme.typography.bodyMedium)
                }
            }
            aviso?.let { Text(it, color = C.Alto, style = MaterialTheme.typography.bodyMedium) }

            resultado?.let { r ->
                val ratio = r.qRef / qObjetivo
                val v = Fuga.veredicto(ratio)
                val color = when (v) {
                    Fuga.Veredicto.Correcta -> C.Zona
                    Fuga.Veredicto.MuyAbierta -> C.Alto
                    Fuga.Veredicto.MuyCerrada -> C.Bajo
                }
                val titulo = when (v) {
                    Fuga.Veredicto.Correcta -> "Apertura correcta"
                    Fuga.Veredicto.MuyAbierta -> "Demasiado abierta"
                    Fuga.Veredicto.MuyCerrada -> "Demasiado cerrada"
                }
                val consejo = when (v) {
                    Fuga.Veredicto.Correcta -> "La fuga coincide con la compresión media del descenso (±25 %)."
                    Fuga.Veredicto.MuyAbierta -> "Pierdes %.0f %% más aire del que comprimiría el agua. Cierra un poco la aguja.".format((ratio - 1) * 100)
                    Fuga.Veredicto.MuyCerrada -> "Pierdes %.0f %% menos aire del necesario. Abre un poco la aguja.".format((1 - ratio) * 100)
                }
                val eq = Fuga.profEquivalente(vol, vel, r.qRef)
                Text(titulo, color = color, style = MaterialTheme.typography.headlineSmall)
                Text(consejo, color = C.Texto, style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Fuga medida: %.1f mL/s a %.0f mbar (objetivo %.1f) · ratio %.2f×\n".format(r.qRef, pRef, qObjetivo, ratio) +
                        "Con esta apertura te quedaría el %.0f %% del aire al final (objetivo %.0f %%), como bajar hasta ${if (eq > 0) "%.0f m".format(eq) else "menos de 0 m"}.\n"
                        .format(maxOf(0.0, 100 * (1 - r.qRef * (prof - dr) / vel / vol)), 100 * (10 + dr) / (10 + prof)) +
                        "Caída %.1f → %.1f mbar en %.0f s · modelo ${r.modelo} (R² %.2f)".format(r.pIni, r.pFin, r.duracionSeg, r.r2),
                    color = C.Tenue, style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
