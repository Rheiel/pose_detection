package com.programminghut.pose_detection

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.*
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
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
import kotlin.math.sqrt

class HammerCurl : AppCompatActivity() {

    val paint = Paint()
    lateinit var imageProcessor: ImageProcessor
    lateinit var model: LiteModelMovenetSingleposeLightningTfliteFloat164
    lateinit var bitmap: Bitmap
    lateinit var imageView: ImageView
    lateinit var handler: Handler
    lateinit var handlerThread: HandlerThread
    lateinit var textureView: TextureView
    lateinit var cameraManager: CameraManager
    lateinit var postureStatus: TextView
    lateinit var mediaPlayer: MediaPlayer
    lateinit var recommendedTempoTextView: TextView
    lateinit var currentTempoTextView: TextView
    lateinit var correctPostureHandler: Handler
    lateinit var correctPostureRunnable: Runnable
    lateinit var keypointDetectionStatus: TextView
    lateinit var distanceFeedback: TextView
    var recommendedTempo = 130 to 140 // Example recommended tempo in beats per minute
    var startTime: Long = 0
    var endTime: Long = 0
    var hammerCurlInProgress = false
    var correctPostureStartTime: Long = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.hammercurl)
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

        recommendedTempoTextView.text = "Recommended Tempo: $recommendedTempo bpm"

        correctPostureHandler = Handler()
        correctPostureRunnable = Runnable {
            if (!mediaPlayer.isPlaying) {
                mediaPlayer.start()
            }
        }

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

                var isHammerCurlCorrect = false
                if (points.size >= 6) {
                    isHammerCurlCorrect = checkHammerCurlPosture(points)
                    if (isHammerCurlCorrect) {
                        paint.color = Color.GREEN
                        postureStatus.text = "Correct Posture"
                        if (!hammerCurlInProgress) {
                            hammerCurlInProgress = true
                            correctPostureStartTime = System.currentTimeMillis()
                            correctPostureHandler.postDelayed(correctPostureRunnable, 800)
                        }
                    } else {
                        hammerCurlInProgress = false
                        paint.color = Color.RED
                        postureStatus.text = "Incorrect Hammer Curl Posture"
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
                    updateDistanceFeedback(points)
                } else {
                    updateKeypointDetectionStatus("No keypoints detected")
                    distanceFeedback.visibility = View.GONE
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        model.close()
        mediaPlayer.release()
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

    private fun checkHammerCurlPosture(points: List<Pair<Float, Float>>): Boolean {
        // Define key point indices (adjust these based on your model and key points)
        val leftShoulderIndex = 0
        val leftElbowIndex = 1
        val leftWristIndex = 2
        val rightShoulderIndex = 3
        val rightElbowIndex = 4
        val rightWristIndex = 5

        // Criteria for hammer curl detection with 5% more allowance
        val leftElbowCloseToBody = points[leftElbowIndex].first <= points[leftShoulderIndex].first * 1.85 // Left elbow is close to the left shoulder horizontally with 5% allowance
        val rightElbowCloseToBody = points[rightElbowIndex].first >= points[rightShoulderIndex].first * 1.80 // Right elbow is close to the right shoulder horizontally with 5% allowance
        val leftElbowAlignedWithWrist = points[leftElbowIndex].second <= points[leftWristIndex].second * 1.85 // Left elbow is aligned vertically with the left wrist with 5% allowance
        val rightElbowAlignedWithWrist = points[rightElbowIndex].second <= points[rightWristIndex].second * 1.85 // Right elbow is aligned vertically with the right wrist with 5% allowance

        return leftElbowCloseToBody && rightElbowCloseToBody && leftElbowAlignedWithWrist && rightElbowAlignedWithWrist
    }

    private fun updateTempo() {
        val elapsedMillis = endTime - startTime
        if (elapsedMillis > 0) {
            val currentTempo = (60000 / elapsedMillis).toInt()
            currentTempoTextView.text = "Current Tempo: $currentTempo bpm"
        }
    }

    private fun updateKeypointDetectionStatus(status: String) {
        keypointDetectionStatus.text = status
        keypointDetectionStatus.visibility = View.VISIBLE
    }

    private fun updateDistanceFeedback(points: List<Pair<Float, Float>>) {
        // Calculate average position of visible keypoints
        val visiblePoints = points.filter { it.first != -1f && it.second != -1f }
        if (visiblePoints.isNotEmpty()) {
            val avgX = visiblePoints.map { it.first }.average().toFloat()
            val avgY = visiblePoints.map { it.second }.average().toFloat()

            // Calculate distance based on avgY (you may adjust this calculation based on your needs)
            val distance = calculateDistance(avgY)
            distanceFeedback.visibility = View.VISIBLE
            when {
                distance < 1.5 -> distanceFeedback.text = "Move backward"
                distance > 2.0 -> distanceFeedback.text = "Move forward"
                else -> distanceFeedback.text = "Correct distance"
            }
        } else {
            distanceFeedback.visibility = View.GONE
        }
    }

    private fun calculateDistance(avgY: Float): Float {
        // Placeholder calculation for distance based on avgY
        // You may need to adjust this based on your specific setup
        return 2.0f - (avgY / 500) // Adjust this calculation as needed
    }
}
