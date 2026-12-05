package dev.frost819.newbv.app

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import dagger.hilt.android.AndroidEntryPoint
import dev.frost819.newbv.BuildConfig
import dev.frost819.newbv.app.ui.component.dialog.UpdateDialog
import dev.frost819.newbv.app.ui.navigation.AppNavHost
import dev.frost819.newbv.app.ui.navigation.HomeRoute
import dev.frost819.newbv.app.util.AppUpdater
import dev.frost819.newbv.app.util.ChineseScript
import dev.frost819.newbv.app.util.LocalAppLanguage
import dev.frost819.newbv.core.interaction.InteractionTracker
import dev.frost819.newbv.core.interaction.LocalInteractionTracker
import dev.frost819.newbv.core.log.Loggers
import dev.frost819.newbv.core.theme.BVTheme
import dev.frost819.newbv.core.theme.SystemBarsEffect
import dev.frost819.newbv.data.datastore.AppLanguage
import dev.frost819.newbv.data.datastore.Prefs
import javax.inject.Inject
import kotlinx.coroutines.delay

/**
 * 主 Activity（单 Activity 架构）。
 *
 * 职责：
 * - SplashScreen 显示
 * - 交互模式追踪（触屏/遥控器）
 * - Navigation 宿主（[AppNavHost]）
 * - 介面語言（繁／簡）+ density 从 Prefs 实时读取（只提供深色主題）
 *
 * 所有页面通过 Navigation-Compose 导航，不启动新 Activity。
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val logger = Loggers.get("MainActivity")

    @Inject
    lateinit var interactionTracker: InteractionTracker

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        setContent {
            val appLanguageFlow = androidx.compose.runtime.remember { Prefs.appLanguageFlow }
            val appLanguage by appLanguageFlow.collectAsState(initial = Prefs.appLanguage)
            val density by Prefs.densityFlow.collectAsState(initial = 2.0f)

            ChineseScript.simplified = appLanguage == AppLanguage.Simplified

            BVTheme(density = density) {
                SystemBarsEffect()
                CompositionLocalProvider(
                    LocalInteractionTracker provides interactionTracker,
                    LocalAppLanguage provides appLanguage,
                ) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        AppNavHost(startDestination = HomeRoute)
                    }
                    // 每日第一次開 app：等首頁出咗先喺背景檢查更新，有新版本先彈窗
                    var update by remember { mutableStateOf<AppUpdater.Result.Available?>(null) }
                    LaunchedEffect(Unit) {
                        delay(3_000)
                        update = AppUpdater.checkDaily(applicationContext, BuildConfig.VERSION_NAME)
                    }
                    update?.let { UpdateDialog(update = it, onDismiss = { update = null }) }
                }
            }
        }
        // 全屏 Surface 已经铺满背景；窗口自己的黑底完全被盖住，却仍要每帧填一次全屏
        window.setBackgroundDrawable(null)
        // 只开着按键类辅助功能服务（如 Glass Pro Launcher 的主页键）时，免去 Compose 每帧的语义树处理
        window.decorView.post { dev.frost819.newbv.app.util.ComposeA11yGate.install(window.decorView) }
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        interactionTracker.onTouch()
        return super.onTouchEvent(event)
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            interactionTracker.onDpadKey()
            logger.info { "[INPUT] keyDown keyCode=${KeyEvent.keyCodeToString(event.keyCode)}" }
        }
        return super.dispatchKeyEvent(event)
    }
}
