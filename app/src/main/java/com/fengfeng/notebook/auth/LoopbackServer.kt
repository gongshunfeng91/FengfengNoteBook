package com.fengfeng.notebook.auth

import android.util.Log
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import kotlin.concurrent.thread

/**
 * 本地回环 HTTP 服务，用于接收 OAuth 授权回调。
 *
 * ## 为什么要这么做
 *
 * 飞书开放平台后台的「重定向 URL」**只接受 http/https 地址**，
 * 配置 `fengfengnote://oauth/callback` 这类自定义 scheme 会提示不合法、保存失败。
 *
 * 而 Android App 又没法真的对外提供 HTTPS 站点（需要公网域名 + 证书）。
 *
 * ## 解法
 *
 * RFC 8252（OAuth 2.0 for Native Apps）的推荐做法：
 * 用 `http://127.0.0.1:<port>/callback`，让系统浏览器把回调打到**本机**。
 *
 *   1. App 启动一个只监听 127.0.0.1 的临时 HTTP 服务，拿到随机端口
 *   2. 用这个地址作为 redirect_uri 发起 OAuth
 *   3. 用户授权后，飞书把浏览器重定向到 127.0.0.1:port/callback?code=xxx
 *   4. 浏览器直接命中本机服务，App 拿到 code，回写一个"可以关闭此页面"的响应
 *
 * 关键点：
 *  - **127.0.0.1 不需要任何系统权限**，不是对外服务
 *  - 飞书后台登记的是 `http://127.0.0.1/callback`（端口可省略，飞书按路径前缀匹配）
 *  - 端口随机，避免冲突
 *
 * ## 飞书后台怎么填
 *
 * 重定向 URL 填：`http://127.0.0.1/callback`
 *
 * 部分账号要求带端口，那就填固定端口，例如 `http://127.0.0.1:8765/callback`，
 * 并在 App 里把 [PREFERRED_PORT] 改成同一个值。
 */
object LoopbackServer {

    private const val TAG = "LoopbackServer"

    /**
     * 固定监听端口。
     *
     * ⚠️ 必须是固定值，不能随机：
     *   飞书会拿「授权时传的 redirect_uri」和「后台登记的值」做严格匹配。
     *   如果 App 用随机端口，而你在后台登记的是不带端口的
     *   `http://127.0.0.1/callback`，两边就对不上，授权必然失败。
     *
     * 这里用 8765：飞书后台登记 `http://127.0.0.1:8765/callback` 即可。
     * 若 8765 被别的程序占用，[start] 会自动退到 [FALLBACK_PORTS] 里的备用端口，
     * 并把实际端口回报给调用方。
     */
    const val PREFERRED_PORT = 8765

    /** 8765 被占用时依次尝试的备用端口 */
    private val FALLBACK_PORTS = intArrayOf(8766, 8767, 8768, 8769)

    const val CALLBACK_PATH = "/callback"

    /** 飞书后台应该登记的重定向地址 */
    val registeredRedirectUri: String
        get() = "http://127.0.0.1:$PREFERRED_PORT$CALLBACK_PATH"

