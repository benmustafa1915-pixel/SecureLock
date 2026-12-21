package com.securelock.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings

// Filtreler: DNS filtresi, kelime engelleri, uygulama kategorileri.
// Her öğenin seviyesi (Serbest, Normal, Sıkı, Katı) Core.kt'deki Store/Policy/Clock ile tutulur.
object Filter {

    // MainActivity'den açılırken kısa süreli giriş izni (FilterActivity dışarıdan açılamaz)
    @Volatile
    var authUntil = 0L

    class Cat(val id: String, val name: String, val info: String, pkgs: List<String>, val dyn: Int) {
        val set: Set<String> = pkgs.toSet()
    }

    class Grp(val id: String, val name: String, val info: String, val defaults: List<String>)

    private val gamePkgs = listOf(
        "com.google.android.play.games", "com.roblox.client", "com.mojang.minecraftpe",
        "com.tencent.ig", "com.dts.freefireth", "com.supercell.brawlstars",
        "com.supercell.clashofclans", "com.supercell.clashroyale", "com.king.candycrushsaga",
        "com.innersloth.spacemafia", "com.kiloo.subwaysurf", "com.miHoYo.GenshinImpact",
        "com.activision.callofduty.shooter", "com.mobile.legends",
        "com.valvesoftware.android.steam.community", "com.nianticlabs.pokemongo",
        "com.samsung.android.game.gamehome"
    )

    private val socialPkgs = listOf(
        "com.instagram.android", "com.facebook.katana", "com.facebook.lite", "com.twitter.android",
        "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.snapchat.android",
        "com.reddit.frontpage", "com.pinterest", "com.discord", "com.tumblr",
        "com.linkedin.android", "com.instagram.barcelona"
    )

    private val videoPkgs = listOf(
        "com.google.android.youtube", "com.netflix.mediaclient", "tv.twitch.android.app",
        "com.amazon.avod.thirdpartyclient", "com.disney.disneyplus"
    )

    private val browserPkgs = listOf(
        "com.android.chrome", "com.sec.android.app.sbrowser", "org.mozilla.firefox",
        "org.mozilla.fenix", "com.microsoft.emmx", "com.opera.browser", "com.opera.mini.native",
        "com.brave.browser", "com.duckduckgo.mobile.android", "com.kiwibrowser.browser",
        "com.vivaldi.browser", "org.torproject.torbrowser"
    )

    private val storePkgs = listOf("com.android.vending", "com.sec.android.app.samsungapps")

    private val vpnKnown = listOf(
        "ch.protonvpn.android", "com.nordvpn.android", "com.expressvpn.vpn",
        "com.surfshark.vpnclient.android", "free.vpn.unblock.proxy.turbovpn",
        "hotspotshield.android.vpn", "com.windscribe.vpn", "com.tunnelbear.android",
        "de.mobileconcepts.cyberghost", "com.psiphon3", "com.cloudflare.onedotonedotonedotone",
        "com.freevpnintouch", "com.fast.free.unblock.thunder.vpn", "com.v2ray.ang",
        "org.torproject.android", "com.privateinternetaccess.android"
    )

    val browsers: Set<String> = browserPkgs.toSet()
    val stores: Set<String> = storePkgs.toSet()
    val installers: Set<String> = setOf(
        "com.google.android.packageinstaller", "com.samsung.android.packageinstaller",
        "com.android.packageinstaller"
    )
    private val socialSet: Set<String> = socialPkgs.toSet()
    private val videoSet: Set<String> = videoPkgs.toSet()
    private val extraScan: Set<String> = setOf("com.google.android.googlequicksearchbox")

    val cats: List<Cat> = listOf(
        Cat("games", "Oyunlar", "Oyun kategorisindeki ve bilinen oyun uygulamaları açılınca engellenir.", gamePkgs, 1),
        Cat("social", "Sosyal medya", "Instagram, Facebook, X, TikTok, Snapchat, Reddit gibi uygulamalar.", socialPkgs, 0),
        Cat("vpn", "VPN uygulamaları", "VPN hizmeti sağlayan tüm uygulamalar ve Ayarlar'daki VPN sayfası (Sıkı ve Katı seviyede).", vpnKnown, 2),
        Cat("browser", "Tarayıcılar", "Chrome, Samsung Internet, Firefox, Edge gibi tarayıcılar.", browserPkgs, 0),
        Cat("video", "Video ve diziler", "YouTube, Netflix, Twitch, Prime Video, Disney+.", videoPkgs, 0),
        Cat("store", "Uygulama mağazaları", "Play Store ve Galaxy Store: yeni uygulama indirmeyi engeller.", storePkgs, 0)
    )

