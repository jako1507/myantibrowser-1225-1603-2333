package com.myantidetect.browser

import android.content.Context
import org.json.JSONObject
import java.io.File

object GeckoConfig {
    fun write(context: Context, p: Profile): String {
        val http = p.proxyType == Profile.HTTP
        val socks = p.proxyType == Profile.SOCKS5
        val language = p.locale.substringBefore('-')
        val languages = if (language == p.locale) language else "${p.locale}, $language"
        val appVersion = if (p.userAgent.contains("Firefox/")) {
            "5.0 (Android " + p.userAgent.substringAfter("Android ").substringBefore(';') + ")"
        } else {
            p.userAgent.removePrefix("Mozilla/")
        }

        val prefs = JSONObject()
            .put("media.peerconnection.enabled", false)
            .put("geo.enabled", false)
            .put("intl.accept_languages", languages)
            .put("general.appversion.override", appVersion)
            .put("network.proxy.type", if (http || socks) 1 else 0)
            .put("network.proxy.http", if (http) p.host else "")
            .put("network.proxy.http_port", if (http) p.port else 0)
            .put("network.proxy.ssl", if (http) p.host else "")
            .put("network.proxy.ssl_port", if (http) p.port else 0)
            .put("network.proxy.socks", if (socks) p.host else "")
            .put("network.proxy.socks_port", if (socks) p.port else 0)
            .put("network.proxy.socks_version", 5)
            .put("network.proxy.socks_remote_dns", true)
            .put("network.proxy.no_proxies_on", "")
            .put("network.proxy.failover_direct", false)
            .put("network.proxy.allow_bypass", false)
            .put("network.dns.disablePrefetch", true)
            .put("network.prefetch-next", false)
            .put("network.http.speculative-parallel-limit", 0)
            .put("network.http.http3.enable", false)
            .put("network.trr.mode", 5)
            .put("network.captive-portal-service.enabled", false)
            .put("network.connectivity-service.enabled", false)

        val config = JSONObject()
            .put("prefs", prefs)
            .put("env", JSONObject().put("TZ", p.timezone))

        // JSON ham to'g'ri YAML hisoblanadi.
        val file = File(context.filesDir, "gecko-config.yaml")
        file.writeText(config.toString().replace("\\/", "/"))
        return file.absolutePath
    }
}