    /**
     * 启动服务并在收到回调时调用 [onCallback]。
     *
     * @return Started(port) 或 Failure(message)
     */
    fun start(onCallback: (LoopbackResult) -> Unit): Result {
        var server: ServerSocket? = null
        var usedPort = 0

        // 先试首选端口，再依次试备用端口
        for (candidate in intArrayOf(PREFERRED_PORT) + FALLBACK_PORTS) {
            try {
                server = ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress("127.0.0.1", candidate))
                }
                usedPort = candidate
                break
            } catch (e: Exception) {
                Log.w(TAG, "端口 $candidate 绑定失败：${e.message}")
            }
        }

        val bound = server ?: return Result.Failure(
            "无法启动本地回调服务：端口 ${PREFERRED_PORT}~${FALLBACK_PORTS.last()} 都被占用"
        )

        val port = usedPort

        thread(name = "loopback-oauth", isDaemon = true) {
            try {
                // 只接受一次连接就够了
                bound.accept().use { socket ->
                    handle(socket, onCallback)
                }
            } catch (e: Exception) {
                Log.w(TAG, "接受回调连接失败", e)
            } finally {
                try {
                    bound.close()
                } catch (_: Exception) {
                }
            }
        }

        return Result.Started(port)
    }

    /**
     * 已处理过的 code。
     *
     * ⚠️ 为什么需要：浏览器对同一 URL 可能发出**多个请求**
     * （favicon、预连接、用户刷新、某些 WebView 的重试等），
     * 每来一次都会走到 [handle]，若无条件调 onCallback，
     * 第二次拿同一个 code 去换 token 就会被飞书拒绝：
     * `invalid_grant: The authorization code can only be used once`。
     *
     * 这是真实踩过的坑。用线程安全集合去重。
     */
    private val handledCodes = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    private fun handle(socket: Socket, onCallback: (LoopbackResult) -> Unit) {
        socket.soTimeout = 10_000

        val requestLine = BufferedReader(InputStreamReader(socket.getInputStream())).readLine()
            ?: return respond(socket, 400, "无效请求")

        // 形如：GET /callback?code=xxx&state=yyy HTTP/1.1
        val parts = requestLine.split(' ')
        if (parts.size < 2) return respond(socket, 400, "无效请求")

        val target = parts[1]
        if (!target.startsWith(CALLBACK_PATH)) {
            return respond(socket, 404, "路径不正确")
        }

        val params = parseQuery(target.substringAfter('?', ""))
        val code = params["code"]
        val state = params["state"]
        val error = params["error"]
        val errorDescription = params["error_description"]

        Log.i(TAG, "收到回调: code=${code?.take(8)}… state=${state?.take(6)}… error=$error")

        if (error != null) {
            val reason = errorDescription?.ifBlank { null } ?: error
            respond(socket, 200, page("授权失败", "原因：$reason，请返回 App 重试。"))
            onCallback(LoopbackResult(null, state, reason))
            return
        }

        if (code.isNullOrBlank()) {
            respond(socket, 400, page("授权失败", "未收到授权码，请返回 App 重试。"))
            onCallback(LoopbackResult(null, state, "missing_code"))
            return
        }

        // 同一个 code 只放行一次；重复请求只回页面，不再触发换 token
        val firstTime = handledCodes.putIfAbsent(code, true) == null
        respond(socket, 200, page("授权成功", "请返回「锋锋记事簿」继续。", success = true))

        if (!firstTime) {
            Log.i(TAG, "重复的 code，已忽略（避免 invalid_grant）")
            return
        }

        onCallback(LoopbackResult(code, state, null))
    }

    private fun respond(socket: Socket, status: Int, body: String) {
        try {
            val reason = if (status == 200) "OK" else "Bad Request"
            val bytes = body.toByteArray(Charsets.UTF_8)
            val header = buildString {
                append("HTTP/1.1 $status $reason\r\n")
                append("Content-Type: text/html; charset=utf-8\r\n")
                append("Content-Length: ${bytes.size}\r\n")
                append("Connection: close\r\n")
                append("\r\n")
            }
            val out = socket.getOutputStream()
            out.write(header.toByteArray(Charsets.US_ASCII))
            out.write(bytes)
            out.flush()
        } catch (e: Exception) {
            Log.w(TAG, "写响应失败", e)
        } finally {
            try {
                OutputStreamWriter(socket.getOutputStream()).close()
                socket.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        return query.split('&').mapNotNull { pair ->
            if (pair.isBlank()) return@mapNotNull null
            val k = pair.substringBefore('=')
            val v = pair.substringAfter('=', "")
            decode(k) to decode(v)
        }.toMap()
    }

    private fun decode(s: String): String = try {
        URLDecoder.decode(s, "UTF-8")
    } catch (e: Exception) {
        s
    }

    /**
     * 回调结果页。
     *
     * @param success 成功时显示「返回 App」按钮；失败时只给提示
     *
     * 「返回 App」用 Android intent:// 直接拉起本应用：
     * 用户在浏览器里看到结果后，点一下就回到 App，不用自己去任务栏找。
     */
    private fun page(title: String, message: String, success: Boolean = false): String {
        val appLink = "intent://open#Intent;scheme=fengfengnote;package=$PACKAGE_NAME;end"

        return """
        <!DOCTYPE html>
        <html lang="zh-CN">
        <head>
          <meta charset="utf-8">
          <meta name="viewport" content="width=device-width,initial-scale=1">
          <title>$title - 锋锋记事簿</title>
          <style>
            *{box-sizing:border-box;}
            body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;
                 background:linear-gradient(135deg,#5B9BF8,#2E6FE0 50%,#17419C);
                 font-family:-apple-system,"PingFang SC","Microsoft YaHei",sans-serif;color:#fff;
                 padding:24px;}
            .card{text-align:center;max-width:420px;width:100%;}
            .icon{font-size:56px;line-height:1;margin-bottom:16px;}
            h1{font-size:22px;margin:0 0 12px;font-weight:600;}
            p{font-size:15px;opacity:.92;margin:0;line-height:1.6;}
            .btn{display:inline-block;margin-top:28px;padding:14px 40px;border-radius:26px;
                 background:#fff;color:#17419C;font-size:16px;font-weight:600;
                 text-decoration:none;box-shadow:0 6px 20px rgba(0,0,0,.15);}
            .hint{margin-top:18px;font-size:13px;opacity:.75;}
          </style>
        </head>
        <body>
          <div class="card">
            <div class="icon">${if (success) "&#9989;" else "&#9888;"}</div>
            <h1>$title</h1>
            <p>$message</p>
            ${if (success) "<a class=\"btn\" href=\"$appLink\">返回 App</a>" +
            "<div class=\"hint\">若按钮无反应，请手动切回「锋锋记事簿」</div>" else ""}
          </div>
        </body>
        </html>
        """.trimIndent()
    }

    /** 本应用包名，用于 intent:// 拉起 */
    private const val PACKAGE_NAME = "com.fengfeng.notebook"

    sealed interface Result {
        data class Started(val port: Int) : Result
        data class Failure(val message: String) : Result
    }
}

data class LoopbackResult(
    val code: String?,
    val state: String?,
    val error: String?,
)
