package com.myantidetect.browser

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.TimeZone

data class Device(val title: String, val userAgent: String)

object Devices {
    private fun firefox(android: Int, version: Int) = Device(
        "Firefox $version - Android $android",
        "Mozilla/5.0 (Android $android; Mobile; rv:$version.0) Gecko/$version.0 Firefox/$version.0"
    )

    private fun chrome(title: String, android: Int, model: String) = Device(
        "Chrome - $title",
        "Mozilla/5.0 (Linux; Android $android; $model) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/159.0.0.0 Mobile Safari/537.36"
    )

    val list: List<Device> = listOf(
        Device("Qo'lda yozilgan User-Agent", ""),
        firefox(14, 133),
        firefox(13, 133),
        firefox(12, 133),
        firefox(15, 133),
        firefox(14, 132),
        firefox(13, 132),
        firefox(12, 132),
        firefox(14, 131),
        firefox(14, 128),
        firefox(13, 128),
        firefox(12, 128),
        chrome("Samsung Galaxy S24 Ultra", 14, "SM-S928B"),
        chrome("Samsung Galaxy A55", 14, "SM-A556B"),
        chrome("Redmi Note 13 Pro", 14, "2312DRA50G"),
        chrome("Xiaomi 14", 14, "23127PN0CG"),
        chrome("Poco X6 Pro", 14, "2311DRK48G"),
        chrome("Google Pixel 8 Pro", 14, "Pixel 8 Pro"),
        chrome("Google Pixel 7", 13, "Pixel 7"),
        chrome("OnePlus 12", 14, "CPH2581"),
        chrome("Samsung Galaxy S21", 13, "SM-G991B"),
        chrome("Realme 12 Pro+", 14, "RMX3840")
    )
}

data class Profile(
    val id: String = "p" + System.currentTimeMillis(),
    val name: String,
    val proxyType: String = DIRECT,
    val host: String = "",
    val port: Int = 0,
    val username: String = "",
    val password: String = "",
    val userAgent: String = Devices.list[1].userAgent,
    val timezone: String = TimeZone.getDefault().id,
    val locale: String = "en-US"
) {
    fun configJson(): JSONObject = JSONObject()
        .put("profileId", id)
        .put("proxyType", proxyType)
        .put("host", host)
        .put("port", port)
        .put("username", username)
        .put("password", password)

    fun toJson(): JSONObject = configJson()
        .put("name", name)
        .put("userAgent", userAgent)
        .put("timezone", timezone)
        .put("locale", locale)

    companion object {
        const val DIRECT = "direct"
        const val HTTP = "http"
        const val SOCKS5 = "socks5"

        fun fromJson(o: JSONObject): Profile = Profile(
            id = o.getString("profileId"),
            name = o.getString("name"),
            proxyType = o.optString("proxyType", DIRECT),
            host = o.optString("host"),
            port = o.optInt("port"),
            username = o.optString("username"),
            password = o.optString("password"),
            userAgent = o.optString("userAgent", Devices.list[1].userAgent),
            timezone = o.optString("timezone", TimeZone.getDefault().id),
            locale = o.optString("locale", "en-US")
        )
    }
}

class ProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences("profiles", Context.MODE_PRIVATE)

    fun all(): List<Profile> {
        val array = JSONArray(prefs.getString("list", "[]") ?: "[]")
        return (0 until array.length()).map { Profile.fromJson(array.getJSONObject(it)) }
    }

    fun active(): Profile {
        val list = all()
        val id = prefs.getString("active", null)
        val found = list.find { it.id == id } ?: list.firstOrNull()
        val profile = found ?: Profile(name = "Profil 1").also { save(it) }
        setActive(profile.id)
        return profile
    }

    fun save(profile: Profile) {
        val list = all().toMutableList()
        val index = list.indexOfFirst { it.id == profile.id }
        if (index >= 0) list[index] = profile else list.add(profile)
        write(list)
    }

    fun delete(id: String) {
        write(all().filter { it.id != id })
    }

    fun setActive(id: String) {
        prefs.edit().putString("active", id).commit()
    }

    private fun write(list: List<Profile>) {
        val array = JSONArray()
        list.forEach { array.put(it.toJson()) }
        prefs.edit().putString("list", array.toString()).commit()
    }
}
