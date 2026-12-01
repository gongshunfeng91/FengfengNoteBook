package com.fengfeng.notebook.ui

import android.Manifest
import android.os.Build
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.fengfeng.notebook.R
import com.fengfeng.notebook.data.config.ConfigRepository
import com.fengfeng.notebook.ui.birthday.BirthdayScreen
import com.fengfeng.notebook.ui.common.PermissionHelper
import com.fengfeng.notebook.ui.exercise.ExerciseScreen
import com.fengfeng.notebook.ui.fishing.FishingScreen
import com.fengfeng.notebook.ui.guide.GuideScreen
import com.fengfeng.notebook.ui.home.HomeScreen
import com.fengfeng.notebook.ui.ledger.LedgerScreen
import com.fengfeng.notebook.ui.notification.NotificationScreen
import com.fengfeng.notebook.ui.profile.ProfileScreen
import com.fengfeng.notebook.ui.social.SocialScreen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private data class Tab(
    val route: String,
    val label: String,
    val offIcon: Int,
    val onIcon: Int,
)

private val TABS = listOf(
    Tab("home", "首页", R.drawable.ic_menu_home_off, R.drawable.ic_menu_home_on),
    Tab("ledger", "记账", R.drawable.ic_menu_ledger_off, R.drawable.ic_menu_ledger_on),
    Tab(
        "exercise", "运动",
        R.drawable.ic_menu_exercise_off, R.drawable.ic_menu_exercise_on,
    ),
    Tab("social", "人情", R.drawable.ic_menu_social_off, R.drawable.ic_menu_social_on),
    Tab("fishing", "钓鱼", R.drawable.ic_menu_fishing_off, R.drawable.ic_menu_fishing_on),
    Tab(
        "birthday", "生日",
        R.drawable.ic_menu_birthday_off, R.drawable.ic_menu_birthday_on,
    ),
)

/**
 * 应用入口：配置没走完向导就停在 [GuideScreen]。
 *
 * 用 when 保持两个分支在同层级（同级组合结构稳定，避免 launcher 被销毁）。
 */
@Composable
fun MainScreen() {
    val appState: AppStateViewModel = hiltViewModel()
    val ready by appState.isReady.collectAsState()
    val defaultStatusBarColor = colorResource(R.color.status_bar).toArgb()
    var statusBarColor by remember { mutableIntStateOf(defaultStatusBarColor) }

    Box(modifier = Modifier.fillMaxSize()) {
        when (ready) {
            null -> AppLoading()
            false -> GuideScreen(onFinish = { appState.completeOnboarding() })
            true -> MainTabs(
                appState = appState,
                onStatusBarColor = { statusBarColor = it },
                defaultStatusBarColor = defaultStatusBarColor,
            )
        }

        // 最顶层状态栏遮罩：edge-to-edge 下盖住透明系统栏区域
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(androidx.compose.ui.graphics.Color(statusBarColor)),
        )
    }
}

