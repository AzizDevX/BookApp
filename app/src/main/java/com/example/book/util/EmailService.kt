package com.example.book.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.book.BuildConfig
import com.example.book.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Sends real verification & password-reset emails via Gmail SMTP (SSL) or Resend HTTP API.
 * When credentials are not configured, delivers a local device notification as a safe fallback
 * so offline RoomDB auth flows remain 100% testable.
 */
object EmailService {

    private const val TAG = "EmailService"
    private const val CHANNEL_ID = "bookapp_auth"

    /**
     * Configure either Gmail SMTP (with a 16-char Google App Password) OR Resend API key
     * to send real emails to user inboxes.
     */
    object EmailConfig {
        const val SMTP_HOST = "smtp.gmail.com"
        const val SMTP_PORT = 465
        const val SMTP_USER = ""         // e.g. "yourapp@gmail.com"
        const val SMTP_APP_PASSWORD = "" // e.g. "abcd efgh ijkl mnop"
        val RESEND_API_KEY: String get() = BuildConfig.RESEND_API_KEY
        const val RESEND_FROM = "BookApp <noreply@sfmfamily.tn>"
        const val SENDER_NAME = "BookApp"

        fun isConfigured(): Boolean {
            return (SMTP_USER.isNotBlank() && SMTP_APP_PASSWORD.isNotBlank()) ||
                RESEND_API_KEY.isNotBlank()
        }
    }

    data class EmailSendResult(
        val sentOverEmail: Boolean,
        val errorMessage: String? = null
    )

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    suspend fun sendVerificationCode(
        context: Context,
        toEmail: String,
        code: String
    ): EmailSendResult {
        val subject = "BookApp — Email Verification Code"
        val htmlBody = """
            <div style="font-family:sans-serif;max-width:480px;margin:auto;padding:24px;border:1px solid #eceef5;border-radius:12px;">
                <h2 style="color:#141E61;margin-top:0;">Verify Your Email</h2>
                <p>Use this 6-digit code to complete your BookApp registration:</p>
                <div style="font-size:28px;font-weight:bold;letter-spacing:6px;color:#F59316;padding:14px 0;">$code</div>
                <p style="color:#6E748A;font-size:13px;">If you did not request this, you can safely ignore this email.</p>
            </div>
        """.trimIndent()

        val result = sendEmailInternal(toEmail, subject, htmlBody)
        if (!result.sentOverEmail) {
            postLocalNotification(
                context = context,
                title = context.getString(R.string.lbl_verify_email_title),
                message = "Code for $toEmail: $code"
            )
        }
        return result
    }

    suspend fun sendPasswordReset(
        context: Context,
        toEmail: String,
        code: String
    ): EmailSendResult {
        val deepLink = "bookapp://reset?email=$toEmail&code=$code"
        val subject = "BookApp — Password Reset"
        val htmlBody = """
            <div style="font-family:sans-serif;max-width:480px;margin:auto;padding:24px;border:1px solid #eceef5;border-radius:12px;">
                <h2 style="color:#141E61;margin-top:0;">Reset Your Password</h2>
                <p>Enter this 6-digit reset code in BookApp:</p>
                <div style="font-size:28px;font-weight:bold;letter-spacing:6px;color:#F59316;padding:14px 0;">$code</div>
                <p>Or tap the link on your device: <a href="$deepLink">$deepLink</a></p>
                <p style="color:#6E748A;font-size:13px;">If you did not request a password reset, ignore this email.</p>
            </div>
        """.trimIndent()

        val result = sendEmailInternal(toEmail, subject, htmlBody)
        if (!result.sentOverEmail) {
            postLocalNotification(
                context = context,
                title = context.getString(R.string.lbl_forgot_password),
                message = "Reset code for $toEmail: $code"
            )
        }
        return result
    }

