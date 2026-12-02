package com.example.book.ui.profile

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.lifecycle.lifecycleScope
import com.example.book.R
import com.example.book.data.FirebaseRepository
import com.example.book.databinding.ActivityAddressesBinding
import com.example.book.model.Address
import com.example.book.ui.base.BaseActivity
import com.example.book.util.AppFeedback
import com.example.book.util.SessionManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.launch

class AddressesActivity : BaseActivity() {

    override val useLightStatusBarIcons: Boolean = true

    private lateinit var binding: ActivityAddressesBinding
    private lateinit var adapter: AddressesAdapter
    private var addressesListener: ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAddressesBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.toolbarAddresses)

        binding.toolbarAddresses.setNavigationOnClickListener { finish() }
        binding.fabAddAddress.setOnClickListener {
            startActivity(Intent(this, AddAddressActivity::class.java))
        }

        setupRecyclerView()
        observeAddresses()
    }

    private fun setupRecyclerView() {
        adapter = AddressesAdapter(
            onSetDefault = { address -> setAsDefault(address) },
            onEdit = { address -> openEditAddress(address) },
            onDelete = { address -> confirmDelete(address) }
        )
        binding.rvAddresses.adapter = adapter
    }

    private fun observeAddresses() {
        val uid = FirebaseRepository.currentUserId()
            ?: SessionManager(this).getCurrentUser().id

        if (uid.isBlank()) {
            showEmptyState(true)
            return
        }

        addressesListener = FirebaseRepository.listenToAddresses(uid) { addresses ->
            adapter.submitList(addresses)
            showEmptyState(addresses.isEmpty())
        }
    }

    private fun showEmptyState(isEmpty: Boolean) {
        binding.layoutEmptyAddresses.visibility = if (isEmpty) View.VISIBLE else View.GONE
        binding.rvAddresses.visibility = if (isEmpty) View.GONE else View.VISIBLE
    }

    private fun setAsDefault(address: Address) {
        val uid = FirebaseRepository.currentUserId()
            ?: SessionManager(this).getCurrentUser().id
        if (uid.isBlank()) return

        lifecycleScope.launch {
            FirebaseRepository.setDefaultAddress(uid, address.id)
                .onSuccess {
                    AppFeedback.showSuccess(binding.root, getString(R.string.msg_default_address_updated))
                }
                .onFailure { err ->
                    AppFeedback.showError(binding.root, err.localizedMessage ?: "Failed to update default")
                }
        }
    }

    private fun openEditAddress(address: Address) {
        val intent = Intent(this, AddAddressActivity::class.java).apply {
            putExtra(AddAddressActivity.EXTRA_ADDRESS_ID, address.id)
            putExtra(AddAddressActivity.EXTRA_LABEL, address.label)
            putExtra(AddAddressActivity.EXTRA_FULL_NAME, address.fullName)
            putExtra(AddAddressActivity.EXTRA_PHONE, address.phone)
            putExtra(AddAddressActivity.EXTRA_STREET, address.street)
            putExtra(AddAddressActivity.EXTRA_CITY, address.city)
            putExtra(AddAddressActivity.EXTRA_GOVERNORATE, address.governorate)
            putExtra(AddAddressActivity.EXTRA_IS_DEFAULT, address.isDefault)
            putExtra(AddAddressActivity.EXTRA_CREATED_AT, address.createdAt)
        }
        startActivity(intent)
    }

    private fun confirmDelete(address: Address) {
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.lbl_delete_address_title))
            .setMessage(getString(R.string.lbl_delete_address_msg))
            .setNegativeButton(getString(R.string.lbl_cancel), null)
            .setPositiveButton(getString(R.string.lbl_delete)) { _, _ ->
                deleteAddress(address)
            }
            .show()
    }

    private fun deleteAddress(address: Address) {
        val uid = FirebaseRepository.currentUserId()
            ?: SessionManager(this).getCurrentUser().id
        if (uid.isBlank()) return

        lifecycleScope.launch {
            FirebaseRepository.deleteAddress(uid, address.id)
                .onSuccess {
                    AppFeedback.showSuccess(binding.root, getString(R.string.msg_address_deleted))
                }
                .onFailure { err ->
                    AppFeedback.showError(binding.root, err.localizedMessage ?: "Failed to delete")
                }
        }
    }

    override fun onDestroy() {
        addressesListener?.remove()
        super.onDestroy()
    }
}
