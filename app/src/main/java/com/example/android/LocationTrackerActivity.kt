package com.example.android

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import org.zeromq.ZMQ
import java.util.concurrent.Executors

class LocationTrackerActivity : AppCompatActivity() {

    private lateinit var latText: TextView
    private lateinit var lonText: TextView
    private lateinit var altText: TextView
    private lateinit var btnLocation: Button
    private lateinit var locationManager: LocationManager

    private val executor = Executors.newSingleThreadExecutor()
    private val serverAddress = "172.30.207.236"
    private val serverPort = 5555

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_gps)

        latText = findViewById(R.id.tvLatitude)
        lonText = findViewById(R.id.tvLongitude)
        altText = findViewById(R.id.tvAltitude)
        btnLocation = findViewById(R.id.btnGetLocation)
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager

        btnLocation.setOnClickListener {
            if (checkPermission()) {
                getLocation()
            } else {
                requestPermission()
            }
        }
    }

    private fun checkPermission(): Boolean {
        return ActivityCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestPermission() {
        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
            100
        )
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100 && grantResults.isNotEmpty()
            && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            getLocation()
        }
    }

    private fun getLocation() {
        try {
            val locationListener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    updateUI(location)
                    sendToServer(location)
                    locationManager.removeUpdates(this)
                }

                override fun onStatusChanged(provider: String, status: Int, extras: Bundle) {}
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
            }

            locationManager.requestSingleUpdate(
                LocationManager.GPS_PROVIDER,
                locationListener,
                mainLooper
            )

            Toast.makeText(this, "Поиск GPS...", Toast.LENGTH_SHORT).show()

        } catch (e: SecurityException) {
            Toast.makeText(this, "Ошибка доступа", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateUI(location: Location) {
        latText.text = "Широта: ${location.latitude}"
        lonText.text = "Долгота: ${location.longitude}"
        altText.text = "Высота: ${location.altitude} м"
    }

    private fun sendToServer(location: Location) {
        executor.submit {
            try {
                val context = ZMQ.context(1)
                val socket = context.socket(ZMQ.REQ)
                socket.connect("tcp://$serverAddress:$serverPort")

                val data = "${location.latitude} ${location.longitude} ${location.altitude}"
                socket.send(data.toByteArray(), 0)
                socket.recv(0)

                socket.close()
                context.term()

                runOnUiThread {
                    Toast.makeText(this@LocationTrackerActivity,
                        "Данные отправлены", Toast.LENGTH_SHORT).show()
                }

            } catch (e: Exception) {
                e.printStackTrace()
                runOnUiThread {
                    Toast.makeText(this@LocationTrackerActivity,
                        "Ошибка: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdownNow()
    }
}