package com.panduplus.auto.car

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.core.app.ActivityCompat
import com.google.android.gms.location.*
import com.panduplus.auto.license.LicenseManager

class WebCarScreen(carContext: CarContext) : Screen(carContext) {

    private var webView: WebView? = null
    private var surfaceContainer: SurfaceContainer? = null
    private val fusedLocationClient = LocationServices.getFusedLocationProviderClient(carContext)
    private val uiHandler = Handler(Looper.getMainLooper())

    private val frameRefreshRunnable = object : Runnable {
        override fun run() {
            renderWebToCarSurface()
            uiHandler.postDelayed(this, 1000L)
        }
    }

    init {
        setupWebView()
        setupSurfaceCallback()
        startGpsTracking()
    }

    private fun setupWebView() {
        webView = WebView(carContext).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            addJavascriptInterface(AndroidAppBridge(), "AndroidBridge")

            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    val isPro = LicenseManager(carContext).isPro()
                    view?.evaluateJavascript("setLicenseStatus($isPro);", null)
                    renderWebToCarSurface()
                }
            }
            loadUrl("file:///android_asset/dashboard.html")
        }
    }

    inner class AndroidAppBridge {
        @JavascriptInterface
        fun launchExternalApp(packageName: String, appName: String) {
            uiHandler.post {
                try {
                    val launchIntent: Intent? = carContext.packageManager.getLaunchIntentForPackage(packageName)
                    if (launchIntent != null) {
                        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        carContext.startActivity(launchIntent)
                    } else {
                        Toast.makeText(carContext, "$appName tidak dipasang di telefon.", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(carContext, "Gagal membuka $appName", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun setupSurfaceCallback() {
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(object : SurfaceCallback {
            override fun onSurfaceAvailable(container: SurfaceContainer) {
                surfaceContainer = container
                renderWebToCarSurface()
                uiHandler.post(frameRefreshRunnable)
            }

            override fun onSurfaceDestroyed(container: SurfaceContainer) {
                surfaceContainer = null
                uiHandler.removeCallbacks(frameRefreshRunnable)
            }

            override fun onClick(x: Float, y: Float) {
                dispatchTouchToWebView(x, y)
            }

            override fun onScroll(distanceX: Float, distanceY: Float) {
                webView?.scrollBy(distanceX.toInt(), distanceY.toInt())
                renderWebToCarSurface()
            }
        })
    }

    private fun dispatchTouchToWebView(x: Float, y: Float) {
        val wv = webView ?: return
        val downTime = SystemClock.uptimeMillis()
        val downEvent = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, y, 0)
        val upEvent = MotionEvent.obtain(downTime, downTime + 50, MotionEvent.ACTION_UP, x, y, 0)
        wv.dispatchTouchEvent(downEvent)
        wv.dispatchTouchEvent(upEvent)
        downEvent.recycle()
        upEvent.recycle()
        uiHandler.postDelayed({ renderWebToCarSurface() }, 120L)
    }

    private fun renderWebToCarSurface() {
        val container = surfaceContainer ?: return
        val surface = container.surface ?: return
        val wv = webView ?: return

        if (container.width > 0 && container.height > 0 && surface.isValid) {
            wv.measure(
                View.MeasureSpec.makeMeasureSpec(container.width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(container.height, View.MeasureSpec.EXACTLY)
            )
            wv.layout(0, 0, container.width, container.height)
            try {
                val canvas: Canvas = surface.lockCanvas(null)
                wv.draw(canvas)
                surface.unlockCanvasAndPost(canvas)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun startGpsTracking() {
        if (ActivityCompat.checkSelfPermission(carContext, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) return

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L).build()
        fusedLocationClient.requestLocationUpdates(request, object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val speedKmh = ((result.lastLocation?.speed ?: 0f) * 3.6).toInt()
                webView?.evaluateJavascript("updateSpeedFromAndroid($speedKmh);", null)
                renderWebToCarSurface()
            }
        }, Looper.getMainLooper())
    }

    override fun onGetTemplate(): Template {
        return NavigationTemplate.Builder()
            .setMapActionStrip(
                ActionStrip.Builder()
                    .addAction(
                        Action.Builder()
                            .setTitle("Muat Semula")
                            .setOnClickListener {
                                webView?.reload()
                                renderWebToCarSurface()
                            }
                            .build()
                    )
                    .build()
            )
            .build()
    }
}
