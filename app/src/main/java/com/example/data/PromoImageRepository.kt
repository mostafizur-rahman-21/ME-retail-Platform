package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.FileOutputStream

private const val TAG = "PromoImageRepository"

enum class PromoImageSize(val label: String, val sdkSize: ImageSize, val pixelsLabel: String) {
    SIZE_1K("1K", ImageSize.SIZE_1K, "1024px"),
    SIZE_2K("2K", ImageSize.SIZE_2K, "2048px"),
    SIZE_4K("4K", ImageSize.SIZE_4K, "4096px")
}

enum class PromoAspectRatio(val label: String, val sdkRatio: AspectRatio) {
    BANNER_16_9("16:9 Banner", AspectRatio.LANDSCAPE_16x9),
    SQUARE_1_1("1:1 Catalog", AspectRatio.SQUARE_1x1),
    POSTER_4_3("4:3 Flyer", AspectRatio.LANDSCAPE_4x3)
}

data class GeneratedPromoAsset(
    val bitmap: Bitmap,
    val localFileUri: String
)

class PromoImageRepository(private val context: Context) {

    private val appContext = context.applicationContext

    suspend fun generatePromoImage(
        prompt: String,
        imageSize: PromoImageSize,
        aspectRatio: PromoAspectRatio
    ): Result<GeneratedPromoAsset> {
        return try {
            val config = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(aspectRatio.sdkRatio)
                    .setImageSize(imageSize.sdkSize)
                    .build()
            }

            // Use gemini-3-pro-image-preview as specified for high-quality image generation
            val model = Firebase.ai.generativeModel(
                modelName = "gemini-3-pro-image-preview",
                generationConfig = config
            )

            val response = withTimeout(60_000L) {
                model.generateContent(prompt)
            }

            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()

            val bitmap = imagePart?.image
                ?: return Result.failure(IllegalStateException("No image was returned by gemini-3-pro-image-preview."))

            val savedUri = withContext(Dispatchers.IO) {
                saveBitmapToAppFiles(bitmap)
            }

            Result.success(GeneratedPromoAsset(bitmap = bitmap, localFileUri = savedUri))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Image generation timed out", e)
            Result.failure(Exception("Image generation timed out after 60 seconds. Please try again."))
        } catch (e: QuotaExceededException) {
            Log.e(TAG, "Quota exceeded", e)
            Result.failure(Exception("Image generation quota exceeded. Please check Firebase Blaze billing/quota."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Image generation failed", e)
            Result.failure(Exception(e.localizedMessage ?: "Failed to generate image."))
        }
    }

    private fun saveBitmapToAppFiles(bitmap: Bitmap): String {
        val dir = File(appContext.filesDir, "promo_banners").apply { mkdirs() }
        val file = File(dir, "promo_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        return Uri.fromFile(file).toString()
    }
}
