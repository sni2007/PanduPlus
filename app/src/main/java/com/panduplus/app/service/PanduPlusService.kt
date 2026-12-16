package com.panduplus.app.service

import android.app.Presentation
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.Display
import android.view.MotionEvent
import androidx.car.app.*
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.Template
import androidx.car.app.navigation.NavigationManager
import androidx.car.app.navigation.NavigationManagerCallback
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.compose.runtime.*
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.*
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.panduplus.app.data.*
import com.panduplus.app.ui.MinimalDashboardScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class PanduPlusService : CarAppService() {
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    override fun onCreateSession(): Session = PanduPlusSession()
}

class PanduPlusSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen = PanduPlusCarScreen(carContext)
}

class PanduPlusCarScreen(carContext: CarContext) : Screen(carContext) {
    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: CarComposePresentation? = null
    private val prefs = LayoutPreferences(carContext)
    private val licenseMgr = LicenseManager(carContext)
    private val telemetry = LiveTelemetryManager(carContext)
    private val externalRepo = ExternalDataRepository()

    init {
        val navManager = carContext.getCarService(NavigationManager::class.java)
        navManager.setNavigationManagerCallback(object : NavigationManagerCallback {})

        carContext.getCarService(AppManager::class.java).setSurfaceCallback(object : SurfaceCallback {
            override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
                val surface = surfaceContainer.surface ?: return
                val dm = carContext.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
                virtualDisplay = dm.createVirtualDisplay(
                    "PanduPlusDisplay",
                    surfaceContainer.width,
                    surfaceContainer.height,
                    surfaceContainer.dpi,
                    surface,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION
                )

                virtualDisplay?.display?.let { display ->
                    presentation = CarComposePresentation(
                        context = carContext,
                        display = display,
                        prefs = prefs,
                        licenseMgr = licenseMgr,
                        telemetry = telemetry,
                        externalRepo = externalRepo
                    ) { geoUri ->
                        val mapIntent = Intent(CarContext.ACTION_NAVIGATE, Uri.parse(geoUri))
                        runCatching { carContext.startCarApp(mapIntent) }
                    }
                    presentation?.show()
                }
            }

            override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
                presentation?.dismiss()
                presentation = null
                virtualDisplay?.release()
                virtualDisplay = null
            }

            override fun onClick(x: Float, y: Float) {
                presentation?.dispatchTouch(x, y)
            }
        })
    }

    override fun onGetTemplate(): Template {
        return NavigationTemplate.Builder()
            .setMapActionStrip(
                ActionStrip.Builder()
                    .addAction(Action.Builder().setTitle("PanduPlus").build())
                    .build()
            )
            .build()
    }
}

private class CarComposePresentation(
    context: Context,
    display: Display,
    private val prefs: LayoutPreferences,
    private val licenseMgr: LicenseManager,
    private val telemetry: LiveTelemetryManager,
    private val externalRepo: ExternalDataRepository,
    private val onNavigate: (String) -> Unit
) : Presentation(context, display), LifecycleOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private var rootComposeView: ComposeView? = null

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedStateRegistryController.performRestore(savedInstanceState)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        rootComposeView = ComposeView(context).apply {
            setViewTreeLifecycleOwner(this@CarComposePresentation)
            setViewTreeSavedStateRegistryOwner(this@CarComposePresentation)
            setContent {
                val settings by prefs.settingsFlow.collectAsState(initial = UserSettings())
                val license by licenseMgr.licenseFlow.collectAsState(initial = LicenseInfo())
                val reading by telemetry.telemetryFlow().collectAsState(initial = TelemetryReading())
                var liveData by remember { mutableStateOf(ExternalLiveData()) }
                var timeNow by remember { mutableStateOf(telemetry.formattedTimeNow()) }
                val scope = rememberCoroutineScope()

                LaunchedEffect(Unit) {
                    liveData = externalRepo.fetchAllLiveData(reading.lat, reading.lon)
                    while (true) {
                        timeNow = telemetry.formattedTimeNow()
                        delay(15_000L)
                    }
                }

                val isPro = license.tier == UserTier.PRO
                val uiState = DashboardState(
                    speedKmh = reading.speedKmh,
                    isMoving = reading.speedKmh > 5,
                    currentTime = timeNow,
                    nextPrayer = liveData.nextPrayerText,
                    weatherTemp = liveData.weatherTempText,
                    fuelMainText = liveData.fuelSummaryText,
                    fuelSubText = liveData.fuelSubText,
                    passengerMode = settings.passengerMode && isPro,
                    isProUser = isPro,
                    activeSideWidget = settings.sideWidget
                )

                MinimalDashboardScreen(
                    state = uiState,
                    onNavigateQuery = onNavigate,
                    onCycleSideWidget = {
                        val next = when (settings.sideWidget) {
                            SideWidgetType.SPEED_WEATHER -> SideWidgetType.FUEL_PRICE
                            SideWidgetType.FUEL_PRICE -> SideWidgetType.EV_CHARGER
                            SideWidgetType.EV_CHARGER -> SideWidgetType.SPEED_WEATHER
                        }
                        scope.launch { prefs.setSideWidget(next) }
                    }
                )
            }
        }
        setContentView(rootComposeView!!)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun dispatchTouch(x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        val downEvent = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0)
        val upEvent = MotionEvent.obtain(now, now + 50, MotionEvent.ACTION_UP, x, y, 0)
        rootComposeView?.dispatchTouchEvent(downEvent)
        rootComposeView?.dispatchTouchEvent(upEvent)
        downEvent.recycle()
        upEvent.recycle()
    }

    override fun dismiss() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        super.dismiss()
    }
}
