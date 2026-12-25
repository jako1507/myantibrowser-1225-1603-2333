package com.myantidetect.browser

import android.util.Base64
import org.json.JSONObject
import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket

// http://ip-api.com/json so'rovini tanlangan proksi orqali yuboradi.
object ProxyChecker {
    private const val HOST = "ip-api.com"
    private const val PATH = "/json"

    data class Info(
        val ip: String,
        val country: String,
        val city: String,
        val timezone: String,
        val ms: Long
    )

    fun check(p: Profile): Info {
        val start = System.currentTimeMillis()
        Socket().use { socket ->
            val direct = p.proxyType == Profile.DIRECT
            val address = InetSocketAddress(
                if (direct) HOST else p.host,
                if (direct) 80 else p.port
            )
            socket.connect(address, 15000)
            socket.soTimeout = 15000
            val input = DataInputStream(socket.getInputStream())
            val output = socket.getOutputStream()
            if (p.proxyType == Profile.SOCKS5) socksConnect(p, input, output)

            val target = if (p.proxyType == Profile.HTTP) "http://$HOST$PATH" else PATH
            var request = "GET $target HTTP/1.0\r\nHost: $HOST\r\nConnection: close\r\n"
            if (p.proxyType == Profile.HTTP && p.username.isNotEmpty()) {
                val token = Base64.encodeToString(
                    "${p.username}:${p.password}".toByteArray(), Base64.NO_WRAP
                )
                request += "Proxy-Authorization: Basic $token\r\n"
            }
            output.write((request + "\r\n").toByteArray())
            output.flush()

            val response = input.readBytes().toString(Charsets.UTF_8)
            val status = response.substringBefore("\r\n")
            if (" 407" in status) throw IOException("Login yoki parol noto'g'ri (407)")
            if (" 200" !in status) throw IOException("Server javobi: $status")

            val json = JSONObject(response.substringAfter("\r\n\r\n"))
            if (json.optString("status") != "success") throw IOException("IP aniqlanmadi")
            return Info(
                json.optString("query"),
                json.optString("country"),
                json.optString("city"),
                json.optString("timezone"),
                System.currentTimeMillis() - start
            )
        }
    }

    private fun socksConnect(p: Profile, input: DataInputStream, output: OutputStream) {
        val greeting = if (p.username.isNotEmpty()) byteArrayOf(5, 2, 0, 2) else byteArrayOf(5, 1, 0)
        output.write(greeting)
        output.flush()
        if (input.readUnsignedByte() != 5) throw IOException("Bu SOCKS5 server emas")

        when (input.readUnsignedByte()) {
            0 -> Unit
            2 -> {
                val user = p.username.toByteArray()
                val pass = p.password.toByteArray()
                output.write(
                    byteArrayOf(1, user.size.toByte()) + user +
                        byteArrayOf(pass.size.toByte()) + pass
                )
                output.flush()
                input.readUnsignedByte()
                if (input.readUnsignedByte() != 0) throw IOException("SOCKS5 login/parol noto'g'ri")
            }
            else -> throw IOException("SOCKS5 autentifikatsiyasi rad etildi")
        }

        val host = HOST.toByteArray()
        output.write(byteArrayOf(5, 1, 0, 3, host.size.toByte()) + host + byteArrayOf(0, 80))
        output.flush()
        input.readUnsignedByte()
        val reply = input.readUnsignedByte()
        if (reply != 0) throw IOException("SOCKS5 ulanish xatosi: $reply")
        input.readUnsignedByte()
        val length = when (input.readUnsignedByte()) {
            1 -> 4
            4 -> 16
            3 -> input.readUnsignedByte()
            else -> throw IOException("SOCKS5 noto'g'ri javob")
        }
        input.readFully(ByteArray(length + 2))
    }
}
