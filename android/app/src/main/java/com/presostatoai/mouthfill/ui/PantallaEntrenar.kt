package com.presostatoai.mouthfill.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.presostatoai.mouthfill.AppViewModel
import com.presostatoai.mouthfill.Estado
import com.presostatoai.mouthfill.Fase
import com.presostatoai.mouthfill.Modo
import com.presostatoai.mouthfill.Sesion
import kotlin.math.ceil

fun fmtSeg(ms: Long): String {
    val s = ms / 1000
    return if (s >= 60) "%d:%02d".format(s / 60, s % 60) else "$s s"
}

@Composable
fun Cabecera(titulo: String, subtitulo: String, vm: AppViewModel, onConectar: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Logo(Modifier.size(40.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.headlineMedium, color = C.Texto, maxLines = 1)
            Text(subtitulo, style = MaterialTheme.typography.bodyMedium, color = C.Tenue, maxLines = 1)
        }
        ChipConexion(vm, onConectar)
    }
}

@Composable
fun PantallaEntrenar(vm: AppViewModel, onConectar: () -> Unit, onIrCalibrar: () -> Unit) {
    val p = vm.mbar
    val estado = vm.estado(p)
    var ampliado by rememberSaveable { mutableIntStateOf(0) }   // 0 normal, 1 dial, 2 gráfica
    val dobleToque = { destino: Int ->
        Modifier.pointerInput(destino) {
            detectTapGestures(onDoubleTap = { ampliado = if (ampliado == destino) 0 else destino })
        }
    }

    Column(Modifier.fillMaxSize()) {
        when {
            // Un solo elemento a pantalla completa (doble toque para volver)
            ampliado == 1 -> Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).then(dobleToque(1))) {
                Dial(vm, p, estado, Modifier.fillMaxSize())
            }
            ampliado == 2 -> Tarjeta(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp).then(dobleToque(2)), 14.dp) {
                PanelGrafica(vm, Modifier.fillMaxSize(), null)
            }
            // Durante la sesión: dial, fase (compacta) y gráfica, los tres a la vez sin scroll
            vm.enCurso -> Column(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp).padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Dial(vm, p, estado, Modifier.fillMaxWidth().weight(1.5f).then(dobleToque(1)))
                TarjetaFase(vm, compacto = true)
                Tarjeta(Modifier.weight(1f).then(dobleToque(2)), 12.dp) {
                    PanelGrafica(vm, Modifier.fillMaxSize(), null)
                }
            }
            else -> Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Cabecera("MouthfillAI", "v${versionApp(LocalContext.current)}", vm, onConectar)
                if (!vm.calibrado) AvisoCalibrar(onIrCalibrar)
                Dial(vm, p, estado, Modifier.fillMaxWidth().then(dobleToque(1)))
                Tarjeta(Modifier.then(dobleToque(2)), 14.dp) {
                    PanelGrafica(vm, Modifier.fillMaxWidth(), 140.dp)
                }
                if (vm.fase == Fase.Terminado) vm.ultimaSesion?.let { ResultadoSesion(it, vm.serieUltima, vm.escalaMax) }
                else Configuracion(vm)
                Spacer(Modifier.height(4.dp))
            }
        }
        // Botones siempre visibles, fijos sobre la barra de navegación
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            when {
                vm.fase == Fase.Terminado -> BotonPrincipal("Nuevo entrenamiento", Icons.Rounded.Refresh, C.Acento) { vm.nuevo() }
                vm.enCurso -> BotonPrincipal("Terminar", Icons.Rounded.Stop, C.Alto) { vm.detener() }
                else -> BarraInicio(vm, onConectar)
            }
        }
    }
}

/** Versión de la app (versionName del build) */
fun versionApp(ctx: android.content.Context): String =
    try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?" } catch (_: Exception) { "?" }

