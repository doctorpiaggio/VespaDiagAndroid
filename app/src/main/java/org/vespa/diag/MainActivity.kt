package org.vespa.diag

import android.app.PendingIntent
import android.content.*
import android.graphics.Color
import android.graphics.Typeface
import android.hardware.usb.*
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.*
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private val ACTION_USB_PERMISSION = "org.vespa.diag.USB_PERMISSION"
    private var usbManager: UsbManager? = null
    private var connection: UsbDeviceConnection? = null
    private var epIn: UsbEndpoint? = null
    private var epOut: UsbEndpoint? = null
    private var conectado = false
    private var motoSeleccionada = 0 // 0 = Vespa, 1 = Husqvarna Nuda 900, 2 = Benelli TNT 125

    private lateinit var btnConectar: Button
    private lateinit var btnService: Button
    private lateinit var txtRpm: TextView
    private lateinit var txtTemp: TextView
    private lateinit var txtBat: TextView
    private lateinit var txtTps: TextView
    private lateinit var txtLog: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        usbManager = getSystemService(Context.USB_SERVICE) as UsbManager

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#16191E"))
            setPadding(40, 50, 40, 35)
        }

        val titulo = TextView(this).apply {
            text = "🛵🔧 MOTODIAG PRO"
            textSize = 23f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#38BDF8"))
            gravity = Gravity.CENTER
        }
        root.addView(titulo)

        val firma = TextView(this).apply {
            text = "by Canelita"
            textSize = 14f
            setTypeface(null, Typeface.ITALIC)
            setTextColor(Color.parseColor("#FACC15"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 18)
        }
        root.addView(firma)

        val spinnerMoto = Spinner(this).apply {
            val motos = arrayOf(
                "Vespa GTS 250 (2006 - Marelli MIU1)",
                "Husqvarna Nuda 900 (BMW BMS-KP)",
                "Benelli TNT 125 (Centralita Athena)"
            )
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, motos)
            setBackgroundColor(Color.parseColor("#2A303C"))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                    motoSeleccionada = pos
                    btnService.visibility = if (pos == 1) View.VISIBLE else View.GONE
                    if (conectado) desconectar()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        root.addView(spinnerMoto)

        btnConectar = crearBoton("CONECTAR CABLE INPA (USB-OTG)", "#16A34A").apply {
            setOnClickListener { if (!conectado) iniciarConexion() else desconectar() }
        }
        root.addView(btnConectar)

        val fila1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        txtRpm = crearTarjeta(fila1, "RÉGIMEN MOTOR", "-- RPM", "#38BDF8")
        txtTemp = crearTarjeta(fila1, "TEMP. MOTOR", "-- °C", "#FB923C")
        root.addView(fila1)

        val fila2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        txtBat = crearTarjeta(fila2, "BATERÍA", "-- V", "#4ADE80")
        txtTps = crearTarjeta(fila2, "MARIPOSA (TPS)", "-- °", "#C084FC")
        root.addView(fila2)

        val filaAcc = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        filaAcc.addView(crearBoton("LEER ERRORES", "#2563EB", 1f).apply { setOnClickListener { leerErrores() } })
        filaAcc.addView(crearBoton("BORRAR ERRORES", "#D97706", 1f).apply { setOnClickListener { borrarErrores() } })
        root.addView(filaAcc)

        root.addView(crearBoton("RESETEAR TPS (PUESTA A CERO)", "#DC2626").apply {
            setOnClickListener { confirmarResetTps() }
        })

        btnService = crearBoton("🔧 RESETEAR AVISO SERVICE (NUDA 900)", "#7C3AED").apply {
            visibility = View.GONE
            setOnClickListener { confirmarResetService() }
        }
        root.addView(btnService)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            setBackgroundColor(Color.parseColor("#0F1115"))
            setPadding(20, 20, 20, 20)
        }
        txtLog = TextView(this).apply {
            text = "[Listo] Elige tu moto arriba, conecta OTG y pulsa Conectar."
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
        }
        scroll.addView(txtLog)
        root.addView(scroll)

        setContentView(root)
    }

    private fun crearBoton(texto: String, colorHex: String, peso: Float = 0f): Button {
        return Button(this).apply {
            text = texto
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            setBackgroundColor(Color.parseColor(colorHex))
            layoutParams = if (peso > 0f) {
                LinearLayout.LayoutParams(0, 120, peso).apply { setMargins(8, 10, 8, 10) }
            } else {
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 125).apply { setMargins(0, 10, 0, 10) }
            }
        }
    }

    private fun crearTarjeta(padre: LinearLayout, titulo: String, valIni: String, colorHex: String): TextView {
        val caja = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#22262E"))
            setPadding(24, 20, 24, 20)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(8, 8, 8, 8)
            }
        }
        caja.addView(TextView(this).apply {
            text = titulo
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
        })
        val lblVal = TextView(this).apply {
            text = valIni
            textSize = 23f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(colorHex))
        }
        caja.addView(lblVal)
        padre.addView(caja)
        return lblVal
    }

    private fun log(msg: String) {
        val hora = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        runOnUiThread { txtLog.text = "[$hora] $msg\n${txtLog.text}" }
    }

    private fun obtenerDireccionEcu(): Byte {
        return when (motoSeleccionada) {
            1 -> 0x12 // BMW BMS-KP (Husqvarna Nuda 900)
            2 -> 0x11 // Athena (Benelli TNT 125)
            else -> 0x10 // Magneti Marelli MIU1 (Vespa GTS 250)
        }
    }

    private fun iniciarConexion() {
        val lista = usbManager?.deviceList?.values?.toList() ?: emptyList()
        if (lista.isEmpty()) {
            log("No se detecta cable USB. Activa OTG en Ajustes de Xiaomi.")
            return
        }
        val dev = lista[0]
        if (usbManager?.hasPermission(dev) == false) {
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val pi = PendingIntent.getBroadcast(this, 0, Intent(ACTION_USB_PERMISSION), flags)
            usbManager?.requestPermission(dev, pi)
            log("Acepta el permiso USB en pantalla y pulsa Conectar de nuevo.")
            return
        }
        thread { conectarFtdi(dev) }
    }

    private fun conectarFtdi(dev: UsbDevice) {
        try {
            val intf = dev.getInterface(0)
            val conn = usbManager?.openDevice(dev) ?: return
            conn.claimInterface(intf, true)
            for (i in 0 until intf.endpointCount) {
                val ep = intf.getEndpoint(i)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    if (ep.direction == UsbConstants.USB_DIR_IN) epIn = ep else epOut = ep
                }
            }
            connection = conn
            conn.controlTransfer(0x40, 0x00, 0, 0, null, 0, 500)
            conn.controlTransfer(0x40, 0x03, 0x0120, 0, null, 0, 500) // 10400 baudios
            conn.controlTransfer(0x40, 0x04, 0x0008, 0, null, 0, 500)

            log("Enviando pulso despertar 25ms (Fast Init)...")
            conn.controlTransfer(0x40, 0x04, 0x4008, 0, null, 0, 500)
            Thread.sleep(25)
            conn.controlTransfer(0x40, 0x04, 0x0008, 0, null, 0, 500)
            Thread.sleep(25)

            val ecuAddr = obtenerDireccionEcu()
            val resp = enviarKwp(byteArrayOf(0x81.toByte()), ecuAddr)
            if (resp.size > 3) {
                conectado = true
                runOnUiThread {
                    btnConectar.text = "DESCONECTAR"
                    btnConectar.setBackgroundColor(Color.parseColor("#DC2626"))
                }
                val nombreEcu = when (motoSeleccionada) {
                    1 -> "BMW BMS-KP (Nuda 900)"
                    2 -> "Athena (Benelli TNT 125)"
                    else -> "Marelli MIU1 (Vespa GTS 250)"
                }
                log("¡CONECTADO! Centralita $nombreEcu detectada.")
                bucleDatos()
            } else {
                log("Sin respuesta de la moto. Revisa contacto y adaptador.")
                desconectar()
            }
        } catch (e: Exception) {
            log("Error USB: ${e.message}")
            desconectar()
        }
    }

    private fun enviarKwp(payload: ByteArray, destino: Byte = 0x10): ByteArray {
        val conn = connection ?: return ByteArray(0)
        val out = epOut ?: return ByteArray(0)
        val inp = epIn ?: return ByteArray(0)

        val len = (0x80 + payload.size).toByte()
        val trama = ByteArray(4 + payload.size)
        trama[0] = len
        trama[1] = destino
        trama[2] = 0xF1.toByte()
        payload.copyInto(trama, 3)
        var sum = 0
        for (i in 0 until trama.size - 1) sum += (trama[i].toInt() and 0xFF)
        trama[trama.size - 1] = (sum and 0xFF).toByte()

        conn.bulkTransfer(out, trama, trama.size, 300)
        Thread.sleep(65)
        val buf = ByteArray(64)
        val n = conn.bulkTransfer(inp, buf, buf.size, 300)
        return if (n > 2) buf.copyOfRange(2, n) else ByteArray(0)
    }

    private fun bucleDatos() {
        val ecuAddr = obtenerDireccionEcu()
        while (conectado) {
            val r = enviarKwp(byteArrayOf(0x21, 0x01), ecuAddr)
            if (r.size >= 12) {
                val rpm = if (motoSeleccionada == 2) {
                    (r[5].toInt() and 0xFF) * 256 + (r[6].toInt() and 0xFF)
                } else {
                    ((r[5].toInt() and 0xFF) * 256 + (r[6].toInt() and 0xFF)) / 4
                }
                val temp = (r[7].toInt() and 0xFF) - 40
                val bat = String.format(Locale.US, "%.1f", (r[8].toInt() and 0xFF) * 0.1)
                val tps = String.format(Locale.US, "%.1f", ((r[9].toInt() and 0xFF) * 256 + (r[10].toInt() and 0xFF)) * 0.1)
                runOnUiThread {
                    txtRpm.text = "$rpm RPM"
                    txtTemp.text = "$temp °C"
                    txtBat.text = "$bat V"
                    txtTps.text = "$tps °"
                }
            }
            Thread.sleep(250)
        }
    }

    private fun leerErrores() {
        if (!conectado) { log("Conecta primero la moto."); return }
        val ecuAddr = obtenerDireccionEcu()
        thread {
            log("Leyendo memoria de averías...")
            val r = enviarKwp(byteArrayOf(0x18, 0x00, 0xFF.toByte(), 0x00), ecuAddr)
            if (r.isNotEmpty()) log("Respuesta ECU: ${r.joinToString(" ") { "%02X".format(it) }}")
            else log("No se recibieron códigos de error.")
        }
    }

    private fun borrarErrores() {
        if (!conectado) { log("Conecta primero la moto."); return }
        val ecuAddr = obtenerDireccionEcu()
        thread {
            log("Borrando errores (0x14)...")
            val r = enviarKwp(byteArrayOf(0x14, 0xFF.toByte(), 0x00), ecuAddr)
            if (r.any { it == 0x54.toByte() }) log("¡ÉXITO! Memoria de errores borrada.")
            else log("Orden enviada. Quita y pon el contacto.")
        }
    }

    private fun confirmarResetTps() {
        if (!conectado) { log("Conecta primero la moto (motor parado, contacto puesto)."); return }
        val ecuAddr = obtenerDireccionEcu()
        AlertDialog.Builder(this)
            .setTitle("Confirmar Reset TPS")
            .setMessage("Motor PARADO, contacto PUESTO y puño sin tocar.\n\n¿Ejecutar puesta a cero del TPS?")
            .setPositiveButton("SÍ, RESETEAR") { _, _ ->
                thread {
                    log("Ejecutando autoadaptación TPS...")
                    val r = enviarKwp(byteArrayOf(0x31, 0x01, 0x00), ecuAddr)
                    if (r.any { it == 0x71.toByte() }) log("¡RESET TPS COMPLETADO! Quita contacto 15 seg.")
                    else log("Rutina enviada. Quita contacto 15 seg para guardar.")
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun confirmarResetService() {
        if (!conectado) { log("Conecta primero la Nuda 900 con el contacto puesto."); return }
        AlertDialog.Builder(this)
            .setTitle("Resetear Service (Nuda 900)")
            .setMessage("Se reiniciará el aviso de revisión en el cuadro (KOMBI) para +10.000 km / 1 año.\n\n¿Continuar?")
            .setPositiveButton("SÍ, RESETEAR SERVICE") { _, _ ->
                thread {
                    log("Conectando con cuadro KOMBI (0x60)...")
                    enviarKwp(byteArrayOf(0x81.toByte()), 0x60)
                    Thread.sleep(100)
                    val r = enviarKwp(byteArrayOf(0x31, 0x01, 0x01), 0x60)
                    if (r.any { it == 0x71.toByte() }) log("¡SERVICE RESETEADO! Quita y pon contacto.")
                    else log("Orden de Service enviada al cuadro. Reinicia contacto.")
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun desconectar() {
        conectado = false
        try { connection?.close() } catch (_: Exception) {}
        connection = null
        runOnUiThread {
            btnConectar.text = "CONECTAR CABLE INPA (USB-OTG)"
            btnConectar.setBackgroundColor(Color.parseColor("#16A34A"))
        }
        log("Desconectado.")
    }
}

