package com.example.book.ui.profile

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.lifecycle.lifecycleScope
import com.example.book.R
import com.example.book.data.FirebaseRepository
import com.example.book.databinding.ActivityWishlistBinding
import com.example.book.model.Book
import com.example.book.ui.base.BaseActivity
import com.example.book.ui.home.BookDetailActivity
import com.example.book.util.AppFeedback
import com.example.book.util.SessionManager
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.launch

class WishlistActivity : BaseActivity() {

    override val useLightStatusBarIcons: Boolean = true

    private lateinit var binding: ActivityWishlistBinding
    private lateinit var adapter: WishlistAdapter
    private var favoritesListener: ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityWishlistBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.toolbarWishlist)

        binding.toolbarWishlist.setNavigationOnClickListener { finish() }
        binding.btnBrowseBooks.setOnClickListener { finish() }

        setupRecyclerView()
        observeFavorites()
    }

    private fun setupRecyclerView() {
        adapter = WishlistAdapter(
            onBookClick = { book -> openBookDetails(book) },
            onAddToCartClick = { book -> addBookToCart(book) },
            onRemoveClick = { book -> removeFromFavorites(book) }
        )
        binding.rvWishlist.adapter = adapter
    }

    private fun observeFavorites() {
        val uid = FirebaseRepository.currentUserId()
            ?: SessionManager(this).getCurrentUser().id

        if (uid.isBlank()) {
            showEmptyState(true)
            return
        }

        favoritesListener = FirebaseRepository.listenToFavorites(uid) { books ->
            adapter.submitList(books)
            showEmptyState(books.isEmpty())
        }
    }

    private fun showEmptyState(isEmpty: Boolean) {
        binding.layoutEmptyWishlist.visibility = if (isEmpty) View.VISIBLE else View.GONE
        binding.rvWishlist.visibility = if (isEmpty) View.GONE else View.VISIBLE
    }

    private fun openBookDetails(book: Book) {
        val intent = Intent(this, BookDetailActivity::class.java).apply {
            putExtra(BookDetailActivity.EXTRA_BOOK_ID, book.id)
            putExtra(BookDetailActivity.EXTRA_BOOK_TITLE, book.title)
            putExtra(BookDetailActivity.EXTRA_BOOK_AUTHOR, book.author)
            putExtra(BookDetailActivity.EXTRA_BOOK_PRICE, book.price)
            putExtra(BookDetailActivity.EXTRA_BOOK_COVER, book.coverUrl)
            putExtra(BookDetailActivity.EXTRA_BOOK_DESC, book.description)
            putExtra(BookDetailActivity.EXTRA_BOOK_CATEGORY, book.category)
            putExtra(BookDetailActivity.EXTRA_BOOK_PAGES, book.pages)
            putExtra(BookDetailActivity.EXTRA_BOOK_LANG, book.language)
            putExtra(BookDetailActivity.EXTRA_BOOK_RATING, book.rating)
        }
        startActivity(intent)
    }

    private fun addBookToCart(book: Book) {
        val uid = FirebaseRepository.currentUserId()
            ?: SessionManager(this).getCurrentUser().id
        if (uid.isBlank()) return

        lifecycleScope.launch {
            FirebaseRepository.addToCart(uid, book)
                .onSuccess {
                    AppFeedback.showSuccess(binding.root, "${book.title} added to cart")
                }
                .onFailure { err ->
                    AppFeedback.showError(binding.root, err.localizedMessage ?: "Failed to add to cart")
                }
        }
    }

    private fun removeFromFavorites(book: Book) {
        val uid = FirebaseRepository.currentUserId()
            ?: SessionManager(this).getCurrentUser().id
        if (uid.isBlank()) return

        lifecycleScope.launch {
            FirebaseRepository.removeFavorite(uid, book.id)
                .onFailure { err ->
                    AppFeedback.showError(binding.root, err.localizedMessage ?: "Failed to remove")
                }
        }
    }

    override fun onDestroy() {
        favoritesListener?.remove()
        super.onDestroy()
    }
}