    val groups: List<Grp> = listOf(
        Grp(
            "adult", "Yetişkin içerik kelimeleri",
            "Tarayıcı, arama, sosyal ve video uygulamalarında ekranda görünen bu kelimeler engellenir.",
            listOf(
                "porno", "porn", "pornhub", "xvideos", "xnxx", "xhamster", "xxx",
                "sikiş", "seks", "sex", "erotik", "hentai", "onlyfans",
                "redtube", "youporn", "brazzers", "chaturbate", "stripchat", "bongacams",
                "spankbang", "eporner", "tube8", "beeg", "livejasmin", "nhentai", "rule34"
            )
        ),
        Grp(
            "bet", "Bahis kelimeleri",
            "Bahis ve kumar kelimeleri ekranda görününce engellenir.",
            listOf("bahis", "casino", "kumar", "iddaa", "rulet", "jackpot")
        ),
        Grp("mine", "Kendi kelimelerim", "Kendi eklediğin kelimeler.", emptyList()),
        Grp(
            "incog", "Gizli sekme ifadeleri",
            "Tarayıcıda gizli sekme açıkken görünen ifadeler. Gizli sekmede gezmeyi engeller.",
            listOf("gizli moda geçtiniz", "gizli sekmedesiniz", "you've gone incognito", "gizli mod açık", "incognito tab")
        )
    )

    val dnsList: List<Pair<String, String>> = listOf(
        Pair("CleanBrowsing Aile: yetişkin ve VPN/proxy engeli", "family-filter-dns.cleanbrowsing.org"),
        Pair("CleanBrowsing Yetişkin", "adult-filter-dns.cleanbrowsing.org"),
        Pair("AdGuard Aile: yetişkin ve güvenli arama", "family.adguard-dns.com"),
        Pair("Cloudflare Aile: zararlı ve yetişkin", "family.cloudflare-dns.com")
    )

    private val vpnPhrases: List<String> = listOf(
        "vpn indir", "ücretsiz vpn", "free vpn", "vpn download", "vpn apk", "unblock site", "proxy sitesi",
        "protonvpn", "nordvpn", "expressvpn", "surfshark", "wireguard", "openvpn", "psiphon", "v2ray",
        "shadowsocks", "orbot", "hotspot shield", "windscribe", "tunnelbear", "cyberghost", "mullvad"
    ).map { norm(it) }

    private val vpnStoreWords: List<String> = listOf(
        "vpn", "proxy", "protonvpn", "nordvpn", "expressvpn", "surfshark", "wireguard",
        "openvpn", "psiphon", "v2ray", "shadowsocks", "orbot", "tor browser", "hotspot shield",
        "windscribe", "tunnelbear", "cyberghost", "mullvad", "1.1.1.1", "cloudflare warp"
    ).map { norm(it) }

    // ---------- kayit ve seviye ----------