    private suspend fun sendEmailInternal(
        toEmail: String,
        subject: String,
        htmlBody: String
    ): EmailSendResult = withContext(Dispatchers.IO) {
        if (!EmailConfig.isConfigured()) {
            return@withContext EmailSendResult(sentOverEmail = false)
        }

        if (EmailConfig.RESEND_API_KEY.isNotBlank()) {
            return@withContext sendViaResend(toEmail, subject, htmlBody)
        }

        return@withContext sendViaSmtpSsl(toEmail, subject, htmlBody)
    }

    private fun sendViaResend(
        toEmail: String,
        subject: String,
        htmlBody: String
    ): EmailSendResult {
        return try {
            val payload = JSONObject().apply {
                put("from", EmailConfig.RESEND_FROM)
                put("to", JSONArray().put(toEmail))
                put("subject", subject)
                put("html", htmlBody)
            }.toString()

            val request = Request.Builder()
                .url("https://api.resend.com/emails")
                .addHeader("Authorization", "Bearer ${EmailConfig.RESEND_API_KEY}")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    EmailSendResult(sentOverEmail = true)
                } else {
                    Log.w(TAG, "Resend API error ${response.code}: ${response.body?.string()}")
                    EmailSendResult(sentOverEmail = false, errorMessage = "HTTP ${response.code}")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Resend send failed", e)
            EmailSendResult(sentOverEmail = false, errorMessage = e.localizedMessage)
        }
    }

    private fun sendViaSmtpSsl(
        toEmail: String,
        subject: String,
        htmlBody: String
    ): EmailSendResult {
        var socket: SSLSocket? = null
        return try {
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            socket = factory.createSocket(EmailConfig.SMTP_HOST, EmailConfig.SMTP_PORT) as SSLSocket
            socket.soTimeout = 10_000
            socket.startHandshake()

            val reader = BufferedReader(InputStreamReader(socket.inputStream))
            val writer = BufferedWriter(OutputStreamWriter(socket.outputStream))

            fun expect(prefix: String) {
                var line = reader.readLine()
                while (line != null && line.length >= 4 && line[3] == '-') {
                    line = reader.readLine()
                }
                if (line == null || !line.startsWith(prefix)) {
                    throw IllegalStateException("SMTP unexpected response: $line")
                }
            }

            fun sendCmd(cmd: String) {
                writer.write(cmd)
                writer.write("\r\n")
                writer.flush()
            }

            expect("220")
            sendCmd("EHLO localhost")
            expect("250")

            sendCmd("AUTH LOGIN")
            expect("334")
            sendCmd(Base64.encodeToString(EmailConfig.SMTP_USER.toByteArray(), Base64.NO_WRAP))
            expect("334")
            sendCmd(Base64.encodeToString(EmailConfig.SMTP_APP_PASSWORD.toByteArray(), Base64.NO_WRAP))
            expect("235")

            sendCmd("MAIL FROM:<${EmailConfig.SMTP_USER}>")
            expect("250")
            sendCmd("RCPT TO:<$toEmail>")
            expect("250")
            sendCmd("DATA")
            expect("354")

            val mimeMessage = buildString {
                append("From: ${EmailConfig.SENDER_NAME} <${EmailConfig.SMTP_USER}>\r\n")
                append("To: <$toEmail>\r\n")
                append("Subject: $subject\r\n")
                append("MIME-Version: 1.0\r\n")
                append("Content-Type: text/html; charset=UTF-8\r\n")
                append("\r\n")
                append(htmlBody)
                append("\r\n.")
            }
            sendCmd(mimeMessage)
            expect("250")
            sendCmd("QUIT")

            EmailSendResult(sentOverEmail = true)
        } catch (e: Exception) {
            Log.e(TAG, "SMTP send failed", e)
            EmailSendResult(sentOverEmail = false, errorMessage = e.localizedMessage)
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun postLocalNotification(context: Context, title: String, message: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Authentication Codes",
                NotificationManager.IMPORTANCE_HIGH
            )
            manager.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notifications)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        manager.notify((System.currentTimeMillis() % 100000).toInt(), notification)
    }
}
