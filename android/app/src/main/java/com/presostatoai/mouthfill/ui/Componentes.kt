package com.presostatoai.mouthfill.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.presostatoai.mouthfill.AppViewModel
import com.presostatoai.mouthfill.Ble
import com.presostatoai.mouthfill.Estado
import kotlin.math.cos
import kotlin.math.sin

/** Fondo de la app: degradado profundo con un resplandor del color del estado */
@Composable
fun FondoApp(glow: Color, content: @Composable () -> Unit) {
    val g by animateColorAsState(glow, tween(700), label = "glow")
    Box(
        Modifier
            .fillMaxSize()
            .background(C.FondoApp)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(g.copy(alpha = 0.16f), Color.Transparent),
                        center = Offset(size.width / 2f, size.height * 0.30f),
                        radius = size.width * 1.0f,
                    )
                )
            }
    ) { content() }
}

/** Tarjeta con relieve: degradado sutil y borde de luz */
@Composable
fun Tarjeta(
    modifier: Modifier = Modifier,
    padding: Dp = 18.dp,
    content: @Composable () -> Unit,
) {
    val forma = RoundedCornerShape(24.dp)
    Box(
        modifier
            .fillMaxWidth()
            .clip(forma)
            .background(C.TarjetaFondo)
            .border(1.dp, C.TarjetaBorde, forma)
            .padding(padding)
    ) { content() }
}

@Composable
fun Etiqueta(texto: String, modifier: Modifier = Modifier, color: Color = C.Tenue) {
    Text(texto.uppercase(), modifier = modifier, style = MaterialTheme.typography.labelMedium, color = color)
}

/** Marca de la app: arco de manómetro con la zona y una burbuja */
@Composable
fun Logo(modifier: Modifier = Modifier.size(34.dp)) {
    Canvas(modifier) {
        val g = size.minDimension * 0.13f
        val r = size.minDimension / 2f - g
        val tl = Offset(center.x - r, center.y - r)
        val sz = Size(r * 2, r * 2)
        drawArc(C.Pista, 135f, 270f, false, tl, sz, style = Stroke(g, cap = StrokeCap.Round))
        drawArc(C.Zona, 225f, 60f, false, tl, sz, style = Stroke(g, cap = StrokeCap.Round))
        drawArc(C.Acento, 135f, 90f, false, tl, sz, style = Stroke(g, cap = StrokeCap.Round))
        drawCircle(Color.White, size.minDimension * 0.13f, center + Offset(0f, size.minDimension * 0.04f))
    }
}

/** Anillo de progreso genérico con contenido centrado */
@Composable
fun Anillo(
    progreso: Float,
    color: Color,
    modifier: Modifier = Modifier,
    grosor: Dp = 10.dp,
    content: @Composable () -> Unit = {},
) {
    val p by animateFloatAsState(progreso.coerceIn(0f, 1f), tween(500), label = "anillo")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val g = grosor.toPx()
            val tl = Offset(g / 2 + 6.dp.toPx(), g / 2 + 6.dp.toPx())
            val sz = Size(size.width - g - 12.dp.toPx(), size.height - g - 12.dp.toPx())
            drawArc(C.Pista, 0f, 360f, false, tl, sz, style = Stroke(g))
            if (p > 0.005f) {
                drawArc(color.copy(alpha = 0.25f), -90f, 360f * p, false, tl, sz, style = Stroke(g + 8.dp.toPx(), cap = StrokeCap.Round))
                drawArc(color, -90f, 360f * p, false, tl, sz, style = Stroke(g, cap = StrokeCap.Round))
            }
        }
        content()
    }
}

