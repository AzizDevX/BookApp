package com.example.book.ui.profile

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebViewClient
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.book.R
import com.example.book.databinding.ActivityMapPickerBinding
import com.example.book.ui.base.BaseActivity
import com.example.book.util.AppFeedback
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class MapPickerActivity : BaseActivity() {

    override val useLightStatusBarIcons: Boolean = true

    private lateinit var binding: ActivityMapPickerBinding
    private var selectedLat: Double = 36.8065
    private var selectedLng: Double = 10.1815
    private var awaitingGpsSettingsReturn = false
    private var activeCancellationSignal: CancellationSignal? = null
    private var activeListener: LocationListener? = null

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            moveToGpsLocation()
        } else {
            AppFeedback.showInfo(binding.root, "Location permission denied. Tap the map to choose.")
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMapPickerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets(topView = binding.toolbarMapPicker, bottomView = binding.layoutMapActions)

        binding.toolbarMapPicker.setNavigationOnClickListener { finish() }

        binding.webMap.settings.javaScriptEnabled = true
        binding.webMap.settings.domStorageEnabled = true
        binding.webMap.addJavascriptInterface(MapBridge(), "AndroidMap")
        binding.webMap.webViewClient = object : WebViewClient() {}
        binding.webMap.loadDataWithBaseURL(
            "https://unpkg.com/",
            buildLeafletHtml(selectedLat, selectedLng),
            "text/html",
            "UTF-8",
            null
        )

        binding.btnMyLocation.setOnClickListener { requestOrFetchGps() }
        binding.btnConfirmLocation.setOnClickListener { confirmSelectedLocation() }
    }

    override fun onResume() {
        super.onResume()
        if (awaitingGpsSettingsReturn) {
            awaitingGpsSettingsReturn = false
            val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            val enabled = lm != null && (
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                    lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
                )
            if (enabled) {
                moveToGpsLocation()
            }
        }
    }

    private fun requestOrFetchGps() {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED) {
            moveToGpsLocation()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun moveToGpsLocation() {
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        val gpsEnabled = runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
        val netEnabled = runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)

        if (!gpsEnabled && !netEnabled) {
            promptToTurnOnGps()
            return
        }

        // 1. Check cached last known location across all providers
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        var best: Location? = null
        for (p in providers) {
            val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull()
            if (loc != null && (best == null || loc.time > best.time)) {
                best = loc
            }
        }
        if (best != null) {
            applyGpsLocation(best)
            return
        }

        // 2. Actively request a live GPS fix (needed on emulators & fresh devices)
        AppFeedback.showInfo(binding.root, getString(R.string.msg_gps_finding))
        val targetProvider = if (gpsEnabled) LocationManager.GPS_PROVIDER else LocationManager.NETWORK_PROVIDER

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activeCancellationSignal?.cancel()
            val signal = CancellationSignal()
            activeCancellationSignal = signal
            runCatching {
                lm.getCurrentLocation(
                    targetProvider,
                    signal,
                    ContextCompat.getMainExecutor(this)
                ) { loc ->
                    if (loc != null) {
                        applyGpsLocation(loc)
                    } else {
                        AppFeedback.showInfo(
                            binding.root,
                            "Could not acquire GPS fix yet. Tap anywhere on the map to pin your address."
                        )
                    }
                }
            }
        } else {
            @Suppress("DEPRECATION")
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    lm.removeUpdates(this)
                    activeListener = null
                    applyGpsLocation(location)
                }

                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            }
            activeListener = listener
            @Suppress("DEPRECATION")
            lm.requestLocationUpdates(targetProvider, 0L, 0f, listener, Looper.getMainLooper())
        }
    }

    private fun applyGpsLocation(location: Location) {
        selectedLat = location.latitude
        selectedLng = location.longitude
        binding.tvSelectedCoords.text = String.format(Locale.US, "%.5f, %.5f", selectedLat, selectedLng)
        binding.webMap.evaluateJavascript("setPin($selectedLat, $selectedLng);", null)
    }

    private fun promptToTurnOnGps() {
        postTurnOnGpsNotification()
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.lbl_gps_off_title))
            .setMessage(getString(R.string.lbl_gps_off_msg))
            .setNegativeButton(getString(R.string.lbl_cancel), null)
            .setPositiveButton(getString(R.string.btn_turn_on_gps)) { _, _ ->
                awaitingGpsSettingsReturn = true
                startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }
            .show()
    }

    private fun postTurnOnGpsNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channelId = "bookapp_gps"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(channelId, "Location Services", NotificationManager.IMPORTANCE_HIGH)
            )
        }

        val settingsIntent = PendingIntent.getActivity(
            this,
            301,
            Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_location)
            .setContentTitle(getString(R.string.lbl_gps_off_title))
            .setContentText(getString(R.string.lbl_gps_off_msg))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(settingsIntent)
            .setAutoCancel(true)
            .build()

        manager.notify(301, notification)
    }

    private fun confirmSelectedLocation() {
        binding.btnConfirmLocation.isEnabled = false
        lifecycleScope.launch {
            val resolved = withContext(Dispatchers.IO) {
                reverseGeocode(selectedLat, selectedLng)
            }
            binding.btnConfirmLocation.isEnabled = true

            val resultIntent = Intent().apply {
                putExtra(EXTRA_STREET, resolved.street)
                putExtra(EXTRA_CITY, resolved.city)
                putExtra(EXTRA_GOVERNORATE, resolved.governorate)
                putExtra(EXTRA_LAT, selectedLat)
                putExtra(EXTRA_LNG, selectedLng)
            }
            setResult(RESULT_OK, resultIntent)
            finish()
        }
    }

    @Suppress("DEPRECATION")
    private fun reverseGeocode(lat: Double, lng: Double): GeoResult {
        return try {
            val geocoder = Geocoder(this, Locale.getDefault())
            val list = geocoder.getFromLocation(lat, lng, 1)
            val addr = list?.firstOrNull()
            if (addr != null) {
                val street = listOfNotNull(
                    addr.thoroughfare,
                    addr.subThoroughfare
                ).joinToString(" ").ifBlank {
                    addr.getAddressLine(0)?.substringBefore(",")?.trim().orEmpty()
                }.ifBlank {
                    String.format(Locale.US, "GPS %.4f, %.4f", lat, lng)
                }
                val city = addr.locality ?: addr.subAdminArea ?: ""
                val rawAdmin = addr.adminArea.orEmpty()
                val matchedGov = AddAddressActivity.TUNISIA_GOVERNORATES.firstOrNull { gov ->
                    rawAdmin.contains(gov, ignoreCase = true) || city.contains(gov, ignoreCase = true)
                }.orEmpty()
                GeoResult(street = street, city = city, governorate = matchedGov)
            } else {
                GeoResult(
                    street = String.format(Locale.US, "GPS %.4f, %.4f", lat, lng),
                    city = "",
                    governorate = ""
                )
            }
        } catch (_: Exception) {
            GeoResult(
                street = String.format(Locale.US, "GPS %.4f, %.4f", lat, lng),
                city = "",
                governorate = ""
            )
        }
    }

    private data class GeoResult(
        val street: String,
        val city: String,
        val governorate: String
    )

    inner class MapBridge {
        @JavascriptInterface
        fun onPinMoved(lat: Double, lng: Double) {
            selectedLat = lat
            selectedLng = lng
            runOnUiThread {
                binding.tvSelectedCoords.text = String.format(Locale.US, "%.5f, %.5f", lat, lng)
            }
        }
    }

    private fun buildLeafletHtml(lat: Double, lng: Double): String = """
        <!DOCTYPE html>
        <html>
        <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
            <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
            <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
            <style>html, body, #map { margin:0; padding:0; width:100%; height:100%; background:#E8EBF5; }</style>
        </head>
        <body>
            <div id="map"></div>
            <script>
                var map = L.map('map').setView([$lat, $lng], 13);
                L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
                    maxZoom: 19
                }).addTo(map);
                var marker = L.marker([$lat, $lng], {draggable: true}).addTo(map);
                function setPin(newLat, newLng) {
                    marker.setLatLng([newLat, newLng]);
                    map.setView([newLat, newLng], 15);
                }
                map.on('click', function(e) {
                    marker.setLatLng(e.latlng);
                    AndroidMap.onPinMoved(e.latlng.lat, e.latlng.lng);
                });
                marker.on('dragend', function(e) {
                    var pos = e.target.getLatLng();
                    AndroidMap.onPinMoved(pos.lat, pos.lng);
                });
            </script>
        </body>
        </html>
    """.trimIndent()

    override fun onDestroy() {
        activeCancellationSignal?.cancel()
        activeListener?.let { listener ->
            val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            lm?.removeUpdates(listener)
        }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_STREET = "extra_street"
        const val EXTRA_CITY = "extra_city"
        const val EXTRA_GOVERNORATE = "extra_governorate"
        const val EXTRA_LAT = "extra_lat"
        const val EXTRA_LNG = "extra_lng"
    }
}
