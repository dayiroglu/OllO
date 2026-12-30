package com.dayiroglu.ollo

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** The car's diagnostic port, through an ELM327 adapter. Runs only while a screen is watching. */
object Obd {
    const val ON = "obd_on"
    const val DEMO = "obd_demo"
    const val TYPE = "obd_type"
    const val MAC = "obd_mac"
    const val NAME = "obd_name"
    const val HOST = "obd_host"
    const val SPEED = "obd_speed"
    const val RPM = "obd_rpm"
    const val TEMP = "obd_temp"
    const val VOLT = "obd_volt"
    const val HOT = "obd_hot"
    const val LOW = "obd_low"
    const val DEFAULT_HOST = "192.168.0.10:35000"
    const val DEFAULT_HOT = 105
    /** Tenths of a volt. */
    const val DEFAULT_LOW = 118

    enum class Status { OFF, NO_DEVICE, NO_PERMISSION, CONNECTING, CONNECTED, FAILED }

    class Reading(
        val status: Status,
        val speed: Int? = null,
        val rpm: Int? = null,
        val temp: Int? = null,
        val volts: Float? = null
    )

    private val main = Handler(Looper.getMainLooper())
    private val watchers = LinkedHashMap<Any, (Reading) -> Unit>()
    private var session: Session? = null
    var state = Reading(Status.OFF)
        private set

    private fun prefs(context: Context) = Look.prefs(context)

    fun on(context: Context) = prefs(context).getBoolean(ON, false)

    fun watch(owner: Any, context: Context, listener: (Reading) -> Unit) {
        watchers[owner] = listener
        sync(context)
        listener(state)
    }

    fun unwatch(owner: Any) {
        watchers.remove(owner)
        if (watchers.isEmpty()) stop()
    }

    /** Starts, stops or restarts the connection to match the settings. */
    fun sync(context: Context, again: Boolean = false) {
        if (!on(context) || watchers.isEmpty()) {
            stop()
            publish(Reading(Status.OFF))
            return
        }
        val store = prefs(context)
        val config = listOf(
            store.getBoolean(DEMO, false), store.getInt(TYPE, 0),
            store.getString(MAC, ""), store.getString(HOST, DEFAULT_HOST)
        ).joinToString()
        if (!again && session?.config == config) return
        stop()
        publish(Reading(Status.CONNECTING))
        session = Session(context.applicationContext, config).also { it.start() }
    }

    private fun stop() {
        session?.end()
        session = null
    }

    private fun publish(next: Reading) {
        state = next
        watchers.values.toList().forEach { it(next) }
    }

    /** Null when there is no connection or the car's answer made no sense. */
    fun readCodes(done: (List<String>?) -> Unit) = ask(done) { it.codes() }

    fun clearCodes(done: (Boolean) -> Unit) = ask<Boolean>({ done(it == true) }) { it.clear() }

    private fun <T> ask(done: (T?) -> Unit, work: (Source) -> T?) {
        val current = session
        if (current == null || state.status != Status.CONNECTED) return done(null)
        current.requests.add { car ->
            val result = car?.let { work(it) }
            main.post { done(result) }
        }
    }

    private interface Source {
        fun read(slow: Boolean): Reading
        fun codes(): List<String>?
        fun clear(): Boolean
        fun close()
    }

    private class Demo : Source {
        private var stored = listOf("P0420", "P0171")

        override fun read(slow: Boolean): Reading {
            val wave = sin(System.currentTimeMillis() % 30_000 / 30_000.0 * 2 * PI)
            val speed = (55 + 20 * wave).roundToInt()
            return Reading(Status.CONNECTED, speed, 900 + speed * 22, 90, 14.1f)
        }

        override fun codes() = stored
        override fun clear(): Boolean {
            stored = emptyList()
            return true
        }

        override fun close() = Unit
    }

    private class Adapter(private val link: Closeable, private val input: InputStream, private val output: OutputStream) : Source {
        private var can = true
        private var temp: Int? = null
        private var volts: Float? = null

        /** One command, and everything up to the adapter's next prompt. */
        private fun send(command: String, wait: Long = 3000): String {
            while (input.available() > 0) input.read()
            output.write((command + "\r").toByteArray())
            output.flush()
            val reply = StringBuilder()
            val until = System.currentTimeMillis() + wait
            while (System.currentTimeMillis() < until) {
                if (input.available() > 0) {
                    val next = input.read()
                    if (next < 0) break
                    if (next == '>'.code) return reply.toString()
                    reply.append(next.toChar())
                } else Thread.sleep(10)
            }
            throw IOException("No answer to $command")
        }

