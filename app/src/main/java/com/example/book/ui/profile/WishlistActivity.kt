package com.example.book.ui.profile

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.book.R
import com.example.book.data.BookAppRepository
import com.example.book.databinding.ActivityWishlistBinding
import com.example.book.model.Book
import com.example.book.ui.base.BaseActivity
import com.example.book.ui.home.BookDetailActivity
import com.example.book.util.AppFeedback
import com.example.book.util.CartNotificationHelper
import com.example.book.util.SessionManager
import kotlinx.coroutines.launch

class WishlistActivity : BaseActivity() {

    override val useLightStatusBarIcons: Boolean = true

    private lateinit var binding: ActivityWishlistBinding
    private lateinit var adapter: WishlistAdapter
    private var allFavorites: List<Book> = emptyList()
    private var searchQuery: String = ""
    private var selectedCategory: String = "ALL"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityWishlistBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.toolbarWishlist)

        binding.toolbarWishlist.setNavigationOnClickListener { finish() }
        binding.btnBrowseBooks.setOnClickListener { finish() }

        setupRecyclerView()
        setupFilters()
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

    private fun setupFilters() {
        binding.etSearchWishlist.doAfterTextChanged { text ->
            searchQuery = text?.toString()?.trim().orEmpty()
            applyFilter()
        }

        binding.cgWishlistCategories.setOnCheckedStateChangeListener { _, checkedIds ->
            selectedCategory = when (checkedIds.firstOrNull()) {
                R.id.chip_fav_fiction -> "Fiction"
                R.id.chip_fav_science -> "Science"
                R.id.chip_fav_tech -> "Tech"
                R.id.chip_fav_history -> "History"
                R.id.chip_fav_art -> "Art"
                R.id.chip_fav_kids -> "Kids"
                else -> "ALL"
            }
            applyFilter()
        }
    }

    private fun observeFavorites() {
        val uid = SessionManager(this).getCurrentUser().id
        if (uid.isBlank()) {
            showEmptyState(true)
            return
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                BookAppRepository.observeFavorites(this@WishlistActivity, uid).collect { books ->
                    allFavorites = books
                    applyFilter()
                }
            }
        }
    }

    private fun applyFilter() {
        val filtered = allFavorites.filter { book ->
            val matchesCat = book.matchesCategory(selectedCategory)
            val matchesQuery = searchQuery.isEmpty() ||
                book.title.contains(searchQuery, ignoreCase = true) ||
                book.author.contains(searchQuery, ignoreCase = true) ||
                book.category.contains(searchQuery, ignoreCase = true)
            matchesCat && matchesQuery
        }
        adapter.submitList(filtered)
        showEmptyState(filtered.isEmpty())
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
            putExtra(BookDetailActivity.EXTRA_BOOK_STOCK_QUANTITY, book.stockQuantity)
        }
        startActivity(intent)
    }

    private fun addBookToCart(book: Book) {
        val uid = SessionManager(this).getCurrentUser().id
        if (uid.isBlank()) return

        lifecycleScope.launch {
            val result = BookAppRepository.addToCart(this@WishlistActivity, uid, book)
            if (result.isFailure) {
                val error = result.exceptionOrNull()
                AppFeedback.showError(
                    binding.root,
                    if (error?.message == "INSUFFICIENT_STOCK") {
                        getString(R.string.err_insufficient_stock)
                    } else {
                        error?.localizedMessage ?: getString(R.string.admin_action_failed)
                    }
                )
                return@launch
            }
            CartNotificationHelper.notifyAddedToCart(this@WishlistActivity, book)
            AppFeedback.showSuccess(binding.root, getString(R.string.msg_added_to_cart, book.title))
        }
    }

    private fun removeFromFavorites(book: Book) {
        val uid = SessionManager(this).getCurrentUser().id
        if (uid.isBlank()) return

        lifecycleScope.launch {
            BookAppRepository.removeFavorite(this@WishlistActivity, uid, book.id)
            AppFeedback.showInfo(binding.root, getString(R.string.msg_removed_from_favorites))
        }
    }
}