    fun sp(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences("slf", Context.MODE_PRIVATE)

    fun key(id: String): String = "ui:flt_$id"

    fun blk(c: Context, id: String): Blk = Policy.blockInfo(c, key(id))

    fun active(c: Context, id: String): Boolean = blk(c, id).kind > 0

    fun levelText(c: Context, id: String): String {
        val k = key(id)
        val b = blk(c, id)
        return when (b.kind) {
            3 -> if (Store.katiExitPending(c, k)) "Katı (kaldırma bekleniyor)" else "Katı (kalıcı)"
            2 -> "Sıkı, kalan " + fmtLeft(b.left)
            1 -> "Normal"
            else -> "Serbest"
        }
    }

    // ---------- kelimeler ----------

    private val wcache = HashMap<String, List<String>>()
    private var wcAt = 0L
    private var actAt = 0L
    private var actVal = false

    private fun lines(s: String?): List<String> =
        (s ?: "").split("\n").map { it.trim() }.filter { it.isNotEmpty() }

    fun touch() {
        wcache.clear()
        actAt = 0L
    }

    fun words(c: Context, gid: String): List<String> {
        val n = System.currentTimeMillis()
        if (n - wcAt > 4000L) {
            wcache.clear()
            wcAt = n
        }
        val hit = wcache[gid]
        if (hit != null) return hit
        val g = groups.firstOrNull { it.id == gid } ?: return emptyList()
        val removed = lines(sp(c).getString("wr_$gid", "")).toSet()
        val out = ArrayList<String>()
        for (d in g.defaults) {
            val w = norm(d)
            if (w.isNotEmpty() && !removed.contains(w)) out.add(w)
        }
        for (x in lines(sp(c).getString("w_$gid", ""))) {
            if (!out.contains(x)) out.add(x)
        }
        wcache[gid] = out
        return out
    }

    fun addWord(c: Context, gid: String, raw: String): Boolean {
        val w = norm(raw)
        if (w.length < 3) return false
        val cur = lines(sp(c).getString("w_$gid", "")).toMutableList()
        if (!cur.contains(w)) {
            cur.add(w)
            sp(c).edit().putString("w_$gid", cur.joinToString("\n")).apply()
        }
        val rem = lines(sp(c).getString("wr_$gid", "")).toMutableList()
        if (rem.remove(w)) sp(c).edit().putString("wr_$gid", rem.joinToString("\n")).apply()
        touch()
        return true
    }

    fun removeWord(c: Context, gid: String, w: String) {
        val cur = lines(sp(c).getString("w_$gid", "")).toMutableList()
        if (cur.remove(w)) {
            sp(c).edit().putString("w_$gid", cur.joinToString("\n")).apply()
        } else {
            val rem = lines(sp(c).getString("wr_$gid", "")).toMutableList()
            if (!rem.contains(w)) {
                rem.add(w)
                sp(c).edit().putString("wr_$gid", rem.joinToString("\n")).apply()
            }
        }
        touch()
    }

    fun resetWords(c: Context, gid: String) {
        sp(c).edit().remove("wr_$gid").apply()
        touch()
    }

    // Kelime tam sözcük olarak geçiyor mu (kısa kelimeler tam eşleşir, 5+ harfli kelimeler ek alabilir)
    fun hasWord(t: String, w: String): Boolean {
        if (w.isEmpty()) return false
        val needAfter = w.length < 5
        var from = 0
        while (true) {
            val i = t.indexOf(w, from)
            if (i < 0) return false
            val before = if (i == 0) ' ' else t[i - 1]
            val ai = i + w.length
            val after = if (ai >= t.length) ' ' else t[ai]
            if (!before.isLetterOrDigit() && (!needAfter || !after.isLetterOrDigit())) return true
            from = i + 1
        }
    }

    fun scanAllApps(c: Context): Boolean = sp(c).getBoolean("scan_all", false)

    fun scanScope(c: Context, pkg: String): Boolean {
        if (scanAllApps(c)) return true
        return browsers.contains(pkg) || stores.contains(pkg) || installers.contains(pkg) ||
            socialSet.contains(pkg) || videoSet.contains(pkg) || extraScan.contains(pkg)
    }

    fun isStoreOrInstaller(pkg: String): Boolean = stores.contains(pkg) || installers.contains(pkg)

    fun anyWordActive(c: Context): Boolean {
        val n = System.currentTimeMillis()
        if (n - actAt > 3000L) {
            actVal = groups.any { active(c, "w_" + it.id) } || active(c, "vpnword") || active(c, "vpn")
            actAt = n
        }
        return actVal
    }

    fun wordsLocked(c: Context): Boolean = groups.any { active(c, "w_" + it.id) } || active(c, "vpnword")

    // Eşleşen grubun adını döndürür, yoksa null
    fun matchWord(c: Context, pkg: String, t: List<String>): String? {
        val isBrowser = browsers.contains(pkg) || extraScan.contains(pkg)
        for (g in groups) {
            if (g.id == "incog" && !browsers.contains(pkg)) continue
            if (!active(c, "w_" + g.id)) continue
            val ws = words(c, g.id)
            if (ws.isEmpty()) continue
            for (s in t) {
                for (w in ws) {
                    if (hasWord(s, w)) return g.name
                }
            }
        }
        if (active(c, "vpnword") || active(c, "vpn")) {
            if (isStoreOrInstaller(pkg)) {
                for (s in t) {
                    for (w in vpnStoreWords) {
                        if (s.contains(w)) return "VPN indirme"
                    }
                }
            } else if (isBrowser) {
                for (s in t) {
                    for (p in vpnPhrases) {
                        if (s.contains(p)) return "VPN"
                    }
                }
            }
        }
        return null
    }

    // ---------- kategoriler ----------

    private val gameCache = HashMap<String, Boolean>()
    private var vpnSet: Set<String> = emptySet()
    private var vpnAt = 0L

    private fun isGame(c: Context, pkg: String): Boolean {
        val cached = gameCache[pkg]
        if (cached != null) return cached
        val r = try {
            c.packageManager.getApplicationInfo(pkg, 0).category == ApplicationInfo.CATEGORY_GAME
        } catch (e: Exception) {
            false
        }
        gameCache[pkg] = r
        return r
    }

    // VPN hizmeti (VpnService) sağlayan tüm paketler
    private fun vpnInstalled(c: Context): Set<String> {
        val n = System.currentTimeMillis()
        if (n - vpnAt > 300000L || (vpnSet.isEmpty() && n - vpnAt > 20000L)) {
            val s = HashSet<String>()
            try {
                val list = c.packageManager.queryIntentServices(Intent("android.net.VpnService"), 0)
                for (ri in list) s.add(ri.serviceInfo.packageName)
            } catch (e: Exception) {
            }
            s.remove(c.packageName)
            vpnSet = s
            vpnAt = n
        }
        return vpnSet
    }

    private fun inCat(c: Context, cat: Cat, pkg: String): Boolean {
        if (cat.set.contains(pkg)) return true
        if (cat.dyn == 1) return isGame(c, pkg)
        if (cat.dyn == 2) return vpnInstalled(c).contains(pkg)
        return false
    }

    // Cihazda şu an aktif bir VPN bağlantısı var mı (hangi uygulama olursa olsun)
    fun isVpnActive(c: Context): Boolean {
        return try {
            val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        } catch (e: Exception) {
            false
        }
    }

    fun catsFor(c: Context, pkg: String): List<Cat> {
        val out = ArrayList<Cat>(2)
        for (cat in cats) {
            if (inCat(c, cat, pkg)) out.add(cat)
        }
        return out
    }

    // ---------- DNS ----------

    fun canWrite(c: Context): Boolean =
        c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    fun dnsHost(c: Context): String =
        sp(c).getString("dns_host", dnsList[0].second) ?: dnsList[0].second

    fun setDnsHost(c: Context, h: String) {
        sp(c).edit().putString("dns_host", h.trim()).apply()
    }

    fun dnsMode(c: Context): String =
        try {
            Settings.Global.getString(c.contentResolver, "private_dns_mode") ?: ""
        } catch (e: Exception) {
            ""
        }

    fun dnsCurrent(c: Context): String =
        try {
            Settings.Global.getString(c.contentResolver, "private_dns_specifier") ?: ""
        } catch (e: Exception) {
            ""
        }

    fun dnsOn(c: Context): Boolean = dnsMode(c) == "hostname" && dnsCurrent(c).isNotEmpty()

    fun applyDns(c: Context, host: String): Boolean {
        return try {
            Settings.Global.putString(c.contentResolver, "private_dns_specifier", host)
            Settings.Global.putString(c.contentResolver, "private_dns_mode", "hostname")
            sp(c).edit().putBoolean("dns_on", true).apply()
            true
        } catch (e: Exception) {
            false
        }
    }

    fun disableDns(c: Context): Boolean {
        return try {
            Settings.Global.putString(c.contentResolver, "private_dns_mode", "opportunistic")
            sp(c).edit().putBoolean("dns_on", false).apply()
            true
        } catch (e: Exception) {
            false
        }
    }

    // DNS kilidi açıksa DNS değiştirilirse geri yükler (GuardService her 15 saniyede çağırır)
    fun dnsKeep(c: Context) {
        val p = sp(c)
        if (!p.getBoolean("dns_on", false)) return
        if (!active(c, "dns")) return
        if (!canWrite(c)) return
        val want = dnsHost(c)
        if (dnsMode(c) != "hostname" || dnsCurrent(c) != want) applyDns(c, want)
    }

    fun dnsSummary(c: Context): String {
        val on = if (dnsOn(c)) "Açık: " + dnsCurrent(c) else "Kapalı"
        return on + "  |  Kilit: " + levelText(c, "dns")
    }
}