@Composable
private fun AppLoading() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(Modifier.height(12.dp))
            Text("正在加载…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MainTabs(
    appState: AppStateViewModel,
    onStatusBarColor: (Int) -> Unit,
    defaultStatusBarColor: Int,
) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    LaunchedEffect(currentRoute) {
        if (currentRoute != "ledger") onStatusBarColor(defaultStatusBarColor)
    }

    RequestPermissionsOnce(appState)

    Scaffold(
        // 页面自己的 Scaffold 会处理状态栏 inset，这里不再重复留白
        contentWindowInsets = WindowInsets(0.dp),
        bottomBar = {
            if (currentRoute != "profile" && currentRoute != "notifications") {
                NavigationBar {
                    TABS.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                Log.d("MainNav", "tab=${tab.route} current=$currentRoute")
                                if (currentRoute != tab.route) {
                                    nav.navigate(tab.route) {
                                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = {
                                Icon(
                                    painter = painterResource(
                                        if (currentRoute == tab.route) tab.onIcon else tab.offIcon,
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    tint = Color.Unspecified,
                                )
                            },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            NavHost(navController = nav, startDestination = "home") {
                composable("home") {
                    HomeScreen(
                        onOpenProfile = { nav.navigate("profile") },
                        onOpenNotifications = { nav.navigate("notifications") },
                        onOpenVoiceTarget = { route ->
                            Log.d("MainNav", "voice target=$route current=$currentRoute")
                            nav.navigate(route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                }
                composable("ledger") {
                    LedgerScreen(onStatusBarColor = onStatusBarColor)
                }
                composable("exercise") { ExerciseScreen() }
                composable("social") {
                    SocialScreen(onStatusBarColor = onStatusBarColor)
                }
                composable("fishing") { FishingScreen() }
                composable("birthday") { BirthdayScreen() }
                composable("profile") { ProfileScreen(onBack = { nav.popBackStack() }) }
                composable("notifications") {
                    NotificationScreen(onBack = { nav.popBackStack() })
                }
            }
        }
    }
}

/**
 * 进入主界面后依次引导：通知权限 → 关闭电池优化。
 *
 * 两者都只问一次；之后想补可以走「我的」和系统设置。
 */
@Composable
private fun RequestPermissionsOnce(appState: AppStateViewModel) {
    val context = LocalContext.current
    val notifyAsked by appState.notifyAsked.collectAsState()
    val batteryAsked by appState.batteryGuideAsked.collectAsState()

    var notificationStepDone by remember { mutableStateOf(false) }
    var showBatteryGuide by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        notificationStepDone = true
    }

    LaunchedEffect(notifyAsked) {
        if (notifyAsked) return@LaunchedEffect

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            PermissionHelper.hasNotification(context)
        ) {
            appState.markNotifyAsked()
            notificationStepDone = true
            return@LaunchedEffect
        }

        appState.markNotifyAsked()
        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    LaunchedEffect(notificationStepDone, batteryAsked) {
        if (!notificationStepDone) return@LaunchedEffect
        if (batteryAsked) return@LaunchedEffect
        if (!PermissionHelper.isBatteryOptimized(context)) return@LaunchedEffect

        appState.markBatteryGuideAsked()
        showBatteryGuide = true
    }

    if (showBatteryGuide) {
        AlertDialog(
            onDismissRequest = { showBatteryGuide = false },
            title = { Text("让同步在后台稳定运行") },
            text = {
                Text(
                    "系统会在息屏后限制后台任务，可能导致同步被延迟。\n\n" +
                        "建议允许「锋锋记事簿」不受电池优化限制；" +
                        "小米手机若看不到这个开关，可在「应用信息 → 省电策略」里选「无限制」。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showBatteryGuide = false
                    PermissionHelper.requestIgnoreBatteryOptimizations(context)
                }) { Text("去设置") }
            },
            dismissButton = {
                TextButton(onClick = { showBatteryGuide = false }) { Text("稍后") }
            },
        )
    }
}

@HiltViewModel
class AppStateViewModel @Inject constructor(
    private val config: ConfigRepository,
) : ViewModel() {

    // null 表示配置还没读出来，先显示加载中，避免闪一下配置向导
    val isReady: StateFlow<Boolean?> = config.onboardingCompleted
        .map<Boolean, Boolean?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun completeOnboarding() {
        viewModelScope.launch { config.markOnboardingCompleted() }
    }

    // 初值 true：DataStore 还没读出来时不要抢先弹窗
    val notifyAsked: StateFlow<Boolean> = config.notifyAsked
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val batteryGuideAsked: StateFlow<Boolean> = config.batteryGuideAsked
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun markNotifyAsked() {
        viewModelScope.launch { config.markNotifyAsked() }
    }

    fun markBatteryGuideAsked() {
        viewModelScope.launch { config.markBatteryGuideAsked() }
    }
}
