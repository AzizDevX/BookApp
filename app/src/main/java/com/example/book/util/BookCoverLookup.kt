package com.example.book.util

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.FileOutputStream
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import java.util.UUID

object BookCoverLookup {

    private val client = OkHttpClient.Builder()
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun findCover(context: Context, title: String, author: String): Result<String?> =
        withContext(Dispatchers.IO) {
            try {
                val encodedTitle = URLEncoder.encode(title.trim(), StandardCharsets.UTF_8.name())
                val encodedAuthor = URLEncoder.encode(author.trim(), StandardCharsets.UTF_8.name())
                val request = Request.Builder()
                    .url(
                        "https://openlibrary.org/search.json?title=$encodedTitle" +
                            "&author=$encodedAuthor&fields=cover_i&limit=10"
                    )
                    .header("User-Agent", "BookApp Android")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Cover search failed with HTTP ${response.code}")
                    }
                    val body = response.body?.string()
                        ?: throw IOException("Cover search returned an empty response")
                    val documents = JSONObject(body).optJSONArray("docs")
                    var coverId: Int? = null
                    if (documents != null) {
                        for (index in 0 until documents.length()) {
                            val id = documents.optJSONObject(index)?.optInt("cover_i", 0) ?: 0
                            if (id > 0) {
                                coverId = id
                                break
                            }
                        }
                    }
                    val imageUrl = coverId?.let { "https://covers.openlibrary.org/b/id/$it-L.jpg" }
                    Result.success(imageUrl?.let { downloadCover(context, it) })
                }
            } catch (error: IOException) {
                Result.failure(error)
            } catch (error: JSONException) {
                Result.failure(error)
            } catch (error: IllegalArgumentException) {
                Result.failure(error)
            }
        }

    suspend fun cacheCover(context: Context, imageUrl: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                Result.success(downloadCover(context, imageUrl))
            } catch (error: IOException) {
                Result.failure(error)
            } catch (error: IllegalArgumentException) {
                Result.failure(error)
            }
        }

    private fun downloadCover(context: Context, imageUrl: String): String {
        val request = Request.Builder()
            .url(imageUrl)
            .header("User-Agent", "BookApp Android")
            .build()
        val directory = File(context.filesDir, COVER_DIRECTORY)
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Could not create the book cover directory")
        }
        val destination = File(directory, "${UUID.randomUUID()}.jpg")
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Cover image request failed with HTTP ${response.code}")
                }
                val body = response.body ?: throw IOException("Cover image response was empty")
                val contentType = body.contentType()?.type
                if (contentType != "image") {
                    throw IOException("Cover image response did not contain an image")
                }
                if (body.contentLength() > MAX_COVER_BYTES) {
                    throw IOException("Cover image is too large")
                }
                body.byteStream().use { input ->
                    FileOutputStream(destination).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var totalBytes = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            totalBytes += count
                            if (totalBytes > MAX_COVER_BYTES) {
                                throw IOException("Cover image is too large")
                            }
                            output.write(buffer, 0, count)
                        }
                    }
                }
            }
            return Uri.fromFile(destination).toString()
        } catch (error: IOException) {
            destination.delete()
            throw error
        }
    }

    private const val COVER_DIRECTORY = "book_covers"
    private const val MAX_COVER_BYTES = 12L * 1024L * 1024L
}
