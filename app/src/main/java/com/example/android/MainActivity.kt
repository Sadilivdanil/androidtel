package com.example.android

import android.content.Intent
import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.widget.Button

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main_hub)


        findViewById<Button>(R.id.btnGoToCalculator).setOnClickListener {
            val intent = Intent(this, CalculatorActivity::class.java)
            startActivity(intent)
        }

        val musicPlayerButton = findViewById<Button>(R.id.musicPlayerButton)
        musicPlayerButton.setOnClickListener {
            val intent = Intent(this, MusicPlayerActivity::class.java)
            startActivity(intent)
        }
        val gpsButton = findViewById<Button>(R.id.btnOpenGps)
        gpsButton.setOnClickListener {
            val intent = Intent(this, LocationTrackerActivity::class.java)
            startActivity(intent)
        }
        val SocketButton = findViewById<Button>(R.id.btnOpenSocket)
        SocketButton.setOnClickListener {
            val intent = Intent(this, com.example.android.SocketsActivity::class.java)
            startActivity(intent)
        }
    }
}