/** Manómetro circular con zona ideal, halo y escala exterior */
@Composable
fun Manometro(
    valor: Float?,
    zonaMin: Float,
    zonaMax: Float,
    escalaMax: Float,
    estado: Estado,
    modifier: Modifier = Modifier,
) {
    val anim by animateFloatAsState(
        targetValue = (valor ?: 0f).coerceIn(0f, escalaMax),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "valor",
    )
    val color by animateColorAsState(colorEstado(estado), tween(400), label = "color")
    val medidor = rememberTextMeasurer()

    Canvas(modifier) {
        val grosor = 13.dp.toPx()
        val margen = 34.dp.toPx()
        val radio = size.minDimension / 2f - margen
        val c = center
        val ini = 135f
        val barrido = 270f
        fun ang(v: Float) = ini + barrido * (v / escalaMax).coerceIn(0f, 1f)
        fun polar(r: Float, grados: Float): Offset {
            val a = Math.toRadians(grados.toDouble())
            return Offset(c.x + r * cos(a).toFloat(), c.y + r * sin(a).toFloat())
        }
        val tl = Offset(c.x - radio, c.y - radio)
        val sz = Size(radio * 2, radio * 2)

        // Halo interior del color del estado
        drawCircle(
            Brush.radialGradient(listOf(color.copy(alpha = 0.08f), Color.Transparent), center = c, radius = radio),
            radio, c,
        )
        // Pista
        drawArc(C.Pista, ini, barrido, false, tl, sz, style = Stroke(grosor, cap = StrokeCap.Round))

        // Zona ideal: resplandor + arco
        val a0 = ang(zonaMin)
        val aSweep = ang(zonaMax) - a0
        drawArc(C.Zona.copy(alpha = 0.16f), a0, aSweep, false, tl, sz, style = Stroke(grosor + 14.dp.toPx(), cap = StrokeCap.Butt))
        drawArc(C.Zona.copy(alpha = 0.55f), a0, aSweep, false, tl, sz, style = Stroke(grosor, cap = StrokeCap.Butt))

        // Marcas interiores
        val paso = if (escalaMax <= 40f) 5 else 10
        var v = 0
        while (v <= escalaMax.toInt()) {
            val grande = v % 10 == 0
            val medio = v % 5 == 0
            val a = ang(v.toFloat())
            val r1 = radio - grosor * 0.5f - 7.dp.toPx()
            val r2 = r1 - (if (grande) 11.dp.toPx() else if (medio) 7.dp.toPx() else 4.dp.toPx())
            drawLine(
                C.Tenue.copy(alpha = if (grande) 0.85f else if (medio) 0.55f else 0.28f),
                polar(r1, a), polar(r2, a), strokeWidth = if (grande) 2.dp.toPx() else 1.2.dp.toPx(), cap = StrokeCap.Round,
            )
            if (grande) {
                val txt = medidor.measure(v.toString(), TextStyle(fontSize = 12.sp, color = C.Tenue, fontWeight = FontWeight.Medium))
                val p = polar(radio + grosor / 2f + 15.dp.toPx(), a)
                drawText(txt, topLeft = Offset(p.x - txt.size.width / 2f, p.y - txt.size.height / 2f))
            }
            v += 1.coerceAtLeast(if (escalaMax <= 40f) 1 else 2)
        }

        // Valor: resplandor + arco
        if (valor != null && anim > 0.05f) {
            val sweep = ang(anim) - ini
            drawArc(color.copy(alpha = 0.26f), ini, sweep, false, tl, sz, style = Stroke(grosor + 12.dp.toPx(), cap = StrokeCap.Round))
            drawArc(color, ini, sweep, false, tl, sz, style = Stroke(grosor * 0.75f, cap = StrokeCap.Round))
        }
        // Indicador
        if (valor != null) {
            val p = polar(radio, ang(anim))
            drawCircle(color.copy(alpha = 0.30f), grosor * 1.05f, p)
            drawCircle(Color.White, grosor * 0.42f, p)
            drawCircle(color, grosor * 0.2f, p)
        }
    }
}

