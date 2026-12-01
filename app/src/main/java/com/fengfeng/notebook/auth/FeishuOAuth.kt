package com.fengfeng.notebook.auth

import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import com.fengfeng.notebook.data.config.ConfigRepository
import com.fengfeng.notebook.network.FeishuApi
import com.fengfeng.notebook.network.dto.OAuthTokenRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 飞书 OAuth 登录。
 *
 * 关键设计：**user_access_token 只用一次就丢**。
 * 我们只需要 open_id 和姓名，拿到后立刻丢弃 token，因此：
 *  - 不需要 refresh_token（也就不需要 offline_access）
 *  - 不需要处理 2 小时过期
 *  - 不需要 Mutex 串行刷新
 *
 * 这消灭了 v2.0 方案里一堆坑。
 */
@Singleton
class FeishuOAuth @Inject constructor(
    private val api: FeishuApi,
    private val config: ConfigRepository,
) {

    companion object {
        /**
         * 回调地址用本机回环 HTTP，而不是自定义 scheme。
         *
         * 原因：飞书后台的「重定向 URL」只接受 http/https，
         * `myapp://oauth/callback` 这种自定义 scheme 会被判定不合法、保存不了。
         *
         * 见 [LoopbackServer] 的说明。
         */
        val REDIRECT_URI: String get() = LoopbackServer.registeredRedirectUri

        private const val AUTHORIZE_URL = "https://accounts.feishu.cn/open-apis/authen/v1/authorize"

        /** 飞书 Applink：在飞书客户端内打开指定网页 */
        private const val APPLINK_BASE = "https://applink.feishu.cn/client/web_url/open"

        /** 登录态临时存放（真实值只活在内存里） */
        @Volatile
        var pendingState: String? = null

        @Volatile
        var pendingVerifier: String? = null
    }

    /** 实际发起授权时使用的 redirect_uri（含随机端口） */
    @Volatile
    private var activeRedirectUri: String? = null

    /**
     * 构造授权 URL 并用 Custom Tabs 打开。
     *
     * 会先启动本地回环服务接收回调。
     *
     * @param activity 必须是 Activity context（CustomTabs 需要）
     * @param onResult 收到回调时触发
     * @throws IllegalStateException 未配置 App ID
     */
    fun launch(
        activity: android.app.Activity,
        onResult: (LoopbackResult) -> Unit,
    ) {
        val appId = kotlinx.coroutines.runBlocking { config.appIdNow() }
        if (appId.isBlank()) {
            throw IllegalStateException("请先填写飞书应用 App ID")
        }

        val verifier = generateCodeVerifier()
        val challenge = codeChallenge(verifier)
        val state = randomString(16)

        pendingVerifier = verifier
        pendingState = state

        // 启动回环服务（固定端口，与后台登记的一致）
        val serverResult = LoopbackServer.start { result ->
            onResult(result)
        }

        val port = when (serverResult) {
            is LoopbackServer.Result.Failure ->
                throw IllegalStateException(serverResult.message)
            is LoopbackServer.Result.Started -> serverResult.port
        }

        // ⚠️ redirect_uri 必须与飞书后台登记的字符串**完全一致**（含端口），
        //    否则飞书会报 20029 redirect_uri 请求不合法。
        //
        //    这里优先用后台登记的那个固定地址；
        //    若端口被占用而退到了备用端口，则用实际端口（此时后台需要补登记该地址）。
        val redirectUri = if (port == LoopbackServer.PREFERRED_PORT) {
            LoopbackServer.registeredRedirectUri
        } else {
            "http://127.0.0.1:$port${LoopbackServer.CALLBACK_PATH}"
        }
        activeRedirectUri = redirectUri

        // 我们只需要 open_id 和姓名。不申请 offline_access，
        // 因为 user token 用完即弃，不需要 refresh_token。
        val authorizeUrl = Uri.parse(AUTHORIZE_URL).buildUpon()
            .appendQueryParameter("client_id", appId)
            .appendQueryParameter("redirect_uri", redirectUri)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("state", state)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("scope", "contact:user.base:readonly")
            .build()

        // ── 优先尝试直接拉起飞书客户端 ──
        //
        // 飞书提供了 Applink：把授权地址 URL 编码后包在
        //   https://applink.feishu.cn/client/web_url/open?url={授权地址}
        // 里，如果手机上装了飞书，会直接在飞书内打开授权页。
        //
        // ⚠️ 注意编码层级：
        //    authorizeUrl 内部的 redirect_uri 参数**已经被 encode 过一次**，
        //    塞进 applink 的 url 参数时不允许再做一次编码 ——
        //    否则飞书拿到的 redirect_uri 会变成双重编码，
        //    与后台登记值不匹配，换 token 时直接 400。
        //    这里用 Uri.Builder 正确做「单层编码」，
        //    并在失败时回退到原始 authorizeUrl（浏览器打开）。
        val applink = Uri.parse(APPLINK_BASE).buildUpon()
            .appendQueryParameter("url", authorizeUrl.toString())
            .build()

        val opened = launchInFeishuApp(activity, applink)
        if (!opened) {
            // 拉不起飞书客户端，退回浏览器直接打开授权页
            CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
                .launchUrl(activity, authorizeUrl)
        }
    }

    /**
     * 尝试用飞书 Applink 直接拉开飞书客户端。
     *
     * @return true 表示成功交给了某个能处理 applink 的应用
     */
    private fun launchInFeishuApp(activity: android.app.Activity, applink: Uri): Boolean {
        return try {
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, applink).apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            // 检查是否有应用（飞书）能处理
            val canHandle = activity.packageManager
                .queryIntentActivities(intent, 0)
                .isNotEmpty()
            if (canHandle) {
                activity.startActivity(intent)
                true
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
    }

    /**
     * 处理 OAuth 回调。
     *
     * @param mobile 用户填的手机号；为空时尝试用飞书返回的手机号
     * @return 登录结果（open_id + 姓名 + 手机号）
     * @throws OAuthException 失败时给出可读原因
     */
    suspend fun handleCallback(
        code: String,
        state: String?,
        mobile: String,
    ): LoginResult = withContext(Dispatchers.IO) {
        val expectedState = pendingState
        if (expectedState != null && state != expectedState) {
            throw OAuthException("登录已过期或被篡改，请重试")
        }

        val verifier = pendingVerifier ?: throw OAuthException("登录会话已失效，请重试")
        val appId = config.appIdNow()
        val appSecret = config.appSecretNow()

        if (appId.isBlank() || appSecret.isBlank()) {
            throw OAuthException("请先配置 App ID 与 App Secret")
        }

        val resp = try {
            api.oauthToken(
                OAuthTokenRequest(
                    // ★ 必须显式传，不能依赖默认值（见 DTO 里的说明）
                    grantType = "authorization_code",
                    clientId = appId,
                    clientSecret = appSecret,
                    code = code,
                    // ★ 必须与发起授权时用的 redirect_uri 完全一致，
                    //   否则飞书会报 redirect_uri 不匹配。
                    redirectUri = activeRedirectUri ?: REDIRECT_URI,
                    codeVerifier = verifier,
                )
            )
        } catch (e: retrofit2.HttpException) {
            // ★ 关键：Retrofit 抛的 HttpException 里带着飞书返回的原始 JSON，
            //   只取 e.message 会得到空洞的「HTTP 400」，完全无法定位问题。
            val body = try {
                e.response()?.errorBody()?.string()
            } catch (_: Exception) {
                null
            }
            throw OAuthException(
                buildString {
                    append("换取访问令牌失败（HTTP ${e.code()}）")
                    if (!body.isNullOrBlank()) {
                        append("\n\n飞书返回：\n")
                        append(body.take(500))
                    }
                    append("\n\n本次使用的 redirect_uri：\n")
                    append(activeRedirectUri ?: REDIRECT_URI)
                    append("\n\n请确认飞书后台「安全设置 → 重定向 URL」里有完全相同的这一条。")
                }
            )
        } catch (e: Exception) {
            throw OAuthException("换取访问令牌失败：${e.message}")
        }

        // ★ v2 接口的 token 在**顶层**，不是 data 里（见 DTO 注释）
        val accessToken = resp.accessToken
        if (accessToken.isBlank()) {
            val detail = resp.errorDescription
                .ifBlank { resp.error }
                .ifBlank { resp.msg }
                .ifBlank { "code=${resp.code}，未返回 access_token" }
            throw OAuthException("登录失败：$detail")
        }

        val info = try {
            api.userInfo("Bearer $accessToken")
        } catch (e: Exception) {
            throw OAuthException("获取用户信息失败：${e.message}")
        }

        val data = info.data
        if (data == null || data.openId.isBlank()) {
            throw OAuthException("未能获取 open_id，请检查应用权限配置")
        }

        // ★ 这里之后 access_token 被丢弃，不落盘
        val result = LoginResult(
            openId = data.openId,
            name = data.name.ifBlank { data.enName },
            avatarUrl = data.avatarUrl,
            // 飞书返回的手机号（可能为空：未开权限 或 用户未允许）
            mobile = data.mobile,
        )

        // 手机号优先级：飞书返回 > 用户手填
        val finalMobile = result.mobile.ifBlank { mobile }

        if (finalMobile.isBlank()) {
            // 都拿不到 → 抛出特殊异常，让 UI 弹「补充手机号」
            // 此时授权已成功，只需补一个手机号即可完成登录
            throw MissingMobileException(
                PendingLogin(
                    openId = result.openId,
                    name = result.name,
                    avatarUrl = result.avatarUrl,
                )
            )
        }

        config.saveFeishuLogin(result.openId, result.name, finalMobile, result.avatarUrl)
        pendingState = null
        pendingVerifier = null
        result.copy(mobile = finalMobile)
    }

    /**
     * 用补填的手机号完成登录（授权已成功，只差手机号）。
     */
    suspend fun completeWithMobile(pending: PendingLogin, mobile: String) {
        config.saveFeishuLogin(
            openId = pending.openId,
            name = pending.name,
            phone = mobile,
            avatarUrl = pending.avatarUrl,
        )
        pendingState = null
        pendingVerifier = null
    }

    // ─────────── PKCE 工具 ───────────

    private fun generateCodeVerifier(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun codeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(hash)
    }

    private fun randomString(len: Int): String {
        val bytes = ByteArray(len)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes).take(len)
    }
}

data class LoginResult(
    val openId: String,
    val name: String,
    val avatarUrl: String = "",
    /** 飞书返回的手机号；为空表示没拿到（未开权限或用户未允许） */
    val mobile: String = "",
)

/**
 * 授权已成功但拿不到手机号。
 *
 * UI 捕获后弹「补充手机号」对话框，填完调 [FeishuOAuth.completeWithMobile] 收尾。
 */
class MissingMobileException(val pending: PendingLogin) : Exception("需要补充手机号")

/** 待补手机号的登录信息 */
data class PendingLogin(
    val openId: String,
    val name: String,
    val avatarUrl: String = "",
) {
    /** 由 ViewModel 注入的收尾动作 */
    var finish: suspend (String) -> Unit = {}
}

class OAuthException(message: String) : Exception(message)
