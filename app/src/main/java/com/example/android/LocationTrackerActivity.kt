package com.example.android

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class LocationTrackerActivity : LocationListener, AppCompatActivity() {

    private val TAG: String = "LOCATION_TRACKER"
    private val DATA_FILE_NAME = "gps_data.json"

    companion object {
        private const val LOCATION_PERMISSION_CODE = 200
    }

    private lateinit var locManager: LocationManager
    private lateinit var latText: TextView
    private lateinit var lonText: TextView
    private lateinit var altText: TextView
    private lateinit var timeText: TextView
    private lateinit var getLocButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_gps)

        locManager = this.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        latText = findViewById(R.id.tvLatitude)
        lonText = findViewById(R.id.tvLongitude)
        altText = findViewById(R.id.tvAltitude)
        timeText = findViewById(R.id.tvTime)
        getLocButton = findViewById(R.id.btnGetLocation)

        getLocButton.setOnClickListener {
            getCurrentLocation()
        }
    }

    override fun onResume() {
        super.onResume()
        getCurrentLocation()
    }

    override fun onPause() {
        super.onPause()
        locManager.removeUpdates(this)
    }

    private fun getCurrentLocation() {
        if (checkPermissions()) {
            if (isGPSEnabled()) {

                if (ActivityCompat.checkSelfPermission(
                        this,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) != PackageManager.PERMISSION_GRANTED && ActivityCompat.checkSelfPermission(
                        this,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    askForPermissions()
                    return
                }

                locManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 5000L, 10f, this)
                locManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 5000L, 10f, this)

                val gpsLocation = locManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                val networkLocation = locManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                val currentLocation = when {
                    gpsLocation == null -> networkLocation
                    networkLocation == null -> gpsLocation
                    gpsLocation.time > networkLocation.time -> gpsLocation
                    else -> networkLocation
                }

                if (currentLocation != null) {
                    onLocationChanged(currentLocation)
                } else {
                    Toast.makeText(this, "Идет поиск GPS сигнала", Toast.LENGTH_SHORT).show()
                }

            } else {
                Toast.makeText(applicationContext, "Включите GPS в настройках", Toast.LENGTH_SHORT).show()
                val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                startActivity(intent)
            }
        } else {
            askForPermissions()
        }
    }

    private fun askForPermissions() {
        ActivityCompat.requestPermissions(
            this,
            arrayOf(
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION
            ),
            LOCATION_PERMISSION_CODE
        )
    }

    private fun checkPermissions(): Boolean {
        return ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED &&
                ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == LOCATION_PERMISSION_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                getCurrentLocation()
            } else {
                Toast.makeText(applicationContext, "Разрешения не предоставлены", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun isGPSEnabled(): Boolean {
        return locManager.isProviderEnabled(LocationManager.GPS_PROVIDER) || locManager.isProviderEnabled(
            LocationManager.NETWORK_PROVIDER
        )
    }

    override fun onLocationChanged(location: Location) {
        Log.d(TAG, "New location: Lat=${location.latitude}")

        val dateFormat = SimpleDateFormat("HH:mm:ss dd.MM.yyyy", Locale.getDefault())
        val currentTime = dateFormat.format(Date(location.time))

        latText.text = "Широта: ${location.latitude}"
        lonText.text = "Долгота: ${location.longitude}"
        altText.text = "Высота: ${String.format("%.2f м", location.altitude)}"
        timeText.text = "Время: $currentTime"

        saveToJsonFile(location)
    }

    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}

    private fun saveToJsonFile(location: Location) {
        try {
            val jsonData = JSONObject().apply {
                put("time", location.time)
                put("date", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault()).format(Date(location.time)))
                put("lat", location.latitude)
                put("lon", location.longitude)
                put("alt", location.altitude)
            }

            val jsonString = jsonData.toString() + "\n"

            val dataFile = File(filesDir, DATA_FILE_NAME)

            dataFile.appendText(jsonString)

        } catch (e: Exception) {
            Log.e(TAG, "Ошибка записи", e)
        }
    }
}