/** Pulso: el valor arriba y debajo el corazón, que late en cada pulso detectado (esquina superior izquierda del dial) */
@Composable
private fun PulsoDial(vm: AppViewModel, esc: Float, modifier: Modifier) {
    val escala = remember { Animatable(1f) }
    LaunchedEffect(vm.latidoTick) {
        if (vm.latidoTick > 0) {
            escala.animateTo(1.5f, tween(70))
            escala.animateTo(1f, tween(190))
        }
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            vm.pulso?.toString() ?: "—",
            color = if (vm.pulso != null) C.Texto else C.Tenue,
            fontSize = (34 * esc).sp, fontWeight = FontWeight.Light, lineHeight = (36 * esc).sp,
        )
        Icon(
            Icons.Rounded.Favorite, null,
            tint = if (vm.pulso != null) C.Alto else C.Tenue.copy(alpha = 0.6f),
            modifier = Modifier.size((26 * esc).dp).graphicsLayer { scaleX = escala.value; scaleY = escala.value },
        )
    }
}

/** SpO2: el valor arriba y debajo la gota (esquina superior derecha del dial) */
@Composable
private fun SpO2Dial(vm: AppViewModel, esc: Float, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            vm.spo2?.let { "%.0f".format(it) } ?: "—",
            color = if (vm.spo2 != null) C.Texto else C.Tenue,
            fontSize = (34 * esc).sp, fontWeight = FontWeight.Light, lineHeight = (36 * esc).sp,
        )
        Icon(
            Icons.Rounded.WaterDrop, null,
            tint = if (vm.spo2 != null) C.Acento else C.Tenue.copy(alpha = 0.6f),
            modifier = Modifier.size((26 * esc).dp),
        )
    }
}

@Composable
private fun PanelGrafica(vm: AppViewModel, modifier: Modifier, alto: androidx.compose.ui.unit.Dp?) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Etiqueta("Últimos 20 s", Modifier.weight(1f))
            if (vm.enCurso || vm.fase == Fase.Terminado) {
                Etiqueta("En zona ${"%.0f".format(vm.pctActual)} %", color = C.Zona)
            }
        }
        Spacer(Modifier.height(8.dp))
        GraficaVivo(
            vm, vm.zonaMinEf, vm.zonaMaxEf, vm.escalaMax, 20,
            if (alto != null) Modifier.fillMaxWidth().height(alto) else Modifier.fillMaxWidth().weight(1f),
        )
    }
}

/** Manómetro con el valor, el estado y la zona; se adapta al espacio disponible */
@Composable
private fun Dial(vm: AppViewModel, p: Float?, estado: Estado, modifier: Modifier) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val h = maxHeight
        val cifra = when {
            h < 330.dp -> Tipo.Cifra.copy(fontSize = 52.sp, lineHeight = 56.sp)
            h > 520.dp -> Tipo.Cifra.copy(fontSize = 104.sp, lineHeight = 108.sp)
            else -> Tipo.Cifra
        }
        val separacion = if (h < 330.dp) 4.dp else 12.dp
        val esc = when { h < 330.dp -> 0.8f; h > 520.dp -> 1.3f; else -> 1f }   // tamaño de pulso y SpO2
        Box(Modifier.aspectRatio(1.04f), contentAlignment = Alignment.Center) {
            Manometro(p, vm.zonaMinEf, vm.zonaMaxEf, vm.escalaMax, estado, Modifier.fillMaxSize())
            if (vm.vitalesDisponible) {
                PulsoDial(vm, esc, Modifier.align(Alignment.TopStart).padding(start = (14 * esc).dp, top = (2 * esc).dp))
                SpO2Dial(vm, esc, Modifier.align(Alignment.TopEnd).padding(end = (14 * esc).dp, top = (2 * esc).dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.offset(y = (-6).dp)) {
                Text(
                    p?.let { "%.1f".format(if (it > -0.5f && it < 0.05f) 0f else it) } ?: "––",
                    style = cifra,
                    color = if (p == null) C.Tenue else C.Texto,
                )
                Text("mbar", style = MaterialTheme.typography.titleMedium, color = C.Tenue)
                Spacer(Modifier.height(separacion))
                PildoraEstado(vm, estado)
            }
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(C.Zona))
                Spacer(Modifier.width(8.dp))
                Text(
                    "Zona ${"%.1f".format(vm.zonaMinEf)} – ${"%.1f".format(vm.zonaMaxEf)} mbar",
                    style = MaterialTheme.typography.labelLarge,
                    color = C.Zona,
                )
            }
        }
    }
}

