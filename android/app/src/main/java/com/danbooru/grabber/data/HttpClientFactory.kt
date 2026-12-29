package com.danbooru.grabber.data

import okhttp3.ConnectionPool
import okhttp3.Credentials
import okhttp3.OkHttpClient
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.util.concurrent.TimeUnit

class HttpClientFactory(private val configStore: ConfigStore) {
    private val lock = Any()

    @Volatile
    private var cachedClient: OkHttpClient? = null

    @Volatile
    private var cachedKey: String = ""

    fun client(): OkHttpClient {
        val cfg = configStore.get()
        val key = "${cfg.proxyMode}|${cfg.proxyUrl}"
        cachedClient?.let { if (cachedKey == key) return it }
        synchronized(lock) {
            cachedClient?.let { if (cachedKey == key) return it }
            val built = buildClient(cfg, readTimeoutSeconds = 30)
            cachedClient = built
            cachedKey = key
            return built
        }
    }

    fun buildDownloadClient(cfg: AppConfig = configStore.get()): OkHttpClient {
        return buildClient(cfg, readTimeoutSeconds = 0)
    }

    fun buildTestClient(cfg: AppConfig): OkHttpClient {
        return buildClient(cfg, readTimeoutSeconds = 15)
    }

    fun reset() {
        synchronized(lock) {
            cachedClient?.connectionPool?.evictAll()
            cachedClient = null
            cachedKey = ""
        }
    }

    fun resolveProxyDescription(cfg: AppConfig = configStore.get()): String {
        return when (cfg.proxyMode) {
            "direct" -> "直连"
            "manual" -> {
                val raw = cfg.proxyUrl.trim()
                if (raw.isEmpty()) "系统/VPN 代理" else "手动代理: ${raw.removePrefix("http://").removePrefix("https://")}"
            }
            else -> "跟随系统/VPN"
        }
    }

    private fun buildClient(cfg: AppConfig, readTimeoutSeconds: Long): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .readTimeout(readTimeoutSeconds, TimeUnit.SECONDS)
            .connectionPool(ConnectionPool(16, 90, TimeUnit.SECONDS))
            .followRedirects(true)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                val orig = chain.request()
                val reqBuilder = orig.newBuilder()
                    .header("User-Agent", DanbooruClient.USER_AGENT)
                if (orig.header("Referer") == null) {
                    reqBuilder.header("Referer", BooruSources.refererForMediaUrl(orig.url.toString(), cfg.baseUrl))
                }
                chain.proceed(reqBuilder.build())
            }

        when (cfg.proxyMode) {
            "direct" -> builder.proxy(Proxy.NO_PROXY)
            "manual" -> {
                val parsed = parseProxy(cfg.proxyUrl)
                if (parsed != null) {
                    builder.proxy(parsed.proxy)
                    if (parsed.username != null) {
                        val cred = Credentials.basic(parsed.username, parsed.password.orEmpty())
                        builder.proxyAuthenticator { _, response ->
                            if (response.request.header("Proxy-Authorization") != null) null
                            else response.request.newBuilder().header("Proxy-Authorization", cred).build()
                        }
                    }
                }
            }
            // "auto" uses Android default ProxySelector + VPN routing automatically
        }
        return builder.build()
    }

    private data class ParsedProxy(
        val proxy: Proxy,
        val username: String? = null,
        val password: String? = null
    )

    companion object {
        fun validateProxyUrl(raw: String): String? {
            if (raw.trim().isEmpty()) return null
            return if (parseProxy(raw) == null) "代理格式无效（支持 http://host:port 或 socks5://host:port）" else null
        }

        private fun parseProxy(raw: String): ParsedProxy? {
            var s = raw.trim()
            if (s.isEmpty()) return null
            if (!s.contains("://")) s = "http://$s"
            return try {
                val uri = URI(s)
                val host = uri.host ?: return null
                val port = if (uri.port > 0) uri.port else return null
                val type = when (uri.scheme?.lowercase()) {
                    "http", "https" -> Proxy.Type.HTTP
                    "socks", "socks5", "socks5h" -> Proxy.Type.SOCKS
                    else -> return null
                }
                val userInfo = uri.userInfo
                val user = userInfo?.substringBefore(':')
                val pass = if (userInfo != null && ':' in userInfo) userInfo.substringAfter(':') else null
                ParsedProxy(
                    proxy = Proxy(type, InetSocketAddress.createUnresolved(host, port)),
                    username = user,
                    password = pass
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}
