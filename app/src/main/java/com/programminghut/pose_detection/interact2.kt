package com.programminghut.pose_detection

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class interact2 : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.interact2)

        val condition = intent.getStringExtra("CONDITION")
        val selectedCondition = findViewById<TextView>(R.id.selectedCondition)
        val exerciseList = findViewById<LinearLayout>(R.id.exerciseList)
        val startButton = findViewById<Button>(R.id.startButton)
        val backButton = findViewById<Button>(R.id.Back)

        selectedCondition.text = "Selected Condition: $condition"

        // Define all exercises
        val allExercises = listOf(
            "Dumbbell Front Raise",
            "Dumbbell Goblet Squat",
            "Dumbbell HammerCurl",
            "Dumbbell Lateral Raise",
            "Dumbbell Deadlift"
        )

        val exercises = when (condition) {
            "Asthma" -> listOf("Front Raise", "Lateral Raise", "Hammer Curl")
            "Chronic Obstructive Pulmonary Disease" -> listOf("Front Raise", "Lateral Raise", "Hammer Curl")
            "Lung Cancer" -> listOf("Front Raise", "Lateral Raise" , "Hammer Curl")
            "Heart Failure" -> listOf("Front Raise", "Lateral Raise" , "Hammer Curl")
            "Chronic Fatigue Syndrome" -> listOf("Front Raise", "Lateral Raise" , "Hammer Curl")
            "Metabolic Myopathies" -> listOf("Lateral Raise", "Goblet Squat")
            "COVID" -> listOf("Goblet Squat", "Deadlift")
            "Diabetes" -> allExercises
            "None" -> allExercises
            else -> emptyList()
        }

        // Display the exercises
        if (exercises.isNotEmpty()) {
            exercises.forEach { exercise ->
                val textView = TextView(this)
                textView.text = "- $exercise"
                textView.textSize = 16f
                textView.setPadding(0, 10, 0, 10)
                textView.setTextColor(getColor(R.color.white)) // Set text color to white
                exerciseList.addView(textView)
            }
        } else {
            val textView = TextView(this)
            textView.text = "No exercises suggested for this condition."
            textView.textSize = 16f
            textView.setPadding(0, 10, 0, 10)
            exerciseList.addView(textView)
        }


        startButton.setOnClickListener {
            val intent = Intent(this, MainActivity::class.java)
            startActivity(intent)
        }


        backButton.setOnClickListener {
            finish()
        }
    }
}

