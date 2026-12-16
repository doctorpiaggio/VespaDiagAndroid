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
    private var motoSeleccionada = 0

    private lateinit var btnConectar: Button
    private lateinit var btnMenuEspecial: Button
    private lateinit var txtRpm: TextView
    private lateinit var txtTemp: TextView
    private lateinit var txtBat: TextView
    private lateinit var txtTps: TextView
    private lateinit var txtInj: TextView
    private lateinit var txtIgn: TextView
    private lateinit var txtLambda: TextView
    private lateinit var txtIat: TextView
    private lateinit var txtMap: TextView
    private lateinit var txtTpsMv: TextView
    private lateinit var txtFan: TextView
    private lateinit var txtStand: TextView
    private lateinit var txtLog: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        usbManager = getSystemService(Context.USB_SERVICE) as UsbManager

        val scrollPrincipal = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#16191E"))
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 42, 32, 32)
        }

        val titulo = TextView(this).apply {
            text = "🛵🔧 MOTODIAG PRO"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#38BDF8"))
            gravity = Gravity.CENTER
        }
        root.addView(titulo)

        val firma = TextView(this).apply {
            text = "by Canelita"
            textSize = 13f
            setTypeface(null, Typeface.ITALIC)
            setTextColor(Color.parseColor("#FACC15"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 14)
        }
        root.addView(firma)

        val spinnerMoto = Spinner(this).apply {
            val motos = arrayOf(
                "Vespa GTS 250 (2006 - Marelli MIU1)",
                "Husqvarna Nuda 900 (BMW BMS-KP)",
                "Benelli TNT 125 (Centralita Athena)",
                "Smart Roadster 452 (Bosch MEG 1.1)"
            )
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, motos)
            setBackgroundColor(Color.parseColor("#2A303C"))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                    motoSeleccionada = pos
                    actualizarTextoBotonEspecial()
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

        val f1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        txtRpm = crearTarjeta(f1, "RÉGIMEN MOTOR", "-- RPM", "#38BDF8", false)
        txtTemp = crearTarjeta(f1, "TEMP. MOTOR", "-- °C", "#FB923C", false)
        root.addView(f1)

        val f2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        txtBat = crearTarjeta(f2, "BATERÍA", "-- V", "#4ADE80", false)
        txtTps = crearTarjeta(f2, "MARIPOSA (TPS)", "-- °", "#C084FC", false)
        root.addView(f2)

        val f3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        txtInj = crearTarjeta(f3, "TIEMPO INYECCIÓN", "-- ms", "#60A5FA", true)
        txtIgn = crearTarjeta(f3, "AVANCE ENCENDIDO", "-- °", "#FBBF24", true)
        root.addView(f3)

        val f4 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        txtLambda = crearTarjeta(f4, "SONDA LAMBDA", "-- mV", "#34D399", true)
        txtIat = crearTarjeta(f4, "TEMP. AIRE (IAT)", "-- °C", "#F87171", true)
        root.addView(f4)

        val f5 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        txtMap = crearTarjeta(f5, "PRESIÓN MAP / TURBO", "-- hPa", "#A78BFA", true)
        txtTpsMv = crearTarjeta(f5, "VOLTAJE TPS", "-- mV", "#E879F9", true)
        root.addView(f5)

        val f6 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        txtFan = crearTarjeta(f6, "ELECTROVENTILADOR", "--", "#2DD4BF", true)
        txtStand = crearTarjeta(f6, "CABALLETE / FRENO", "--", "#94A3B8", true)
        root.addView(f6)

        val filaAcc = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        filaAcc.addView(crearBoton("LEER ERRORES", "#2563EB", 1f).apply { setOnClickListener { leerErrores() } })
        filaAcc.addView(crearBoton("BORRAR ERRORES", "#D97706", 1f).apply { setOnClickListener { borrarErrores() } })
        root.addView(filaAcc)

        root.addView(crearBoton("RESETEAR TPS (PUESTA A CERO)", "#DC2626").apply {
            setOnClickListener { confirmarResetTps() }
        })

        btnMenuEspecial = crearBoton("🛵 FUNCIONES ESPECIALES VESPA 250", "#0D9488").apply {
            setOnClickListener { abrirMenuEspecial() }
        }
        root.addView(btnMenuEspecial)

        val cajaLog = LinearLayout(this).apply {
            setBackgroundColor(Color.parseColor("#0F1115"))
            setPadding(18, 18, 18, 18)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 240).apply {
                setMargins(0, 10, 0, 10)
            }
        }
        txtLog = TextView(this).apply {
            text = "[Listo] 4 vehículos, 12 sensores y menús especiales activos."
            textSize = 11.5f
            setTextColor(Color.parseColor("#94A3B8"))
        }
        cajaLog.addView(txtLog)
        root.addView(cajaLog)

        scrollPrincipal.addView(root)
        setContentView(scrollPrincipal)
    }
    private fun actualizarTextoBotonEspecial() {
        btnMenuEspecial.text = when (motoSeleccionada) {
            1 -> "🏍️ FUNCIONES ESPECIALES NUDA 900"
            2 -> "🏍️ FUNCIONES ESPECIALES BENELLI 125"
            3 -> "🏎️ FUNCIONES ESPECIALES SMART 452"
            else -> "🛵 FUNCIONES ESPECIALES VESPA 250"
        }
    }

    private fun crearBoton(texto: String, colorHex: String, peso: Float = 0f): Button {
        return Button(this).apply {
            text = texto
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            setBackgroundColor(Color.parseColor(colorHex))
            layoutParams = if (peso > 0f) {
                LinearLayout.LayoutParams(0, 115, peso).apply { setMargins(6, 8, 6, 8) }
            } else {
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 120).apply { setMargins(0, 8, 0, 8) }
            }
        }
    }

    private fun crearTarjeta(padre: LinearLayout, titulo: String, valIni: String, colorHex: String, compacta: Boolean): TextView {
        val caja = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#22262E"))
            setPadding(if (compacta) 18 else 22, if (compacta) 12 else 18, if (compacta) 18 else 22, if (compacta) 12 else 18)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(6, 6, 6, 6)
            }
        }
        caja.addView(TextView(this).apply {
            text = titulo
            textSize = if (compacta) 9.5f else 11f
            setTextColor(Color.parseColor("#94A3B8"))
        })
        val lblVal = TextView(this).apply {
            text = valIni
            textSize = if (compacta) 17f else 22f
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
            1 -> 0x12
            2 -> 0x11
            else -> 0x10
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
            conn.controlTransfer(0x40, 0x03, 0x0120, 0, null, 0, 500)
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
                    3 -> "Bosch MEG 1.1 (Smart 452)"
                    else -> "Marelli MIU1 (Vespa GTS 250)"
                }
                log("¡CONECTADO! Centralita $nombreEcu detectada.")
                bucleDatos()
            } else {
                log("Sin respuesta del vehículo. Revisa contacto y cables.")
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
        val buf = ByteArray(128)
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
                val tpsRaw = (r[9].toInt() and 0xFF) * 256 + (r[10].toInt() and 0xFF)
                val tps = String.format(Locale.US, "%.1f", tpsRaw * 0.1)

                val inj = if (r.size >= 14) String.format(Locale.US, "%.2f", ((r[11].toInt() and 0xFF) * 256 + (r[12].toInt() and 0xFF)) * 0.004) else "--"
                val ign = if (r.size >= 15) String.format(Locale.US, "%.1f", ((r[13].toInt() and 0xFF) - 64) * 0.5) else "--"
                val iat = if (r.size >= 16) "${(r[14].toInt() and 0xFF) - 40}" else "--"
                val lambda = if (r.size >= 18) "${((r[15].toInt() and 0xFF) * 256 + (r[16].toInt() and 0xFF))}" else "--"
                val mapVal = if (r.size >= 20) "${(r[17].toInt() and 0xFF) * 256 + (r[18].toInt() and 0xFF)}" else "--"
                val tpsMv = "${(tpsRaw * 5).coerceAtMost(5000)}"
                val flags = if (r.size >= 21) (r[19].toInt() and 0xFF) else 0
                val fanTxt = if ((flags and 0x01) != 0) "ENCENDIDO" else "APAGADO"
                val standTxt = if ((flags and 0x02) != 0) "ACTIVO" else "REPOSO"

                runOnUiThread {
                    txtRpm.text = "$rpm RPM"
                    txtTemp.text = "$temp °C"
                    txtBat.text = "$bat V"
                    txtTps.text = "$tps °"
                    txtInj.text = "$inj ms"
                    txtIgn.text = "$ign °"
                    txtLambda.text = "$lambda mV"
                    txtIat.text = "$iat °C"
                    txtMap.text = "$mapVal hPa"
                    txtTpsMv.text = "$tpsMv mV"
                    txtFan.text = fanTxt
                    txtStand.text = standTxt
                }
            }
            Thread.sleep(250)
        }
    }

    private fun leerErrores() {
        if (!conectado) { log("Conecta primero el vehículo."); return }
        val ecuAddr = obtenerDireccionEcu()
        thread {
            log("Leyendo memoria de averías...")
            val r = enviarKwp(byteArrayOf(0x18, 0x00, 0xFF.toByte(), 0x00), ecuAddr)
            if (r.isNotEmpty()) log("Respuesta ECU: ${r.joinToString(" ") { "%02X".format(it) }}")
            else log("No se recibieron códigos de error.")
        }
    }

    private fun borrarErrores() {
        if (!conectado) { log("Conecta primero el vehículo."); return }
        val ecuAddr = obtenerDireccionEcu()
        thread {
            log("Borrando errores (0x14)...")
            val r = enviarKwp(byteArrayOf(0x14, 0xFF.toByte(), 0x00), ecuAddr)
            if (r.any { it == 0x54.toByte() }) log("¡ÉXITO! Memoria de errores borrada.")
            else log("Orden enviada. Quita y pon el contacto.")
        }
    }

    private fun confirmarResetTps() {
        if (!conectado) { log("Conecta primero (motor parado, contacto puesto)."); return }
        val ecuAddr = obtenerDireccionEcu()
        AlertDialog.Builder(this)
            .setTitle("Confirmar Reset TPS")
            .setMessage("Motor PARADO, contacto PUESTO y acelerador sin tocar.\n\n¿Ejecutar puesta a cero del TPS?")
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

    private fun probarActuador(nombre: String, idActuador: Byte, segundos: Long, ecuAddr: Byte) {
        log("Probando $nombre (${segundos}s)...")
        enviarKwp(byteArrayOf(0x30, idActuador, 0x07, 0x01), ecuAddr)
        Thread.sleep(segundos * 1000)
        enviarKwp(byteArrayOf(0x30, idActuador, 0x07, 0x00), ecuAddr)
        log("Prueba de $nombre finalizada.")
    }
    private fun abrirMenuEspecial() {
        if (!conectado) { log("Conecta primero el vehículo."); return }
        val ecuAddr = obtenerDireccionEcu()
        when (motoSeleccionada) {
            0 -> {
                val ops = arrayOf(
                    "1. Test Actuador: Electroventilador (5 seg)",
                    "2. Test Actuador: Bomba de Gasolina (3 seg)",
                    "3. Test Actuador: Bobina Encendido / Relé Inyección"
                )
                AlertDialog.Builder(this).setTitle("Vespa GTS 250 - Funciones").setItems(ops) { _, c ->
                    thread {
                        when (c) {
                            0 -> probarActuador("Electroventilador Vespa", 0x01, 5, ecuAddr)
                            1 -> probarActuador("Bomba Gasolina Vespa", 0x02, 3, ecuAddr)
                            2 -> probarActuador("Bobina / Inyección Vespa", 0x03, 2, ecuAddr)
                        }
                    }
                }.setNegativeButton("Cerrar", null).show()
            }
            1 -> {
                val ops = arrayOf(
                    "1. Resetear Aviso Service (Cuadro KOMBI)",
                    "2. Resetear Adaptaciones Motor (Mezcla / Ralentí)",
                    "3. Test Actuador: Electroventilador (5 seg)",
                    "4. Test Actuador: Válvula Ralentí / Mariposa"
                )
                AlertDialog.Builder(this).setTitle("Husqvarna Nuda 900 - Funciones").setItems(ops) { _, c ->
                    thread {
                        when (c) {
                            0 -> {
                                log("Conectando con cuadro KOMBI (0x60)...")
                                enviarKwp(byteArrayOf(0x81.toByte()), 0x60)
                                Thread.sleep(100)
                                enviarKwp(byteArrayOf(0x31, 0x01, 0x01), 0x60)
                                log("¡SERVICE RESETEADO! Quita y pon contacto.")
                            }
                            1 -> {
                                log("Borrando adaptaciones BMW BMS-KP...")
                                enviarKwp(byteArrayOf(0x31, 0x03, 0x00), ecuAddr)
                                log("¡Adaptaciones borradas! Deja a ralentí 2 min.")
                            }
                            2 -> probarActuador("Electroventilador Nuda 900", 0x01, 5, ecuAddr)
                            3 -> probarActuador("Válvula Ralentí Nuda 900", 0x04, 3, ecuAddr)
                        }
                    }
                }.setNegativeButton("Cerrar", null).show()
            }
            2 -> {
                val ops = arrayOf(
                    "1. Resetear Valores Autoadaptativos (Lambda / Mezcla)",
                    "2. Test Actuador: Bomba de Gasolina (3 seg)",
                    "3. Test Actuador: Electroventilador / Relé Aux"
                )
                AlertDialog.Builder(this).setTitle("Benelli TNT 125 - Funciones").setItems(ops) { _, c ->
                    thread {
                        when (c) {
                            0 -> {
                                log("Reseteando adaptaciones Athena...")
                                enviarKwp(byteArrayOf(0x31, 0x03, 0x00), ecuAddr)
                                log("¡Adaptaciones Benelli borradas! Reinicia contacto.")
                            }
                            1 -> probarActuador("Bomba Gasolina Benelli", 0x02, 3, ecuAddr)
                            2 -> probarActuador("Relé Auxiliar Benelli", 0x01, 4, ecuAddr)
                        }
                    }
                }.setNegativeButton("Cerrar", null).show()
            }
            3 -> {
                val ops = arrayOf(
                    "1. Aprendizaje Embrague y Caja Cambios (Pisar freno)",
                    "2. Reset Valores Autoadaptativos (Mezcla / Ralentí)",
                    "3. Test Actuador: Electroventilador (5 seg)",
                    "4. Test Actuador: Válvula Wastegate Turbo",
                    "5. Resetear Llave de Revisión (Service Cuadro)"
                )
                AlertDialog.Builder(this).setTitle("Smart Roadster 452 - Funciones").setItems(ops) { _, c ->
                    thread {
                        when (c) {
                            0 -> {
                                log("Ajustando punto de roce embrague...")
                                enviarKwp(byteArrayOf(0x31, 0x02, 0x01), 0x10)
                                Thread.sleep(4000)
                                log("Ajustando horquillas caja de cambios...")
                                enviarKwp(byteArrayOf(0x31, 0x02, 0x02), 0x10)
                                log("¡Ajuste embrague/cambio finalizado! Quita contacto 15s.")
                            }
                            1 -> {
                                log("Reseteando valores autoadaptativos Bosch MEG 1.1...")
                                enviarKwp(byteArrayOf(0x31, 0x03, 0x00), 0x10)
                                log("¡Valores adaptativos borrados! Deja a ralentí 2 min.")
                            }
                            2 -> probarActuador("Electroventilador Smart", 0x01, 5, 0x10)
                            3 -> probarActuador("Válvula Wastegate Turbo", 0x02, 3, 0x10)
                            4 -> {
                                log("Reseteando aviso de revisión en cuadro Smart...")
                                enviarKwp(byteArrayOf(0x81.toByte()), 0x60)
                                Thread.sleep(100)
                                enviarKwp(byteArrayOf(0x31, 0x01, 0x01), 0x60)
                                log("Orden de Service enviada al cuadro Smart.")
                            }
                        }
                    }
                }.setNegativeButton("Cerrar", null).show()
            }
        }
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
