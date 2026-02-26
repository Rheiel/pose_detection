package com.programminghut.pose_detection

import android.content.Intent
import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.widget.Button

class startpage : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_startpage)

        var Back = findViewById<Button>(R.id.Back)
        Back.setOnClickListener {
            val intent = Intent(this, First::class.java)
            startActivity(intent)
        }
        var startButton = findViewById<Button>(R.id.startButton)
        startButton.setOnClickListener {
            val intent = Intent(this, interact1::class.java)
            startActivity(intent)
        }
    }
}