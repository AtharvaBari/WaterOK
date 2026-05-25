package com.waterok.app

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabel
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object WaterDetector {

    private val labeler by lazy {
        ImageLabeling.getClient(
            ImageLabelerOptions.Builder()
                .setConfidenceThreshold(0.35f)
                .build()
        )
    }

    // Keywords matched as substrings against returned labels (case-insensitive).
    // ML Kit's base model emits things like "Bottle", "Drinking water", "Mineral water",
    // "Drink", "Liquid", "Drinkware", "Tableware", "Wine glass", "Juice", "Beverage", "Jar".
    private val KEYWORDS = listOf(
        "bottle",
        "water",
        "drink",
        "liquid",
        "drinkware",
        "tableware",
        "glass",
        "jar",
        "juice",
        "beverage",
    )

    data class Result(
        val isWater: Boolean,
        val topLabel: String?,
        val confidence: Float,
        val all: List<ImageLabel>,
    )

    suspend fun detect(bitmap: Bitmap, rotationDegrees: Int = 0): Result {
        val labels = label(InputImage.fromBitmap(bitmap, rotationDegrees))
        val hit = labels
            .filter { l -> KEYWORDS.any { l.text.contains(it, ignoreCase = true) } }
            .maxByOrNull { it.confidence }
        return Result(
            isWater = hit != null,
            topLabel = hit?.text,
            confidence = hit?.confidence ?: 0f,
            all = labels,
        )
    }

    private suspend fun label(image: InputImage): List<ImageLabel> =
        suspendCancellableCoroutine { cont ->
            labeler.process(image)
                .addOnSuccessListener { cont.resume(it) }
                .addOnFailureListener { cont.resumeWithException(it) }
        }
}
