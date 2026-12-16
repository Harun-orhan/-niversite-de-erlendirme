package com.harun.universite_degerlendirme

import android.content.Intent
import android.location.Address
import android.location.Geocoder
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.annotations.Marker
import org.maplibre.android.annotations.MarkerOptions
import java.util.Locale

class DiscoverActivity : AppCompatActivity() {
    private lateinit var mapView: MapView
    private lateinit var connectivityMonitor: ConnectivityMonitor
    private var map: MapLibreMap? = null
    private var universityMarker: Marker? = null
    private var lastOnlineState: Boolean? = null

    private val universitySearchLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.getStringExtra(UniversitySearchActivity.RESULT_UNIVERSITY_NAME)
                ?.takeIf { it.isNotBlank() }
                ?.let(::locateUniversity)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MapLibre.getInstance(this)
        setContentView(R.layout.activity_discover)
        connectivityMonitor = ConnectivityMonitor(this) { online ->
            runOnUiThread { updateConnectivityUi(online) }
        }

        mapView = findViewById(R.id.turkeyMap)
        mapView.onCreate(savedInstanceState)
        mapView.getMapAsync { mapInstance ->
            map = mapInstance
            mapInstance.cameraPosition = CameraPosition.Builder()
                .target(LatLng(39.0, 35.0))
                .zoom(4.6)
                .build()
            mapInstance.setStyle(Style.Builder().fromUri("asset://turkey_map_style.json"))
        }
        val searchInput = findViewById<TextInputEditText>(R.id.etDiscoverSearch)
        findViewById<MaterialButton>(R.id.btnDiscoverSearch).setOnClickListener {
            openSearch(searchInput.text?.toString().orEmpty())
        }
        searchInput.setOnEditorActionListener { _, _, _ ->
            openSearch(searchInput.text?.toString().orEmpty())
            true
        }
        showPopularSearches(emptyList(), loading = true)
        findViewById<MaterialButton>(R.id.btnRetryConnection).setOnClickListener {
            retryOnlineContent()
        }
        findViewById<MaterialButton>(R.id.btnStudentVerification).setOnClickListener {
            startActivity(Intent(this, StudentVerificationActivity::class.java))
        }
        findViewById<MaterialButton>(R.id.btnAdminVerification).setOnClickListener {
            startActivity(Intent(this, AdminVerificationActivity::class.java))
        }
        findViewById<MaterialButton>(R.id.btnProfile).setOnClickListener {
            startActivity(Intent(this, ProfileActivity::class.java))
        }
        findViewById<MaterialButton>(R.id.btnAdvancedSearch).setOnClickListener {
            openOnlineFeature(Intent(this, AdvancedSearchActivity::class.java))
        }
        findViewById<MaterialButton>(R.id.btnAnalytics).setOnClickListener {
            openOnlineFeature(Intent(this, AnalyticsActivity::class.java))
        }
        NotificationRegistrar.requestPermissionIfNeeded(this)
        NotificationRegistrar.registerCurrentToken()
    }

    private fun refreshSessionState() {
        val user = FirebaseAuth.getInstance().currentUser ?: return
        user.reload().addOnCompleteListener { reloadTask ->
            if (reloadTask.isSuccessful && user.isEmailVerified) {
                // E-posta bağlantısı tarayıcıda onaylandıktan sonra Firestore
                // kurallarının da güncel email_verified bilgisini görmesini sağlar.
                user.getIdToken(true).addOnCompleteListener {
                    refreshVerificationState()
                    refreshAdminAccess()
                }
            } else {
                refreshVerificationState()
                refreshAdminAccess()
            }
        }
    }

    private fun refreshAdminAccess() {
        val button = findViewById<MaterialButton>(R.id.btnAdminVerification)
        AdminAccess.ensureAndCheck { isAdmin ->
            button.visibility = if (isAdmin) View.VISIBLE else View.GONE
        }
    }

    private fun refreshVerificationState() {
        val user = FirebaseAuth.getInstance().currentUser ?: return
        val email = user.email.orEmpty()
        if (email.isBlank()) return
        val button = findViewById<MaterialButton>(R.id.btnStudentVerification)
        StudentVerificationLinker.relinkIfNeeded { result ->
            when (result) {
                StudentVerificationLinker.Result.NO_DOCUMENT -> {
                    button.setText(R.string.student_verification_button)
                    button.isEnabled = true
                }
                StudentVerificationLinker.Result.EMAIL_VERIFICATION_REQUIRED -> {
                    button.setText(R.string.verification_relink_email_required)
                    button.isEnabled = false
                }
                StudentVerificationLinker.Result.FAILED -> {
                    button.setText(R.string.verification_relink_failed_short)
                    button.isEnabled = false
                }
                StudentVerificationLinker.Result.CURRENT_OR_LINKED -> {
                    loadVerificationState(user.uid, email, button)
                }
            }
        }
    }

    private fun loadVerificationState(uid: String, email: String, button: MaterialButton) {
        FirebaseFirestore.getInstance().collection("studentVerificationDocuments")
            .document(ReviewKeys.emailHash(email))
            .get()
            .addOnSuccessListener { document ->
                val status = document.getString("status").takeIf {
                    document.getString("authorUid") == uid
                }
                button.setText(
                    when (status) {
                        "approved" -> R.string.student_verification_approved
                        "pending" -> R.string.student_verification_pending
                        else -> R.string.student_verification_button
                    }
                )
                button.isEnabled = status == null ||
                    status == "resubmission_required" ||
                    status == "rejected"
            }
    }

    private fun openSearch(query: String) {
        universitySearchLauncher.launch(
            Intent(this, UniversitySearchActivity::class.java)
                .putExtra(UniversitySearchActivity.EXTRA_UNIVERSITY_QUERY, query)
        )
    }

    private fun locateUniversity(universityName: String) {
        if (!connectivityMonitor.isOnline()) {
            Toast.makeText(this, R.string.offline_map_unavailable, Toast.LENGTH_LONG).show()
            return
        }
        if (!Geocoder.isPresent()) {
            Toast.makeText(this, R.string.map_location_unavailable, Toast.LENGTH_LONG).show()
            return
        }

        val geocoder = Geocoder(this, Locale("tr", "TR"))
        val searchQuery = "$universityName, Türkiye"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            geocoder.getFromLocationName(searchQuery, 1) { addresses ->
                runOnUiThread { showUniversityOnMap(universityName, addresses) }
            }
        } else {
            Thread {
                val addresses = runCatching {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocationName(searchQuery, 1).orEmpty()
                }.getOrDefault(emptyList())
                runOnUiThread { showUniversityOnMap(universityName, addresses) }
            }.start()
        }
    }

    private fun showUniversityOnMap(universityName: String, addresses: List<Address>) {
        val address = addresses.firstOrNull()
        val currentMap = map
        if (address == null || currentMap == null) {
            Toast.makeText(this, R.string.map_university_not_found, Toast.LENGTH_LONG).show()
            return
        }

        universityMarker?.let { currentMap.removeMarker(it) }
        val location = LatLng(address.latitude, address.longitude)
        universityMarker = currentMap.addMarker(
            MarkerOptions().position(location).title(universityName)
        )
        currentMap.cameraPosition = CameraPosition.Builder()
            .target(location)
            .zoom(10.5)
            .build()
        universityMarker?.showInfoWindow(currentMap, mapView)
    }

    override fun onStart() {
        super.onStart()
        mapView.onStart()
        connectivityMonitor.start()
    }
    override fun onResume() {
        super.onResume()
        mapView.onResume()
        if (connectivityMonitor.isOnline()) {
            refreshOnlineContent()
        } else {
            showPopularSearches(emptyList(), offline = true)
        }
    }
    override fun onPause() { mapView.onPause(); super.onPause() }
    override fun onStop() {
        connectivityMonitor.stop()
        mapView.onStop()
        super.onStop()
    }
    override fun onLowMemory() { super.onLowMemory(); mapView.onLowMemory() }
    override fun onDestroy() { mapView.onDestroy(); super.onDestroy() }
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        mapView.onSaveInstanceState(outState)
    }

    private fun showPopularSearches(
        items: List<PopularSearchItem>,
        loading: Boolean = false,
        offline: Boolean = false
    ) {
        val views = listOf(
            findViewById<TextView>(R.id.tvPopularSearch1),
            findViewById<TextView>(R.id.tvPopularSearch2),
            findViewById<TextView>(R.id.tvPopularSearch3)
        )
        if (loading || offline) {
            views.first().apply {
                visibility = View.VISIBLE
                setText(if (offline) R.string.popular_offline else R.string.popular_loading)
                setOnClickListener(null)
            }
            views.drop(1).forEach { it.visibility = View.GONE }
            return
        }
        if (items.isEmpty()) {
            views.first().apply {
                visibility = View.VISIBLE
                setText(R.string.popular_empty)
                setOnClickListener(null)
            }
            views.drop(1).forEach { it.visibility = View.GONE }
            return
        }
        views.forEachIndexed { index, view ->
            val item = items.getOrNull(index)
            view.visibility = if (item == null) View.GONE else View.VISIBLE
            if (item != null) {
                view.text = getString(R.string.popular_rank_item, index + 1, item.title)
                view.setOnClickListener { openPopularSearch(item) }
            } else {
                view.setOnClickListener(null)
            }
        }
    }

    private fun updateConnectivityUi(online: Boolean) {
        if (isFinishing || isDestroyed) return
        findViewById<View>(R.id.offlineBanner).visibility = if (online) View.GONE else View.VISIBLE
        val shouldRefresh = OfflineUiPolicy.shouldRefresh(lastOnlineState, online)
        lastOnlineState = online
        if (shouldRefresh) {
            Toast.makeText(this, R.string.connection_restored, Toast.LENGTH_SHORT).show()
            refreshOnlineContent(showLoading = true)
        } else if (!online) {
            showPopularSearches(emptyList(), offline = true)
        }
    }

    private fun retryOnlineContent() {
        connectivityMonitor.refresh()
        if (connectivityMonitor.isOnline()) {
            refreshOnlineContent(showLoading = true)
        } else {
            Toast.makeText(this, R.string.still_offline, Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshOnlineContent(showLoading: Boolean = false) {
        if (showLoading) showPopularSearches(emptyList(), loading = true)
        refreshSessionState()
        SearchPopularityTracker.loadTop { items ->
            runOnUiThread { showPopularSearches(items) }
        }
    }

    private fun openOnlineFeature(intent: Intent) {
        if (OfflineUiPolicy.canOpenOnlineFeature(connectivityMonitor.isOnline())) {
            startActivity(intent)
        } else {
            Toast.makeText(this, R.string.online_feature_required, Toast.LENGTH_LONG).show()
        }
    }

    private fun openPopularSearch(item: PopularSearchItem) {
        when (item.type) {
            PopularSearchItem.Type.UNIVERSITY -> openSearch(item.university)
            PopularSearchItem.Type.INSTRUCTOR -> startActivity(
                Intent(this, AdvancedSearchActivity::class.java)
                    .putExtra(AdvancedSearchActivity.EXTRA_QUERY, item.instructor.ifBlank { item.title })
            )
            PopularSearchItem.Type.COURSE -> startActivity(
                Intent(this, CourseDetailActivity::class.java)
                    .putExtra(CourseDetailActivity.EXTRA_COURSE_CODE, item.courseCode)
                    .putExtra(CourseDetailActivity.EXTRA_COURSE_TITLE, item.courseTitle)
                    .putExtra(CourseDetailActivity.EXTRA_INSTRUCTOR, item.instructor)
                    .putExtra(CourseDetailActivity.EXTRA_TERM, item.term)
                    .putExtra(CourseDetailActivity.EXTRA_UNIVERSITY, item.university)
                    .putExtra(CourseDetailActivity.EXTRA_DEPARTMENT, item.department)
            )
        }
    }
}
