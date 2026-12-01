package com.fengfeng.notebook

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.core.view.WindowInsetsControllerCompat
import com.fengfeng.notebook.R
import com.fengfeng.notebook.ui.MainScreen
import com.fengfeng.notebook.ui.theme.FengfengTheme
import dagger.hilt.android.AndroidEntryPoint

/**
 * 单 Activity。
 *
 * 飞书 OAuth 回调走本机回环 HTTP（见 auth/LoopbackServer），
 * 不依赖 Activity 的 Intent 回调，因此这里不需要 onActivityResult。
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // edge-to-edge 下系统栏是透明的，真正露出来的是根布局背景色
        WindowInsetsControllerCompat(window, window.decorView)
            .isAppearanceLightStatusBars = false

        setContent {
            FengfengTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = colorResource(R.color.status_bar),
                ) {
                    MainScreen()
                }
            }
        }
    }
}
