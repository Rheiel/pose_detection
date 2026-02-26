package com.programminghut.pose_detection

import android.content.Intent
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class interact1 : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.interact1)

        val ageInput = findViewById<EditText>(R.id.ageInput)
        val genderInput = findViewById<EditText>(R.id.genderInput)
        val conditionSpinner = findViewById<Spinner>(R.id.illnessSpinner)
        val startButton = findViewById<Button>(R.id.startButton)
        val backButton = findViewById<Button>(R.id.Back)

        // Populate the Spinner with health conditions
        val conditions = arrayOf("Asthma", "Chronic Obstructive Pulmonary Disease", "Lung Cancer", "Heart Failure", "Chronic Fatigue Syndrome", "Metabolic Myopathies", "COVID", "Diabetes", "None")
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, conditions)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        conditionSpinner.adapter = adapter

        startButton.setOnClickListener {
            val age = ageInput.text.toString()
            val gender = genderInput.text.toString()
            val condition = conditionSpinner.selectedItem.toString()

            // Validate input
            if (validateInput(age, gender)) {
                // Create an Intent to start interact2
                val intent = Intent(this, interact2::class.java)
                intent.putExtra("AGE", age)
                intent.putExtra("GENDER", gender)
                intent.putExtra("CONDITION", condition)

                // Start interact2 activity
                startActivity(intent)
            } else {
                // Handle input validation failure
                // You might want to show a toast or an alert dialog
                showToast("Please enter valid age and gender.")
            }
        }

        backButton.setOnClickListener {
            val intent = Intent(this, startpage::class.java)
            startActivity(intent)
            finish() // Optionally, finish the current activity
        }
    }

    private fun validateInput(age: String, gender: String): Boolean {
        // Add your input validation logic here
        // For example, check if the age is a number and if gender is "M", "F", or "O"
        return age.isNotEmpty() && age.all { it.isDigit() } &&
                (gender.equals("M", true) || gender.equals("F", true) || gender.equals("O", true))
    }

    private fun showToast(message: String) {
        // Display a toast message
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}

