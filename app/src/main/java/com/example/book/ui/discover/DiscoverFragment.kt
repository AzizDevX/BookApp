package com.example.book.ui.discover

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.widget.PopupMenu
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.example.book.MainActivity
import com.example.book.R
import com.example.book.data.BookAppRepository
import com.example.book.databinding.BottomSheetFilterBinding
import com.example.book.databinding.FragmentDiscoverBinding
import com.example.book.model.Book
import com.example.book.ui.home.BookDetailActivity
import com.example.book.util.AppFeedback
import com.example.book.util.CartNotificationHelper
import com.example.book.util.SessionManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

class DiscoverFragment : Fragment() {

    private var _binding: FragmentDiscoverBinding? = null
    private val binding get() = _binding!!

    private lateinit var sessionManager: SessionManager
    private lateinit var gridAdapter: BookGridAdapter
    private var allBooks: List<Book> = emptyList()

    private var searchQuery: String = ""
    private val selectedCategories = mutableSetOf<String>()
    private var maxPrice: Float = 150f
    private var minRating: Float = 0f
    private var inStockOnly: Boolean = false
    private var sortMode: SortMode = SortMode.FEATURED

    private enum class SortMode {
        FEATURED,
        PRICE_ASC,
        PRICE_DESC,
        RATING_DESC
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDiscoverBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sessionManager = SessionManager(requireContext())
        val uid = sessionManager.getCurrentUser().id

        gridAdapter = BookGridAdapter(
            onBookClick = { book -> openBookDetail(book) },
            onAddToCartClick = { book -> addToCartWithNotification(book) },
            onFavoriteClick = { book -> toggleFavorite(book) }
        )
        binding.rvDiscover.adapter = gridAdapter

        binding.etSearch.doAfterTextChanged { text ->
            searchQuery = text?.toString()?.trim().orEmpty()
            applyFilters()
        }

        binding.btnFilter.setOnClickListener { showFilterBottomSheet() }
        binding.btnSort.setOnClickListener { showSortMenu() }

        observeData(uid)
    }

    private fun observeData(uid: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            BookAppRepository.ensureCatalogSeeded(requireContext())
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    BookAppRepository.observeBooks(requireContext()).collect { books ->
                        allBooks = books
                        if (_binding != null) {
                            applyFilters()
                        }
                    }
                }
                if (uid.isNotBlank()) {
                    launch {
                        BookAppRepository.observeFavorites(requireContext(), uid).collect { favs ->
                            if (_binding != null) {
                                gridAdapter.updateFavorites(favs.map { it.id }.toSet())
                            }
                        }
                    }
                }
            }
        }
    }

    private fun applyFilters() {
        var result = allBooks.filter { book ->
            val matchesQuery = searchQuery.isEmpty() ||
                book.title.contains(searchQuery, ignoreCase = true) ||
                book.author.contains(searchQuery, ignoreCase = true) ||
                book.description.contains(searchQuery, ignoreCase = true) ||
                book.category.contains(searchQuery, ignoreCase = true)

            val matchesCategory = selectedCategories.isEmpty() ||
                selectedCategories.any { cat -> book.matchesCategory(cat) }

            val matchesPrice = book.price <= maxPrice.toDouble()
            val matchesRating = book.rating >= minRating
            val matchesStock = !inStockOnly || book.inStock

            matchesQuery && matchesCategory && matchesPrice && matchesRating && matchesStock
        }

        result = when (sortMode) {
            SortMode.FEATURED -> result
            SortMode.PRICE_ASC -> result.sortedBy { it.price }
            SortMode.PRICE_DESC -> result.sortedByDescending { it.price }
            SortMode.RATING_DESC -> result.sortedByDescending { it.rating }
        }

        gridAdapter.submitList(result)
        binding.tvResultsCount.text = getString(R.string.lbl_books_found_count, result.size)
    }

    private fun showFilterBottomSheet() {
        val dialog = BottomSheetDialog(requireContext())
        val sheet = BottomSheetFilterBinding.inflate(layoutInflater)
        dialog.setContentView(sheet.root)

        sheet.chipFilterFiction.isChecked = selectedCategories.contains("Fiction")
        sheet.chipFilterScience.isChecked = selectedCategories.contains("Science")
        sheet.chipFilterTech.isChecked = selectedCategories.contains("Tech")
        sheet.chipFilterHistory.isChecked = selectedCategories.contains("History")
        sheet.chipFilterArt.isChecked = selectedCategories.contains("Art")
        sheet.chipFilterKids.isChecked = selectedCategories.contains("Kids")

        sheet.sliderMaxPrice.value = maxPrice.coerceIn(10f, 150f)
        sheet.tvMaxPriceValue.text = "${sheet.sliderMaxPrice.value.toInt()} TND"
        sheet.sliderMaxPrice.addOnChangeListener { _, value, _ ->
            sheet.tvMaxPriceValue.text = "${value.toInt()} TND"
        }

        when {
            minRating >= 4.5f -> sheet.chipRating45.isChecked = true
            minRating >= 4.0f -> sheet.chipRating40.isChecked = true
            else -> sheet.chipRatingAny.isChecked = true
        }
        sheet.switchInStock.isChecked = inStockOnly

        sheet.btnResetFilter.setOnClickListener {
            sheet.chipFilterFiction.isChecked = false
            sheet.chipFilterScience.isChecked = false
            sheet.chipFilterTech.isChecked = false
            sheet.chipFilterHistory.isChecked = false
            sheet.chipFilterArt.isChecked = false
            sheet.chipFilterKids.isChecked = false
            sheet.sliderMaxPrice.value = 150f
            sheet.chipRatingAny.isChecked = true
            sheet.switchInStock.isChecked = false
        }

        sheet.btnApplyFilter.setOnClickListener {
            selectedCategories.clear()
            if (sheet.chipFilterFiction.isChecked) selectedCategories.add("Fiction")
            if (sheet.chipFilterScience.isChecked) selectedCategories.add("Science")
            if (sheet.chipFilterTech.isChecked) selectedCategories.add("Tech")
            if (sheet.chipFilterHistory.isChecked) selectedCategories.add("History")
            if (sheet.chipFilterArt.isChecked) selectedCategories.add("Art")
            if (sheet.chipFilterKids.isChecked) selectedCategories.add("Kids")

            maxPrice = sheet.sliderMaxPrice.value
            minRating = when {
                sheet.chipRating45.isChecked -> 4.5f
                sheet.chipRating40.isChecked -> 4.0f
                else -> 0f
            }
            inStockOnly = sheet.switchInStock.isChecked
            applyFilters()
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun showSortMenu() {
        val popup = PopupMenu(requireContext(), binding.btnSort)
        popup.menu.add(0, 0, 0, "Featured")
        popup.menu.add(0, 1, 1, "Price: Low to High")
        popup.menu.add(0, 2, 2, "Price: High to Low")
        popup.menu.add(0, 3, 3, "Highest Rated")
        popup.setOnMenuItemClickListener { item ->
            sortMode = when (item.itemId) {
                1 -> SortMode.PRICE_ASC
                2 -> SortMode.PRICE_DESC
                3 -> SortMode.RATING_DESC
                else -> SortMode.FEATURED
            }
            applyFilters()
            true
        }
        popup.show()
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
                AppFeedback.showInfo(binding.root, msg)
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
