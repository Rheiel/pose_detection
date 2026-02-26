package com.programminghut.pose_detection

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
    }

    fun userguide(view: android.view.View) {
        val intent = Intent(this, userguide::class.java)
        startActivity(intent)

    }

    fun FrontRaiseGuide(view: android.view.View) {
        val intent = Intent(this, FrontRaiseGuide::class.java)
        startActivity(intent)

    }

    fun GobletSquatGuide(view: android.view.View) {
        val intent = Intent(this, GobletSquatGuide::class.java)
        startActivity(intent)

    }

    fun LateralRaiseGuide(view: android.view.View) {
        val intent = Intent(this, LateralRaiseGuide::class.java)
        startActivity(intent)

    }

    fun HammerCurlGuide(view: android.view.View) {
        val intent = Intent(this, HammerCurlGuide::class.java)
        startActivity(intent)

    }
    fun GobletSquat(view: android.view.View) {
        val intent = Intent(this, GobletSquat::class.java)
        startActivity(intent)
    }
    fun FrontRaise(view: android.view.View) {
        val intent = Intent(this, FrontRaise::class.java)
        startActivity(intent)
    }
    fun LateralRaise(view: android.view.View) {
        val intent = Intent(this, LateralRaise::class.java)
        startActivity(intent)
    }
    fun HammerCurl(view: android.view.View) {
        val intent = Intent(this, HammerCurl::class.java)
        startActivity(intent)
    }

    fun interact1(view: android.view.View) {
        val intent = Intent(this, interact1::class.java)
        startActivity(intent)
    }

    fun interact2(view: android.view.View) {
        val intent = Intent(this, interact2::class.java)
        startActivity(intent)
    }

}