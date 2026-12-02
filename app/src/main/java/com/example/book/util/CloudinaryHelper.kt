package com.example.book.util

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class CloudinaryUploadResult(
    val secureUrl: String,
    val publicId: String,
    val deleteToken: String
)

/**
 * Free unsigned image upload & token-based deletion helper using Cloudinary.
 */
object CloudinaryHelper {

    private const val CLOUD_NAME = "dk2gz9mpm"
    private const val UPLOAD_PRESET = "bookapp_unsigned"
    private const val UPLOAD_URL = "https://api.cloudinary.com/v1_1/$CLOUD_NAME/image/upload"
    private const val DELETE_BY_TOKEN_URL = "https://api.cloudinary.com/v1_1/$CLOUD_NAME/delete_by_token"

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    suspend fun uploadImage(context: Context, imageUri: Uri): Result<CloudinaryUploadResult> =
        withContext(Dispatchers.IO) {
            try {
                val bytes = context.contentResolver.openInputStream(imageUri)?.use { it.readBytes() }
                    ?: return@withContext Result.failure(IllegalArgumentException("Cannot read image"))

                val requestBody = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart(
                        "file",
                        "avatar_${System.currentTimeMillis()}.jpg",
                        bytes.toRequestBody("image/jpeg".toMediaTypeOrNull())
                    )
                    .addFormDataPart("upload_preset", UPLOAD_PRESET)
                    .addFormDataPart("folder", "bookapp")
                    .build()

                val request = Request.Builder()
                    .url(UPLOAD_URL)
                    .post(requestBody)
                    .build()

                client.newCall(request).execute().use { response ->
                    val bodyString = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val errorMsg = runCatching {
                            JSONObject(bodyString).optJSONObject("error")?.optString("message")
                        }.getOrNull() ?: "Upload failed (${response.code})"
                        return@withContext Result.failure(RuntimeException(errorMsg))
                    }
                    val json = JSONObject(bodyString)
                    Result.success(
                        CloudinaryUploadResult(
                            secureUrl = json.getString("secure_url"),
                            publicId = json.optString("public_id", ""),
                            deleteToken = json.optString("delete_token", "")
                        )
                    )
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Deletes a recently uploaded image using its Cloudinary delete_token (valid for 10 minutes
     * after upload on unsigned presets, requiring zero API secret on the client).
     */
    suspend fun deleteByToken(deleteToken: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (deleteToken.isBlank()) return@withContext Result.success(Unit)
        try {
            val formBody = FormBody.Builder()
                .add("token", deleteToken)
                .build()
            val request = Request.Builder()
                .url(DELETE_BY_TOKEN_URL)
                .post(formBody)
                .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) Result.success(Unit)
                else Result.failure(RuntimeException("Delete failed (${response.code})"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
