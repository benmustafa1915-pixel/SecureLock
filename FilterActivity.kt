package com.securelock.app

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

// Filtreler ve engeller ekranı. Sadece MainActivity'den (yönetici şifresiyle girildikten sonra) açılır.
class FilterActivity : Activity() {

    private val h = Handler(Looper.getMainLooper())
    private var tickR: Runnable? = null
    private var backFn: (() -> Unit)? = null
    private var pendTv: TextView? = null
    private var pendKey = ""
    private var pendRef: (() -> Unit)? = null
    private val green = Color.parseColor("#66BB6A")
    private val red = Color.parseColor("#E57373")
    private val adbCmd = "pm grant com.securelock.app android.permission.WRITE_SECURE_SETTINGS"
    private val sugNames = listOf(
        "15 dakika", "30 dakika", "1 saat", "2 saat", "4 saat", "8 saat",
        "1 gün", "3 gün", "1 hafta", "1 ay", "Özel süre (saat)..."
    )
    private val sugMs = longArrayOf(
        900000L, 1800000L, 3600000L, 7200000L, 14400000L, 28800000L,
        86400000L, 259200000L, 604800000L, 2592000000L, 0L
    )

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        UI.useTheme(this)
        if (!Store.isSetup(this)) {
            val (v0, col0) = UI.page(this)
            col0.gravity = Gravity.CENTER_VERTICAL
            col0.addView(UI.tv(this, "Önce Secure Lock'u kur", 24f, UI.TXT, true))
            col0.addView(
                UI.tv(this, "Şifreler henüz belirlenmemiş. Secure Lock'u açıp yönetici, Katı Mod ve kilit şifrelerini belirle, sonra Filtreler'i aç.", 14f, UI.DIM),
                UI.lp(this, 10)
            )
            col0.addView(UI.button(this, "Secure Lock'u aç", UI.ACC) {
                startActivity(Intent(this, MainActivity::class.java))
                finish()
            }, UI.lp(this, 18))
            show(v0) { finish() }
            return
        }
        if (System.currentTimeMillis() <= Filter.authUntil) {
            Filter.authUntil = 0L
            home()
        } else {
            login()
        }
    }

    private fun login() {
        val (v, col) = UI.page(this)
        col.gravity = Gravity.CENTER_VERTICAL
        col.addView(UI.tv(this, "Filtreler", 28f, UI.TXT, true))
        val et = UI.input(this, "Yönetici şifresi", false)
        col.addView(et, UI.lp(this, 20))
        col.addView(UI.tv(this, "Doğru şifreyi yazınca otomatik açılır.", 13f, UI.DIM), UI.lp(this, 8))
        var done = false
        et.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                val t = s?.toString() ?: ""
                if (!done && t.isNotEmpty() && Store.checkAdmin(this@FilterActivity, t)) {
                    done = true
                    home()
                }
            }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        show(v) { finish() }
    }

    override fun onStop() {
        super.onStop()
        stopTick()
        finish()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        val f = backFn
        if (f != null) f() else finish()
    }

    // ---------- yardimcilar ----------

    private fun show(v: View, back: (() -> Unit)?) {
        stopTick()
        setContentView(v)
        backFn = back
    }

    private fun stopTick() {
        tickR?.let { h.removeCallbacks(it) }
        tickR = null
    }

    private fun toast(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    }

    private fun copy(s: String) {
        val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("kopya", s))
        toast("Kopyalandı")
    }

    private fun hdr(col: LinearLayout, title: String, back: () -> Unit) {
        col.addView(UI.button(this, "Geri") { back() }, LinearLayout.LayoutParams(-2, -2))
        col.addView(UI.tv(this, title, 24f, UI.TXT, true), UI.lp(this, 14))
    }

    private fun confirm(title: String, msg: String, ok: () -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(msg)
            .setPositiveButton("Evet") { _, _ -> ok() }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun askSecret(title: String, ok: (String) -> Unit) {
        val e = EditText(this)
        e.hint = "Şifre"
        e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(e)
            .setPositiveButton("Tamam") { _, _ -> ok(e.text.toString()) }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun inputDialog(title: String, hint: String, ok: (String) -> Unit) {
        val e = EditText(this)
        e.hint = hint
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(e)
            .setPositiveButton("Tamam") { _, _ ->
                val s = e.text.toString().trim()
                if (s.isEmpty()) toast("Boş bırakılamaz") else ok(s)
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun pickDuration(title: String, ok: (Long, String) -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(sugNames.toTypedArray()) { _, i ->
                if (i == sugNames.size - 1) askHours(title, ok) else ok(sugMs[i], sugNames[i])
            }
            .show()
    }

    private fun askHours(title: String, ok: (Long, String) -> Unit) {
        inputDialog(title, "Saat (1-99999)") { s ->
            val n = s.toLongOrNull() ?: 0L
            if (n < 1L || n > 99999L) {
                toast("1 ile 99999 arası bir sayı yaz")
            } else {
                ok(n * 3600000L, "$n saat")
            }
        }
    }

    // ---------- seviye ekrani (Serbest, Normal, Siki, Kati) ----------

    private fun katiEnable(key: String, title: String, done: () -> Unit) {
        confirm(
            "Katı: kalıcı",
            "$title kalıcı olacak, süre yok. Kaldırmak için Katı şifresi ve 24 saat bekleme gerekir. Devam edilsin mi?"
        ) {
            askSecret("Katı Mod şifresi") { s ->
                if (Store.checkStrict(this, s)) {
                    Store.setKati(this, key, true)
                    done()
                } else {
                    toast("Katı Mod şifresi yanlış")
                }
            }
        }
    }

    private fun katiExit(box: LinearLayout, key: String, title: String, refresh: () -> Unit) {
        if (Store.katiExitPending(this, key)) {
            val st = UI.tv(this, "Kaldırma bekleniyor, kalan: " + fmtLeft(Store.katiExitLeft(this, key)), 13f, UI.TXT, true)
            box.addView(st, UI.lp(this, 8))
            pendTv = st
            pendKey = key
            pendRef = refresh
            box.addView(UI.button(this, "Vazgeç, Katı kalsın") {
                Store.cancelKatiExit(this, key)
                refresh()
            }, UI.lp(this, 8))
        } else {
            box.addView(UI.button(this, "Katı'yı kaldır (24 saat beklemeli)") {
                askSecret("Katı Mod şifresi") { s ->
                    if (Store.checkStrict(this, s)) {
                        confirm("Kaldırma başlasın mı?", "$title 24 saat sonra kalkar. O süre boyunca Katı sürer, istersen vazgeçebilirsin.") {
                            Store.requestKatiExit(this, key)
                            refresh()
                        }
                    } else {
                        toast("Katı Mod şifresi yanlış")
                    }
                }
            }, UI.lp(this, 8))
        }
    }

    private fun levelScreen(id: String, title: String, desc: String, normalInfo: String, back: () -> Unit) {
        pendTv = null
        val key = Filter.key(id)
        val refresh: () -> Unit = { levelScreen(id, title, desc, normalInfo, back) }
        val (v, col) = UI.page(this)
        hdr(col, title, back)
        col.addView(UI.tv(this, desc, 13f, UI.DIM), UI.lp(this, 4))
        val st = UI.tv(this, "", 16f, UI.TXT, true)
        col.addView(st, UI.lp(this, 10))

        val katiOn = Store.katiOn(this, key)
        val sLeft = Clock.left(this, "is_$key")
        val normal = (Store.tags(this, key) and 1) != 0

        fun card(name: String, info: String, act: () -> Unit) {
            val c = UI.card(this)
            c.addView(UI.tv(this, name, 16f, UI.TXT, true))
            c.addView(UI.tv(this, info, 12f, UI.DIM), UI.lp(this, 2))
            c.isClickable = true
            c.setOnClickListener { act() }
            col.addView(c, UI.lp(this, 8))
        }

        card("Serbest", "Kısıtlama yok.") {
            if (katiOn) {
                toast("Katı'yı kaldırmak için aşağıdaki düğmeyi kullan")
            } else if (sLeft > 0L) {
                toast("Sıkı süre bitmeden kaldırılamaz")
            } else if (normal) {
                askSecret("Yönetici şifresi") { s ->
                    if (Store.checkAdmin(this, s)) {
                        Store.setTags(this, key, 0)
                        Filter.touch()
                        refresh()
                    } else {
                        toast("Yanlış şifre")
                    }
                }
            } else {
                refresh()
            }
        }
        card("Normal", normalInfo) {
            if (katiOn) {
                toast("Zaten Katı")
            } else {
                Store.setTags(this, key, Store.tags(this, key) or 1)
                Filter.touch()
                refresh()
            }
        }
        card("Sıkı (süreli)", "Süre dolana kadar kaldırılamaz. Süre bitince kendiliğinden kalkar.") {
            if (katiOn) {
                toast("Zaten Katı")
            } else {
                pickDuration("$title: Sıkı süre") { ms, txt ->
                    confirm("Geri dönüş yok", "$title $txt boyunca engelli kalacak. Kısaltılamaz. Devam edilsin mi?") {
                        Clock.add(this, "is_$key", ms)
                        Filter.touch()
                        refresh()
                    }
                }
            }
        }
        card("Katı (kalıcı)", "Süre yok. Kaldırmak için Katı şifresi ve 24 saat bekleme gerekir.") {
            if (katiOn) {
                toast("Zaten Katı")
            } else {
                katiEnable(key, title) {
                    Filter.touch()
                    refresh()
                }
            }
        }

        if (katiOn) {
            val c = UI.card(this)
            c.addView(UI.tv(this, "Katı kaldırma", 15f, UI.TXT, true))
            katiExit(c, key, title, refresh)
            col.addView(c, UI.lp(this, 12))
        }

        show(v, back)
        val run = object : Runnable {
            override fun run() {
                if (pendTv != null && !Store.katiOn(this@FilterActivity, pendKey)) {
                    pendRef?.invoke()
                    return
                }
                st.text = "Şu an: " + Filter.levelText(this@FilterActivity, id)
                pendTv?.text = "Kaldırma bekleniyor, kalan: " + fmtLeft(Store.katiExitLeft(this@FilterActivity, pendKey))
                h.postDelayed(this, 1000)
            }
        }
        tickR = run
        run.run()
    }

    // ---------- ana ekran ----------

    private fun home() {
        pendTv = null
        val (v, col) = UI.page(this)
        hdr(col, "Filtreler ve engeller") { finish() }
        col.addView(
            UI.tv(this, "Her satıra dokun, seviye seç: Serbest, Normal, Sıkı (süreli) ya da Katı (kalıcı).", 13f, UI.DIM),
            UI.lp(this, 4)
        )

        col.addView(UI.label(this, "DNS filtresi (müstehcen siteler)"), UI.lp(this, 16))
        col.addView(UI.rowBtn(this, "DNS filtresi", Filter.dnsSummary(this)) { dnsScreen() }, UI.lp(this, 6))

        col.addView(UI.label(this, "Uygulama kategorileri"), UI.lp(this, 16))
        for (cat in Filter.cats) {
            col.addView(UI.rowBtn(this, cat.name, Filter.levelText(this, cat.id)) {
                levelScreen(cat.id, cat.name, cat.info, "Şifreyle açılır.") { home() }
            }, UI.lp(this, 6))
        }

        col.addView(UI.label(this, "Kelime engelleri"), UI.lp(this, 16))
        for (g in Filter.groups) {
            col.addView(UI.rowBtn(this, g.name, Filter.levelText(this, "w_" + g.id)) { wordsScreen(g) }, UI.lp(this, 6))
        }
        col.addView(
            UI.rowBtn(this, "VPN ve proxy kelimeleri", Filter.levelText(this, "vpnword")) {
                levelScreen(
                    "vpnword", "VPN ve proxy kelimeleri",
                    "Play Store, Galaxy Store ve uygulama yükleyicide \"vpn\" ya da \"proxy\" geçince, tarayıcılarda \"ücretsiz vpn\" gibi ifadeler görününce engellenir. VPN indirmeyi engeller.",
                    "Açık. Kapatmak için yönetici şifresi gerekir."
                ) { home() }
            }, UI.lp(this, 6)
        )
        col.addView(UI.switchRow(this, "Tüm uygulamalarda kelime tara", Filter.scanAllApps(this)) { on ->
            if (!on && Filter.wordsLocked(this)) {
                toast("Kelime filtresi açıkken kapatılamaz")
                h.post { home() }
            } else {
                Filter.sp(this).edit().putBoolean("scan_all", on).apply()
            }
        }, UI.lp(this, 12))
        col.addView(
            UI.tv(this, "Kapalıyken sadece tarayıcı, arama, sosyal, video ve mağaza uygulamaları taranır. Açıkken her uygulama taranır, sohbetlerde yanlış alarm olabilir.", 12f, UI.DIM),
            UI.lp(this, 4)
        )
        show(v) { finish() }
    }

    // ---------- kelime listesi ----------

    private fun wordsScreen(g: Filter.Grp) {
        pendTv = null
        val back: () -> Unit = { home() }
        val (v, col) = UI.page(this)
        hdr(col, g.name, back)
        col.addView(UI.tv(this, g.info, 13f, UI.DIM), UI.lp(this, 4))
        col.addView(UI.rowBtn(this, "Seviye", Filter.levelText(this, "w_" + g.id)) {
            levelScreen("w_" + g.id, g.name, g.info, "Açık. Kapatmak için yönetici şifresi gerekir.") { wordsScreen(g) }
        }, UI.lp(this, 12))
        val locked = Filter.blk(this, "w_" + g.id).kind > 0
        col.addView(UI.label(this, "Kelimeler"), UI.lp(this, 16))
        val ws = Filter.words(this, g.id)
        if (ws.isEmpty()) {
            col.addView(UI.tv(this, "Liste boş.", 13f, UI.DIM), UI.lp(this, 6))
        }
        for (w in ws) {
            val row = UI.card(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.addView(UI.tv(this, w, 15f), LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(UI.button(this, "Sil") {
                if (locked) {
                    toast("Filtre açıkken kelime silinemez")
                } else {
                    Filter.removeWord(this, g.id, w)
                    wordsScreen(g)
                }
            })
            col.addView(row, UI.lp(this, 6))
        }
        col.addView(UI.button(this, "Kelime ekle", UI.ACC) {
            inputDialog("Yeni kelime", "En az 3 harf") { s ->
                if (Filter.addWord(this, g.id, s)) wordsScreen(g) else toast("En az 3 harf yaz")
            }
        }, UI.lp(this, 14))
        col.addView(UI.button(this, "Silinen varsayılanları geri getir") {
            Filter.resetWords(this, g.id)
            wordsScreen(g)
        }, UI.lp(this, 8))
        show(v, back)
    }

    // ---------- DNS ----------

    private fun dnsScreen() {
        pendTv = null
        val back: () -> Unit = { home() }
        val (v, col) = UI.page(this)
        hdr(col, "DNS filtresi", back)
        col.addView(
            UI.tv(this, "Müstehcen siteleri telefon genelinde DNS düzeyinde engeller (Özel DNS). Tarayıcıların ve uygulamaların hepsi etkilenir.", 13f, UI.DIM),
            UI.lp(this, 4)
        )

        val can = Filter.canWrite(this)
        val st = UI.card(this)
        st.addView(
            UI.tv(
                this,
                "Şu an: " + (if (Filter.dnsOn(this)) "Özel DNS açık, " + Filter.dnsCurrent(this) else "Özel DNS kapalı"),
                14f, UI.TXT, true
            )
        )
        st.addView(
            UI.tv(this, "Yazma izni: " + (if (can) "Tamam" else "Eksik"), 13f, if (can) green else red),
            UI.lp(this, 4)
        )
        col.addView(st, UI.lp(this, 10))

        if (!can) {
            col.addView(UI.tv(this, "İzin için Bugjaeger kabuğunda bir kere çalıştır:", 13f, UI.DIM), UI.lp(this, 8))
            val cmd = UI.tv(this, adbCmd, 13f, UI.TXT)
            cmd.setTextIsSelectable(true)
            col.addView(cmd, UI.lp(this, 4))
            col.addView(UI.button(this, "Komutu kopyala") { copy(adbCmd) }, UI.lp(this, 8))
        }

        col.addView(UI.label(this, "Sağlayıcı"), UI.lp(this, 16))
        val cur = Filter.dnsHost(this)
        for ((name, host) in Filter.dnsList) {
            col.addView(UI.rowBtn(this, name, host + (if (host == cur) "  (seçili)" else "")) {
                if (Filter.blk(this, "dns").kind >= 2) {
                    toast("DNS kilitli")
                } else {
                    Filter.setDnsHost(this, host)
                    dnsScreen()
                }
            }, UI.lp(this, 6))
        }
        col.addView(UI.rowBtn(this, "Kendi adresim", "Özel DNS ana makine adı yaz") {
            if (Filter.blk(this, "dns").kind >= 2) {
                toast("DNS kilitli")
            } else {
                inputDialog("DNS ana makine adı", "ornek.dns.com") { s ->
                    Filter.setDnsHost(this, s)
                    dnsScreen()
                }
            }
        }, UI.lp(this, 6))

        col.addView(UI.button(this, "DNS filtresini uygula", UI.ACC) {
            if (!Filter.canWrite(this)) {
                toast("Önce yazma iznini ver (yukarıdaki komut)")
            } else if (Filter.applyDns(this, Filter.dnsHost(this))) {
                toast("Uygulandı")
                dnsScreen()
            } else {
                toast("Uygulanamadı")
            }
        }, UI.lp(this, 14))
        col.addView(UI.button(this, "DNS filtresini kapat") {
            if (Filter.blk(this, "dns").kind > 0) {
                toast("Kilit açıkken kapatılamaz. Önce kilidi Serbest'e al.")
            } else if (!Filter.canWrite(this)) {
                toast("Yazma izni yok")
            } else {
                Filter.disableDns(this)
                toast("Kapatıldı")
                dnsScreen()
            }
        }, UI.lp(this, 8))
        col.addView(UI.button(this, "Özel DNS ayarını elle aç") {
            try {
                startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
            } catch (e: Exception) {
                toast("Açılamadı")
            }
        }, UI.lp(this, 8))

        col.addView(UI.label(this, "Kilit"), UI.lp(this, 16))
        col.addView(UI.rowBtn(this, "DNS kilidi", Filter.levelText(this, "dns")) {
            levelScreen(
                "dns", "DNS kilidi",
                "Normal: DNS değiştirilirse geri yüklenir. Sıkı ve Katı: Ayarlar'daki Özel DNS sayfasına girilemez ve DNS geri yüklenir.",
                "DNS değişirse geri yüklenir."
            ) { dnsScreen() }
        }, UI.lp(this, 6))
        col.addView(
            UI.tv(this, "Not: Chrome'daki \"Güvenli DNS\" ayarı sistem DNS'ini atlayabilir. Chrome'u Tarayıcılar kategorisiyle ya da kelime engeliyle birlikte kullan.", 12f, UI.DIM),
            UI.lp(this, 10)
        )
        show(v, back)
    }
}
