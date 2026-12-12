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

        Text(
            "PresostatoAI · Mouthfill 1.0\nSensor HX710B + ESP32-C6 por Bluetooth LE",
            color = C.Tenue, style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(8.dp))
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
