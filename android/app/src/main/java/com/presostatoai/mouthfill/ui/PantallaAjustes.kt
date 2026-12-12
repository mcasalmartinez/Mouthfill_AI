package com.presostatoai.mouthfill.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.presostatoai.mouthfill.AppViewModel
import com.presostatoai.mouthfill.Ble
import kotlin.math.roundToInt

@Composable
fun PantallaAjustes(vm: AppViewModel, onConectar: () -> Unit) {
    val a = vm.ajustes
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Cabecera("Ajustes", "Preferencias", vm, onConectar)

        Tarjeta {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Etiqueta("Zona ideal")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Paso("Mínimo (mbar)", "%.1f".format(a.zonaMin),
                        { vm.actualizar { it.copy(zonaMin = (it.zonaMin - 0.5f).coerceAtLeast(0f)) } },
                        { vm.actualizar { it.copy(zonaMin = (it.zonaMin + 0.5f).coerceAtMost(it.zonaMax - 0.5f)) } })
                    Paso("Máximo (mbar)", "%.1f".format(a.zonaMax),
                        { vm.actualizar { it.copy(zonaMax = (it.zonaMax - 0.5f).coerceAtLeast(it.zonaMin + 0.5f)) } },
                        { vm.actualizar { it.copy(zonaMax = (it.zonaMax + 0.5f).coerceAtMost(200f)) } })
                }
                HorizontalDivider(color = C.Linea)
                Etiqueta("Gracia al inicio de cada apnea: ${a.graciaSeg} s")
                Text(
                    "Tiempo para llenar la boca que no cuenta en la puntuación.",
                    color = C.Tenue, style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = a.graciaSeg.toFloat(),
                    onValueChange = { v -> vm.actualizar { it.copy(graciaSeg = v.roundToInt()) } },
                    valueRange = 0f..5f, steps = 4,
                    colors = SliderDefaults.colors(thumbColor = C.Acento, activeTrackColor = C.Acento, inactiveTrackColor = C.Pista, activeTickColor = C.Fondo.copy(alpha = 0.5f), inactiveTickColor = C.Tenue.copy(alpha = 0.5f)),
                )
            }
        }

        Tarjeta {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val segs = a.suavizado / maxOf(vm.hz, 1f)
                Etiqueta("Suavizado: media de ${a.suavizado} lecturas")
                Text(
                    if (vm.hz > 1f) "≈ ${"%.2f".format(segs)} s. Más alto = más estable pero responde más lento."
                    else "Más alto = más estable pero responde más lento.",
                    color = C.Tenue, style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = a.suavizado.toFloat(),
                    onValueChange = { v -> vm.actualizar { it.copy(suavizado = v.roundToInt().coerceIn(1, 40)) } },
                    valueRange = 1f..40f,
                    colors = SliderDefaults.colors(thumbColor = C.Acento, activeTrackColor = C.Acento, inactiveTrackColor = C.Pista, activeTickColor = C.Fondo.copy(alpha = 0.5f), inactiveTickColor = C.Tenue.copy(alpha = 0.5f)),
                )
            }
        }

        Tarjeta {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Etiqueta("Avisos")
                Interruptor("Vibrar al salir de la zona", a.vibracion) { v -> vm.actualizar { it.copy(vibracion = v) } }
                Interruptor("Pitidos de inicio y cuenta atrás", a.sonido) { v -> vm.actualizar { it.copy(sonido = v) } }
                Interruptor("Mantener la pantalla encendida", a.pantallaEncendida) { v -> vm.actualizar { it.copy(pantallaEncendida = v) } }
            }
        }

        Tarjeta {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Etiqueta("Sensor")
                val estado = when {
                    a.demo -> "Modo demo (datos simulados)"
                    vm.estadoBle == Ble.Estado.Conectado -> "Conectado a ${vm.nombreDispositivo ?: "PresostatoAI"}"
                    vm.estadoBle == Ble.Estado.Buscando -> "Buscando PresostatoAI…"
                    vm.estadoBle == Ble.Estado.Conectando -> "Conectando…"
                    else -> "Desconectado"
                }
                Text(estado, color = C.Texto, style = MaterialTheme.typography.titleMedium)
                if (!a.demo) {
                    if (vm.estadoBle == Ble.Estado.Desconectado) {
                        Button(onClick = onConectar, shape = RoundedCornerShape(14.dp)) { Text("Conectar") }
                    } else {
                        OutlinedButton(onClick = { vm.desconectar() }, shape = RoundedCornerShape(14.dp)) { Text("Desconectar") }
                    }
                }
                Interruptor("Tara automática al conectar", a.taraAuto) { v -> vm.actualizar { it.copy(taraAuto = v) } }
                Interruptor("Modo demo (sin sensor)", a.demo) { v -> vm.actualizar { it.copy(demo = v) } }
            }
        }

        TarjetaPulso(vm)

        Text(
            "MouthfillAI · versión ${versionApp(LocalContext.current)}\nSensores HX710B (presión) y MAX30102 (pulso, SpO₂) + ESP32-C6 por Bluetooth LE",
            color = C.Tenue, style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(8.dp))
    }
}

