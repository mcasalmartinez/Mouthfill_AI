package com.presostatoai.mouthfill.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.presostatoai.mouthfill.Estado

/** Paleta "aguas profundas + aurora" */
object C {
    val Fondo = Color(0xFF050D18)
    val Panel = Color(0xFF0E1D33)
    val Panel2 = Color(0xFF162A47)
    val Pista = Color(0xFF15284A)
    val Linea = Color(0xFF223B5E)
    val Texto = Color(0xFFEAF2FB)
    val Tenue = Color(0xFF8AA4C2)
    val Acento = Color(0xFF2EC5FF)
    val Zona = Color(0xFF2EE59D)
    val Bajo = Color(0xFFFFB547)
    val Alto = Color(0xFFFF5C7A)

    val FondoApp = Brush.verticalGradient(listOf(Color(0xFF040B15), Color(0xFF081528), Color(0xFF050D18)))
    val TarjetaFondo = Brush.verticalGradient(listOf(Color(0xFF14283F), Color(0xFF0D1B30)))
    val TarjetaBorde = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.03f)))
}

fun colorEstado(e: Estado): Color = when (e) {
    Estado.EnZona -> C.Zona
    Estado.Bajo -> C.Bajo
    Estado.Alto -> C.Alto
    Estado.SinDatos -> C.Tenue
}

fun textoEstado(e: Estado): String = when (e) {
    Estado.EnZona -> "EN ZONA"
    Estado.Bajo -> "SUBE ↑"
    Estado.Alto -> "BAJA ↓"
    Estado.SinDatos -> "SIN DATOS"
}

/** Color según el % de tiempo en zona */
fun colorPct(p: Float): Color = when {
    p >= 80f -> C.Zona
    p >= 50f -> C.Bajo
    else -> C.Alto
}

/** Cifras grandes: ligeras, de ancho fijo para que no "bailen" al cambiar */
object Tipo {
    val Cifra = TextStyle(
        fontSize = 76.sp, fontWeight = FontWeight.Light, letterSpacing = (-2).sp,
        fontFeatureSettings = "tnum", lineHeight = 80.sp,
    )
    val CifraMedia = TextStyle(
        fontSize = 40.sp, fontWeight = FontWeight.Light, letterSpacing = (-1).sp,
        fontFeatureSettings = "tnum",
    )
    val Dato = TextStyle(
        fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum",
    )
}

private val tipografia = Typography(
    displayLarge = TextStyle(fontSize = 52.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
    headlineMedium = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp),
)

@Composable
fun MouthfillTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.Acento,
            onPrimary = Color(0xFF002235),
            secondary = C.Zona,
            onSecondary = Color(0xFF00281A),
            background = C.Fondo,
            onBackground = C.Texto,
            surface = C.Panel,
            onSurface = C.Texto,
            surfaceVariant = C.Panel2,
            onSurfaceVariant = C.Tenue,
            surfaceContainer = C.Panel,
            surfaceContainerHigh = C.Panel2,
            surfaceContainerHighest = C.Panel2,
            outline = C.Linea,
            outlineVariant = C.Linea,
            error = C.Alto,
        ),
        typography = tipografia,
        content = content,
    )
}