        fun prepare() {
            send("ATZ", 6000)
            for (command in listOf("ATE0", "ATL0", "ATS0", "ATH0", "ATSP0")) send(command)
            // The first request makes the adapter look for the car's protocol.
            if (!send("0100", 15_000).replace(" ", "").contains("4100")) throw IOException("The car is silent")
            can = ObdParser.isCan(send("ATDPN"))
        }

        override fun read(slow: Boolean): Reading {
            val speed = ObdParser.speed(send("010D"))
            val rpm = ObdParser.rpm(send("010C"))
            if (slow) {
                temp = ObdParser.coolant(send("0105"))
                volts = ObdParser.volts(send("ATRV"))
            }
            return Reading(Status.CONNECTED, speed, rpm, temp, volts)
        }

        override fun codes() = ObdParser.codes(send("03", 8000), can)

        override fun clear() = send("04", 8000).replace(" ", "").contains("44")

        override fun close() {
            try {
                link.close()
            } catch (e: IOException) {
                // Already gone.
            }
        }
    }

    private class Session(private val context: Context, val config: String) : Thread("obd") {
        val requests = ConcurrentLinkedQueue<(Source?) -> Unit>()
        @Volatile private var ended = false
        @Volatile private var opening: Closeable? = null

        fun end() {
            ended = true
            // Breaks off a connection attempt that is still waiting.
            try {
                opening?.close()
            } catch (e: IOException) {
                // Already gone.
            }
            interrupt()
        }

        private fun tell(next: Reading) {
            main.post { if (session === this) publish(next) }
        }

        override fun run() {
            while (!ended) {
                var car: Source? = null
                var failure = Status.FAILED
                try {
                    val store = prefs(context)
                    car = when {
                        store.getBoolean(DEMO, false) -> Demo()
                        store.getInt(TYPE, 0) == 1 -> wifi(store.getString(HOST, DEFAULT_HOST).orEmpty())
                        else -> {
                            val mac = store.getString(MAC, "").orEmpty()
                            if (mac.isEmpty()) {
                                failure = Status.NO_DEVICE
                                null
                            } else if (!mayUseBluetooth(context)) {
                                failure = Status.NO_PERMISSION
                                null
                            } else bluetooth(mac)
                        }
                    }
                    var round = 0
                    while (car != null && !ended) {
                        while (true) (requests.poll() ?: break).invoke(car)
                        tell(car.read(round++ % 10 == 0))
                        sleep(300)
                    }
                } catch (e: InterruptedException) {
                    // Told to stop.
                } catch (e: Exception) {
                    // Lost, or never there: said below, then tried again.
                }
                car?.close()
                while (true) (requests.poll() ?: break).invoke(null)
                if (ended) break
                tell(Reading(failure))
                try {
                    sleep(8000)
                } catch (e: InterruptedException) {
                    break
                }
                tell(Reading(Status.CONNECTING))
            }
        }

        private fun started(link: Closeable, input: InputStream, output: OutputStream): Source {
            val car = Adapter(link, input, output)
            try {
                car.prepare()
            } catch (e: Exception) {
                car.close()
                throw e
            }
            return car
        }

        private fun wifi(address: String): Source {
            val host = address.substringBefore(':').trim()
            val port = address.substringAfter(':', "35000").trim().toIntOrNull() ?: 35000
            // The adapter's network has no internet, so Android would rather use mobile data.
            val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            @Suppress("DEPRECATION")
            val network = manager.allNetworks.firstOrNull {
                manager.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            }
            val socket = network?.socketFactory?.createSocket() ?: Socket()
            opening = socket
            socket.connect(InetSocketAddress(host, port), 6000)
            return started(socket, socket.getInputStream(), socket.getOutputStream())
        }

        @Suppress("DEPRECATION", "MissingPermission")
        private fun bluetooth(mac: String): Source {
            val radio = BluetoothAdapter.getDefaultAdapter() ?: throw IOException("No Bluetooth")
            val device = radio.getRemoteDevice(mac)
            val serial = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
            var socket = device.createRfcommSocketToServiceRecord(serial)
            opening = socket
            try {
                socket.connect()
            } catch (e: IOException) {
                socket.close()
                if (ended) throw e
                // Many cheap adapters only accept the unpaired kind of link.
                socket = device.createInsecureRfcommSocketToServiceRecord(serial)
                opening = socket
                socket.connect()
            }
            return started(socket, socket.inputStream, socket.outputStream)
        }
    }

    fun mayUseBluetooth(context: Context) = Build.VERSION.SDK_INT < 31 ||
        context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
}