/** Pulso y SpO2: lectura en vivo y calibración del SpO2 contra un oxímetro de referencia */
@Composable
private fun TarjetaPulso(vm: AppViewModel) {
    var refTxt by rememberSaveable { mutableStateOf("") }
    var mensaje by rememberSaveable { mutableStateOf<String?>(null) }
    val off = vm.ajustes.spo2Offset
    Tarjeta {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Etiqueta("Pulso y SpO₂ (MAX30102)")
            if (!vm.vitalesDisponible) {
                Text(
                    "Sin datos del sensor de pulso. Comprueba que la placa tiene el firmware nuevo y está conectada.",
                    color = C.Tenue, style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(vm.pulso?.let { "$it lpm" } ?: "— lpm", color = C.Texto, style = MaterialTheme.typography.titleMedium)
                    Text(vm.spo2?.let { "SpO₂ %.1f %%".format(it) } ?: "SpO₂ —", color = C.Texto, style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    if (!vm.dedoPuesto) "Apoya el dedo sobre el sensor, sin apretar y sin moverlo."
                    else "Sin ajuste: ${vm.spo2Sin?.let { "%.1f %%".format(it) } ?: "midiendo…"} · ajuste actual ${"%+.1f".format(off)} puntos",
                    color = C.Tenue, style = MaterialTheme.typography.bodyMedium,
                )
                HorizontalDivider(color = C.Linea)
                Etiqueta("Suavizado: media de ${vm.ajustes.suavizadoVitales} s")
                Text(
                    "Promedia el pulso y el SpO₂ de los últimos segundos. Más alto = más estable, pero tarda más en reaccionar.",
                    color = C.Tenue, style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = vm.ajustes.suavizadoVitales.toFloat(),
                    onValueChange = { v -> vm.actualizar { it.copy(suavizadoVitales = v.roundToInt().coerceIn(1, 20)) } },
                    valueRange = 1f..20f, steps = 18,
                    colors = SliderDefaults.colors(thumbColor = C.Acento, activeTrackColor = C.Acento, inactiveTrackColor = C.Pista, activeTickColor = C.Fondo.copy(alpha = 0.5f), inactiveTickColor = C.Tenue.copy(alpha = 0.5f)),
                )
                HorizontalDivider(color = C.Linea)
                Text(
                    "El pulso no necesita calibración. El SpO₂ sale de una fórmula genérica: para afinarlo, ponte a la vez este sensor y un " +
                        "oxímetro de dedo, espera ~20 s con valores estables, escribe lo que marca el oxímetro y pulsa Calibrar.",
                    color = C.Tenue, style = MaterialTheme.typography.bodyMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Campo(refTxt, { refTxt = it }, "SpO₂ del oxímetro (%)", Modifier.weight(1f))
                    Button(
                        onClick = {
                            val ref = refTxt.replace(",", ".").toFloatOrNull()
                            mensaje = if (ref != null && vm.calibrarSpO2(ref)) "SpO₂ calibrado ✓"
                            else "Necesitas el dedo puesto y un valor entre 50 y 100."
                        },
                        enabled = vm.spo2Sin != null,
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("Calibrar") }
                }
                mensaje?.let {
                    Text(it, color = if (it.endsWith("✓")) C.Zona else C.Alto, style = MaterialTheme.typography.bodyMedium)
                }
                if (off != 0f) {
                    OutlinedButton(onClick = { vm.restablecerSpO2(); mensaje = null }, shape = RoundedCornerShape(14.dp)) {
                        Text("Restablecer ajuste")
                    }
                }
            }
        }
    }
}

@Composable
private fun Interruptor(texto: String, valor: Boolean, onCambio: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(texto, color = C.Texto, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(
            checked = valor,
            onCheckedChange = onCambio,
            colors = SwitchDefaults.colors(checkedTrackColor = C.Acento),
        )
    }
}
