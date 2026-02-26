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
import kotlin.math.sqrt

class FrontRaise : AppCompatActivity() {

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
    lateinit var keypointDetectionStatus: TextView
    lateinit var distanceFeedback: TextView // Add this TextView in your layout XML
    var recommendedTempo = 130 to 150 // Example recommended tempo in beats per minute
    var startTime: Long = 0
    var endTime: Long = 0
    var dumbbellFrontRaisesInProgress = false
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
        keypointDetectionStatus.text = "Some keypoints are missing, make sure your whole body is in the frame"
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
        setContentView(R.layout.frontraise)
        getPermissions()

        imageProcessor = ImageProcessor.Builder().add(ResizeOp(192, 192, ResizeOp.ResizeMethod.BILINEAR)).build()
        model = LiteModelMovenetSingleposeLightningTfliteFloat164.newInstance(this)
        imageView = findViewById(R.id.imageView)
        textureView = findViewById(R.id.textureView)
        postureStatus = findViewById(R.id.postureStatus)
        recommendedTempoTextView = findViewById(R.id.recommendedTempo)
        currentTempoTextView = findViewById(R.id.currentTempo)
        keypointDetectionStatus = findViewById(R.id.keypointDetectionStatus)
        distanceFeedback = findViewById(R.id.distanceFeedback) // Ensure this is in your layout XML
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
                    if (outputFeature0[i + 2] > 0.5) {  // Increased threshold for better accuracy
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
                    var isDumbbellFrontRaisesCorrect = checkDumbbellFrontRaisePosture(points)
                    if (isDumbbellFrontRaisesCorrect) {
                        paint.color = Color.GREEN
                        postureStatus.text = "Correct Front Raise Posture"
                        if (!mediaPlayer.isPlaying) {
                            mediaPlayer.start()
                        }
                        dumbbellFrontRaisesInProgress = true
                        startTime = System.currentTimeMillis() // Set start time when posture is correct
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
                        dumbbellFrontRaisesInProgress = false
                        paint.color = Color.RED
                        postureStatus.text = "Incorrect Front Raise Posture"
                        endTime = System.currentTimeMillis()
                        updateTempo()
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
                                    distanceFeedback.text = "Correct Distance"
                                }
                            }
                            distanceFeedbackRunnable.run()
                        }
                    }
                } else {
                    postureStatus.text = "Could not detect person"
                }

                for (point in points) {
                    if (point.first != -1f && point.second != -1f) {
                        canvas.drawCircle(point.first, point.second, 10f, paint)
                    }
                }
                imageView.setImageBitmap(mutable)
            }
        }
    }

    // Function to check the front raise posture
    private fun checkDumbbellFrontRaisePosture(points: List<Pair<Float, Float>>): Boolean {
        // Implement the logic to check if the posture is correct based on keypoints
        // For example, check the angles between shoulders, elbows, and wrists
        return true // Return true if the posture is correct, otherwise false
    }

    @SuppressLint("MissingPermission")
    private fun openCamera() {
        val cameraId = cameraManager.cameraIdList[1]
        val cameraCharacteristics = cameraManager.getCameraCharacteristics(cameraId)
        val streamConfigurationMap = cameraCharacteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val imageDimensions = streamConfigurationMap!!.getOutputSizes(SurfaceTexture::class.java)[0]
        cameraManager.openCamera(cameraId, object : CameraDevice.StateCallback() {
            override fun onOpened(camera: CameraDevice) {
                val surfaceTexture = textureView.surfaceTexture
                surfaceTexture!!.setDefaultBufferSize(imageDimensions.width, imageDimensions.height)
                val surface = Surface(surfaceTexture)
                val captureRequestBuilder = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                captureRequestBuilder.addTarget(surface)
                camera.createCaptureSession(listOf(surface), object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        captureRequestBuilder.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
                        session.setRepeatingRequest(captureRequestBuilder.build(), null, handler)
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {}
                }, handler)
            }

            override fun onDisconnected(camera: CameraDevice) {}

            override fun onError(camera: CameraDevice, p1: Int) {}
        }, handler)
    }

    // Function to update the current tempo
    private fun updateTempo() {
        val elapsedTime = (endTime - startTime) / 1000.0 // Convert to seconds
        if (elapsedTime > 0) {
            val currentTempo = (60 / elapsedTime).toInt()
            currentTempoTextView.text = "Current Tempo: $currentTempo bpm"
        }
    }

    private fun getPermissions() {
        if (checkSelfPermission(android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.CAMERA), 101)
        }
    }
}
