package com.programminghut.pose_detection

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.*
import android.hardware.camera2.*
import android.media.MediaPlayer
import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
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

class GobletSquat : AppCompatActivity() {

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
    private lateinit var distanceFeedback: TextView
    private var recommendedTempo = 130 to 140 // Example recommended tempo in beats per minute
    private var startTime: Long = 0
    private var endTime: Long = 0
    private var squatInProgress = false
    private val correctPostureHandler = Handler()
    private val keypointStatusHandler = Handler()
    private var lastCorrectPostureTime: Long = 0
    private val keypointDisplayDuration: Long = 10000 // 10 seconds
    private var incorrectPostureStartTime: Long = 0
    private val minDistancePx = 100 // Adjust as necessary for your application
    private val maxDistancePx = 300 // Adjust as necessary for your application

    private val correctPostureRunnable = Runnable {
        mediaPlayer.pause()
    }

    private val keypointStatusRunnable = Runnable {
        keypointDetectionStatus.text = "Some keypoints are missing"
        keypointDetectionStatus.visibility = View.VISIBLE
        keypointDetectionStatus.setBackgroundColor(Color.BLACK)
        keypointDetectionStatus.setTextColor(Color.WHITE)
        keypointDetectionStatus.setPadding(10, 10, 10, 10)
    }

    private val distanceFeedbackRunnable = Runnable {
        distanceFeedback.visibility = View.VISIBLE
        distanceFeedback.setBackgroundColor(Color.BLACK)
        distanceFeedback.setTextColor(Color.WHITE)
        distanceFeedback.setPadding(10, 10, 10, 10)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.gobletsquat)
        getPermissions()

        imageProcessor = ImageProcessor.Builder().add(ResizeOp(192, 192, ResizeOp.ResizeMethod.BILINEAR)).build()
        model = LiteModelMovenetSingleposeLightningTfliteFloat164.newInstance(this)
        imageView = findViewById(R.id.imageView)
        textureView = findViewById(R.id.textureView)
        postureStatus = findViewById(R.id.postureStatus)
        recommendedTempoTextView = findViewById(R.id.recommendedTempo)
        currentTempoTextView = findViewById(R.id.currentTempo)
        keypointDetectionStatus = findViewById(R.id.keypointDetectionStatus)
        distanceFeedback = findViewById(R.id.distanceFeedback)
        cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        handlerThread = HandlerThread("videoThread")
        handlerThread.start()
        handler = Handler(handlerThread.looper)

        mediaPlayer = MediaPlayer.create(this, R.raw.correct_posture)

        paint.color = Color.YELLOW

        recommendedTempoTextView.text = "Recommended Tempo: ${recommendedTempo.first}-${recommendedTempo.second} bpm"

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
                var keypointsDetected = true
                for (i in 0 until 51 step 3) {
                    if (outputFeature0[i + 2] > 0.45) {
                        points.add(Pair(outputFeature0[i + 1] * w, outputFeature0[i] * h))
                    } else {
                        points.add(Pair(-1f, -1f))
                        keypointsDetected = false
                    }
                }

                // Estimate the bounding box of the detected person
                val xCoords = points.filter { it.first != -1f }.map { it.first }
                val yCoords = points.filter { it.second != -1f }.map { it.second }

