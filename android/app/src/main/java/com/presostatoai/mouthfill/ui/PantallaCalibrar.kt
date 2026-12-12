package com.presostatoai.mouthfill.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.presostatoai.mouthfill.AppViewModel

private fun fmtCuentas(v: Double) = "%,.0f".format(v)

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PantallaCalibrar(vm: AppViewModel, onConectar: () -> Unit) {
    var deltaTxt by rememberSaveable { mutableStateOf("") }
    var mbarTxt by rememberSaveable { mutableStateOf("25") }
    var mensaje by rememberSaveable { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Cabecera("Calibración", "Sensor y manómetro", vm, onConectar)

        // Lectura en vivo
        Tarjeta {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Etiqueta("Lectura en vivo")
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (vm.tarado && vm.hayDatos) fmtCuentas(vm.delta) else "—",
                            style = Tipo.CifraMedia, color = C.Acento,
                        )
                        Text("cuentas sobre la tara", color = C.Tenue, style = MaterialTheme.typography.bodyMedium)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            vm.mbar?.let { "%.2f".format(it) } ?: "—",
                            style = Tipo.CifraMedia, color = C.Texto,
                        )
                        Text("mbar", color = C.Tenue, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Crudo ${if (vm.hayDatos) fmtCuentas(vm.crudo.toDouble()) else "—"}", color = C.Tenue, style = MaterialTheme.typography.bodyMedium)
                    Text("Máx ${fmtCuentas(vm.maxDelta)}", color = C.Tenue, style = MaterialTheme.typography.bodyMedium)
                    Text("${"%.0f".format(vm.hz)} lect/s", color = C.Tenue, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        // Paso 1: cero
        Tarjeta {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NumeroPaso(1, hecho = vm.tarado)
                    Text("Cero (tara)", style = MaterialTheme.typography.titleMedium, color = C.Texto, modifier = Modifier.padding(start = 10.dp))
                }
                Text(
                    "Sin presión en el sensor (manómetro a 0), pulsa Tara. También reinicia el máximo.",
                    color = C.Tenue, style = MaterialTheme.typography.bodyMedium,
                )
                FilledTonalButton(
                    onClick = { vm.tarar() },
                    enabled = vm.conectado && !vm.tarando,
                    shape = RoundedCornerShape(14.dp),
                ) { Text(if (vm.tarando) "Tarando…" else if (vm.tarado) "Repetir tara" else "Hacer tara") }
            }
        }

        // Paso 2: referencia
        Tarjeta {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NumeroPaso(2, hecho = vm.ajustes.factor != null)
                    Text("Punto de referencia", style = MaterialTheme.typography.titleMedium, color = C.Texto, modifier = Modifier.padding(start = 10.dp))
                }
                Text(
                    "Sube la presión hasta un valor conocido del manómetro (p. ej. 25 mbar). " +
                        "Usa el máximo alcanzado o la lectura actual si la mantienes estable, o escribe las cuentas a mano.",
                    color = C.Tenue, style = MaterialTheme.typography.bodyMedium,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(
                        onClick = { deltaTxt = "%.0f".format(vm.maxDelta) },
                        enabled = vm.maxDelta > 0,
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Usar máx") }
                    OutlinedButton(
                        onClick = { deltaTxt = "%.0f".format(vm.delta) },
                        enabled = vm.tarado && vm.hayDatos,
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Usar actual") }
                    TextButton(onClick = { vm.reiniciarMax() }) { Text("Reiniciar máx") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Campo(deltaTxt, { deltaTxt = it }, "Cuentas (delta)", Modifier.weight(1.4f))
                    Text("=", color = C.Tenue, fontSize = 22.sp)
                    Campo(mbarTxt, { mbarTxt = it }, "mbar", Modifier.weight(1f))
                }
                Button(
                    onClick = {
                        val d = deltaTxt.replace(",", ".").replace(" ", "").toDoubleOrNull()
                        val m = mbarTxt.replace(",", ".").toDoubleOrNull()
                        mensaje = if (d != null && m != null && vm.calibrar(d, m)) "Calibración guardada ✓"
                        else "Revisa los valores: deben ser números positivos."
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = C.Zona, contentColor = C.Fondo),
                ) { Text("Guardar calibración", style = MaterialTheme.typography.titleMedium) }
                mensaje?.let {
                    Text(it, color = if (it.endsWith("✓")) C.Zona else C.Alto, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        // Calibración actual
        Tarjeta {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Etiqueta("Calibración actual")
                val f = vm.ajustes.factor
                if (f == null) {
                    Text(
                        if (vm.ajustes.demo) "Sin calibrar (la demo usa una calibración simulada)" else "Sin calibrar",
                        color = C.Bajo, style = MaterialTheme.typography.titleMedium,
                    )
                } else {
                    Text("1 mbar = ${fmtCuentas(1 / f)} cuentas", color = C.Texto, style = MaterialTheme.typography.titleMedium)
                    Text(vm.ajustes.calibInfo, color = C.Tenue, style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Invertir signo", color = C.Texto, style = MaterialTheme.typography.bodyLarge)
                        Text("Si al soplar los valores bajan en vez de subir", color = C.Tenue, style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(
                        checked = vm.ajustes.invertir,
                        onCheckedChange = { v -> vm.actualizar { it.copy(invertir = v) } },
                        colors = SwitchDefaults.colors(checkedTrackColor = C.Acento),
                    )
                }
                if (f != null) {
                    TextButton(onClick = { vm.borrarCalibracion(); mensaje = null }) {
                        Text("Borrar calibración", color = C.Alto)
                    }
                }
            }
        }
        TarjetaValvula(vm)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun NumeroPaso(n: Int, hecho: Boolean) {
    if (hecho) {
        Icon(Icons.Rounded.CheckCircle, null, tint = C.Zona, modifier = Modifier.size(28.dp))
    } else {
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(C.Acento.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center,
        ) { Text("$n", color = C.Acento, fontWeight = FontWeight.Bold) }
    }
}

@Composable
internal fun Campo(valor: String, onCambio: (String) -> Unit, etiqueta: String, modifier: Modifier) {
    OutlinedTextField(
        value = valor,
        onValueChange = { nuevo -> onCambio(nuevo.filter { it.isDigit() || it == '.' || it == ',' || it == '-' }) },
        label = { Text(etiqueta) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = C.Acento,
            unfocusedBorderColor = C.Linea,
            focusedLabelColor = C.Acento,
            unfocusedLabelColor = C.Tenue,
            focusedTextColor = C.Texto,
            unfocusedTextColor = C.Texto,
            cursorColor = C.Acento,
        ),
        modifier = modifier,
    )
}