/** Gráfica de los últimos segundos con la banda de la zona ideal */
@Composable
fun GraficaVivo(
    vm: AppViewModel,
    zonaMin: Float,
    zonaMax: Float,
    escalaMax: Float,
    segundos: Int,
    modifier: Modifier = Modifier,
) {
    val medidor = rememberTextMeasurer()
    Canvas(modifier) {
        @Suppress("UNUSED_VARIABLE")
        val version = vm.versionGrafica // redibuja con cada muestra
        val w = size.width
        val h = size.height
        fun y(v: Float) = h * (1f - (v / escalaMax).coerceIn(0f, 1f))

        // Rejilla tenue
        var g = 10
        while (g < escalaMax) {
            drawLine(Color.White.copy(alpha = 0.05f), Offset(0f, y(g.toFloat())), Offset(w, y(g.toFloat())), 1.dp.toPx())
            g += 10
        }
        val puntos = vm.grafica
        val ahoraT = if (puntos.isEmpty()) 0L else puntos.last().t
        val ventanaMs = segundos * 1000f
        val guion = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))

        // Banda de zona: sigue los cambios de zona (ejercicios con zona variable)
        val visibles = puntos.filter { ahoraT - it.t <= ventanaMs }
        if (visibles.size >= 2) {
            fun xp(p: com.presostatoai.mouthfill.Punto) = w * (1f - (ahoraT - p.t) / ventanaMs)
            val banda = Path()
            visibles.forEachIndexed { k, p -> if (k == 0) banda.moveTo(xp(p), y(p.zmax)) else banda.lineTo(xp(p), y(p.zmax)) }
            visibles.asReversed().forEach { p -> banda.lineTo(xp(p), y(p.zmin)) }
            banda.close()
            drawPath(banda, C.Zona.copy(alpha = 0.14f))
            val arriba = Path(); val abajo = Path()
            visibles.forEachIndexed { k, p ->
                if (k == 0) { arriba.moveTo(xp(p), y(p.zmax)); abajo.moveTo(xp(p), y(p.zmin)) }
                else { arriba.lineTo(xp(p), y(p.zmax)); abajo.lineTo(xp(p), y(p.zmin)) }
            }
            drawPath(arriba, C.Zona.copy(alpha = 0.55f), style = Stroke(1.dp.toPx(), pathEffect = guion))
            drawPath(abajo, C.Zona.copy(alpha = 0.55f), style = Stroke(1.dp.toPx(), pathEffect = guion))
        } else {
            drawRect(C.Zona.copy(alpha = 0.14f), Offset(0f, y(zonaMax)), Size(w, y(zonaMin) - y(zonaMax)))
            for (z in listOf(zonaMin, zonaMax)) {
                drawLine(C.Zona.copy(alpha = 0.55f), Offset(0f, y(z)), Offset(w, y(z)), 1.dp.toPx(), pathEffect = guion)
            }
        }
        for (z in listOf(zonaMin, zonaMax)) {
            val t = medidor.measure("%.0f".format(z), TextStyle(fontSize = 10.sp, color = C.Zona.copy(alpha = 0.8f)))
            drawText(t, topLeft = Offset(w - t.size.width - 2.dp.toPx(), y(z) - t.size.height - 1.dp.toPx()))
        }

        if (puntos.size < 2) return@Canvas
        val ahora = puntos.last().t
        val ventana = ventanaMs
        val linea = Path()
        var primero = true
        var x0 = 0f
        var xUlt = 0f
        for (p in puntos) {
            val edad = ahora - p.t
            if (edad > ventana) continue
            val x = w * (1f - edad / ventana)
            if (primero) { linea.moveTo(x, y(p.v)); x0 = x; primero = false } else linea.lineTo(x, y(p.v))
            xUlt = x
        }
        val relleno = Path().apply {
            addPath(linea)
            lineTo(xUlt, h)
            lineTo(x0, h)
            close()
        }
        drawPath(relleno, Brush.verticalGradient(listOf(C.Acento.copy(alpha = 0.30f), Color.Transparent)))
        drawPath(linea, C.Acento.copy(alpha = 0.30f), style = Stroke(7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(linea, C.Acento, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val ult = puntos.last()
        val col = colorEstado(vm.estado(ult.v))
        drawCircle(col.copy(alpha = 0.3f), 9.dp.toPx(), Offset(xUlt, y(ult.v)))
        drawCircle(col, 4.5.dp.toPx(), Offset(xUlt, y(ult.v)))
    }
}

/** Indicador de conexión, pulsable para conectar / desconectar */
@Composable
fun ChipConexion(vm: AppViewModel, onConectar: () -> Unit) {
    val (texto, color, icono) = when {
        vm.ajustes.demo -> Triple("Demo", C.Bajo, Icons.Rounded.Science)
        vm.estadoBle == Ble.Estado.Conectado ->
            Triple("Conectado", C.Zona, Icons.Rounded.BluetoothConnected)
        vm.estadoBle == Ble.Estado.Buscando -> Triple("Buscando…", C.Acento, Icons.AutoMirrored.Rounded.BluetoothSearching)
        vm.estadoBle == Ble.Estado.Conectando -> Triple("Conectando…", C.Acento, Icons.AutoMirrored.Rounded.BluetoothSearching)
        else -> Triple("Conectar", C.Tenue, Icons.Rounded.Bluetooth)
    }
    Row(
        Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.40f), CircleShape)
            .clickable(enabled = !vm.ajustes.demo) {
                if (vm.estadoBle == Ble.Estado.Desconectado) onConectar() else vm.desconectar()
            }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icono, null, tint = color, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(texto, color = color, style = MaterialTheme.typography.labelLarge)
    }
}