@Composable
private fun BotonPrincipal(texto: String, icono: androidx.compose.ui.graphics.vector.ImageVector, color: Color, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(60.dp),
        shape = RoundedCornerShape(20.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = C.Fondo),
    ) {
        Icon(icono, null)
        Spacer(Modifier.width(8.dp))
        Text(texto, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun AvisoCalibrar(onIrCalibrar: () -> Unit) {
    val forma = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(forma)
            .background(Brush.horizontalGradient(listOf(C.Bajo.copy(alpha = 0.16f), C.Bajo.copy(alpha = 0.05f))))
            .border(1.dp, C.Bajo.copy(alpha = 0.35f), forma)
            .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Sensor sin calibrar", style = MaterialTheme.typography.titleMedium, color = C.Bajo)
            Text("Calibra con tu manómetro para medir en mbar.", style = MaterialTheme.typography.bodyMedium, color = C.Tenue)
        }
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = onIrCalibrar,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = C.Bajo, contentColor = C.Fondo),
        ) {
            Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Calibrar")
        }
    }
}

@Composable
private fun PildoraEstado(vm: AppViewModel, estado: Estado) {
    val texto = when {
        !vm.conectado -> "DESCONECTADO"
        vm.tarando -> "TARANDO…"
        !vm.calibrado -> "SIN CALIBRAR"
        vm.enGracia -> "¡LLENA!"
        else -> textoEstado(estado)
    }
    val color by animateColorAsState(
        if (vm.enGracia) C.Acento else colorEstado(estado), label = "pildora",
    )
    Box(
        Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.15f))
            .border(1.dp, color.copy(alpha = 0.50f), CircleShape)
            .padding(horizontal = 18.dp, vertical = 7.dp)
    ) {
        Text(texto, color = color, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 1.6.sp)
    }
}

