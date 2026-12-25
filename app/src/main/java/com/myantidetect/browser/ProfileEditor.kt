package com.myantidetect.browser

import android.app.Activity
import android.content.DialogInterface
import android.text.InputType
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import java.util.TimeZone
import kotlin.concurrent.thread

private const val PLAIN = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS

fun showProfileEditor(activity: Activity, original: Profile, onSave: (Profile) -> Unit) {
    val dp = activity.resources.displayMetrics.density
    val form = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        val pad = (20 * dp).toInt()
        setPadding(pad, 0, pad, pad)
    }

    fun <T : View> add(label: String, view: T): T {
        form.addView(TextView(activity).apply {
            text = label
            setPadding(0, (10 * dp).toInt(), 0, 0)
        })
        form.addView(view)
        return view
    }

    fun input(value: String, kind: Int = PLAIN) = EditText(activity).apply {
        inputType = kind
        setText(value)
    }

    fun spinner(items: List<String>, selected: Int) = Spinner(activity).apply {
        adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, items)
        setSelection(selected)
    }

    fun autoComplete(value: String, options: List<String>) = AutoCompleteTextView(activity).apply {
        inputType = PLAIN
        setText(value, false)
        setAdapter(ArrayAdapter(activity, android.R.layout.simple_dropdown_item_1line, options))
        threshold = 1
    }

    val types = listOf(Profile.DIRECT, Profile.HTTP, Profile.SOCKS5)
    val zones = TimeZone.getAvailableIDs().toList()
    val deviceIndex = Devices.list.indexOfFirst { it.userAgent == original.userAgent }.coerceAtLeast(0)

    val name = add("Profil nomi", input(original.name))
    val type = add(
        "Proksi turi",
        spinner(listOf("Direct", "HTTP", "SOCKS5"), types.indexOf(original.proxyType).coerceAtLeast(0))
    )
    val host = add("Host", input(original.host))
    val port = add(
        "Port",
        input(if (original.port > 0) original.port.toString() else "", InputType.TYPE_CLASS_NUMBER)
    )
    val user = add("Username", input(original.username))
    val pass = add(
        "Password",
        input(original.password, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
    )
    val checkButton = Button(activity).apply { text = "Check Proxy" }
    form.addView(checkButton)
    val checkResult = TextView(activity)
    form.addView(checkResult)

    val device = add("User-Agent shabloni", spinner(Devices.list.map { it.title }, deviceIndex))
    val agent = add("User-Agent", input(original.userAgent, PLAIN or InputType.TYPE_TEXT_FLAG_MULTI_LINE))
    val zone = add("Vaqt mintaqasi", autoComplete(original.timezone, zones))
    val locale = add(
        "Til (Locale)",
        autoComplete(original.locale, listOf("en-US", "en-GB", "de-DE", "fr-FR", "es-ES", "ru-RU", "tr-TR", "uz-UZ"))
    )

    var lastDevice = deviceIndex
    device.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
        override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
            if (position != lastDevice && position > 0) agent.setText(Devices.list[position].userAgent)
            lastDevice = position
        }

        override fun onNothingSelected(parent: AdapterView<*>?) {}
    }

    fun read(): Profile = original.copy(
        name = name.text.toString().trim(),
        proxyType = types[type.selectedItemPosition],
        host = host.text.toString().trim(),
        port = port.text.toString().toIntOrNull() ?: 0,
        username = user.text.toString().trim(),
        password = pass.text.toString(),
        userAgent = agent.text.toString().replace("\n", " ").trim(),
        timezone = zone.text.toString().trim(),
        locale = locale.text.toString().trim()
    )

    fun proxyError(p: Profile): String? = when {
        p.proxyType == Profile.DIRECT -> null
        p.host.isEmpty() || p.host.contains('/') || p.host.contains(' ') -> "Host noto'g'ri (http:// yozmang)"
        p.port !in 1..65535 -> "Port 1-65535 oralig'ida bo'lsin"
        p.username.toByteArray().size > 255 || p.password.toByteArray().size > 255 -> "Login/parol juda uzun"
        else -> null
    }

    checkButton.setOnClickListener {
        val draft = read()
        val error = proxyError(draft)
        if (error != null) {
            checkResult.text = error
            return@setOnClickListener
        }
        checkButton.isEnabled = false
        checkResult.text = "Tekshirilmoqda..."
        thread {
            val outcome = runCatching { ProxyChecker.check(draft) }
            activity.runOnUiThread {
                checkButton.isEnabled = true
                outcome.onSuccess {
                    checkResult.text = "IP: ${it.ip}\nDavlat: ${it.country}\nShahar: ${it.city}\n" +
                        "Vaqt mintaqasi: ${it.timezone}\nJavob vaqti: ${it.ms} ms"
                    if (it.timezone.isNotEmpty()) zone.setText(it.timezone, false)
                }.onFailure {
                    checkResult.text = "Xato: ${it.message}"
                }
            }
        }
    }

    val dialog = AlertDialog.Builder(activity)
        .setTitle("Profil sozlamalari")
        .setView(ScrollView(activity).apply { addView(form) })
        .setPositiveButton("Saqlash", null)
        .setNegativeButton("Bekor qilish", null)
        .show()

    dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
        val profile = read()
        val error = when {
            profile.name.isEmpty() -> "Profil nomini kiriting"
            profile.userAgent.isEmpty() -> "User-Agent kiriting"
            profile.timezone !in zones -> "Vaqt mintaqasi noto'g'ri"
            !profile.locale.matches(Regex("[a-z]{2,3}(-[A-Z]{2})?")) -> "Til formati: en-US"
            else -> proxyError(profile)
        }
        if (error != null) {
            Toast.makeText(activity, error, Toast.LENGTH_LONG).show()
        } else {
            dialog.dismiss()
            onSave(profile)
        }
    }
}