/** Selector numérico con botones − / + */
@Composable
fun Paso(
    titulo: String,
    valor: String,
    onMenos: () -> Unit,
    onMas: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Etiqueta(titulo)
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.05f))
                .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(16.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onMenos, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Remove, "menos", tint = C.Acento, modifier = Modifier.size(20.dp))
            }
            Text(
                valor,
                modifier = Modifier.widthIn(min = 32.dp),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                color = C.Texto,
            )
            IconButton(onClick = onMas, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Add, "más", tint = C.Acento, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Valor con etiqueta para filas de estadísticas */
@Composable
fun Dato(titulo: String, valor: String, modifier: Modifier = Modifier, color: Color = C.Texto) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(valor, style = Tipo.Dato, color = color)
        Spacer(Modifier.height(2.dp))
        Etiqueta(titulo)
    }
}

/** Barras pequeñas con el % en zona de cada repetición */
@Composable
fun BarrasReps(pcts: List<Float>, modifier: Modifier = Modifier, alto: Dp = 36.dp) {
    Row(modifier.height(alto), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
        pcts.forEach { p ->
            Box(
                Modifier
                    .width(10.dp)
                    .height(alto * (p / 100f).coerceIn(0.08f, 1f))
                    .clip(RoundedCornerShape(4.dp))
                    .background(Brush.verticalGradient(listOf(colorPct(p), colorPct(p).copy(alpha = 0.45f))))
            )
        }
    }
}