@Composable
private fun TarjetaFase(vm: AppViewModel, compacto: Boolean = false) {
    AnimatedVisibility(vm.enCurso) {
        val (titulo, color) = when (vm.fase) {
            Fase.Preparando -> "PREPÁRATE" to C.Acento
            Fase.Aguanta -> when {
                vm.modo == Modo.Descenso && vm.pulsoActivo -> "¡RECARGA!" to C.Acento
                vm.modo == Modo.Descenso && vm.recargaEn in 0.01f..5f -> "PREPARA RECARGA" to C.Acento
                vm.modo == Modo.Descenso -> "DESCIENDE" to C.Zona
                else -> "AGUANTA" to C.Zona
            }
            Fase.Descanso -> "DESCANSA" to C.Bajo
            else -> "" to C.Tenue
        }
        val libre = vm.fase == Fase.Aguanta && vm.modo == Modo.Libre
        Tarjeta(padding = if (compacto) 10.dp else 18.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(if (compacto) 0.dp else 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(titulo, color = color, fontWeight = FontWeight.Bold, fontSize = if (compacto) 19.sp else 24.sp, letterSpacing = 1.5.sp)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            when {
                                vm.modo == Modo.Libre -> "Modo libre · apnea ${vm.repActual}"
                                vm.modo == Modo.Descenso && vm.fase == Fase.Aguanta ->
                                    when {
                                        vm.pulsoActivo -> "Rellena el mouthfill y vuelve a la presión constante"
                                        vm.recargaEn > 0f -> "Recarga a ${vm.proximaComp} m · en ${ceil(vm.recargaEn).toInt()} s"
                                        else -> "Mantén la presión constante · fondo ${vm.ajustes.profundidad} m"
                                    }
                                vm.fase == Fase.Preparando -> "Empieza en breve"
                                else -> "Repetición ${vm.repActual} de ${vm.ajustes.reps}"
                            },
                            color = C.Tenue, style = MaterialTheme.typography.bodyMedium,
                        )
                        if (vm.repsHechas.isNotEmpty() && !compacto) {
                            Spacer(Modifier.height(10.dp))
                            BarrasReps(vm.repsHechas.map { it.enZonaPct }, alto = 26.dp)
                        }
                    }
                    val descenso = vm.modo == Modo.Descenso && vm.fase == Fase.Aguanta
                    val progreso = when {
                        descenso -> vm.profundidadActual / vm.ajustes.profundidad
                        libre -> (vm.transcurridoMs % 60_000) / 60_000f
                        vm.faseDuracionMs > 0 -> 1f - vm.transcurridoMs.toFloat() / vm.faseDuracionMs
                        else -> 0f
                    }
                    Anillo(progreso, color, Modifier.size(if (compacto) 60.dp else 104.dp), grosor = if (compacto) 5.dp else 8.dp) {
                        if (descenso) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text("${vm.profundidadActual.toInt()}", style = if (compacto) Tipo.CifraMedia.copy(fontSize = 22.sp) else Tipo.CifraMedia, color = C.Texto)
                                Text("m", color = C.Tenue, fontSize = if (compacto) 11.sp else 15.sp, modifier = Modifier.padding(bottom = if (compacto) 3.dp else 7.dp, start = 2.dp))
                            }
                        } else {
                            Text(
                                if (libre) fmtSeg(vm.transcurridoMs) else "${ceil(vm.restanteMs / 1000.0).toLong()}",
                                style = if (compacto) Tipo.CifraMedia.copy(fontSize = 22.sp) else Tipo.CifraMedia, color = C.Texto,
                            )
                        }
                    }
                }
                if (vm.fase == Fase.Aguanta && !compacto) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Dato("En zona", "${"%.0f".format(vm.pctActual)} %", color = C.Zona)
                        Dato("Racha", fmtSeg(vm.rachaMs))
                        Dato("Mejor", fmtSeg(vm.mejorRachaMs))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Configuracion(vm: AppViewModel) {
    val a = vm.ajustes
    Tarjeta {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Modo.entries.forEachIndexed { i, m ->
                    SegmentedButton(
                        selected = vm.modo == m,
                        onClick = { vm.modo = m },
                        shape = SegmentedButtonDefaults.itemShape(i, Modo.entries.size),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = C.Acento.copy(alpha = 0.18f),
                            activeContentColor = C.Acento,
                            inactiveContainerColor = Color.Transparent,
                            inactiveContentColor = C.Tenue,
                            activeBorderColor = C.Acento.copy(alpha = 0.5f),
                            inactiveBorderColor = C.Linea,
                        ),
                    ) { Text(when (m) { Modo.Serie -> "Serie"; Modo.Libre -> "Libre"; Modo.Descenso -> "Descenso"; Modo.Visor -> "Visor" }) }
                }
            }
            if (vm.modo == Modo.Serie) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Paso("Aguanta", "${a.holdSeg} s",
                        { vm.actualizar { it.copy(holdSeg = (it.holdSeg - 5).coerceAtLeast(5)) } },
                        { vm.actualizar { it.copy(holdSeg = (it.holdSeg + 5).coerceAtMost(600)) } })
                    Paso("Descanso", "${a.descansoSeg} s",
                        { vm.actualizar { it.copy(descansoSeg = (it.descansoSeg - 5).coerceAtLeast(5)) } },
                        { vm.actualizar { it.copy(descansoSeg = (it.descansoSeg + 5).coerceAtMost(600)) } })
                    Paso("Reps", "${a.reps}",
                        { vm.actualizar { it.copy(reps = (it.reps - 1).coerceAtLeast(1)) } },
                        { vm.actualizar { it.copy(reps = (it.reps + 1).coerceAtMost(30)) } })
                }
            } else if (vm.modo == Modo.Descenso) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Paso("Profundidad", "${a.profundidad} m",
                        { vm.actualizar { it.copy(profundidad = (it.profundidad - 5).coerceAtLeast(10)) } },
                        { vm.actualizar { it.copy(profundidad = (it.profundidad + 5).coerceAtMost(100)) } })
                    Paso("Velocidad", "%.2f m/s".format(a.velocidad),
                        { vm.actualizar { it.copy(velocidad = (it.velocidad - 0.25f).coerceAtLeast(0.25f)) } },
                        { vm.actualizar { it.copy(velocidad = (it.velocidad + 0.25f).coerceAtMost(1.5f)) } })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Paso("Recarga a", if (a.profRecarga == 0) "no" else "${a.profRecarga} m",
                        { vm.actualizar { it.copy(profRecarga = if (it.profRecarga <= 5) 0 else it.profRecarga - 1) } },
                        { vm.actualizar { it.copy(profRecarga = (if (it.profRecarga == 0) 5 else it.profRecarga + 1).coerceAtMost(it.profundidad - 5)) } })
                    Paso("Duración", "${a.recargaSeg} s",
                        { vm.actualizar { it.copy(recargaSeg = (it.recargaSeg - 1).coerceAtLeast(3)) } },
                        { vm.actualizar { it.copy(recargaSeg = (it.recargaSeg + 1).coerceAtMost(15)) } })
                }
                Text(
                    "Pulsa Empezar, infla con aire en las mejillas y baja ${a.profundidad} m a ${"%.2f".format(a.velocidad)} m/s manteniendo la presión de la zona. " +
                        (if (a.profRecarga > 0) "A ${a.profRecarga} m avisa (3-2-1 y vibración): recarga el mouthfill; esos ${a.recargaSeg} s no puntúan. " else "") +
                        "La válvula del circuito simula la compresión.",
                    color = C.Tenue, style = MaterialTheme.typography.bodyMedium,
                )
            } else if (vm.modo == Modo.Visor) {
                val f = vm.factor
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Dato("Máx", if (f != null && vm.tarado) "%.1f mbar".format(vm.maxDelta * f) else "—", color = C.Acento)
                    Dato("Lecturas", "${"%.0f".format(vm.hz)} /s")
                }
                Text(
                    "Sin sesión: sopla y mira el valor en tiempo real. La zona sigue marcada como referencia.",
                    color = C.Tenue, style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Text(
                    "Mantén la presión todo lo que puedas. Pulsa Terminar cuando acabes.",
                    color = C.Tenue, style = MaterialTheme.typography.bodyMedium,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Paso("Zona mín", "%.1f".format(a.zonaMin),
                    { vm.actualizar { it.copy(zonaMin = (it.zonaMin - 0.5f).coerceAtLeast(0f)) } },
                    { vm.actualizar { it.copy(zonaMin = (it.zonaMin + 0.5f).coerceAtMost(it.zonaMax - 0.5f)) } })
                Paso("Zona máx", "%.1f".format(a.zonaMax),
                    { vm.actualizar { it.copy(zonaMax = (it.zonaMax - 0.5f).coerceAtLeast(it.zonaMin + 0.5f)) } },
                    { vm.actualizar { it.copy(zonaMax = (it.zonaMax + 0.5f).coerceAtMost(200f)) } })
            }
        }
    }
}

