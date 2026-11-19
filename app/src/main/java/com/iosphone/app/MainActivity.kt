package com.iosphone.app

import android.content.Intent
import android.content.Context
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import com.iosphone.app.data.AppData
import com.iosphone.app.data.AppSettings
import com.iosphone.app.telecom.Transitions
import com.iosphone.app.util.LocaleHelper
import com.iosphone.app.ui.common.LocalBlurTarget
import com.iosphone.app.ui.common.Route
import com.iosphone.app.ui.common.SimPickerHost
import com.iosphone.app.ui.shell.PhoneChrome
import com.iosphone.app.ui.shell.PhoneContent
import com.iosphone.app.ui.shell.ShellViewModel
import com.iosphone.app.ui.theme.IosTheme
import eightbitlab.com.blurview.BlurTarget

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    private val vm: ShellViewModel by viewModels()
    private var dialNumber by mutableStateOf<String?>(null)

    private val splashGate = com.iosuite.core.SplashGate()

    override fun onCreate(savedInstanceState: Bundle?) {
        AppSettings.init(this)
        splashGate.install(this)
        super.onCreate(savedInstanceState)
        com.iosuite.core.WindowBg.apply(this, AppSettings.appearance)
        Transitions.install(this)
        com.iosphone.app.util.SmoothDisplay.apply(this)
        com.iosuite.core.Jank.attach(this, "Phone")
        AppData.warm(this)
        if (BuildConfig.BENCH) runBenchHooks()
        lifecycleScope.launch {
            snapshotFlow { AppData.shared.loaded }.first { it }
            splashGate.release()
        }
        vm.nav.onEmpty = { finish() }
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        dialNumber = numberFrom(intent)
        if (dialNumber != null) showKeypad()
        if (savedInstanceState == null) {
            routeFrom(intent)
            if (intent?.action == ACTION_CALL_INFO) com.iosuite.core.HeroHost.accept(intent)
        }

        val root = FrameLayout(this)
        val target = BlurTarget(this)
        val content = ComposeView(this).apply {
            setContent {
                IosTheme(syncSystemBars = true) {
                    PhoneContent(vm, dialNumber)
                    com.iosuite.core.ReportFullyDrawnWhen(AppData.shared.loaded)
                }
            }
        }
        target.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(target, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val chrome = ComposeView(this).apply {
            setContent {
                IosTheme(syncSystemBars = true) {
                    CompositionLocalProvider(LocalBlurTarget provides target) { PhoneChrome(vm) }
                }
            }
        }
        root.addView(
            chrome,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM),
        )
        val overlay = ComposeView(this).apply {
            setContent {
                IosTheme(syncSystemBars = true) {
                    CompositionLocalProvider(LocalBlurTarget provides target) { SimPickerHost() }
                    HeroLayer()
                }
            }
        }
        root.addView(
            overlay,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        setContentView(root)
    }

    override fun onStop() {
        vm.nav.returnOnEmpty = false
        com.iosuite.core.WindowBg.persistSplash(this, AppSettings.appearance)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        com.iosuite.core.ContactCache.get(this).syncAsync()
    }

    /** Macrobenchmark only (benchmark build type): seeded lists, and a programmatic hop to the Contacts app. */
    private fun runBenchHooks() {
        val items = intent.getIntExtra("bench_items", 0)
        if (items > 0) AppData.shared.seedBenchmark(items)
        if (intent.getStringExtra("bench_action") == "open_peer") {
            lifecycleScope.launch {
                kotlinx.coroutines.delay(900)
                com.iosphone.app.telecom.ContactsLink.create(
                    this@MainActivity, "5550100",
                    com.iosuite.core.Hero("Benchmark", null, com.iosuite.core.HeroRect(60, 320, 160, 160), null)
                )
            }
        }
    }

    override fun onDestroy() {
        vm.nav.onEmpty = null
        super.onDestroy()
    }

    override fun finish() {
        super.finish()
        Transitions.finished(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dialNumber = numberFrom(intent)
        if (dialNumber != null) showKeypad()
        routeFrom(intent)
        if (intent.action == ACTION_CALL_INFO) com.iosuite.core.HeroHost.accept(intent)
    }

    /** Deep links from the Contacts app: the call history / block screen of a number. */
    private fun routeFrom(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_VIEW -> if (intent.type == CALLS_TYPE) {
                vm.tab = 0
                vm.searching = false
                vm.query = ""
                vm.nav.stack.clear()
                val filter = intent.getIntExtra(com.iosphone.app.telecom.MissedCalls.EXTRA_FILTER, -1)
                if (filter >= 0) AppData.shared.pendingFilter = filter
            }
            Intent.ACTION_CALL_BUTTON -> showKeypad()
            ACTION_CALL_INFO -> {
                val number = intent.getStringExtra(EXTRA_NUMBER)?.takeIf { it.isNotBlank() } ?: return
                vm.nav.stack.clear()
                vm.nav.returnOnEmpty = intent.getBooleanExtra(Transitions.EXTRA_RETURN, false)
                vm.nav.push(Route.CallInfo(number))
            }
        }
    }

    private fun showKeypad() {
        vm.tab = 2
        vm.searching = false
        vm.query = ""
    }

    private fun numberFrom(intent: Intent?): String? {
        val uri = intent?.data ?: return null
        if (uri.scheme != "tel") return null
        return uri.schemeSpecificPart?.takeIf { it.isNotBlank() }
    }

    companion object {
        const val CALLS_TYPE = "vnd.android.cursor.dir/calls"
        const val ACTION_CALL_INFO = "com.iosphone.app.action.CALL_INFO"
        const val EXTRA_CONTACT_ID = "contact_id"
        const val EXTRA_NUMBER = "number"
    }
}

@androidx.compose.runtime.Composable
private fun HeroLayer() {
    val hero = com.iosuite.core.HeroHost.landing?.hero
    com.iosuite.core.HeroHost.Overlay(
        avatar = { sz -> com.iosphone.app.ui.common.Avatar(hero?.name.orEmpty(), hero?.photo, sz) },
    )
}
