package com.example.book.ui.home

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.bumptech.glide.Glide
import com.example.book.MainActivity
import com.example.book.R
import com.example.book.data.BookAppRepository
import com.example.book.databinding.FragmentHomeBinding
import com.example.book.model.Book
import com.example.book.ui.profile.NotificationsActivity
import com.example.book.util.CartNotificationHelper
import com.example.book.util.ScrollAnimationHelper
import com.example.book.util.SessionManager
import com.example.book.util.setStockAvailability
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private lateinit var sessionManager: SessionManager
    private lateinit var bookAdapter: BookListAdapter
    private var allBooks: List<Book> = emptyList()
    private var selectedCategory: String = "ALL"
    private var searchQuery: String = ""

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sessionManager = SessionManager(requireContext())

        val user = sessionManager.getCurrentUser()
        val firstName = user.fullName.substringBefore(" ").ifBlank { "Reader" }
        binding.tvGreeting.text = "${getString(R.string.lbl_good_morning)}, $firstName"

        ScrollAnimationHelper.attachScrollReveal(binding.scrollHome)

        bookAdapter = BookListAdapter(
            onBookClick = { book -> openBookDetail(book) },
            onAddToCartClick = { book -> addToCartWithNotification(book) },
            onFavoriteClick = { book -> toggleFavorite(book) }
        )
        binding.rvNewArrivals.layoutManager = LinearLayoutManager(requireContext())
        binding.rvNewArrivals.adapter = bookAdapter
        ScrollAnimationHelper.attachRecyclerViewScrollAnimation(binding.rvNewArrivals)

        setupInteractions()
        observeCatalog()
    }

    private fun setupInteractions() {
        binding.btnNotification.setOnClickListener {
            startActivity(Intent(requireContext(), NotificationsActivity::class.java))
        }

        binding.btnHeroShopNow.setOnClickListener {
            binding.scrollHome.smoothScrollTo(0, binding.tvNewArrivalsTitle.top)
        }

        val openCatalog = View.OnClickListener {
            (activity as? MainActivity)?.switchTab(R.id.nav_discover)
        }
        binding.tvSeeAllFeatured.setOnClickListener(openCatalog)
        binding.tvSeeAllNewArrivals.setOnClickListener(openCatalog)

        binding.etSearch.doAfterTextChanged { text ->
            searchQuery = text?.toString()?.trim().orEmpty()
            applyFilter()
        }

        binding.cgCategories.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull()
            selectedCategory = when (checkedId) {
                R.id.chip_fiction -> "Fiction"
                R.id.chip_science -> "Science"
                R.id.chip_history -> "History"
                R.id.chip_art -> "Art"
                R.id.chip_kids -> "Kids"
                else -> "ALL"
            }
            applyFilter()
        }
    }

    private fun observeCatalog() {
        val uid = sessionManager.getCurrentUser().id
        viewLifecycleOwner.lifecycleScope.launch {
            BookAppRepository.ensureCatalogSeeded(requireContext())
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    BookAppRepository.observeBooks(requireContext()).collect { books ->
                        allBooks = books
                        if (_binding != null) {
                            bindFeaturedCards(books)
                            applyFilter()
                        }
                    }
                }
                if (uid.isNotBlank()) {
                    launch {
                        BookAppRepository.observeFavorites(requireContext(), uid).collect { favs ->
                            if (_binding != null) {
                                bookAdapter.updateFavorites(favs.map { it.id }.toSet())
                            }
                        }
                    }
                }
            }
        }
    }

    private fun toggleFavorite(book: Book) {
        val uid = sessionManager.getCurrentUser().id
        if (uid.isBlank()) return
        viewLifecycleOwner.lifecycleScope.launch {
            val isNowFav = BookAppRepository.toggleFavorite(requireContext(), uid, book)
            if (_binding != null) {
                val msg = if (isNowFav) {
                    getString(R.string.msg_added_to_favorites)
                } else {
                    getString(R.string.msg_removed_from_favorites)
                }
                com.example.book.util.AppFeedback.showInfo(binding.root, msg)
            }
        }
    }

    private fun bindFeaturedCards(books: List<Book>) {
        val first = books.getOrNull(0)
        val second = books.getOrNull(1)

        if (first != null) {
            binding.cardFeatured1.visibility = View.VISIBLE
            binding.tvFeaturedTitle1.text = first.title
            binding.tvFeaturedAuthor1.text = first.author
            binding.tvFeaturedPrice1.text = getString(
                R.string.lbl_currency_format,
                CartNotificationHelper.formatTnd(first.price)
            )
            loadCover(first.coverUrl, binding.ivFeaturedCover1)
            binding.cardFeatured1.setOnClickListener { openBookDetail(first) }
            binding.btnAddToCartFeatured1.setStockAvailability(first.stockQuantity)
            binding.btnAddToCartFeatured1.setOnClickListener { addToCartWithNotification(first) }
        } else {
            binding.cardFeatured1.visibility = View.GONE
        }

        if (second != null) {
            binding.cardFeatured2.visibility = View.VISIBLE
            binding.tvFeaturedTitle2.text = second.title
            binding.tvFeaturedAuthor2.text = second.author
            binding.tvFeaturedPrice2.text = getString(
                R.string.lbl_currency_format,
                CartNotificationHelper.formatTnd(second.price)
            )
            loadCover(second.coverUrl, binding.ivFeaturedCover2)
            binding.cardFeatured2.setOnClickListener { openBookDetail(second) }
            binding.btnAddToCartFeatured2.setStockAvailability(second.stockQuantity)
            binding.btnAddToCartFeatured2.setOnClickListener { addToCartWithNotification(second) }
        } else {
            binding.cardFeatured2.visibility = View.GONE
        }
    }

    private fun loadCover(url: String, imageView: android.widget.ImageView) {
        if (url.isNotBlank()) {
            imageView.setPadding(0, 0, 0, 0)
            imageView.scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            Glide.with(this)
                .load(url)
                .placeholder(R.drawable.ic_book_logo)
                .error(R.drawable.ic_book_logo)
                .centerCrop()
                .into(imageView)
        } else {
            imageView.setImageResource(R.drawable.ic_book_logo)
        }
    }

    private fun applyFilter() {
        val isFiltering = searchQuery.isNotEmpty() || selectedCategory != "ALL"
        val bannerVis = if (isFiltering) View.GONE else View.VISIBLE
        binding.cardHeroBanner.visibility = bannerVis
        binding.tvFeaturedBooksTitle.visibility = bannerVis
        binding.tvSeeAllFeatured.visibility = bannerVis
        binding.hsvFeaturedBooks.visibility = bannerVis

        val filtered = allBooks.filter { book ->
            val matchesCategory = book.matchesCategory(selectedCategory)
            val matchesQuery = searchQuery.isEmpty() ||
                book.title.contains(searchQuery, ignoreCase = true) ||
                book.author.contains(searchQuery, ignoreCase = true) ||
                book.description.contains(searchQuery, ignoreCase = true) ||
                book.category.contains(searchQuery, ignoreCase = true)
            matchesCategory && matchesQuery
        }
        bookAdapter.submitList(filtered)
    }

    private fun openBookDetail(book: Book) {
        val bundle = Bundle().apply {
            putString(BookDetailActivity.EXTRA_BOOK_ID, book.id)
            putString(BookDetailActivity.EXTRA_BOOK_TITLE, book.title)
            putString(BookDetailActivity.EXTRA_BOOK_AUTHOR, book.author)
            putDouble(BookDetailActivity.EXTRA_BOOK_PRICE, book.price)
            putString(BookDetailActivity.EXTRA_BOOK_COVER, book.coverUrl)
            putString(BookDetailActivity.EXTRA_BOOK_DESC, book.description)
            putString(BookDetailActivity.EXTRA_BOOK_CATEGORY, book.category)
            putInt(BookDetailActivity.EXTRA_BOOK_PAGES, book.pages)
            putString(BookDetailActivity.EXTRA_BOOK_LANG, book.language)
            putFloat(BookDetailActivity.EXTRA_BOOK_RATING, book.rating)
            putInt(BookDetailActivity.EXTRA_BOOK_STOCK_QUANTITY, book.stockQuantity)
        }
        findNavController().navigate(R.id.nav_book_detail, bundle)
    }

    private fun addToCartWithNotification(book: Book) {
        val uid = sessionManager.getCurrentUser().id
        if (uid.isBlank()) return

        viewLifecycleOwner.lifecycleScope.launch {
            val result = BookAppRepository.addToCart(requireContext(), uid, book)
            if (result.isFailure) {
                if (_binding != null) {
                    val error = result.exceptionOrNull()
                    Snackbar.make(
                        binding.root,
                        if (error?.message == "INSUFFICIENT_STOCK") {
                            getString(R.string.err_insufficient_stock)
                        } else {
                            error?.localizedMessage ?: getString(R.string.admin_action_failed)
                        },
                        Snackbar.LENGTH_LONG
                    ).show()
                }
                return@launch
            }
            CartNotificationHelper.notifyAddedToCart(requireContext(), book)
            if (_binding != null) {
                Snackbar.make(
                    binding.root,
                    getString(R.string.msg_added_to_cart, book.title),
                    Snackbar.LENGTH_SHORT
                ).setAction(getString(R.string.btn_view_cart)) {
                    (activity as? MainActivity)?.switchTab(R.id.nav_cart)
                }.show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
