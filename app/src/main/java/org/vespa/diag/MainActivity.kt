package org.vespa.diag

import android.app.PendingIntent
import android.content.*
import android.graphics.*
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
    private var pausarBucle = false

    private var motoSeleccionada = 0

    private lateinit var vistaGaraje: ScrollView
    private lateinit var vistaCuadro: ScrollView
    private lateinit var vistaAverias: ScrollView
    private lateinit var vistaTaller: ScrollView
    private lateinit var tabBtns: List<Button>

    private lateinit var btnDetectarUsb: Button
    private lateinit var btnConectarEcu: Button
    private lateinit var txtLedUsb: TextView
    private lateinit var txtLedEcu: TextView
    private lateinit var txtPinout: TextView
    private lateinit var txtEstadoConexion: TextView

    private lateinit var s2000Cluster: S2000ClusterView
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
    private lateinit var txtAverias: TextView
    private lateinit var txtLog: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        usbManager = getSystemService(Context.USB_SERVICE) as UsbManager

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0D10"))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#12151B"))
            setPadding(24, 36, 24, 16)
        }
        header.addView(TextView(this).apply {
            text = "🛵🔧 MOTODIAG PRO  •  by Canelita"
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FF9500"))
            gravity = Gravity.CENTER
        })
        txtEstadoConexion = TextView(this).apply {
            text = "● DESCONECTADO (MODO ESPERA)"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#EF4444"))
            gravity = Gravity.CENTER
            setPadding(0, 6, 0, 12)
        }
        header.addView(txtEstadoConexion)

                val tabBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val nombresTabs = listOf("GARAJE", "CUADRO", "AVERÍAS", "TALLER")
        tabBtns = nombresTabs.mapIndexed { idx, nombre ->
            Button(this).apply {
                text = nombre
                textSize = 11f
                setPadding(0, 0, 0, 0)
                setTypeface(null, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, 115, 1f).apply { setMargins(4, 0, 4, 0) }
                setOnClickListener { cambiarPestana(idx) }
            }.also { tabBar.addView(it) }
        }

        header.addView(tabBar)
        root.addView(header)
        vistaGaraje = ScrollView(this).apply { layoutParams = LinearLayout.LayoutParams(-1, 0, 1f) }
        val layGaraje = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(28, 24, 28, 28) }

        layGaraje.addView(TextView(this).apply {
            text = "SELECCIONA TU VEHÍCULO"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 0, 0, 8)
        })

        val spinnerMoto = Spinner(this).apply {
            val motos = arrayOf(
                "Vespa GTS 250 (2006 - Marelli MIU1)",
                "Husqvarna Nuda 900 (BMW BMS-KP)",
                "Benelli TNT 125 (Centralita Athena)",
                "Smart Roadster 452 (Bosch MEG 1.1)"
            )
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, motos)
            setBackgroundColor(Color.parseColor("#1E242E"))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                    motoSeleccionada = pos
                    actualizarDatosVehiculo()
                    if (conectado) desconectar()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        layGaraje.addView(spinnerMoto)

                val panelLeds = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#161B22"))
            setPadding(22, 18, 22, 18)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 14, 0, 10) }
        }
        txtLedUsb = TextView(this).apply {
            text = "🔴 1. CABLE USB (FTDI): DESCONECTADO"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#EF4444"))
            setPadding(0, 0, 0, 8)
        }
        txtLedEcu = TextView(this).apply {
            text = "🔴 2. CENTRALITA (ECU): SIN CONEXIÓN"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#EF4444"))
        }
        panelLeds.addView(txtLedUsb)
        panelLeds.addView(txtLedEcu)
        layGaraje.addView(panelLeds)

        btnDetectarUsb = crearBoton("1. DETECTAR CABLE USB (OTG)", "#2563EB").apply {
            setOnClickListener { detectarCableUsb() }
        }
        layGaraje.addView(btnDetectarUsb)

        btnConectarEcu = crearBoton("2. CONECTAR CENTRALITA", "#16A34A").apply {
            setOnClickListener { if (!conectado) conectarCentralita() else desconectar() }
        }
        layGaraje.addView(btnConectarEcu)
        layGaraje.addView(crearBoton("3. DESCONECTAR CABLE Y ECU", "#DC2626").apply {
            setOnClickListener { desconectar() }
        })


        val cardPinout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#161B22"))
            setPadding(24, 20, 24, 20)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 14, 0, 0) }
        }
        cardPinout.addView(TextView(this).apply {
            text = "🔌 GUÍA RÁPIDA DE CONEXIÓN Y PINES"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FF9500"))
            setPadding(0, 0, 0, 8)
        })
        txtPinout = TextView(this).apply {
            textSize = 12.5f
            setTextColor(Color.parseColor("#CBD5E1"))
        }
        cardPinout.addView(txtPinout)
        layGaraje.addView(cardPinout)
        vistaGaraje.addView(layGaraje)
        root.addView(vistaGaraje)

        vistaCuadro = ScrollView(this).apply { layoutParams = LinearLayout.LayoutParams(-1, 0, 1f); visibility = View.GONE }
        val layCuadro = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(20, 16, 20, 24) }

        s2000Cluster = S2000ClusterView(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, 470).apply { setMargins(0, 0, 0, 12) }
        }
        layCuadro.addView(s2000Cluster)

        val f1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        txtRpm = crearTarjeta(f1, "RÉGIMEN MOTOR", "-- RPM", "#FF9500")
        txtTemp = crearTarjeta(f1, "TEMP. MOTOR", "-- °C", "#FB923C")
        layCuadro.addView(f1)

        val f2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        txtBat = crearTarjeta(f2, "BATERÍA", "-- V", "#4ADE80")
        txtTps = crearTarjeta(f2, "MARIPOSA (TPS)", "-- °", "#C084FC")
        layCuadro.addView(f2)

        val f3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        txtInj = crearTarjeta(f3, "TIEMPO INYECCIÓN", "-- ms", "#60A5FA")
        txtIgn = crearTarjeta(f3, "AVANCE ENCENDIDO", "-- °", "#FBBF24")
        layCuadro.addView(f3)

        val f4 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        txtLambda = crearTarjeta(f4, "SONDA LAMBDA", "-- mV", "#34D399")
        txtIat = crearTarjeta(f4, "TEMP. AIRE (IAT)", "-- °C", "#F87171")
        layCuadro.addView(f4)

        val f5 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        txtMap = crearTarjeta(f5, "PRESIÓN MAP / TURBO", "-- hPa", "#A78BFA")
        txtTpsMv = crearTarjeta(f5, "VOLTAJE TPS", "-- mV", "#E879F9")
        layCuadro.addView(f5)

        val f6 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        txtFan = crearTarjeta(f6, "ELECTROVENTILADOR", "--", "#2DD4BF")
        txtStand = crearTarjeta(f6, "CABALLETE / FRENO", "--", "#94A3B8")
        layCuadro.addView(f6)

        vistaCuadro.addView(layCuadro)
        root.addView(vistaCuadro)
        vistaAverias = ScrollView(this).apply { layoutParams = LinearLayout.LayoutParams(-1, 0, 1f); visibility = View.GONE }
        val layAverias = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(28, 24, 28, 28) }

        val filaErr = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        filaErr.addView(crearBoton("🔍 LEER ERRORES", "#2563EB", 1f).apply { setOnClickListener { leerErrores() } })
        filaErr.addView(crearBoton("🗑️ BORRAR ERRORES", "#D97706", 1f).apply { setOnClickListener { borrarErrores() } })
        layAverias.addView(filaErr)

        txtAverias = TextView(this).apply {
            text = "Pulsa LEER ERRORES con el contacto dado para analizar la memoria de averías de la centralita."
            textSize = 13f
            setTextColor(Color.parseColor("#E2E8F0"))
            setBackgroundColor(Color.parseColor("#161B22"))
            setPadding(24, 24, 24, 24)
            layoutParams = LinearLayout.LayoutParams(-1, 520).apply { setMargins(0, 16, 0, 0) }
        }
        layAverias.addView(txtAverias)
        vistaAverias.addView(layAverias)
        root.addView(vistaAverias)

        vistaTaller = ScrollView(this).apply { layoutParams = LinearLayout.LayoutParams(-1, 0, 1f); visibility = View.GONE }
        val layTaller = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(28, 24, 28, 28) }

        layTaller.addView(crearBoton("🎯 RESETEAR TPS (PUESTA A CERO)", "#DC2626").apply {
            setOnClickListener { confirmarResetTps() }
        })

        btnMenuEspecial = crearBoton("🛵 FUNCIONES ESPECIALES VESPA 250", "#0D9488").apply {
            setOnClickListener { abrirMenuEspecial() }
        }
        layTaller.addView(btnMenuEspecial)

        layTaller.addView(TextView(this).apply {
            text = "CONSOLA TÉCNICA EN TIEMPO REAL"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 18, 0, 8)
        })

        txtLog = TextView(this).apply {
            text = "[Sistema listo] Selecciona vehículo en GARAJE y pulsa Conectar."
            textSize = 11.5f
            setTextColor(Color.parseColor("#38BDF8"))
            setBackgroundColor(Color.parseColor("#050709"))
            setPadding(20, 20, 20, 20)
            layoutParams = LinearLayout.LayoutParams(-1, 420)
        }
        layTaller.addView(txtLog)
        vistaTaller.addView(layTaller)
        root.addView(vistaTaller)

        setContentView(root)
        cambiarPestana(0)
        actualizarDatosVehiculo()
    }

    private fun cambiarPestana(indice: Int) {
        val vistas = listOf(vistaGaraje, vistaCuadro, vistaAverias, vistaTaller)
        vistas.forEachIndexed { i, v -> v.visibility = if (i == indice) View.VISIBLE else View.GONE }
        tabBtns.forEachIndexed { i, b ->
            if (i == indice) {
                b.setBackgroundColor(Color.parseColor("#FF9500"))
                b.setTextColor(Color.BLACK)
            } else {
                b.setBackgroundColor(Color.parseColor("#1E242E"))
                b.setTextColor(Color.parseColor("#CBD5E1"))
            }
        }
    }

    private fun actualizarDatosVehiculo() {
        btnMenuEspecial.text = when (motoSeleccionada) {
            1 -> "🏍️ FUNCIONES ESPECIALES NUDA 900"
            2 -> "🏍️ FUNCIONES ESPECIALES BENELLI 125"
            3 -> "🏎️ FUNCIONES ESPECIALES SMART 452"
            else -> "🛵 FUNCIONES ESPECIALES VESPA 250"
        }
        txtPinout.text = when (motoSeleccionada) {
            1 -> "• Conector redondo BMW 10 pines (bajo asiento).\n• Usar adaptador OBD2 a BMW 10 pines.\n• Interruptor cable INPA: sin continuidad entre pines 7 y 8.\n• Dirección ECU: 0x12 (BMS-KP) / Cuadro: 0x60."
            2 -> "• Conector diagnóstico Benelli 5/6 pines (bajo asiento).\n• Pin 7 OBD2 -> Línea K | Pin 4 -> Masa | Pin 16 -> +12V.\n• Interruptor cable INPA: sin continuidad entre pines 7 y 8.\n• Dirección ECU: 0x11 (Athena Euro 4)."
            3 -> "• Toma OBD2 estándar 16 pines (bajo volante, izquierda).\n• Enchufar cable INPA directo sin adaptadores.\n• Para ajuste embrague: contacto dado, palanca en N y pisar freno.\n• Dirección ECU: 0x10 (Bosch MEG 1.1)."
            else -> "• Conector Fiat 3 pines (junto a batería / bajo asiento).\n• Pin Izq -> Pin 7 OBD2 | Pin Centro -> Pin 4 (Masa).\n• Pin 16 OBD2 -> Pinza positiva (+) directa a batería.\n• Dirección ECU: 0x10 (Magneti Marelli MIU1)."
        }
        s2000Cluster.maxRpm = when (motoSeleccionada) {
            1 -> 10000
            2 -> 11000
            3 -> 7000
            else -> 10000
        }
        s2000Cluster.invalidate()
    }
    inner class S2000ClusterView(context: Context) : View(context) {
        var rpm = 0
        var maxRpm = 10000
        var temp = 0
        var tps = 0f
        var bat = 0f

        private val pBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0D1015"); style = Paint.Style.FILL }
        private val pSegOff = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#232832"); style = Paint.Style.STROKE; strokeWidth = 26f }
        private val pSegAmber = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF9500"); style = Paint.Style.STROKE; strokeWidth = 26f }
        private val pSegRed = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF2A00"); style = Paint.Style.STROKE; strokeWidth = 26f }
        private val pTextBig = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFB700"); textSize = 96f; typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD); textAlign = Paint.Align.CENTER }
        private val pTextSub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#94A3B8"); textSize = 26f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
        private val pBar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#38BDF8"); style = Paint.Style.FILL }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            canvas.drawRoundRect(0f, 0f, w, h, 28f, 28f, pBg)

            val cx = w * 0.5f
            val cy = h * 0.62f
            val radius = (w * 0.39f).coerceAtMost(h * 0.48f)
            val oval = RectF(cx - radius, cy - radius, cx + radius, cy + radius)

            val totalSegs = 36
            val startAngle = 165f
            val sweepTotal = 210f
            val step = sweepTotal / totalSegs
            val ratio = (rpm.toFloat() / maxRpm).coerceIn(0f, 1f)
            val activeSegs = (ratio * totalSegs).toInt()

            for (i in 0 until totalSegs) {
                val angle = startAngle + i * step
                val paint = when {
                    i >= activeSegs -> pSegOff
                    i >= (totalSegs * 0.80).toInt() -> pSegRed
                    else -> pSegAmber
                }
                canvas.drawArc(oval, angle, step * 0.68f, false, paint)
            }

            canvas.drawText("$rpm", cx, cy + 15f, pTextBig)
            canvas.drawText("RPM  (MAX $maxRpm)", cx, cy + 52f, pTextSub)

            val barW = w * 0.36f
            canvas.drawText("TEMP ${temp}°C", w * 0.24f, h - 46f, pTextSub)
            canvas.drawRect(w * 0.06f, h - 32f, w * 0.06f + barW * ((temp.coerceIn(0, 120)) / 120f), h - 18f, pBar.apply { color = if (temp > 102) Color.RED else Color.parseColor("#FB923C") })

            canvas.drawText("GAS ${String.format(Locale.US, "%.0f", tps)}%", w * 0.76f, h - 46f, pTextSub)
            canvas.drawRect(w * 0.58f, h - 32f, w * 0.58f + barW * ((tps.coerceIn(0f, 100f)) / 100f), h - 18f, pBar.apply { color = Color.parseColor("#FF9500") })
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
                LinearLayout.LayoutParams(-1, 120).apply { setMargins(0, 10, 0, 10) }
            }
        }
    }

    private fun crearTarjeta(padre: LinearLayout, titulo: String, valIni: String, colorHex: String): TextView {
        val caja = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#161B22"))
            setPadding(18, 12, 18, 12)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(5, 5, 5, 5) }
        }
        caja.addView(TextView(this).apply { text = titulo; textSize = 9.5f; setTextColor(Color.parseColor("#94A3B8")) })
        val lblVal = TextView(this).apply { text = valIni; textSize = 17f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor(colorHex)) }
        caja.addView(lblVal)
        padre.addView(caja)
        return lblVal
    }

    private fun log(msg: String) {
        val hora = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        runOnUiThread { txtLog.text = "[$hora] $msg\n${txtLog.text}" }
    }

    private fun obtenerDireccionEcu(): Byte = when (motoSeleccionada) { 1 -> 0x12; 2 -> 0x11; else -> 0x10 }

            private fun detectarCableUsb() {
        val lista = usbManager?.deviceList?.values?.toList() ?: emptyList()
        if (lista.isEmpty()) {
            txtLedUsb.text = "🔴 1. CABLE USB (FTDI): NO DETECTADO"
            txtLedUsb.setTextColor(Color.parseColor("#EF4444"))
            log("No se detecta cable USB. Activa OTG en Xiaomi.")
            return
        }
        val dev = lista[0]
        if (usbManager?.hasPermission(dev) == false) {
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
            usbManager?.requestPermission(dev, PendingIntent.getBroadcast(this, 0, Intent(ACTION_USB_PERMISSION), flags))
            txtLedUsb.text = "🟡 1. CABLE USB: ESPERANDO PERMISO..."
            txtLedUsb.setTextColor(Color.parseColor("#FACC15"))
            log("Acepta el permiso USB en pantalla y pulsa de nuevo el botón 1.")
            return
        }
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

            txtLedUsb.text = "🟢 1. CABLE USB (FTDI): CONECTADO OK"
            txtLedUsb.setTextColor(Color.parseColor("#4ADE80"))
            log("Cable INPA listo. Ahora pulsa '2. CONECTAR CENTRALITA'.")
        } catch (e: Exception) {
            txtLedUsb.text = "🔴 1. CABLE USB: ERROR AL ABRIR"
            txtLedUsb.setTextColor(Color.parseColor("#EF4444"))
            log("Error abriendo cable USB: ${e.message}")
        }
    }

            private fun esperarExactoMs(ms: Double) {
        val fin = System.nanoTime() + (ms * 1_000_000).toLong()
        while (System.nanoTime() < fin) { /* espera precisa */ }
    }

        private fun conectarCentralita() {
        val conn = connection
        if (conn == null) {
            log("⚠️ Pulsa primero '1. DETECTAR CABLE USB' hasta que salga en verde.")
            return
        }
        thread {
            try {
                val basura = ByteArray(256)
                epIn?.let { conn.bulkTransfer(it, basura, basura.size, 80) }

                runOnUiThread {
                    txtLedEcu.text = "🟡 2. CENTRALITA: PROBANDO 5-BAUD Y FAST..."
                    txtLedEcu.setTextColor(Color.parseColor("#FACC15"))
                }

                // 1. Configurar FTDI: Latency 1ms + 8N1 (0x0008)
                conn.controlTransfer(0x40, 0x09, 1, 0, null, 0, 500)
                conn.controlTransfer(0x40, 0x04, 0x0008, 0, null, 0, 500)

                // MÉTODO A: Fast Init (25ms Break)
                conn.controlTransfer(0x40, 0x03, 0x0120, 0, null, 0, 500)
                Thread.sleep(300)
                conn.controlTransfer(0x40, 0x04, 0x4008, 0, null, 0, 500)
                Thread.sleep(25)
                conn.controlTransfer(0x40, 0x04, 0x0008, 0, null, 0, 500)
                Thread.sleep(25)

                val ecuAddr = obtenerDireccionEcu()
                var resp = enviarKwp(byteArrayOf(0x81.toByte()), ecuAddr)
                log("FastInit RX: ${resp.joinToString(" ") { "%02X".format(it) }}")

                // MÉTODO B: Si Fast Init no da 0xC1, probar 5-Baud Init (0x10 -> 200ms/bit)
                if (!resp.contains(0xC1.toByte())) {
                    log("Probando 5-Baud Init (0x10)...")
                    Thread.sleep(300)
                    // 0x10 en binario LSB first con Start(0) y Stop(1): 0, 0,0,0,0,1,0,0,0, 1
                    val bits = intArrayOf(0, 0, 0, 0, 0, 1, 0, 0, 0, 1)
                    for (b in bits) {
                        conn.controlTransfer(0x40, 0x04, if (b == 0) 0x4008 else 0x0008, 0, null, 0, 500)
                        Thread.sleep(200)
                    }
                    Thread.sleep(50)
                    val syncBuf = ByteArray(64)
                    val nSync = conn.bulkTransfer(epIn!!, syncBuf, syncBuf.size, 300)
                    if (nSync > 2) {
                        val sHex = syncBuf.copyOfRange(2, nSync).joinToString(" ") { "%02X".format(it) }
                        log("5-Baud Sync: $sHex")
                        // Responder complemento de KW2 (~0x8F = 0x70)
                        val kw2 = syncBuf[nSync - 1]
                        val invKw2 = (kw2.toInt().inv() and 0xFF).toByte()
                        conn.bulkTransfer(epOut!!, byteArrayOf(invKw2), 1, 200)
                        Thread.sleep(60)
                        resp = enviarKwp(byteArrayOf(0x81.toByte()), ecuAddr)
                        log("5-Baud KWP RX: ${resp.joinToString(" ") { "%02X".format(it) }}")
                    }
                }

                if (resp.contains(0xC1.toByte())) {
                    conectado = true
                    runOnUiThread {
                        txtLedEcu.text = "🟢 2. CENTRALITA (ECU): CONECTADA REAL"
                        txtLedEcu.setTextColor(Color.parseColor("#4ADE80"))
                        btnConectarEcu.text = "DESCONECTAR CENTRALITA"
                        btnConectarEcu.setBackgroundColor(Color.parseColor("#DC2626"))
                        txtEstadoConexion.text = "● CONECTADO EN VIVO (10400 BPS)"
                        txtEstadoConexion.setTextColor(Color.parseColor("#4ADE80"))
                        cambiarPestana(1)
                    }
                    log("¡CONECTADO (0xC1)! Abriendo cuadro.")
                    bucleDatos()
                } else {
                    runOnUiThread {
                        txtLedEcu.text = "🔴 2. CENTRALITA: SIN RESPUESTA"
                        txtLedEcu.setTextColor(Color.parseColor("#EF4444"))
                    }
                    log("Sin respuesta. Si tienes el Smart 452 cerca, pruébalo ahí para verificar el cable.")
                }
            } catch (e: Exception) {
                log("Error ECU: ${e.message}")
            }
        }
    }





        private fun enviarKwp(payload: ByteArray, destino: Byte = 0x10): ByteArray {
        val conn = connection ?: return ByteArray(0)
        val out = epOut ?: return ByteArray(0)
        val inp = epIn ?: return ByteArray(0)
        val trama = ByteArray(4 + payload.size)
        trama[0] = (0x80 + payload.size).toByte()
        trama[1] = destino
        trama[2] = 0xF1.toByte()
        payload.copyInto(trama, 3)
        var sum = 0
        for (i in 0 until trama.size - 1) sum += (trama[i].toInt() and 0xFF)
        trama[trama.size - 1] = (sum and 0xFF).toByte()

        conn.bulkTransfer(out, trama, trama.size, 300)
        Thread.sleep(150)
        val buf = ByteArray(128)
        val n = conn.bulkTransfer(inp, buf, buf.size, 300)
        if (n <= 2) return ByteArray(0)
        val rxLimpio = buf.copyOfRange(2, n)
        // Eliminar el eco de nuestra propia trama enviada si el cable lo devuelve
        return if (rxLimpio.size > trama.size && rxLimpio[0] == trama[0] && rxLimpio[1] == trama[1]) {
            rxLimpio.copyOfRange(trama.size, rxLimpio.size)
        } else {
            rxLimpio
        }
    }


        private fun bucleDatos() {
        val ecuAddr = obtenerDireccionEcu()
        var primerCiclo = true
        while (conectado) {
            if (pausarBucle) { Thread.sleep(100); continue }

            if (motoSeleccionada == 0) {
                // Lectura específica Magneti Marelli MIU1 (Vespa GTS 250)
                val r3 = enviarKwp(byteArrayOf(0x21, 0x03), ecuAddr)
                val r4 = enviarKwp(byteArrayOf(0x21, 0x04), ecuAddr)
                if (primerCiclo) {
                    log("MIU1 RX03: ${r3.joinToString(" ") { "%02X".format(it) }}")
                    log("MIU1 RX04: ${r4.joinToString(" ") { "%02X".format(it) }}")
                    primerCiclo = false
                }
                if (r3.size >= 10) {
                    val rpm = ((r3[5].toInt() and 0xFF) * 256 + (r3[6].toInt() and 0xFF)) / 4
                    val batVal = (r3[7].toInt() and 0xFF) * 0.1f
                    val temp = (r3[8].toInt() and 0xFF) - 40
                    val iat = (r3[9].toInt() and 0xFF) - 40
                    runOnUiThread {
                        s2000Cluster.rpm = rpm
                        s2000Cluster.temp = temp
                        s2000Cluster.bat = batVal
                        s2000Cluster.invalidate()
                        txtRpm.text = "$rpm RPM"
                        txtTemp.text = "$temp °C"
                        txtBat.text = String.format(Locale.US, "%.1f V", batVal)
                        txtIat.text = "$iat °C"
                    }
                }
                if (r4.size >= 11) {
                    val tpsRaw = (r4[5].toInt() and 0xFF) * 256 + (r4[6].toInt() and 0xFF)
                    val tpsVal = tpsRaw * 0.1f
                    val inj = String.format(Locale.US, "%.2f", ((r4[7].toInt() and 0xFF) * 256 + (r4[8].toInt() and 0xFF)) * 0.004)
                    val ign = String.format(Locale.US, "%.1f", ((r4[9].toInt() and 0xFF) - 64) * 0.5)
                    val lambda = if (r4.size >= 12) "${(r4[10].toInt() and 0xFF) * 4}" else "--"
                    runOnUiThread {
                        s2000Cluster.tps = tpsVal
                        s2000Cluster.invalidate()
                        txtTps.text = String.format(Locale.US, "%.1f °", tpsVal)
                        txtTpsMv.text = "${(tpsRaw * 5).coerceAtMost(5000)} mV"
                        txtInj.text = "$inj ms"
                        txtIgn.text = "$ign °"
                        txtLambda.text = "$lambda mV"
                    }
                }
            } else {
                val r = enviarKwp(byteArrayOf(0x21, 0x01), ecuAddr)
                if (primerCiclo && r.isNotEmpty()) {
                    log("ECU RX01: ${r.joinToString(" ") { "%02X".format(it) }}")
                    primerCiclo = false
                }
                if (r.size >= 12) {
                    val rpm = if (motoSeleccionada == 2) (r[5].toInt() and 0xFF) * 256 + (r[6].toInt() and 0xFF)
                              else ((r[5].toInt() and 0xFF) * 256 + (r[6].toInt() and 0xFF)) / 4
                    val temp = (r[7].toInt() and 0xFF) - 40
                    val batVal = (r[8].toInt() and 0xFF) * 0.1f
                    val tpsRaw = (r[9].toInt() and 0xFF) * 256 + (r[10].toInt() and 0xFF)
                    val tpsVal = tpsRaw * 0.1f
                    runOnUiThread {
                        s2000Cluster.rpm = rpm
                        s2000Cluster.temp = temp
                        s2000Cluster.tps = tpsVal
                        s2000Cluster.bat = batVal
                        s2000Cluster.invalidate()
                        txtRpm.text = "$rpm RPM"
                        txtTemp.text = "$temp °C"
                        txtBat.text = String.format(Locale.US, "%.1f V", batVal)
                        txtTps.text = String.format(Locale.US, "%.1f °", tpsVal)
                        txtTpsMv.text = "${(tpsRaw * 5).coerceAtMost(5000)} mV"
                    }
                }
            }
            Thread.sleep(220)
        }
    }


        private fun leerErrores() {
        if (!conectado) {
            runOnUiThread { txtAverias.text = "⚠️ Conecta primero el vehículo en la pestaña GARAJE." }
            return
        }
        thread {
            pausarBucle = true
            Thread.sleep(300)
            val basura = ByteArray(128)
            epIn?.let { connection?.bulkTransfer(it, basura, basura.size, 80) }

            val r = enviarKwp(byteArrayOf(0x18, 0x00, 0x00, 0x00), obtenerDireccionEcu())
            pausarBucle = false

            val hexStr = r.joinToString(" ") { "%02X".format(it) }
            val diag = when {
                r.isEmpty() -> "No se recibió respuesta de la memoria de fallos."
                r.contains(0x58.toByte()) && r.size <= 6 -> "✅ CERO AVERÍAS MEMORIZADAS EN LA CENTRALITA."
                hexStr.contains("01 15") || hexStr.contains("01 18") -> "⚠️ Fallo: Sensor Temperatura Motor (ECT)."
                hexStr.contains("01 20") || hexStr.contains("01 22") -> "⚠️ Fallo: Sensor Posición Mariposa (TPS)."
                hexStr.contains("01 30") || hexStr.contains("01 35") -> "⚠️ Fallo: Sonda Lambda / Calefactor."
                hexStr.contains("01 05") || hexStr.contains("01 07") -> "⚠️ Fallo: Sensor Presión Colector (MAP)."
                hexStr.contains("03 51") || hexStr.contains("03 52") -> "⚠️ Fallo: Bobina de Encendido."
                hexStr.contains("02 01") || hexStr.contains("02 02") -> "⚠️ Fallo: Circuito Inyector."
                else -> "⚠️ Código(s) detectado(s) en memoria (ver HEX abajo)."
            }
            runOnUiThread { txtAverias.text = "$diag\n\nTrama limpia ECU (HEX):\n$hexStr" }
        }
    }

    private fun borrarErrores() {
        if (!conectado) { runOnUiThread { txtAverias.text = "⚠️ Conecta primero el vehículo en la pestaña GARAJE." }; return }
        thread {
            val r = enviarKwp(byteArrayOf(0x14, 0xFF.toByte(), 0x00), obtenerDireccionEcu())
            val msg = if (r.any { it == 0x54.toByte() }) "✅ MEMORIA DE AVERÍAS BORRADA CORRECTAMENTE." else "Orden enviada. Quita y pon el contacto."
            runOnUiThread { txtAverias.text = msg }
        }
    }

    private fun confirmarResetTps() {
        if (!conectado) { log("Conecta primero el vehículo."); return }
        AlertDialog.Builder(this).setTitle("Confirmar Reset TPS")
            .setMessage("Motor PARADO, contacto PUESTO y acelerador sin tocar.\n\n¿Ejecutar puesta a cero del TPS?")
            .setPositiveButton("SÍ, RESETEAR") { _, _ ->
                thread {
                    val r = enviarKwp(byteArrayOf(0x31, 0x01, 0x00), obtenerDireccionEcu())
                    log(if (r.any { it == 0x71.toByte() }) "¡RESET TPS COMPLETADO! Quita contacto 15 seg." else "Rutina enviada. Quita contacto 15 seg.")
                }
            }.setNegativeButton("Cancelar", null).show()
    }

        private fun probarActuador(nombre: String, idActuador: Byte, segundos: Long, ecuAddr: Byte) {
        val idReal = if (motoSeleccionada == 0 && idActuador == 0x01.toByte()) 0x05.toByte() else idActuador
        log("Activando $nombre (ID ${"%02X".format(idReal)}) por ${segundos}s...")
        val rOn = enviarKwp(byteArrayOf(0x30, idReal, 0x07, 0xFF.toByte()), ecuAddr)
        log("Resp ECU: ${rOn.joinToString(" ") { "%02X".format(it) }}")
        Thread.sleep(segundos * 1000)
        enviarKwp(byteArrayOf(0x30, idReal, 0x00, 0x00), ecuAddr)
        log("Prueba de $nombre finalizada.")
    }


    private fun abrirMenuEspecial() {
        if (!conectado) { log("Conecta primero el vehículo."); return }
        val ecuAddr = obtenerDireccionEcu()
        val ops = when (motoSeleccionada) {
            0 -> arrayOf("1. Test Electroventilador (5s)", "2. Test Bomba Gasolina (3s)", "3. Test Bobina / Relé Inyección")
            1 -> arrayOf("1. Resetear Service (KOMBI)", "2. Reset Adaptaciones Motor", "3. Test Electroventilador (5s)", "4. Test Válvula Ralentí")
            2 -> arrayOf("1. Reset Valores Autoadaptativos", "2. Test Bomba Gasolina (3s)", "3. Test Relé Auxiliar")
            else -> arrayOf("1. Aprendizaje Embrague y Cambio", "2. Reset Adaptaciones MEG 1.1", "3. Test Electroventilador (5s)", "4. Test Wastegate Turbo", "5. Reset Service Cuadro")
        }
        AlertDialog.Builder(this).setTitle("Funciones Especiales").setItems(ops) { _, c ->
            thread {
                when (motoSeleccionada) {
                    0 -> when (c) {
                        0 -> probarActuador("Electroventilador", 0x01, 5, ecuAddr)
                        1 -> probarActuador("Bomba Gasolina", 0x02, 3, ecuAddr)
                        2 -> probarActuador("Bobina", 0x03, 2, ecuAddr)
                    }
                    1 -> when (c) {
                        0 -> {
                            enviarKwp(byteArrayOf(0x81.toByte()), 0x60)
                            Thread.sleep(100)
                            enviarKwp(byteArrayOf(0x31, 0x01, 0x01), 0x60)
                            log("Service Nuda reseteado.")
                        }
                        1 -> {
                            enviarKwp(byteArrayOf(0x31, 0x03, 0x00), ecuAddr)
                            log("Adaptaciones Nuda borradas.")
                        }
                        2 -> probarActuador("Electroventilador", 0x01, 5, ecuAddr)
                        3 -> probarActuador("Válvula Ralentí", 0x04, 3, ecuAddr)
                    }
                    2 -> when (c) {
                        0 -> {
                            enviarKwp(byteArrayOf(0x31, 0x03, 0x00), ecuAddr)
                            log("Adaptaciones Benelli borradas.")
                        }
                        1 -> probarActuador("Bomba Gasolina", 0x02, 3, ecuAddr)
                        2 -> probarActuador("Relé Aux", 0x01, 4, ecuAddr)
                    }
                    3 -> when (c) {
                        0 -> {
                            log("Ajustando embrague...")
                            enviarKwp(byteArrayOf(0x31, 0x02, 0x01), 0x10)
                            Thread.sleep(4000)
                            log("Ajustando cambio...")
                            enviarKwp(byteArrayOf(0x31, 0x02, 0x02), 0x10)
                            log("Ajuste Smart completado. Quita contacto 15s.")
                        }
                        1 -> {
                            enviarKwp(byteArrayOf(0x31, 0x03, 0x00), 0x10)
                            log("Adaptaciones Smart borradas.")
                        }
                        2 -> probarActuador("Electroventilador", 0x01, 5, 0x10)
                        3 -> probarActuador("Wastegate Turbo", 0x02, 3, 0x10)
                        4 -> {
                            enviarKwp(byteArrayOf(0x81.toByte()), 0x60)
                            Thread.sleep(100)
                            enviarKwp(byteArrayOf(0x31, 0x01, 0x01), 0x60)
                            log("Service Smart reseteado.")
                        }
                    }
                }
            }
        }.setNegativeButton("Cerrar", null).show()
    }

        private fun desconectar() {
        conectado = false
        try { connection?.close() } catch (_: Exception) {}
        connection = null
        runOnUiThread {
            txtLedUsb.text = "🔴 1. CABLE USB (FTDI): DESCONECTADO"
            txtLedUsb.setTextColor(Color.parseColor("#EF4444"))
            txtLedEcu.text = "🔴 2. CENTRALITA (ECU): SIN CONEXIÓN"
            txtLedEcu.setTextColor(Color.parseColor("#EF4444"))
            btnConectarEcu.text = "2. CONECTAR CENTRALITA"
            btnConectarEcu.setBackgroundColor(Color.parseColor("#16A34A"))
            txtEstadoConexion.text = "● DESCONECTADO (MODO ESPERA)"
            txtEstadoConexion.setTextColor(Color.parseColor("#EF4444"))
        }
        log("Desconectado.")
    }
}
