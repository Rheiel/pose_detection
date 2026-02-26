package com.programminghut.pose_detection

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.*
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.MediaPlayer
import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.programminghut.pose_detection.ml.LiteModelMovenetSingleposeLightningTfliteFloat164
import org.tensorflow.lite.DataType
import org.tensorflow.lite.support.image.ImageProcessor
import org.tensorflow.lite.support.image.TensorImage
import org.tensorflow.lite.support.image.ops.ResizeOp
import org.tensorflow.lite.support.tensorbuffer.TensorBuffer
import kotlin.math.atan2
import kotlin.math.pow
import kotlin.math.sqrt

class LateralRaise : AppCompatActivity() {

    private val paint = Paint()
    private lateinit var imageProcessor: ImageProcessor
    private lateinit var model: LiteModelMovenetSingleposeLightningTfliteFloat164
    private lateinit var bitmap: Bitmap
    private lateinit var imageView: ImageView
    private lateinit var handler: Handler
    private lateinit var handlerThread: HandlerThread
    private lateinit var textureView: TextureView
    private lateinit var cameraManager: CameraManager
    private lateinit var postureStatus: TextView
    private lateinit var mediaPlayer: MediaPlayer
    private lateinit var recommendedTempoTextView: TextView
    private lateinit var currentTempoTextView: TextView
    private lateinit var keypointDetectionStatus: TextView
    private lateinit var distanceFeedbackTextView: TextView
    private var recommendedTempo = 130 to 150 // Example recommended tempo in beats per minute
    private var startTime: Long = 0
    private var endTime: Long = 0
    private var dumbbellLateralRaisesInProgress = false
    private val correctPostureHandler = Handler()

    private val correctPostureRunnable = Runnable {
        mediaPlayer.pause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.lateralraise)
        getPermissions()

        imageProcessor = ImageProcessor.Builder().add(ResizeOp(192, 192, ResizeOp.ResizeMethod.BILINEAR)).build()
        model = LiteModelMovenetSingleposeLightningTfliteFloat164.newInstance(this)
        imageView = findViewById(R.id.imageView)
        textureView = findViewById(R.id.textureView)
        postureStatus = findViewById(R.id.postureStatus)
        recommendedTempoTextView = findViewById(R.id.recommendedTempo)
        currentTempoTextView = findViewById(R.id.currentTempo)
        keypointDetectionStatus = findViewById(R.id.keypointDetectionStatus)
        distanceFeedbackTextView = findViewById(R.id.distanceFeedback)
        cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        handlerThread = HandlerThread("videoThread")
        handlerThread.start()
        handler = Handler(handlerThread.looper)

        mediaPlayer = MediaPlayer.create(this, R.raw.correct_posture)

        paint.color = Color.YELLOW

        recommendedTempoTextView.text = "Recommended Tempo: $recommendedTempo bpm"

        textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(p0: SurfaceTexture, p1: Int, p2: Int) {
                openCamera()
            }

            override fun onSurfaceTextureSizeChanged(p0: SurfaceTexture, p1: Int, p2: Int) {}

            override fun onSurfaceTextureDestroyed(p0: SurfaceTexture): Boolean {
                return false
            }

            override fun onSurfaceTextureUpdated(p0: SurfaceTexture) {
                bitmap = textureView.bitmap!!
                var tensorImage = TensorImage(DataType.UINT8)
                tensorImage.load(bitmap)
                tensorImage = imageProcessor.process(tensorImage)

                val inputFeature0 = TensorBuffer.createFixedSize(intArrayOf(1, 192, 192, 3), DataType.UINT8)
                inputFeature0.loadBuffer(tensorImage.buffer)

                val outputs = model.process(inputFeature0)
                val outputFeature0 = outputs.outputFeature0AsTensorBuffer.floatArray

                var mutable = bitmap.copy(Bitmap.Config.ARGB_8888, true)
                var canvas = Canvas(mutable)
                val h = bitmap.height
                val w = bitmap.width

                // Keypoint extraction

                val points = mutableListOf<Pair<Float, Float>>()
                for (i in 0 until 51 step 3) {
                    if (outputFeature0[i + 2] > 0.45) {
                        points.add(Pair(outputFeature0[i + 1] * w, outputFeature0[i] * h))
                    } else {
                        points.add(Pair(-1f, -1f))
                    }
                }

                var isDumbbellLateralRaisesCorrect = false
                if (points.size >= 6) {
                    isDumbbellLateralRaisesCorrect = checkDumbbellLateralRaisesPosture(points)
                    if (isDumbbellLateralRaisesCorrect) {
                        paint.color = Color.GREEN
                        postureStatus.text = "Correct Posture"
                        if (!mediaPlayer.isPlaying) {
                            mediaPlayer.start()
                        }
                        dumbbellLateralRaisesInProgress = true
                        startTime = System.currentTimeMillis() // Set start time when posture is correct
                        correctPostureHandler.postDelayed(correctPostureRunnable, 1000) // 1 second delay
                    } else {
                        dumbbellLateralRaisesInProgress = false
                        paint.color = Color.RED
                        postureStatus.text = "Incorrect Lateral Posture"
                        correctPostureHandler.removeCallbacks(correctPostureRunnable)
                        endTime = System.currentTimeMillis()
                        updateTempo()
                    }
                }

                drawPoints(points, canvas, paint)

                imageView.setImageBitmap(mutable)

                // Update keypoint detection status
                if (points.isNotEmpty() && points.any { it.first != -1f && it.second != -1f }) {
                    updateKeypointDetectionStatus("Keypoints detected")
                    updateDistanceFeedback(calculateDistance(points))
                } else {
                    updateKeypointDetectionStatus("No keypoints detected")
                    distanceFeedbackTextView.text = ""
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        model.close()
        mediaPlayer.release()
        correctPostureHandler.removeCallbacksAndMessages(null) // Cleanup handler
    }

    @SuppressLint("MissingPermission")
    private fun openCamera() {
        val cameraIdList = cameraManager.cameraIdList
        var frontCameraId: String? = null
        for (id in cameraIdList) {
            val characteristics = cameraManager.getCameraCharacteristics(id)
            val facing = characteristics.get(CameraCharacteristics.LENS_FACING)
            if (facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT) {
                frontCameraId = id
                break
            }
        }
        frontCameraId?.let { cameraId ->
            cameraManager.openCamera(cameraId, object : CameraDevice.StateCallback() {
                override fun onOpened(cameraDevice: CameraDevice) {
                    val captureRequest = cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                    val surface = Surface(textureView.surfaceTexture)
                    captureRequest.addTarget(surface)
                    cameraDevice.createCaptureSession(listOf(surface), object : CameraCaptureSession.StateCallback() {
                        override fun onConfigured(cameraCaptureSession: CameraCaptureSession) {
                            cameraCaptureSession.setRepeatingRequest(captureRequest.build(), null, null)
                        }

                        override fun onConfigureFailed(cameraCaptureSession: CameraCaptureSession) {}
                    }, handler)
                }

                override fun onDisconnected(cameraDevice: CameraDevice) {}

                override fun onError(cameraDevice: CameraDevice, error: Int) {}
            }, handler)
        }
    }

    private fun getPermissions() {
        if (checkSelfPermission(android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.CAMERA), 101)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults[0] != PackageManager.PERMISSION_GRANTED) getPermissions()
    }

