package com.presostatoai.mouthfill

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.util.UUID

/**
 * Conexión BLE con la placa PresostatoAI (ESP32-C6).
 * La placa envía notificaciones de 6 bytes: int32 lectura cruda (LE) + uint16 secuencia.
 * Pulso/SpO2 (MAX30102): 5 bytes cada 0,5 s: uint16 pulso (lpm), uint16 R*1000, uint8 flags (bit0 dedo, bit1 pulso válido, bit2 R válido) + uint8 contador de latidos (opcional).
 * Todos los callbacks se entregan en el hilo principal.
 */
@SuppressLint("MissingPermission")
class Ble(private val ctx: Context) {
    enum class Estado { Desconectado, Buscando, Conectando, Conectado }

    companion object {
        val SERVICIO: UUID = UUID.fromString("8f1d0001-6c2b-4d3e-9a51-6a0f2e7b1c01")
        val LECTURA: UUID = UUID.fromString("8f1d0002-6c2b-4d3e-9a51-6a0f2e7b1c01")
        val VITALES: UUID = UUID.fromString("8f1d0004-6c2b-4d3e-9a51-6a0f2e7b1c01")
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        const val NOMBRE = "PresostatoAI"
    }

    var onEstado: (Estado, String?) -> Unit = { _, _ -> }
    var onLectura: (Int) -> Unit = {}
    var onVitales: (hr: Int, r1000: Int, flags: Int, latidos: Int) -> Unit = { _, _, _, _ -> }

    private val main = Handler(Looper.getMainLooper())
    private val adaptador get() = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    private var gatt: BluetoothGatt? = null
    private var buscando = false
    private var quiereConexion = false
    var estado = Estado.Desconectado; private set

    fun habilitado(): Boolean = adaptador?.isEnabled == true

    private fun cambiar(e: Estado, nombre: String? = null) {
        estado = e
        main.post { onEstado(e, nombre) }
    }

    fun conectar() {
        quiereConexion = true
        if (estado == Estado.Conectado || estado == Estado.Conectando) return
        buscar()
    }

    fun desconectar() {
        quiereConexion = false
        pararBusqueda()
        gatt?.let { it.disconnect(); it.close() }
        gatt = null
        cambiar(Estado.Desconectado)
    }

    private val tiempoBusqueda = Runnable {
        if (buscando) {
            pararBusqueda()
            cambiar(Estado.Desconectado)
        }
    }

    private fun buscar() {
        val scanner = adaptador?.bluetoothLeScanner ?: run { cambiar(Estado.Desconectado); return }
        if (buscando) return
        cambiar(Estado.Buscando)
        val ajustes = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        // Sin filtro: el nombre o el UUID pueden ir en la respuesta de escaneo
        scanner.startScan(null, ajustes, scanCb)
        buscando = true
        main.postDelayed(tiempoBusqueda, 20_000)
    }

    private fun pararBusqueda() {
        main.removeCallbacks(tiempoBusqueda)
        if (!buscando) return
        buscando = false
        try { adaptador?.bluetoothLeScanner?.stopScan(scanCb) } catch (_: Exception) {}
    }

    private val scanCb = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val uuids = result.scanRecord?.serviceUuids?.map { it.uuid } ?: emptyList()
            val nombre = result.scanRecord?.deviceName ?: result.device.name
            if (SERVICIO in uuids || nombre?.startsWith(NOMBRE) == true) {
                if (!buscando) return
                pararBusqueda()
                abrir(result.device)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            buscando = false
            cambiar(Estado.Desconectado)
        }
    }

    private fun abrir(d: BluetoothDevice) {
        cambiar(Estado.Conectando)
        gatt = d.connectGatt(ctx, false, gattCb, BluetoothDevice.TRANSPORT_LE)
    }

    private val gattCb = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                g.close()
                if (gatt == g) gatt = null
                cambiar(Estado.Desconectado)
                if (quiereConexion) main.postDelayed({ if (quiereConexion) buscar() }, 1500)
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            val ch = g.getService(SERVICIO)?.getCharacteristic(LECTURA)
            if (ch == null) {
                g.disconnect()
                return
            }
            if (!activar(g, ch)) cambiar(Estado.Conectado, g.device.name)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            // Las escrituras de descriptor deben ir de una en una: primero presión, luego pulso/SpO2
            val vit = g.getService(SERVICIO)?.getCharacteristic(VITALES)
            if (d.characteristic.uuid == LECTURA && vit != null && activar(g, vit)) return
            cambiar(Estado.Conectado, g.device.name)
        }

        // Android 13+
        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray) {
            if (ch.uuid == VITALES) procesarVitales(value) else procesar(value)
        }

        // Android 12 o anterior
        @Deprecated("API antigua")
        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            val v = ch.value ?: return
            if (ch.uuid == VITALES) procesarVitales(v) else procesar(v)
        }
    }

    /** Activa las notificaciones de una característica; false si no hay descriptor que escribir */
    private fun activar(g: BluetoothGatt, ch: BluetoothGattCharacteristic): Boolean {
        g.setCharacteristicNotification(ch, true)
        val d = ch.getDescriptor(CCCD) ?: return false
        if (Build.VERSION.SDK_INT >= 33) {
            g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
        } else {
            @Suppress("DEPRECATION")
            d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            @Suppress("DEPRECATION")
            g.writeDescriptor(d)
        }
        return true
    }

    private fun procesarVitales(v: ByteArray) {
        if (v.size < 5) return
        val hr = (v[0].toInt() and 0xFF) or ((v[1].toInt() and 0xFF) shl 8)
        val r = (v[2].toInt() and 0xFF) or ((v[3].toInt() and 0xFF) shl 8)
        val flags = v[4].toInt() and 0xFF
        val latidos = if (v.size >= 6) v[5].toInt() and 0xFF else -1
        main.post { onVitales(hr, r, flags, latidos) }
    }

    private fun procesar(v: ByteArray) {
        if (v.size < 4) return
        val raw = (v[0].toInt() and 0xFF) or
            ((v[1].toInt() and 0xFF) shl 8) or
            ((v[2].toInt() and 0xFF) shl 16) or
            (v[3].toInt() shl 24)
        main.post { onLectura(raw) }
    }
}