@Composable
private fun BarraInicio(vm: AppViewModel, onConectar: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(
            onClick = { vm.tarar() },
            enabled = vm.conectado && !vm.tarando,
            modifier = Modifier.height(60.dp),
            shape = RoundedCornerShape(20.dp),
        ) { Text(if (vm.tarando) "Tarando…" else "Tara") }
        if (vm.modo == Modo.Visor) {
            if (!vm.conectado) {
                Button(onClick = onConectar, Modifier.weight(1f).height(60.dp), shape = RoundedCornerShape(20.dp)) {
                    Text("Conectar sensor", style = MaterialTheme.typography.titleMedium)
                }
            } else {
                OutlinedButton(
                    onClick = { vm.reiniciarMax() },
                    modifier = Modifier.weight(1f).height(60.dp),
                    shape = RoundedCornerShape(20.dp),
                ) { Text("Reiniciar máx", style = MaterialTheme.typography.titleMedium) }
            }
        } else if (!vm.conectado) {
            Button(onClick = onConectar, Modifier.weight(1f).height(60.dp), shape = RoundedCornerShape(20.dp)) {
                Text("Conectar sensor", style = MaterialTheme.typography.titleMedium)
            }
        } else {
            Button(
                onClick = { vm.iniciar() },
                enabled = vm.calibrado && vm.tarado && !vm.tarando,
                modifier = Modifier.weight(1f).height(60.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(containerColor = C.Zona, contentColor = C.Fondo),
            ) {
                Icon(Icons.Rounded.PlayArrow, null)
                Spacer(Modifier.width(6.dp))
                Text("Empezar", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
    Text(
        "Haz Tara con la boca relajada, sin presión, antes de empezar.",
        color = C.Tenue, style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
fun ResultadoSesion(s: Sesion, serie: List<com.presostatoai.mouthfill.PuntoSes> = emptyList(), escala: Float = 40f) {
    Tarjeta {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Etiqueta("Resultado")
            Row(verticalAlignment = Alignment.CenterVertically) {
                val color = colorPct(s.enZonaPct)
                Anillo(s.enZonaPct / 100f, color, Modifier.size(120.dp), grosor = 9.dp) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("${"%.0f".format(s.enZonaPct)}", style = Tipo.CifraMedia, color = C.Texto)
                        Text("%", color = C.Tenue, fontSize = 16.sp, modifier = Modifier.padding(bottom = 7.dp, start = 2.dp))
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        when {
                            s.enZonaPct >= 90f -> "Excelente"
                            s.enZonaPct >= 75f -> "Muy bien"
                            s.enZonaPct >= 50f -> "Vas mejorando"
                            else -> "A seguir practicando"
                        },
                        color = color, style = MaterialTheme.typography.titleLarge,
                    )
                    Text("del tiempo en zona", color = C.Texto, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${s.reps.size} ${if (s.reps.size == 1) "apnea" else "apneas"} · ${fmtSeg((s.duracionTotal * 1000).toLong())}",
                        color = C.Tenue, style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Dato("Media mbar", "%.1f".format(s.media))
                Dato("Estabilidad ±", "%.1f".format(s.desv))
                Dato("Máx mbar", "%.1f".format(s.reps.maxOf { it.max }))
            }
            if (serie.size > 5) {
                GraficaSesion(serie, escala, Modifier.fillMaxWidth().height(110.dp))
                BarraTiempo(serie)
            }
            if (s.reps.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    s.reps.forEachIndexed { i, r ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("#${i + 1}", color = C.Tenue, modifier = Modifier.width(32.dp), style = MaterialTheme.typography.bodyMedium)
                            Box(Modifier.weight(1f).height(10.dp).clip(CircleShape).background(C.Pista)) {
                                Box(
                                    Modifier.fillMaxWidth((r.enZonaPct / 100f).coerceAtLeast(0.02f)).height(10.dp).clip(CircleShape)
                                        .background(Brush.horizontalGradient(listOf(colorPct(r.enZonaPct).copy(alpha = 0.6f), colorPct(r.enZonaPct))))
                                )
                            }
                            Text(
                                "${"%.0f".format(r.enZonaPct)}%",
                                color = C.Texto, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.width(48.dp).padding(start = 10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