    private fun drawPoints(points: List<Pair<Float, Float>>, canvas: Canvas, paint: Paint) {
        for (point in points) {
            if (point.first != -1f && point.second != -1f) {
                canvas.drawCircle(point.first, point.second, 10f, paint)
            }
        }
    }

    private fun checkDumbbellLateralRaisesPosture(points: List<Pair<Float, Float>>): Boolean {
        // Define key point indices (adjust these based on your model and key points)
        val leftShoulderIndex = 0
        val leftElbowIndex = 1
        val leftWristIndex  = 2
        val rightShoulderIndex = 3
        val rightElbowIndex = 4
        val rightWristIndex = 5

        // Example criteria: Adjusted thresholds for more accurate detection
        val leftElbowAboveShoulder = points[leftElbowIndex].second < points[leftShoulderIndex].second + 27 // Allow less margin
        val leftWristBelowShoulder = points[leftWristIndex].second >= points[leftShoulderIndex].second - 27 // Allow less margin
        val leftShoulderAligned = points[leftWristIndex].second - points[leftElbowIndex].second < 120 // Adjust threshold for alignment
        val rightElbowAboveShoulder = points[rightElbowIndex].second < points[rightShoulderIndex].second + 27 // Allow less margin
        val rightWristBelowShoulder = points[rightWristIndex].second >= points[rightShoulderIndex].second - 27 // Allow less margin
        val rightShoulderAligned = points[rightWristIndex].second - points[rightElbowIndex].second < 120 // Adjust threshold for alignment

        // Additional criterion: Angle between shoulders and wrists
        val angleThreshold = 15 // Degree threshold for acceptable angle

        // Calculate angles between shoulders and wrists
        val leftShoulderWristAngle = calculateAngle(points[leftShoulderIndex], points[leftWristIndex])
        val rightShoulderWristAngle = calculateAngle(points[rightShoulderIndex], points[rightWristIndex])

        return leftElbowAboveShoulder && leftWristBelowShoulder && leftShoulderAligned &&
                rightElbowAboveShoulder && rightWristBelowShoulder && rightShoulderAligned &&
                kotlin.math.abs(leftShoulderWristAngle - rightShoulderWristAngle) <= angleThreshold
    }

    private fun calculateAngle(p1: Pair<Float, Float>, p2: Pair<Float, Float>): Float {
        return Math.toDegrees(atan2((p2.second - p1.second).toDouble(), (p2.first - p1.first).toDouble())).toFloat()
    }

    private fun updateTempo() {
        if (dumbbellLateralRaisesInProgress && startTime > 0 && endTime > startTime) {
            val duration = (endTime - startTime) / 1000.0 // Duration in seconds
            val tempo = (60 / duration).toInt() // Tempo in beats per minute (bpm)
            currentTempoTextView.text = "Current Tempo: $tempo bpm"
        }
    }

    private fun updateKeypointDetectionStatus(status: String) {
        keypointDetectionStatus.text = status
        keypointDetectionStatus.visibility = View.VISIBLE
    }

    private fun calculateDistance(points: List<Pair<Float, Float>>): Float {
        // Using the shoulders for distance calculation (indices 0 and 3)
        val leftShoulder = points[0]
        val rightShoulder = points[3]

        if (leftShoulder.first == -1f || rightShoulder.first == -1f) {
            return -1f // Invalid points
        }

        val distance = sqrt((rightShoulder.first - leftShoulder.first).pow(2) +
                (rightShoulder.second - leftShoulder.second).pow(2))
        return distance
    }

    private fun updateDistanceFeedback(distance: Float) {
        if (distance == -1f) {
            distanceFeedbackTextView.text = ""
            return
        }

        val distanceInMeters = distance / 100 // Assuming 100 pixels = 1 meter, adjust this based on actual calibration

        when {
            distanceInMeters < 1.5 -> distanceFeedbackTextView.text = "Move Backward"
            distanceInMeters > 2 -> distanceFeedbackTextView.text = "Move Forward"
            else -> distanceFeedbackTextView.text = "Correct Distance"
        }

        distanceFeedbackTextView.visibility = View.VISIBLE
    }
}
