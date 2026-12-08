package io.github.CyberTimon.RapidRAW

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.webkit.WebView
import androidx.activity.enableEdgeToEdge
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : TauriActivity() {
  private val safeMarginBackgroundColor = Color.rgb(24, 24, 24)
  private var webView: WebView? = null

  private val mediaLocationPermissionLauncher =
    registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
      if (results[Manifest.permission.ACCESS_MEDIA_LOCATION] != true) {
        mediaLocationPermissionDeclined.set(true)
      }
      mediaLocationPermissionPending.set(false)
    }

  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)
    currentActivity = WeakReference(this)

    val rootView: View = findViewById(android.R.id.content)
    rootView.setBackgroundColor(safeMarginBackgroundColor)

    ViewCompat.setOnApplyWindowInsetsListener(rootView) { view, insets ->
      val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
      val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
      val bottomPadding = if (insets.isVisible(WindowInsetsCompat.Type.ime())) {
        ime.bottom
      } else {
        systemBars.bottom
      }

      view.setPadding(
        systemBars.left,
        systemBars.top,
        systemBars.right,
        bottomPadding
      )

      insets
    }

    ViewCompat.requestApplyInsets(rootView)
  }

  override fun onWebViewCreate(webView: WebView) {
    super.onWebViewCreate(webView)
    this.webView = webView

    webView.setBackgroundColor(safeMarginBackgroundColor)
    webView.fitsSystemWindows = true
    webView.settings.useWideViewPort = true

    onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
      override fun handleOnBackPressed() {
        this@MainActivity.webView?.evaluateJavascript("window.__handleAndroidBack()", null)
      }
    })
  }

  companion object {
    const val MEDIA_LOCATION_GRANTED = 0
    const val MEDIA_LOCATION_REQUESTED = 1
    const val MEDIA_LOCATION_UNAVAILABLE = 2

    @Volatile private var currentActivity: WeakReference<MainActivity>? = null
    private val mediaLocationPermissionPending = AtomicBoolean(false)
    private val mediaLocationPermissionDeclined = AtomicBoolean(false)

    /**
     * Ensures the app may read unredacted location metadata. Called from Rust via JNI before
     * importing media. Returns MEDIA_LOCATION_GRANTED when nothing needs to happen,
     * MEDIA_LOCATION_REQUESTED when a permission prompt was started (poll
     * isMediaLocationPermissionPending until it clears), or MEDIA_LOCATION_UNAVAILABLE when
     * no prompt can be shown (no activity, or already declined in this process).
     */
    @JvmStatic
    fun requestMediaLocationPermission(): Int {
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return MEDIA_LOCATION_GRANTED
      val activity = currentActivity?.get() ?: return MEDIA_LOCATION_UNAVAILABLE
      val granted = ContextCompat.checkSelfPermission(
        activity,
        Manifest.permission.ACCESS_MEDIA_LOCATION
      ) == PackageManager.PERMISSION_GRANTED
      if (granted) return MEDIA_LOCATION_GRANTED
      if (mediaLocationPermissionDeclined.get()) return MEDIA_LOCATION_UNAVAILABLE
      if (!mediaLocationPermissionPending.compareAndSet(false, true)) return MEDIA_LOCATION_REQUESTED

      // ACCESS_MEDIA_LOCATION is silently denied unless requested with a media read
      // permission of its group.
      val mediaReadPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_IMAGES
      } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
      }
      activity.runOnUiThread {
        activity.mediaLocationPermissionLauncher.launch(
          arrayOf(mediaReadPermission, Manifest.permission.ACCESS_MEDIA_LOCATION)
        )
      }
      return MEDIA_LOCATION_REQUESTED
    }

    @JvmStatic
    fun isMediaLocationPermissionPending(): Boolean = mediaLocationPermissionPending.get()
  }
}
