package com.example.book.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.example.book.BuildConfig
import com.example.book.model.OrderStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Sends order confirmations & status updates to the customer's phone via WhatsApp Cloud API
 * (Meta Graph API) when WHATSAPP_TOKEN & WHATSAPP_PHONE_ID are configured in local.properties,
 * or falls back to a pre-filled wa.me WhatsApp message intent.
 */
object WhatsAppService {

    data class WhatsAppResult(
        val sentOverApi: Boolean,
        val errorDetail: String? = null
    )

    private const val TAG = "WhatsAppService"

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    fun isCloudApiConfigured(): Boolean {
        return BuildConfig.WHATSAPP_TOKEN.isNotBlank() && BuildConfig.WHATSAPP_PHONE_ID.isNotBlank()
    }

    fun buildOrderMessage(
        orderNumber: String,
        recipientName: String,
        totalTnd: Double,
        deliveryAddress: String
    ): String {
        return "📚 BookApp Order Confirmed!\n" +
            "Order: $orderNumber\n" +
            "Customer: $recipientName\n" +
            "Total: ${CartNotificationHelper.formatTnd(totalTnd)} TND (Cash on Delivery)\n" +
            "Delivery to: $deliveryAddress\n" +
            "Thank you for shopping with BookApp!"
    }

    fun buildOrderStatusMessage(
        orderNumber: String,
        recipientName: String,
        newStatus: OrderStatus,
        totalTnd: Double,
        deliveryAddress: String
    ): String {
        val statusLabel = when (newStatus) {
            OrderStatus.PENDING -> "Pending"
            OrderStatus.PROCESSING -> "Confirmed & Preparing"
            OrderStatus.SHIPPED -> "Shipped"
            OrderStatus.DELIVERED -> "Delivered"
            OrderStatus.CANCELLED -> "Cancelled"
        }
        return "📦 BookApp Order Update\n" +
            "Hello $recipientName,\n" +
            "Your order $orderNumber is now: $statusLabel\n" +
            "Total: ${CartNotificationHelper.formatTnd(totalTnd)} TND (Cash on Delivery)\n" +
            "Address: $deliveryAddress"
    }

    private fun normalizePhone(phone: String): String {
        var digits = phone.filter { it.isDigit() }
        if (digits.startsWith("00")) {
            digits = digits.drop(2)
        }
        if (digits.length == 8) {
            digits = "216$digits"
        }
        return digits
    }

    suspend fun sendOrderConfirmation(
        phone: String,
        orderNumber: String,
        recipientName: String,
        totalTnd: Double,
        deliveryAddress: String
    ): WhatsAppResult {
        val bodyText = buildOrderMessage(orderNumber, recipientName, totalTnd, deliveryAddress)
        return sendCloudMessage(phone, bodyText)
    }

    suspend fun sendOrderStatusUpdate(
        phone: String,
        orderNumber: String,
        recipientName: String,
        newStatus: OrderStatus,
        totalTnd: Double,
        deliveryAddress: String
    ): WhatsAppResult {
        val bodyText = buildOrderStatusMessage(
            orderNumber = orderNumber,
            recipientName = recipientName,
            newStatus = newStatus,
            totalTnd = totalTnd,
            deliveryAddress = deliveryAddress
        )
        return sendCloudMessage(phone, bodyText)
    }

    private suspend fun sendCloudMessage(
        phone: String,
        bodyText: String
    ): WhatsAppResult = withContext(Dispatchers.IO) {
        if (!isCloudApiConfigured()) {
            return@withContext WhatsAppResult(false, "WhatsApp Cloud API not configured")
        }

        val cleanPhone = normalizePhone(phone)
        if (cleanPhone.isBlank()) {
            return@withContext WhatsAppResult(false, "Missing recipient phone number")
        }

        return@withContext try {
            val payload = JSONObject().apply {
                put("messaging_product", "whatsapp")
                put("to", cleanPhone)
                put("type", "text")
                put("text", JSONObject().put("body", bodyText))
            }.toString()

            val request = Request.Builder()
                .url("https://graph.facebook.com/v21.0/${BuildConfig.WHATSAPP_PHONE_ID}/messages")
                .addHeader("Authorization", "Bearer ${BuildConfig.WHATSAPP_TOKEN}")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    Log.i(TAG, "WhatsApp text sent to $cleanPhone")
                    return@withContext WhatsAppResult(true)
                }
                val errBody = response.body?.string().orEmpty()
                Log.w(TAG, "WhatsApp text error ${response.code}: $errBody")

                // If outside 24h window, fall back to Meta's built-in hello_world template
                val templatePayload = JSONObject().apply {
                    put("messaging_product", "whatsapp")
                    put("to", cleanPhone)
                    put("type", "template")
                    put(
                        "template",
                        JSONObject().apply {
                            put("name", "hello_world")
                            put("language", JSONObject().put("code", "en_US"))
                        }
                    )
                }.toString()

                val templateReq = Request.Builder()
                    .url("https://graph.facebook.com/v21.0/${BuildConfig.WHATSAPP_PHONE_ID}/messages")
                    .addHeader("Authorization", "Bearer ${BuildConfig.WHATSAPP_TOKEN}")
                    .post(templatePayload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()

                httpClient.newCall(templateReq).execute().use { tplResp ->
                    val tplErr = if (tplResp.isSuccessful) null else tplResp.body?.string().orEmpty()
                    if (tplErr != null) {
                        Log.w(TAG, "WhatsApp template error ${tplResp.code}: $tplErr")
                    }
                    val friendlyErr = when {
                        tplResp.isSuccessful -> null
                        tplResp.code == 401 || errBody.contains("\"code\":190") ->
                            "WhatsApp token expired (code 190). Refresh WHATSAPP_TOKEN."
                        else -> "WhatsApp API error (${tplResp.code})"
                    }
                    WhatsAppResult(tplResp.isSuccessful, friendlyErr)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "WhatsApp Cloud API failed", e)
            WhatsAppResult(false, e.localizedMessage)
        }
    }

    fun openWhatsAppChatIntent(
        context: Context,
        phone: String,
        orderNumber: String,
        recipientName: String,
        totalTnd: Double,
        deliveryAddress: String
    ) {
        val message = buildOrderMessage(orderNumber, recipientName, totalTnd, deliveryAddress)
        openWhatsAppTextIntent(context, phone, message)
    }

    fun openWhatsAppStatusIntent(
        context: Context,
        phone: String,
        orderNumber: String,
        recipientName: String,
        newStatus: OrderStatus,
        totalTnd: Double,
        deliveryAddress: String
    ) {
        val message = buildOrderStatusMessage(
            orderNumber = orderNumber,
            recipientName = recipientName,
            newStatus = newStatus,
            totalTnd = totalTnd,
            deliveryAddress = deliveryAddress
        )
        openWhatsAppTextIntent(context, phone, message)
    }

    private fun openWhatsAppTextIntent(context: Context, phone: String, message: String) {
        val cleanPhone = normalizePhone(phone)
        val uri = Uri.parse("https://wa.me/$cleanPhone?text=${Uri.encode(message)}")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
