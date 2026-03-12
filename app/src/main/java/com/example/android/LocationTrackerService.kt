package com.example.android

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.telephony.*
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

class LocationTrackerService : Service() {

    private val TAG = "LocationTrackerService"
    private val CHANNEL_ID = "location_channel"
    private val NOTIFICATION_ID = 12345

    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)

    private lateinit var locationManager: LocationManager
    private lateinit var telephonyManager: TelephonyManager
    private var zmqSender: ZmqSender? = null

    private val serverAddress = "172.30.207.236"
    private val serverPort = 5555

    private var locationListener: LocationListener? = null

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "Service created")

        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager

        createNotificationChannel()
        startForeground(NOTIFICATION_ID, createNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "Service started")

        if (!checkPermissions()) {
            sendMessageToActivity("NO_PERMISSIONS")
            stopSelf()
            return START_NOT_STICKY
        }

        try {
            zmqSender = ZmqSender(serverAddress, serverPort)
            zmqSender?.start()
        } catch (e: Exception) {
            Log.e(TAG, "Error starting ZmqSender: ${e.message}")
            sendMessageToActivity("ZMQ_ERROR")
        }

        startLocationUpdates()

        return START_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Location Service Channel",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Channel for location tracking service"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Location Tracker")
            .setContentText("Tracking location...")
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun checkPermissions(): Boolean {
        return ActivityCompat.checkSelfPermission(this,
            Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED &&
                ActivityCompat.checkSelfPermission(this,
                    Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
    }

    private fun startLocationUpdates() {
        try {
            locationListener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    handleLocationUpdate(location)
                }
                override fun onStatusChanged(provider: String, status: Int, extras: Bundle) {}
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
            }

            if (ActivityCompat.checkSelfPermission(this,
                    Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    5000,
                    10f,
                    locationListener!!
                )
                sendMessageToActivity("LOCATION_UPDATES_STARTED")
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Security error: ${e.message}")
            sendMessageToActivity("SECURITY_ERROR")
        } catch (e: Exception) {
            Log.e(TAG, "Error: ${e.message}")
            sendMessageToActivity("LOCATION_ERROR")
        }
    }

    private fun handleLocationUpdate(location: Location) {
        serviceScope.launch {
            try {
                val cellInfo = getCellInfo()
                val data = buildDataString(location, cellInfo)

                zmqSender?.sendData(data)

                withContext(Dispatchers.Main) {
                    sendLocationToActivity(location, cellInfo)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error handling location: ${e.message}")
            }
        }
    }

    private fun buildDataString(location: Location, cellInfo: String): String {
        return try {
            val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            "$time|${location.latitude} ${location.longitude}|${location.accuracy}|${location.speed}|$cellInfo"
        } catch (e: Exception) {
            "error|invalid_data"
        }
    }

    private fun getCellInfo(): String {
        return try {
            val allCells = telephonyManager.allCellInfo
            if (allCells.isNullOrEmpty()) return "no_cell"

            val info = allCells.first()
            when (info) {
                is CellInfoNr -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val id = info.cellIdentity as CellIdentityNr
                        val sig = info.cellSignalStrength as CellSignalStrengthNr

                        val rsrp = if (sig.ssRsrp == Int.MAX_VALUE) "0" else sig.ssRsrp.toString()
                        val rsrq = if (sig.ssRsrq == Int.MAX_VALUE) "0" else sig.ssRsrq.toString()
                        val sinr = if (sig.ssSinr == Int.MAX_VALUE) "0" else sig.ssSinr.toString()

                        "nci=${id.nci}|pci=${id.pci}|nrarfcn=${id.nrarfcn}|tac=${id.tac}|ssRsrp=$rsrp|ssRsrq=$rsrq|ssSinr=$sinr"
                    } else "no_5g"
                }
                is CellInfoLte -> {
                    val id = info.cellIdentity as CellIdentityLte
                    val sig = info.cellSignalStrength as CellSignalStrengthLte
                    "LTE|mcc=${id.mcc}|mnc=${id.mnc}|earfcn=${id.earfcn}|pci=${id.pci}|tac=${id.tac}|rsrp=${sig.rsrp}|rsrq=${sig.rsrq}"
                }
                is CellInfoGsm -> {
                    val id = info.cellIdentity as CellIdentityGsm
                    val sig = info.cellSignalStrength as CellSignalStrengthGsm
                    "GSM|mcc=${id.mcc}|mnc=${id.mnc}|lac=${id.lac}|arfcn=${id.arfcn}|dbm=${sig.dbm}"
                }
                is CellInfoWcdma -> {
                    val id = info.cellIdentity as CellIdentityWcdma
                    val sig = info.cellSignalStrength as CellSignalStrengthWcdma
                    "WCDMA|mcc=${id.mcc}|mnc=${id.mnc}|lac=${id.lac}|cid=${id.cid}|dbm=${sig.dbm}"
                }
                else -> "other"
            }
        } catch (e: Exception) {
            "error"
        }
    }

    private fun sendLocationToActivity(location: Location, cellInfo: String) {
        val intent = Intent("LOCATION_UPDATE").apply {
            putExtra("latitude", location.latitude)
            putExtra("longitude", location.longitude)
            putExtra("altitude", location.altitude)
            putExtra("accuracy", location.accuracy)
            putExtra("speed", location.speed)
            putExtra("cellInfo", cellInfo)
        }
        LocalBroadcastManager.getInstance(this).sendBroadcast(intent)
    }

    private fun sendMessageToActivity(msg: String) {
        val intent = Intent("SERVICE_MESSAGE").apply {
            putExtra("message", msg)
        }
        LocalBroadcastManager.getInstance(this).sendBroadcast(intent)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        serviceJob.cancel()

        locationListener?.let {
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                locationManager.removeUpdates(it)
            }
        }

        try {
            zmqSender?.stop()
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping ZmqSender: ${e.message}")
        }

        Log.d(TAG, "Service destroyed")
    }
}