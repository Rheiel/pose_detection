package com.programminghut.pose_detection

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class userguide : AppCompatActivity() {

    private lateinit var weightInput: EditText
    private lateinit var fitnessLevelSpinner: Spinner
    private lateinit var recommendationText: TextView
    private lateinit var getRecommendationButton: Button
    private lateinit var backButton: Button
    private lateinit var startButton: Button

    private lateinit var webView: WebView
    private var isWebViewVisible = false

    @SuppressLint("MissingInflatedId")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_userguide)

        // Initialize views
        weightInput = findViewById(R.id.weightInput)
        fitnessLevelSpinner = findViewById(R.id.fitnessLevelSpinner)
        recommendationText = findViewById(R.id.recommendation)
        getRecommendationButton = findViewById(R.id.submitButton)
        backButton = findViewById(R.id.backButton)
        startButton = findViewById(R.id.startButton)
        webView = findViewById(R.id.webView)

        // Setup Spinner
        val fitnessLevels = arrayOf("Beginner", "Intermediate", "Advanced")
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, fitnessLevels)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        fitnessLevelSpinner.adapter = adapter

        // Set up WebView
        webView.webViewClient = WebViewClient()
        val webSettings: WebSettings = webView.settings
        webSettings.javaScriptEnabled = true
        webSettings.domStorageEnabled = true
        webSettings.loadWithOverviewMode = true
        webSettings.useWideViewPort = true

        // Set up button click listeners
        getRecommendationButton.setOnClickListener {
            getRecommendation()
        }

        backButton.setOnClickListener {
            finish()
        }

        startButton.setOnClickListener {
            val intent = Intent(this, Deadlift::class.java)
            startActivity(intent)
        }

        val previewButton = findViewById<Button>(R.id.previewButton)
        previewButton.setOnClickListener {
            toggleWebView()
        }
    }

    private fun getRecommendation() {
        val weightStr = weightInput.text.toString()
        val fitnessLevel = fitnessLevelSpinner.selectedItem.toString()

        if (weightStr.isEmpty()) {
            recommendationText.text = "Please enter your weight."
            return
        }

        val weight = weightStr.toIntOrNull() ?: return
        val recommendation = when {
            weight in 40..50 -> {
                when (fitnessLevel) {
                    "Beginner" -> "Deadlift: 20-30 kg, Reps: 8-12"
                    "Intermediate" -> "Deadlift: 35-45 kg, Reps: 8-12"
                    "Advanced" -> "Deadlift: 50-60 kg, Reps: 8-12"
                    else -> "Invalid fitness level."
                }
            }
            weight in 54..82 -> {
                when (fitnessLevel) {
                    "Beginner" -> "Deadlift: 30-40 kg, Reps: 8-12"
                    "Intermediate" -> "Deadlift: 50-60 kg, Reps: 8-12"
                    "Advanced" -> "Deadlift: 70-80 kg, Reps: 8-12"
                    else -> "Invalid fitness level."
                }
            }
            weight > 82 -> {
                when (fitnessLevel) {
                    "Beginner" -> "Deadlift: 40-50 kg, Reps: 8-12"
                    "Intermediate" -> "Deadlift: 60-70 kg, Reps: 8-12"
                    "Advanced" -> "Deadlift: 80 kg and above, Reps: 8-12"
                    else -> "Invalid fitness level."
                }
            }
            else -> "Weight not in the defined range."
        }

        recommendationText.text = "Recommended: $recommendation"
    }

    private fun toggleWebView() {
        if (isWebViewVisible) {
            webView.visibility = View.GONE
        } else {
            webView.loadUrl("https://www.youtube.com/watch?v=xAL7lHwj30E")
            webView.visibility = View.VISIBLE
        }
        isWebViewVisible = !isWebViewVisible
    }
}
