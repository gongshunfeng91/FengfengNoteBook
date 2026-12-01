package com.fengfeng.notebook.network

import com.fengfeng.notebook.data.config.ConfigRepository
import com.fengfeng.notebook.network.dto.TenantTokenRequest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 应用身份 token 管理与刷新。
 *
 * tenant_access_token 有效期约 2 小时，提前 5 分钟主动刷新。
 * **刷新不需要用户参与**，这也是本方案比 user token 简单的地方。
 */
class TenantTokenManager(
    private val api: FeishuApi,
    private val config: ConfigRepository,
) {

    private val mutex = Mutex()

    @Volatile
    private var cachedToken: String? = null

    @Volatile
    private var expiresAt: Long = 0L

    /**
     * 获取可用 token。
     * @throws FeishuAuthException 凭证无效时抛出，附可读原因
     */
    suspend fun getToken(forceRefresh: Boolean = false): String = mutex.withLock {
        val now = System.currentTimeMillis()
        if (!forceRefresh && cachedToken != null && now < expiresAt - 5 * 60_000L) {
            return@withLock cachedToken!!
        }

        val appId = config.appIdNow()
        val appSecret = config.appSecretNow()
        if (appId.isBlank() || appSecret.isBlank()) {
            throw FeishuAuthException("未配置 App ID 或 App Secret")
        }

        val resp = try {
            api.tenantAccessToken(TenantTokenRequest(appId, appSecret))
        } catch (e: Exception) {
            throw FeishuNetworkException("网络异常：${e.message}", e)
        }

        if (resp.code != 0 || resp.tenantAccessToken.isBlank()) {
            throw FeishuAuthException(
                "获取应用凭证失败（${resp.code}）：${resp.msg.ifBlank { "请检查 App ID / App Secret" }}"
            )
        }

        cachedToken = resp.tenantAccessToken
        // expire 单位秒，提前量已在读取时扣除
        expiresAt = now + (resp.expire.takeIf { it > 0 } ?: 7200L) * 1000L
        resp.tenantAccessToken
    }

    /** 令牌失效时清缓存，下次调用会重新获取 */
    suspend fun invalidate() = mutex.withLock {
        cachedToken = null
        expiresAt = 0L
    }

    fun bearer(token: String) = "Bearer $token"
}

/** 凭证/权限类错误：不重试，需要用户去改配置 */
class FeishuAuthException(message: String) : Exception(message)

/** 权限不足：通常在应用没加为表格协作者时出现 */
class FeishuPermissionException(message: String) : Exception(message)

/** 可重试的网络/服务端异常 */
class FeishuNetworkException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** 文件相关错误（超限、半截等） */
class FeishuFileException(message: String) : Exception(message)
