package com.example.book.ui.home

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.bumptech.glide.Glide
import com.example.book.MainActivity
import com.example.book.R
import com.example.book.data.BookAppRepository
import com.example.book.databinding.ActivityBookDetailBinding
import com.example.book.model.Book
import com.example.book.util.AppFeedback
import com.example.book.util.CartNotificationHelper
import com.example.book.util.SessionManager
import com.example.book.util.setStockAvailability
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

/**
 * In-shell Book Detail view so BottomNavigationView remains visible at the bottom.
 */
class BookDetailFragment : Fragment() {

    private var _binding: ActivityBookDetailBinding? = null
    private val binding get() = _binding!!
    private var isExpanded = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = ActivityBookDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.toolbar.setNavigationOnClickListener {
            findNavController().navigateUp()
        }

        val args = arguments ?: Bundle()
        val book = Book(
            id = args.getString(BookDetailActivity.EXTRA_BOOK_ID).orEmpty(),
            title = args.getString(BookDetailActivity.EXTRA_BOOK_TITLE) ?: getString(R.string.placeholder_book_title),
            author = args.getString(BookDetailActivity.EXTRA_BOOK_AUTHOR) ?: getString(R.string.placeholder_author),
            price = args.getDouble(BookDetailActivity.EXTRA_BOOK_PRICE, 0.0),
            coverUrl = args.getString(BookDetailActivity.EXTRA_BOOK_COVER).orEmpty(),
            description = args.getString(BookDetailActivity.EXTRA_BOOK_DESC) ?: getString(R.string.placeholder_description),
            category = args.getString(BookDetailActivity.EXTRA_BOOK_CATEGORY) ?: getString(R.string.cat_all),
            pages = args.getInt(BookDetailActivity.EXTRA_BOOK_PAGES, 0),
            language = args.getString(BookDetailActivity.EXTRA_BOOK_LANG) ?: "FR",
            rating = args.getFloat(BookDetailActivity.EXTRA_BOOK_RATING, 4.5f),
            stockQuantity = args.getInt(BookDetailActivity.EXTRA_BOOK_STOCK_QUANTITY, 0),
            inStock = args.getInt(BookDetailActivity.EXTRA_BOOK_STOCK_QUANTITY, 0) > 0
        )

        bindBook(book)
        setupActions(book)
    }

    private fun bindBook(book: Book) {
        if (book.stockQuantity <= 0) {
            binding.btnAddToCart.visibility = View.GONE
        } else {
            binding.btnAddToCart.visibility = View.VISIBLE
            binding.btnAddToCart.setStockAvailability(book.stockQuantity)
        }
        binding.btnBuyNow.setStockAvailability(book.stockQuantity, R.string.lbl_buy_now)
        binding.toolbar.title = book.title
        binding.tvTitle.text = book.title
        binding.tvAuthor.text = book.author
        binding.tvPrice.text = getString(
            R.string.lbl_currency_format,
            CartNotificationHelper.formatTnd(book.price)
        )
        binding.ratingBar.rating = book.rating
        binding.tvRating.text = String.format("%.1f", book.rating)
        binding.chipPages.text = if (book.pages > 0) "${book.pages} ${getString(R.string.lbl_pages)}" else getString(R.string.lbl_pages)
        binding.chipLanguage.text = book.language
        binding.chipCategory.text = book.category
        binding.tvDescription.text = book.description

        if (book.coverUrl.isNotBlank()) {
            Glide.with(this)
                .load(book.coverUrl)
                .placeholder(R.drawable.ic_book_logo)
                .error(R.drawable.ic_book_logo)
                .centerCrop()
                .into(binding.ivBookCover)
        } else {
            binding.ivBookCover.setImageResource(R.drawable.ic_book_logo)
        }
    }

    private fun setupActions(book: Book) {
        binding.tvReadMore.setOnClickListener {
            isExpanded = !isExpanded
            binding.tvDescription.maxLines = if (isExpanded) Int.MAX_VALUE else 4
        }

        val uid = SessionManager(requireContext()).getCurrentUser().id
        if (uid.isNotBlank() && book.id.isNotBlank()) {
            viewLifecycleOwner.lifecycleScope.launch {
                val isFav = BookAppRepository.isFavorite(requireContext(), uid, book.id)
                if (_binding != null) {
                    binding.btnFavorite.alpha = if (isFav) 1.0f else 0.45f
                }
            }
        }

        binding.btnFavorite.setOnClickListener {
            if (uid.isBlank() || book.id.isBlank()) return@setOnClickListener
            viewLifecycleOwner.lifecycleScope.launch {
                val isNowFav = BookAppRepository.toggleFavorite(requireContext(), uid, book)
                if (_binding != null) {
                    binding.btnFavorite.alpha = if (isNowFav) 1.0f else 0.45f
                    AppFeedback.showInfo(
                        binding.root,
                        getString(
                            if (isNowFav) R.string.msg_added_to_favorites
                            else R.string.msg_removed_from_favorites
                        )
                    )
                }
            }
        }

        binding.fabShare.setOnClickListener {
            val shareText = "${book.title} — ${book.author}\n" +
                "${CartNotificationHelper.formatTnd(book.price)} TND\n\n${book.description}"
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, book.title)
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            startActivity(Intent.createChooser(shareIntent, getString(R.string.cd_share_book)))
        }

        binding.btnAddToCart.setOnClickListener {
            val uid = SessionManager(requireContext()).getCurrentUser().id
            if (uid.isBlank() || book.id.isBlank()) return@setOnClickListener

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

        binding.btnBuyNow.setOnClickListener {
            val uid = SessionManager(requireContext()).getCurrentUser().id
            if (uid.isBlank() || book.id.isBlank()) return@setOnClickListener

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
                (activity as? MainActivity)?.switchTab(R.id.nav_cart)
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