                if (xCoords.isNotEmpty() && yCoords.isNotEmpty()) {
                    val minX = xCoords.minOrNull() ?: 0f
                    val maxX = xCoords.maxOrNull() ?: 0f
                    val minY = yCoords.minOrNull() ?: 0f
                    val maxY = yCoords.maxOrNull() ?: 0f

                    val bboxWidth = maxX - minX
                    val bboxHeight = maxY - minY

                    // Check posture and update feedback
                    var isSquatCorrect = false
                    if (points.size >= 17) {
                        isSquatCorrect = checkSquatPosture(points)
                        if (isSquatCorrect) {
                            paint.color = Color.GREEN
                            postureStatus.text = "Correct Posture"
                            if (!mediaPlayer.isPlaying) {
                                mediaPlayer.start()
                            }
                            if (!squatInProgress) {
                                squatInProgress = true
                                startTime = System.currentTimeMillis()
                                correctPostureHandler.postDelayed(correctPostureRunnable, 10000) // 10 seconds delay
                            }
                            keypointDetectionStatus.text = "Keypoints successfully detected"
                            keypointDetectionStatus.visibility = View.VISIBLE
                            keypointDetectionStatus.setBackgroundColor(Color.BLACK)
                            keypointDetectionStatus.setTextColor(Color.WHITE)
                            keypointDetectionStatus.setPadding(10, 10, 10, 10)
                            lastCorrectPostureTime = System.currentTimeMillis()
                            incorrectPostureStartTime = 0 // Reset incorrect posture timer
                            keypointStatusHandler.removeCallbacks(keypointStatusRunnable)
                            distanceFeedback.text = "Correct Distance"
                            distanceFeedback.visibility = View.VISIBLE
                            distanceFeedback.setBackgroundColor(Color.BLACK)
                            distanceFeedback.setTextColor(Color.WHITE)
                            distanceFeedback.setPadding(10, 10, 10, 10)
                            distanceFeedbackRunnable.run()
                        } else {
                            paint.color = Color.RED
                            postureStatus.text = "Incorrect Goblet Posture"
                            if (squatInProgress) {
                                squatInProgress = false
                                correctPostureHandler.removeCallbacks(correctPostureRunnable)
                                endTime = System.currentTimeMillis()
                                updateTempo()
                            }
                            if (incorrectPostureStartTime == 0L) {
                                incorrectPostureStartTime = System.currentTimeMillis()
                            }
                            if (System.currentTimeMillis() - incorrectPostureStartTime >= keypointDisplayDuration) {
                                keypointStatusHandler.post(keypointStatusRunnable)
                                // Update distance feedback based on incorrect posture
                                when {
                                    bboxWidth < minDistancePx || bboxHeight < minDistancePx -> {
                                        distanceFeedback.text = "Move Forward"
                                    }
                                    bboxWidth > maxDistancePx || bboxHeight > maxDistancePx -> {
                                        distanceFeedback.text = "Move Backward"
                                    }
                                    else -> {
                                        distanceFeedback.visibility = View.INVISIBLE
                                    }
                                }
                                distanceFeedback.visibility = View.VISIBLE
                                distanceFeedback.setBackgroundColor(Color.BLACK)
                                distanceFeedback.setTextColor(Color.WHITE)
                                distanceFeedback.setPadding(10, 10, 10, 10)
                            }
                        }
                    }
                }

                drawPoints(points, canvas, paint)
                imageView.setImageBitmap(mutable)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        model.close()
        mediaPlayer.release()
        correctPostureHandler.removeCallbacksAndMessages(null) // Cleanup handler
        keypointStatusHandler.removeCallbacksAndMessages(null) // Cleanup handler
        distanceFeedback.visibility = View.INVISIBLE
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

    private fun checkSquatPosture(points: List<Pair<Float, Float>>): Boolean {
        // Example criteria: The knee should not pass the toe
        val hip = points[11]
        val knee = points[13]
        val ankle = points[15]

        if (hip.first == -1f || knee.first == -1f || ankle.first == -1f) {
            return false
        }

        val kneeAnkleAngle = calculateAngle(hip, knee, ankle)
        val kneeToePosition = knee.first <= ankle.first

        // Adjust the criteria as per the new requirement
        return kneeAnkleAngle > (70 - 4.5) && kneeAnkleAngle < (160 + 4.5) && kneeToePosition
    }

    private fun calculateAngle(point1: Pair<Float, Float>, point2: Pair<Float, Float>, point3: Pair<Float, Float>): Double {
        val angle = Math.toDegrees(
            (atan2(point3.second - point2.second, point3.first - point2.first) - atan2(point1.second - point2.second, point1.first - point2.first)).toDouble()
        )
        return if (angle < 0) angle + 360 else angle
    }

    private fun updateTempo() {
        val elapsedMillis = endTime - startTime
        if (elapsedMillis > 0) {
            val currentTempo = (60000 / elapsedMillis).toInt()
            currentTempoTextView.text = "Current Tempo: $currentTempo bpm"
        }
    }
}
