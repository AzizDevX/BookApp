package com.example.book.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.book.R
import com.example.book.model.Book
import java.util.Locale

/**
 * Posts local notifications when the user adds a book to their cart.
 */
object CartNotificationHelper {

    private const val CHANNEL_ID = "bookapp_cart"

    fun formatTnd(amount: Double): String {
        return String.format(Locale.US, "%.2f", amount)
    }

    fun notifyAddedToCart(context: Context, book: Book) {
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
                "Cart & Orders",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            manager.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_cart)
            .setContentTitle(context.getString(R.string.lbl_notif_cart_title))
            .setContentText(
                context.getString(
                    R.string.lbl_notif_cart_body,
                    book.title,
                    formatTnd(book.price)
                )
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        manager.notify(("cart_${book.id}".hashCode() and 0x7fffffff), notification)
    }
}
