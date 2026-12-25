package com.myantidetect.browser

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebExtension

class MainActivity : AppCompatActivity() {

    companion object {
        private const val HOME = "https://browserleaks.com/ip"
        private const val EXTENSION_URI = "resource://android/assets/extension/"

        // GeckoRuntime bitta jarayonda faqat bir marta yaratiladi.
        private var runtime: GeckoRuntime? = null
        private var guard: WebExtension? = null
        private var ready = false
    }

    private lateinit var store: ProfileStore
    private lateinit var profile: Profile
    private lateinit var geckoView: GeckoView
    private lateinit var urlInput: EditText
    private var session: GeckoSession? = null
    private var canGoBack = false
    private val handler = Handler(Looper.getMainLooper())

    private val messageDelegate = object : WebExtension.MessageDelegate {
        override fun onMessage(
            nativeApp: String,
            message: Any,
            sender: WebExtension.MessageSender
        ): GeckoResult<Any>? {
            return when ((message as? JSONObject)?.optString("type")) {
                "getConfig" -> GeckoResult.fromValue<Any>(profile.configJson())
                "ready" -> {
                    ready = true
                    if (session == null) openSession(HOME)
                    GeckoResult.fromValue<Any>("ok")
                }
                else -> null
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        store = ProfileStore(this)
        profile = store.active()
        bindViews()

        val rt = runtime ?: createRuntime().also { runtime = it }
        connectExtension(rt)

        if (ready) {
            openSession(HOME)
        } else {
            handler.postDelayed({
                if (!ready) toast("Proksi moduli javob bermadi. Ilovani qayta oching.")
            }, 20000)
        }
    }

    private fun bindViews() {
        geckoView = findViewById(R.id.geckoView)
        urlInput = findViewById(R.id.inputUrl)

        val profileButton = findViewById<Button>(R.id.btnProfile)
        profileButton.text = profile.name
        profileButton.setOnClickListener { showProfiles() }
        findViewById<Button>(R.id.btnGo).setOnClickListener { navigate() }
        findViewById<Button>(R.id.btnBack).setOnClickListener { goBack() }
        findViewById<Button>(R.id.btnRefresh).setOnClickListener { session?.reload() }
        findViewById<Button>(R.id.btnClear).setOnClickListener { confirmClear() }

        urlInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) {
                navigate()
                true
            } else {
                false
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (canGoBack) session?.goBack() else moveTaskToBack(true)
            }
        })
    }

    private fun createRuntime(): GeckoRuntime {
        val settings = GeckoRuntimeSettings.Builder()
            .configFilePath(GeckoConfig.write(this, profile))
            .locales(arrayOf(profile.locale))
            .consoleOutput(false)
            .build()
        return GeckoRuntime.create(applicationContext, settings)
    }

    private fun connectExtension(rt: GeckoRuntime) {
        val installed = guard
        if (installed != null) {
            installed.setMessageDelegate(messageDelegate, "browser")
            return
        }
        rt.webExtensionController
            .installBuiltIn(EXTENSION_URI)
            .accept(
                { extension ->
                    guard = extension
                    extension?.setMessageDelegate(messageDelegate, "browser")
                },
                { error -> toast("Extension xatosi: ${error?.message}") }
            )
    }

    private fun openSession(url: String) {
        val rt = runtime ?: return
        if (!ready) return
        closeSession()

        val settings = GeckoSessionSettings.Builder()
            .contextId(profile.id)
            .userAgentOverride(profile.userAgent)
            .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
            .build()
        val newSession = GeckoSession(settings)

        newSession.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                this@MainActivity.canGoBack = canGoBack
            }

            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                session.loadUri(uri)
                return null
            }
        }
        newSession.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                if (!urlInput.hasFocus()) urlInput.setText(url)
            }
        }
        newSession.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onCrash(session: GeckoSession) {
                handler.post { openSession("about:blank") }
            }

            override fun onKill(session: GeckoSession) {
                handler.post { openSession("about:blank") }
            }
        }

        newSession.open(rt)
        geckoView.setSession(newSession)
        newSession.loadUri(url)
        session = newSession
    }

    private fun closeSession() {
        val current = session ?: return
        geckoView.releaseSession()
        current.close()
        session = null
        canGoBack = false
    }

    private fun navigate() {
        val text = urlInput.text.toString().trim()
        if (text.isEmpty()) return
        val current = session
        if (current == null) {
            toast("Brauzer hali tayyor emas")
            return
        }
        val url = when {
            text.contains("://") || text.startsWith("about:") -> text
            text.contains('.') && !text.contains(' ') -> "https://$text"
            else -> "https://duckduckgo.com/?q=" + Uri.encode(text)
        }
        urlInput.clearFocus()
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(urlInput.windowToken, 0)
        current.loadUri(url)
    }

    private fun goBack() {
        if (canGoBack) session?.goBack() else toast("Orqaga sahifa yo'q")
    }

    private fun showProfiles() {
        val profiles = store.all()
        val labels = profiles.map {
            (if (it.id == profile.id) "● " else "○ ") + "${it.name}  [${it.proxyType.uppercase()}]"
        }
        AlertDialog.Builder(this)
            .setTitle("Profillar")
            .setItems(labels.toTypedArray()) { _, index -> showActions(profiles[index]) }
            .setPositiveButton("+ Yangi profil") { _, _ ->
                showProfileEditor(this, Profile(name = "Profil ${profiles.size + 1}")) {
                    store.save(it)
                    switchTo(it.id)
                }
            }
            .setNegativeButton("Yopish", null)
            .show()
    }

    private fun showActions(target: Profile) {
        AlertDialog.Builder(this)
            .setTitle(target.name)
            .setItems(arrayOf("Tanlash", "Tahrirlash", "O'chirish")) { _, index ->
                when (index) {
                    0 -> switchTo(target.id)
                    1 -> showProfileEditor(this, target) {
                        store.save(it)
                        if (it.id == profile.id) restart()
                    }
                    else -> confirmDelete(target)
                }
            }
            .show()
    }

    private fun confirmDelete(target: Profile) {
        if (store.all().size <= 1) {
            toast("Oxirgi profil o'chirilmaydi. Avval yangisini yarating.")
            return
        }
        AlertDialog.Builder(this)
            .setMessage("\"${target.name}\" va uning ma'lumotlari o'chirilsinmi?")
            .setPositiveButton("O'chirish") { _, _ -> delete(target) }
            .setNegativeButton("Bekor qilish", null)
            .show()
    }

    private fun delete(target: Profile) {
        val active = target.id == profile.id
        if (active) closeSession()
        runtime?.storageController?.clearDataForSessionContext(target.id)
        store.delete(target.id)
        if (active) {
            store.setActive(store.all().first().id)
            // Tozalash tugashiga vaqt beriladi.
            handler.postDelayed({ restart() }, 1200)
        }
    }

    private fun confirmClear() {
        AlertDialog.Builder(this)
            .setMessage("\"${profile.name}\" profilining cookie, cache va storage ma'lumotlari tozalansinmi?")
            .setPositiveButton("Tozalash") { _, _ ->
                closeSession()
                runtime?.storageController?.clearDataForSessionContext(profile.id)
                handler.postDelayed({ openSession(HOME) }, 800)
            }
            .setNegativeButton("Bekor qilish", null)
            .show()
    }

    private fun switchTo(id: String) {
        if (id == profile.id) return
        store.setActive(id)
        restart()
    }

    // Proksi, vaqt mintaqasi va til to'liq almashishi uchun jarayon qayta ishga tushadi.
    private fun restart() {
        closeSession()
        startActivity(
            Intent(this, RestartActivity::class.java)
                .putExtra("pid", Process.myPid())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        closeSession()
        super.onDestroy()
    }
}
