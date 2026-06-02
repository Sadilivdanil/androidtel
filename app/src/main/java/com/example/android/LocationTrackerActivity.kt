package com.example.android

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import android.util.Log

class LocationTrackerActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "LocationTrackerActivity"
        private const val PERMISSION_REQUEST_CODE = 100
    }

    private lateinit var tvLatitude: TextView
    private lateinit var tvLongitude: TextView
    private lateinit var tvAltitude: TextView
    private lateinit var tvCellInfo: TextView
    private lateinit var tvStatus: TextView

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = with(intent) {
            Log.d(TAG, "Received broadcast: $action")
            when (action) {
                "LOCATION_UPDATE" -> {
                    val lat = getDoubleExtra("latitude", 0.0)
                    val lon = getDoubleExtra("longitude", 0.0)
                    val alt = getDoubleExtra("altitude", 0.0)
                    val cell = getStringExtra("cellInfo") ?: ""

                    tvLatitude.text = "Широта: $lat"
                    tvLongitude.text = "Долгота: $lon"
                    tvAltitude.text = "Высота: $alt м"
                    tvCellInfo.text = "Сеть: $cell"

                    Log.d(TAG, "Location update: $lat, $lon")
                }
                "SERVICE_MESSAGE" -> {
                    getStringExtra("message")?.let { msg ->
                        tvStatus.text = "Статус: $msg"
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        Log.d(TAG, "Service message: $msg")
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_gps)
        Log.d(TAG, "Activity created")

        tvLatitude = findViewById(R.id.tvLatitude)
        tvLongitude = findViewById(R.id.tvLongitude)
        tvAltitude = findViewById(R.id.tvAltitude)
        tvCellInfo = findViewById(R.id.tvCellInfo)
        tvStatus = findViewById(R.id.tvStatus)

        registerReceiver()
        setupButtons()

        // Проверяем разрешения при запуске
        checkAndRequestPermissions()
    }

    private fun registerReceiver() {
        LocalBroadcastManager.getInstance(this).apply {
            registerReceiver(receiver, IntentFilter("LOCATION_UPDATE"))
            registerReceiver(receiver, IntentFilter("SERVICE_MESSAGE"))
        }
        Log.d(TAG, "Receiver registered")
    }

    private fun setupButtons() {
        findViewById<Button>(R.id.btnStartService).setOnClickListener {
            Log.d(TAG, "Start button clicked")
            if (allPermissionsGranted()) {
                startService()
            } else {
                Toast.makeText(this, "Сначала выдайте все разрешения", Toast.LENGTH_SHORT).show()
                checkAndRequestPermissions()
            }
        }

        findViewById<Button>(R.id.btnStopService).setOnClickListener {
            Log.d(TAG, "Stop button clicked")
            val intent = Intent(this, LocationTrackerService::class.java)
            stopService(intent)
            tvStatus.text = "Статус: Остановлен"

            tvLatitude.text = "Широта: --"
            tvLongitude.text = "Долгота: --"
            tvAltitude.text = "Высота: -- м"
            tvCellInfo.text = "Сеть: --"
        }
    }

    private fun allPermissionsGranted(): Boolean {
        val fineLocation = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        val phoneState = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE)

        return fineLocation == PackageManager.PERMISSION_GRANTED &&
                phoneState == PackageManager.PERMISSION_GRANTED
    }

    private fun checkAndRequestPermissions() {
        val missingPermissions = mutableListOf<String>()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            missingPermissions.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            missingPermissions.add(Manifest.permission.READ_PHONE_STATE)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                missingPermissions.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        if (missingPermissions.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missingPermissions.toTypedArray(), PERMISSION_REQUEST_CODE)
        } else {
            Log.d(TAG, "All permissions already granted")
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == PERMISSION_REQUEST_CODE) {
            val allGranted = grantResults.all { it == PackageManager.PERMISSION_GRANTED }
            if (allGranted) {
                Log.d(TAG, "All permissions granted")
                Toast.makeText(this, "Разрешения получены", Toast.LENGTH_SHORT).show()
            } else {
                Log.d(TAG, "Some permissions denied")
                Toast.makeText(this, "Нужны все разрешения для работы", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun startService() {
        Log.d(TAG, "startService() called")
        val intent = Intent(this, LocationTrackerService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        tvStatus.text = "Статус: Запуск..."
    }

    override fun onDestroy() {
        super.onDestroy()
        LocalBroadcastManager.getInstance(this).unregisterReceiver(receiver)
        Log.d(TAG, "Activity destroyed")
    }
}