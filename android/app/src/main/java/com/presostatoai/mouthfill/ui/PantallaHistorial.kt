package com.presostatoai.mouthfill.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.presostatoai.mouthfill.AppViewModel
import com.presostatoai.mouthfill.Modo
import com.presostatoai.mouthfill.Sesion
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PantallaHistorial(vm: AppViewModel) {
    var confirmar by remember { mutableStateOf(false) }
    var abierta by remember { mutableStateOf<Sesion?>(null) }
    val fecha = remember { SimpleDateFormat("EEE d MMM · HH:mm", Locale("es", "ES")) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Logo(Modifier.size(40.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Historial", style = MaterialTheme.typography.headlineMedium, color = C.Texto)
                    Text("${vm.historial.size} sesiones", style = MaterialTheme.typography.bodyMedium, color = C.Tenue)
                }
                if (vm.historial.isNotEmpty()) {
                    IconButton(onClick = { confirmar = true }) {
                        Icon(Icons.Rounded.DeleteOutline, "Borrar todo", tint = C.Tenue)
                    }
                }
            }
        }

        if (vm.historial.isNotEmpty()) {
            item { Resumen(vm.historial) }
        } else {
            item {
                Tarjeta {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.Timeline, null, tint = C.Tenue, modifier = Modifier.size(40.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("Aún no hay entrenamientos", color = C.Texto, style = MaterialTheme.typography.titleMedium)
                        Text("Tus sesiones aparecerán aquí al terminarlas.", color = C.Tenue, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        items(vm.historial, key = { it.fecha }) { s ->
            Tarjeta(Modifier.clickable { abierta = if (abierta == s) null else s }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(fecha.format(Date(s.fecha)).replaceFirstChar { it.uppercase() }, color = C.Texto, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${when (s.modo) { Modo.Serie -> "Serie"; Modo.Libre -> "Libre"; Modo.Descenso -> "Descenso"; Modo.Visor -> "Visor" }} · ${s.reps.size} apneas · zona ${"%.1f".format(s.zonaMin)}–${"%.1f".format(s.zonaMax)}",
                                color = C.Tenue, style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        val color = when {
                            s.enZonaPct >= 80f -> C.Zona
                            s.enZonaPct >= 50f -> C.Bajo
                            else -> C.Alto
                        }
                        Text("${"%.0f".format(s.enZonaPct)}%", color = color, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        BarrasReps(s.reps.map { it.enZonaPct }, Modifier.weight(1f), alto = 26.dp)
                        Text(
                            "media ${"%.1f".format(s.media)} ±${"%.1f".format(s.desv)} mbar",
                            color = C.Tenue, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (abierta == s) {
                        ResultadoSesion(s)
                        TextButton(onClick = { vm.borrarSesion(s); abierta = null }) {
                            Text("Borrar esta sesión", color = C.Alto)
                        }
                    }
                }
            }
        }
    }

    if (confirmar) {
        AlertDialog(
            onDismissRequest = { confirmar = false },
            title = { Text("¿Borrar todo el historial?") },
            text = { Text("Se eliminarán las ${vm.historial.size} sesiones guardadas.") },
            confirmButton = {
                TextButton(onClick = { vm.borrarHistorial(); confirmar = false }) { Text("Borrar", color = C.Alto) }
            },
            dismissButton = { TextButton(onClick = { confirmar = false }) { Text("Cancelar") } },
            containerColor = C.Panel,
        )
    }
}

@Composable
private fun Resumen(lista: List<Sesion>) {
    val ultimas = lista.take(10)
    Tarjeta {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Etiqueta("Últimas ${ultimas.size} sesiones")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Dato("En zona", "${"%.0f".format(ultimas.map { it.enZonaPct }.average())}%", color = C.Zona)
                Dato("Mejor", "${"%.0f".format(ultimas.maxOf { it.enZonaPct })}%")
                Dato("Estab. ±", "%.1f".format(ultimas.map { it.desv }.average()))
            }
            // Evolución (más antigua a la izquierda)
            Tendencia(ultimas.reversed().map { it.enZonaPct }, Modifier.fillMaxWidth().height(90.dp).padding(top = 6.dp))
        }
    }
}
