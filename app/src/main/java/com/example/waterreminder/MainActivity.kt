package com.example.waterreminder

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.waterreminder.data.UserPrefs
import com.example.waterreminder.data.WaterRecordRepository
import com.example.waterreminder.data.remote.UpdateDownloadCoordinator
import com.example.waterreminder.notification.AlarmManagerHelper
import com.example.waterreminder.ui.BayScreen
import com.example.waterreminder.ui.HistoryScreen
import com.example.waterreminder.ui.OnboardingScreen
import com.example.waterreminder.ui.SettingsScreen
import com.example.waterreminder.ui.UpdateHost
import com.example.waterreminder.ui.WaterReminderScreen
import com.example.waterreminder.ui.theme.LocalOptions
import com.example.waterreminder.ui.theme.WaterReminderTheme
import com.example.waterreminder.widget.WaterWidgetUpdater
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onResume() {
        super.onResume()
        AlarmManagerHelper(applicationContext).restoreAlarmIfNeeded()
        UpdateDownloadCoordinator.resume(applicationContext)
        lifecycleScope.launch { WaterWidgetUpdater.refresh(applicationContext) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Android 15+ 强制全面屏（targetSdk 35+ 系统忽略 opt-out），
        // 统一在所有版本开启 edge-to-edge，由界面自行避让系统栏
        enableEdgeToEdge()

        setContent {
            val options by remember { UserPrefs.observe(applicationContext, UserPrefs::options) }
                .collectAsStateWithLifecycle(initialValue = remember { UserPrefs.options(applicationContext) })
            val dark = when (options.theme) {
                1 -> false
                2 -> true
                else -> isSystemInDarkTheme()
            }
            SideEffect {
                val controller = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
            CompositionLocalProvider(LocalOptions provides options) {
                WaterReminderTheme(darkTheme = dark, dynamicColor = options.dynamicColor) {
                    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        UpdateHost(this@MainActivity) { check -> AppNavigation(check) }
                    }
                }
            }
        }
    }
}

@Composable
fun AppNavigation(onCheckUpdate: () -> Unit) {
    val navController = rememberNavController()
    val duration = if (LocalOptions.current.motion) 210 else 0
    val context = LocalContext.current
    // 首启门控要查一次库；各屏的业务操作经各自的 ViewModel（repository 单一出口）
    val recordRepository = remember { WaterRecordRepository.from(context) }

    // 首启门控：仅在「无任何记录且未完成引导」时进引导——老用户升级后不受影响
    //（Hidroly 的数据驱动判定式）；判定需异步查库，查清前给最小加载态
    var startDestination by remember {
        mutableStateOf(if (UserPrefs.isOnboardingCompleted(context)) "home" else null)
    }
    var retry by remember { mutableIntStateOf(0) }
    var readFailed by remember(retry) { mutableStateOf(false) }
    LaunchedEffect(retry) {
        if (startDestination == null) {
            try {
                startDestination = if (recordRepository.hasRecords()) "home" else "onboarding"
            } catch (e: android.database.sqlite.SQLiteException) {
                readFailed = true
            }
        }
    }
    val start = startDestination
    if (start == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            if (readFailed) TextButton(onClick = { retry++ }) { Text("记录读取失败，点按重试") }
            else CircularProgressIndicator()
        }
        return
    }

    NavHost(
        navController = navController,
        startDestination = start,
        enterTransition = {
            slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(duration))
        },
        exitTransition = {
            slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(duration))
        },
        popEnterTransition = {
            slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(duration))
        },
        popExitTransition = {
            slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(duration))
        }
    ) {
        composable("onboarding") {
            OnboardingScreen(
                onComplete = {
                    if (navController.previousBackStackEntry != null) {
                        navController.popBackStack()
                    } else navController.navigate("home") {
                        popUpTo("onboarding") { inclusive = true }
                        launchSingleTop = true
                    }
                }
            )
        }
        composable("home") {
            WaterReminderScreen(
                onHistoryClick = { navController.navigate("history") },
                onCheckUpdate = onCheckUpdate,
                onRerunOnboarding = { navController.navigate("onboarding") },
                onSettings = { navController.navigate("settings") },
                onBay = { navController.navigate("bay") }
            )
        }
        composable("settings") {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onCheckUpdate = onCheckUpdate,
                onProfile = { navController.navigate("onboarding") },
                onHistory = { navController.navigate("history") }
            )
        }
        composable("bay") { BayScreen { navController.popBackStack() } }
        composable("history") {
            HistoryScreen(
                onBack = { navController.popBackStack() }
            )
        }
    }
}
