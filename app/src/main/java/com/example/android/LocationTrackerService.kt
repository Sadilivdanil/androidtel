package com.example.android

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.telephony.TelephonyManager
import android.telephony.CellInfoLte
import android.telephony.CellInfoGsm
import android.telephony.CellInfoWcdma
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

class LocationTrackerService : Service() {

    companion object {
        private const val TAG = "LocationTracker"
        private const val CHANNEL_ID = "location_channel"
        private const val NOTIFICATION_ID = 12345
        private const val SERVER_ADDRESS = "192.168.0.107"
        private const val SERVER_PORT = 5555
    }

    private lateinit var locationManager: LocationManager
    private lateinit var telephonyManager: TelephonyManager
    private var zmqSender: ZmqSender? = null
    private var locationListener: LocationListener? = null
    private val serviceScope = CoroutineScope(Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "Service CREATED")
        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        telephonyManager = getSystemService(TELEPHONY_SERVICE) as TelephonyManager
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, createNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "Service STARTED")

        if (!hasPermissions()) {
            sendMessage("NO_PERMISSIONS")
            stopSelf()
            return START_NOT_STICKY
        }

        zmqSender = ZmqSender(SERVER_ADDRESS, SERVER_PORT).apply { start() }
        startLocationUpdates()
        return START_STICKY
    }

    private fun hasPermissions(): Boolean {
        return ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED &&
                ActivityCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Location Service", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Location Tracker")
            .setContentText("Tracking location...")
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .build()
    }

    private fun startLocationUpdates() {
        if (!hasLocationPermission()) {
            sendMessage("NO_LOCATION_PERMISSION")
            return
        }

        locationListener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                Log.d(TAG, "Location changed: ${location.latitude}, ${location.longitude}")
                sendData(location)
            }

            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }

        try {
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    3000,
                    0f,
                    locationListener!!,
                    Looper.getMainLooper()
                )

                locationManager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    3000,
                    0f,
                    locationListener!!,
                    Looper.getMainLooper()
                )
            }

            sendMessage("LOCATION_UPDATES_STARTED")
            Log.d(TAG, "Location updates requested")
            getLastKnownLocation()

        } catch (e: SecurityException) {
            Log.e(TAG, "Security error: ${e.message}")
            sendMessage("SECURITY_ERROR")
        } catch (e: Exception) {
            Log.e(TAG, "Location error: ${e.message}")
            sendMessage("LOCATION_ERROR")
        }
    }

    private fun getLastKnownLocation() {
        if (!hasLocationPermission()) return

        try {
            val lastKnown = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)

            lastKnown?.let {
                Log.d(TAG, "Last known location: ${it.latitude}, ${it.longitude}")
                sendData(it)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting last known location: ${e.message}")
        }
    }

    private fun hasLocationPermission(): Boolean {
        return ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    private fun sendData(location: Location) {
        serviceScope.launch {
            try {
                val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                val cellInfo = getCellInfoForServer()
                val data = "$time|${location.latitude}|${location.longitude}|${location.altitude}|${location.accuracy}|$cellInfo"

                zmqSender?.sendData(data)
                Log.d(TAG, "SENT to server: $data")

                sendBroadcastToActivity(location, cellInfo)
            } catch (e: Exception) {
                Log.e(TAG, "Send error: ${e.message}")
            }
        }
    }

    // Функция для расчета SINR по формуле
    // SINR (dB) = RSRP (dBm) - RSSI (dBm) +  correction
    private fun calculateSinr(rsrp: Int, rssi: Int): Int {
        // Примерная формула: SINR = RSRP - RSSI + 25
        // В реальности SINR обычно в диапазоне от -5 до +30 dB
        var sinr = rsrp - rssi + 25
        if (sinr < -5) sinr = -5
        if (sinr > 35) sinr = 35
        return sinr
    }

    private fun getCellInfoForServer(): String {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            return "no_cell"
        }

        return try {
            val allCells = telephonyManager.allCellInfo
            val info = allCells?.firstOrNull() ?: return "no_cell"

            when (info) {
                is CellInfoLte -> {
                    val id = info.cellIdentity
                    val signal = info.cellSignalStrength

                    val mcc = id.mcc?.toString() ?: "0"
                    val mnc = id.mnc?.toString() ?: "0"
                    val cid = id.ci?.toString() ?: "0"
                    val pci = id.pci?.toString() ?: "0"
                    val rsrp = signal.rsrp?.toString() ?: "-140"
                    val rsrq = signal.rsrq?.toString() ?: "-20"
                    val rssi = signal.rssi?.toString() ?: "-120"

                    // Получаем RSSI как Int для расчета SINR
                    val rssiInt = signal.rssi ?: -120
                    val rsrpInt = signal.rsrp ?: -140
                    val sinr = calculateSinr(rsrpInt, rssiInt)

                    "LTE|mcc=$mcc|mnc=$mnc|cid=$cid|pci=$pci|rsrp=$rsrp|rsrq=$rsrq|rssi=$rssi|sinr=$sinr"
                }
                is CellInfoGsm -> {
                    val id = info.cellIdentity
                    val signal = info.cellSignalStrength
                    val mcc = id.mcc?.toString() ?: "0"
                    val mnc = id.mnc?.toString() ?: "0"
                    val cid = id.cid?.toString() ?: "0"
                    val dbm = signal.dbm?.toString() ?: "-120"
                    "GSM|mcc=$mcc|mnc=$mnc|cid=$cid|dbm=$dbm"
                }
                is CellInfoWcdma -> {
                    val id = info.cellIdentity
                    val signal = info.cellSignalStrength
                    val mcc = id.mcc?.toString() ?: "0"
                    val mnc = id.mnc?.toString() ?: "0"
                    val cid = id.cid?.toString() ?: "0"
                    val dbm = signal.dbm?.toString() ?: "-120"
                    "WCDMA|mcc=$mcc|mnc=$mnc|cid=$cid|dbm=$dbm"
                }
                else -> "other"
            }
        } catch (e: Exception) {
            Log.e(TAG, "Cell info error: ${e.message}")
            "error"
        }
    }

    private fun sendBroadcastToActivity(location: Location, cellInfo: String) {
        LocalBroadcastManager.getInstance(this).sendBroadcast(
            Intent("LOCATION_UPDATE").apply {
                putExtra("latitude", location.latitude)
                putExtra("longitude", location.longitude)
                putExtra("altitude", location.altitude)
                putExtra("accuracy", location.accuracy)
                putExtra("cellInfo", cellInfo)
            }
        )
    }

    private fun sendMessage(msg: String) {
        Log.d(TAG, "Message: $msg")
        LocalBroadcastManager.getInstance(this).sendBroadcast(
            Intent("SERVICE_MESSAGE").putExtra("message", msg)
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "Service DESTROYED")

        try {
            locationListener?.let {
                locationManager.removeUpdates(it)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Remove updates error: ${e.message}")
        }

        zmqSender?.stop()
        serviceScope.cancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}