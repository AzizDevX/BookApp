package com.example.book.ui.profile

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.book.R
import com.example.book.data.BookAppRepository
import com.example.book.databinding.ActivityNotificationsBinding
import com.example.book.databinding.ItemNotificationBinding
import com.example.book.ui.base.BaseActivity
import com.example.book.util.ScrollAnimationHelper
import com.example.book.util.SessionManager
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NotificationsActivity : BaseActivity() {

    override val useLightStatusBarIcons: Boolean = true

    private lateinit var binding: ActivityNotificationsBinding
    private lateinit var sessionManager: SessionManager
    private val adapter = NotificationAdapter()

    data class NotificationItem(
        val title: String,
        val message: String,
        val time: String
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityNotificationsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.toolbarNotifications)

        sessionManager = SessionManager(this)
        binding.toolbarNotifications.setNavigationOnClickListener { finish() }
        binding.rvNotifications.layoutManager = LinearLayoutManager(this)
        binding.rvNotifications.adapter = adapter
        ScrollAnimationHelper.attachRecyclerViewScrollAnimation(binding.rvNotifications)

        loadNotifications()
    }

    private fun loadNotifications() {
        val user = sessionManager.getCurrentUser()
        val formatter = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                BookAppRepository.observeOrders(this@NotificationsActivity, user.id).collect { orders ->
                    val items = if (orders.isEmpty()) {
                        listOf(
                            NotificationItem(
                                title = getString(R.string.app_name),
                                message = getString(R.string.lbl_welcome_back),
                                time = formatter.format(Date())
                            )
                        )
                    } else {
                        orders.map { order ->
                            NotificationItem(
                                title = "${getString(R.string.lbl_order_number)}${order.id.takeLast(6)}",
                                message = "${getString(R.string.lbl_order_status)}: ${order.status}",
                                time = formatter.format(Date(order.createdAt))
                            )
                        }
                    }
                    adapter.submitItems(items)
                }
            }
        }
    }

    private class NotificationAdapter : RecyclerView.Adapter<NotificationAdapter.ViewHolder>() {

        private val items = mutableListOf<NotificationItem>()

        fun submitItems(newItems: List<NotificationItem>) {
            items.clear()
            items.addAll(newItems)
            notifyDataSetChanged()
        }

        inner class ViewHolder(val binding: ItemNotificationBinding) :
            RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val binding = ItemNotificationBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
            return ViewHolder(binding)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            holder.binding.tvNotifTitle.text = item.title
            holder.binding.tvNotifMessage.text = item.message
            holder.binding.tvNotifTime.text = item.time
        }

        override fun getItemCount(): Int = items.size
    }
}