/** Barra de navegación flotante */
@Composable
fun BarraNavegacion(
    items: List<Triple<String, ImageVector, Boolean>>,
    onClick: (Int) -> Unit,
) {
    val forma = RoundedCornerShape(30.dp)
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(forma)
                .background(Brush.verticalGradient(listOf(Color(0xFF14283F), Color(0xFF0C1A2D))))
                .border(1.dp, C.TarjetaBorde, forma)
                .padding(6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            items.forEachIndexed { i, (titulo, icono, activo) ->
                val tinte by animateColorAsState(if (activo) C.Acento else C.Tenue, tween(250), label = "tinte")
                val fondo by animateColorAsState(if (activo) C.Acento.copy(alpha = 0.14f) else Color.Transparent, tween(250), label = "fondoItem")
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(fondo)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onClick(i) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(icono, titulo, tint = tinte, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.height(2.dp))
                    Text(titulo, color = tinte, fontSize = 11.sp, fontWeight = if (activo) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }
    }
}

/** Curva de evolución (0-100 %) con puntos coloreados */
@Composable
fun Tendencia(valores: List<Float>, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val pad = 8.dp.toPx()
        fun y(v: Float) = pad + (h - 2 * pad) * (1f - v.coerceIn(0f, 100f) / 100f)
        // línea del 80 % (objetivo)
        val guion = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
        drawLine(C.Zona.copy(alpha = 0.35f), Offset(0f, y(80f)), Offset(w, y(80f)), 1.dp.toPx(), pathEffect = guion)
        if (valores.isEmpty()) return@Canvas
        val n = valores.size
        fun x(i: Int) = if (n == 1) w / 2f else pad + (w - 2 * pad) * i / (n - 1)
        val linea = Path()
        valores.forEachIndexed { i, v -> if (i == 0) linea.moveTo(x(i), y(v)) else linea.lineTo(x(i), y(v)) }
        if (n > 1) {
            val rel = Path().apply { addPath(linea); lineTo(x(n - 1), h); lineTo(x(0), h); close() }
            drawPath(rel, Brush.verticalGradient(listOf(C.Acento.copy(alpha = 0.25f), Color.Transparent)))
            drawPath(linea, C.Acento, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        valores.forEachIndexed { i, v ->
            drawCircle(colorPct(v).copy(alpha = 0.3f), 8.dp.toPx(), Offset(x(i), y(v)))
            drawCircle(colorPct(v), 4.dp.toPx(), Offset(x(i), y(v)))
        }
    }
}

/** Eje X compacto: acumula el tiempo real entre muestras, colapsando los huecos (descansos) */
private fun ejeSesion(pts: List<com.presostatoai.mouthfill.PuntoSes>): FloatArray {
    val xs = FloatArray(pts.size)
    var acc = 0f
    for (i in pts.indices) {
        if (i > 0) acc += (pts[i].t - pts[i - 1].t).coerceAtMost(1000L).toFloat()
        xs[i] = acc
    }
    return xs
}

/** Gráfica de toda la sesión: zona, tramos que no puntúan (recarga/gracia) y línea coloreada por estado */
@Composable
fun GraficaSesion(
    pts: List<com.presostatoai.mouthfill.PuntoSes>,
    escalaMax: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        if (pts.size < 2) return@Canvas
        val w = size.width
        val h = size.height
        val maxV = maxOf(escalaMax, pts.maxOf { it.v } * 1.1f)
        fun y(v: Float) = h * (1f - (v / maxV).coerceIn(0f, 1f))
        val xs = ejeSesion(pts)
        val total = xs.last().coerceAtLeast(1f)
        fun x(i: Int) = w * xs[i] / total

        // Banda de zona
        val banda = Path()
        pts.forEachIndexed { i, p -> if (i == 0) banda.moveTo(x(i), y(p.zmax)) else banda.lineTo(x(i), y(p.zmax)) }
        for (i in pts.indices.reversed()) banda.lineTo(x(i), y(pts[i].zmin))
        banda.close()
        drawPath(banda, C.Zona.copy(alpha = 0.16f))

        // Tramos que no puntúan
        var i = 0
        while (i < pts.size) {
            if (!pts[i].cuenta) {
                var j = i
                while (j + 1 < pts.size && !pts[j + 1].cuenta) j++
                drawRect(Color.White.copy(alpha = 0.07f), Offset(x(i), 0f), Size((x(j) - x(i)).coerceAtLeast(2f), h))
                drawLine(C.Tenue.copy(alpha = 0.5f), Offset(x(i), 0f), Offset(x(i), h), 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                i = j + 1
            } else i++
        }

        // Pulso: línea fina rosa, escala propia (40–180 lpm)
        if (pts.count { it.hr > 0 } > 3) {
            fun yh(hr: Int) = h * (1f - ((hr - 40f) / 140f).coerceIn(0f, 1f))
            for (k in 1 until pts.size) {
                if (pts[k].hr > 0 && pts[k - 1].hr > 0)
                    drawLine(Color(0xFFFF5C7A).copy(alpha = 0.55f), Offset(x(k - 1), yh(pts[k - 1].hr)), Offset(x(k), yh(pts[k].hr)), 1.2.dp.toPx())
            }
        }

        // Línea coloreada por estado
        for (k in 1 until pts.size) {
            val p = pts[k]
            val col = when {
                !p.cuenta -> C.Tenue
                p.v < p.zmin -> C.Bajo
                p.v > p.zmax -> C.Alto
                else -> C.Zona
            }
            drawLine(col, Offset(x(k - 1), y(pts[k - 1].v)), Offset(x(k), y(p.v)), 2.4.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

/** Barra de tiempo con segmentos por debajo / en zona / por encima */
@Composable
fun BarraTiempo(pts: List<com.presostatoai.mouthfill.PuntoSes>, modifier: Modifier = Modifier) {
    val validos = pts.filter { it.cuenta }
    if (validos.isEmpty()) return
    val bajo = validos.count { it.v < it.zmin }.toFloat()
    val alto = validos.count { it.v > it.zmax }.toFloat()
    val dentro = validos.size - bajo - alto
    val n = validos.size.toFloat()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape)) {
            if (bajo > 0) Box(Modifier.weight(bajo).fillMaxSize().background(C.Bajo))
            if (dentro > 0) Box(Modifier.weight(dentro).fillMaxSize().background(C.Zona))
            if (alto > 0) Box(Modifier.weight(alto).fillMaxSize().background(C.Alto))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("▼ Bajo ${"%.0f".format(bajo * 100 / n)}%", color = C.Bajo, style = MaterialTheme.typography.labelMedium)
            Text("● Zona ${"%.0f".format(dentro * 100 / n)}%", color = C.Zona, style = MaterialTheme.typography.labelMedium)
            Text("▲ Alto ${"%.0f".format(alto * 100 / n)}%", color = C.Alto, style = MaterialTheme.typography.labelMedium)
        }
    }
}
