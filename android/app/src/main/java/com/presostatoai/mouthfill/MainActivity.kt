package com.presostatoai.mouthfill

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.presostatoai.mouthfill.ui.BarraNavegacion
import com.presostatoai.mouthfill.ui.C
import com.presostatoai.mouthfill.ui.FondoApp
import com.presostatoai.mouthfill.ui.colorEstado
import com.presostatoai.mouthfill.ui.MouthfillTheme
import com.presostatoai.mouthfill.ui.PantallaAjustes
import com.presostatoai.mouthfill.ui.PantallaCalibrar
import com.presostatoai.mouthfill.ui.PantallaEntrenar
import com.presostatoai.mouthfill.ui.PantallaHistorial

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent { MouthfillTheme { App() } }
    }
}

enum class Pantalla(val titulo: String, val icono: ImageVector) {
    Entrenar("Entrenar", Icons.Rounded.Air),
    Calibrar("Calibrar", Icons.Rounded.Tune),
    Historial("Historial", Icons.Rounded.BarChart),
    Ajustes("Ajustes", Icons.Rounded.Settings),
}

private val PERMISOS: Array<String> =
    if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

private fun tienePermisos(ctx: Context) =
    PERMISOS.all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }

@Composable
fun App(vm: AppViewModel = viewModel()) {
    val ctx = LocalContext.current
    var pantalla by rememberSaveable { mutableStateOf(Pantalla.Entrenar) }

    // Flujo de conexión: permisos → Bluetooth activado → conectar
    val activarBt = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (vm.bluetoothHabilitado()) vm.conectar()
    }
    val pedirPermisos = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.all { it }) {
            if (vm.bluetoothHabilitado()) vm.conectar()
            else activarBt.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        }
    }
    val conectar: () -> Unit = {
        when {
            !tienePermisos(ctx) -> pedirPermisos.launch(PERMISOS)
            !vm.bluetoothHabilitado() -> activarBt.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            else -> vm.conectar()
        }
    }

    // Conexión automática al abrir si ya hay permisos
    LaunchedEffect(Unit) {
        if (!vm.ajustes.demo && tienePermisos(ctx) && vm.bluetoothHabilitado()) vm.conectar()
    }

    val vista = LocalView.current
    DisposableEffect(vm.ajustes.pantallaEncendida) {
        vista.keepScreenOn = vm.ajustes.pantallaEncendida
        onDispose { vista.keepScreenOn = false }
    }

    // El resplandor del fondo refleja el estado de la presión
    val glow = when {
        vm.ajustes.demo || vm.conectado -> if (vm.calibrado && vm.mbar != null) colorEstado(vm.estado()) else C.Acento
        else -> C.Acento
    }

    FondoApp(glow) {
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            bottomBar = {
                BarraNavegacion(
                    items = Pantalla.entries.map { Triple(it.titulo, it.icono, it == pantalla) },
                    onClick = { pantalla = Pantalla.entries[it] },
                )
            },
        ) { relleno ->
            Box(Modifier.padding(relleno).fillMaxSize()) {
                when (pantalla) {
                    Pantalla.Entrenar -> PantallaEntrenar(vm, conectar) { pantalla = Pantalla.Calibrar }
                    Pantalla.Calibrar -> PantallaCalibrar(vm, conectar)
                    Pantalla.Historial -> PantallaHistorial(vm)
                    Pantalla.Ajustes -> PantallaAjustes(vm, conectar)
                }
            }
        }
    }
}