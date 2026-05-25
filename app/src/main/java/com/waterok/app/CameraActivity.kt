package com.waterok.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.common.util.concurrent.ListenableFuture
import com.waterok.app.ui.WaterOkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val SKIP_AFTER_FAILS = 3

class CameraActivity : ComponentActivity() {

    private val executor by lazy { Executors.newSingleThreadExecutor() }
    private var dismissedLock = false
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (!granted) finish() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }

        setContent {
            WaterOkTheme {
                CameraScreen(
                    onSuccess = {
                        dismissedLock = true
                        LockService.unlock(this)
                        finish()
                    },
                    onIDrank = {
                        dismissedLock = true
                        LockService.unlock(this)
                        finish()
                    },
                    onSkip = {
                        dismissedLock = true
                        LockService.skip(this)
                        finish()
                    },
                    onCancel = { finish() },
                    onCapture = ::captureAndDetect,
                )
            }
        }
    }

    override fun onDestroy() {
        executor.shutdown()
        if (!dismissedLock) LockService.relock(this)
        super.onDestroy()
    }

    private suspend fun captureAndDetect(capture: ImageCapture): WaterDetector.Result {
        val proxy = takePicture(capture)
        return try {
            val bitmap = proxy.toBitmapCompat()
            withContext(Dispatchers.Default) {
                WaterDetector.detect(bitmap, proxy.imageInfo.rotationDegrees)
            }
        } finally {
            proxy.close()
        }
    }

    private suspend fun takePicture(capture: ImageCapture): ImageProxy =
        suspendCancellableCoroutine { cont ->
            capture.takePicture(
                executor,
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) { cont.resume(image) }
                    override fun onError(exc: ImageCaptureException) { cont.resumeWithException(exc) }
                }
            )
        }
}

@Composable
private fun CameraScreen(
    onSuccess: () -> Unit,
    onIDrank: () -> Unit,
    onSkip: () -> Unit,
    onCancel: () -> Unit,
    onCapture: suspend (ImageCapture) -> WaterDetector.Result,
) {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val previewView = remember {
        PreviewView(ctx).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val imageCapture = remember { ImageCapture.Builder().build() }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var fails by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        val provider = ProcessCameraProvider.getInstance(ctx).await()
        val preview = Preview.Builder().build().also {
            it.setSurfaceProvider(previewView.surfaceProvider)
        }
        provider.unbindAll()
        provider.bindToLifecycle(
            lifecycleOwner,
            CameraSelector.DEFAULT_BACK_CAMERA,
            preview,
            imageCapture,
        )
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Pill(
                "Frame a glass or bottle of water",
                modifier = Modifier.padding(top = 32.dp),
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                message?.let {
                    Pill(it, modifier = Modifier.padding(bottom = 12.dp))
                }
                if (fails >= SKIP_AFTER_FAILS) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Button(
                            onClick = onIDrank,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color(0xFF0E3354),
                            ),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("I drank", fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = onSkip,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.Black.copy(alpha = 0.55f),
                                contentColor = Color.White,
                            ),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Skip", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                CaptureButton(busy = busy, onClick = {
                    if (busy) return@CaptureButton
                    busy = true
                    message = null
                    scope.launch {
                        val result = runCatching { onCapture(imageCapture) }.getOrNull()
                        busy = false
                        if (result?.isWater == true) {
                            onSuccess()
                        } else {
                            fails += 1
                            val top = result?.all
                                ?.sortedByDescending { it.confidence }
                                ?.take(3)
                                ?.joinToString(", ") {
                                    "${it.text.lowercase()} ${(it.confidence * 100).toInt()}%"
                                }
                            android.util.Log.d("WaterOk", "labels: $top")
                            message = if (!top.isNullOrEmpty()) {
                                "I see: $top"
                            } else "I didn't see anything. Try again."
                        }
                    }
                })
                Box(Modifier.height(12.dp))
                TextButton(onClick = onCancel) {
                    Text("Cancel", color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun Pill(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun CaptureButton(busy: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(82.dp)
            .clip(CircleShape)
            .background(Color.White)
            .clickable(enabled = !busy, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) {
            CircularProgressIndicator(color = Color(0xFF1FA8C9))
        } else {
            Box(
                Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1FA8C9)),
            )
        }
    }
}

private fun ImageProxy.toBitmapCompat(): Bitmap {
    val buffer: ByteBuffer = planes[0].buffer
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    return if (imageInfo.rotationDegrees == 0) raw else {
        val m = Matrix().apply { postRotate(imageInfo.rotationDegrees.toFloat()) }
        Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
    }
}

private suspend fun <T> ListenableFuture<T>.await(): T =
    suspendCancellableCoroutine { cont ->
        addListener(
            { runCatching { cont.resume(get()) }.onFailure { cont.resumeWithException(it) } },
            Runnable::run,
        )
    }
