package com.applitrieur.app.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.text.Html
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset

/** Titre et favicon d'un site ; null pour ce qui n'a pas pu être obtenu. */
class SiteInfo(val title: String?, val icon: Bitmap?)

/**
 * Adresse saisie par l'utilisateur, complétée par https:// si besoin.
 * Retourne null si ce n'est pas une adresse web.
 */
fun normalizeUrl(input: String): String? {
    val text = input.trim()
    if (text.isEmpty() || text.any { it.isWhitespace() }) return null
    val uri = Uri.parse(if ("://" in text.substringBefore('?')) text else "https://$text").normalizeScheme()
    val host = uri.host ?: return null
    if (uri.scheme != "http" && uri.scheme != "https") return null
    if ('.' !in host.trim('.')) return null
    return uri.toString()
}

/** Nom court d'un site : son domaine, sans « www. ». */
fun siteName(url: String): String = Uri.parse(url).host?.removePrefix("www.") ?: url

/**
 * Lit le titre et le favicon directement sur le site, sans service tiers :
 * personne d'autre ne sait quels liens sont rangés dans l'appli.
 */
object SiteInfoLoader {

    private const val MAX_HTML = 1024 * 1024
    private const val MAX_ICON = 2 * 1024 * 1024
    private const val MAX_ICON_PX = 2048
    private const val MAX_TRIES = 6

    private val LINK_TAG = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val TITLE_TAG = Regex("<title\\b[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val META_CHARSET = Regex("<meta\\b[^>]*charset\\s*=\\s*[\"']?([\\w-]+)", RegexOption.IGNORE_CASE)
    private val HEADER_CHARSET = Regex("charset\\s*=\\s*\"?([\\w-]+)", RegexOption.IGNORE_CASE)

    /** Appel réseau bloquant : à lancer hors du fil principal. */
    fun load(url: String): SiteInfo {
        var base = https(URL(url))
        var html = ""
        runCatching {
            get(base) { conn, body ->
                base = https(conn.url) // adresse après redirections
                if (conn.contentType.orEmpty().contains("html", ignoreCase = true)) {
                    html = decode(body.readAtMost(MAX_HTML), conn.contentType)
                }
            }
        }
        val title = TITLE_TAG.find(html)?.groupValues?.get(1)
            ?.let { unescape(it).replace(Regex("\\s+"), " ").trim() }
            ?.ifBlank { null }
        val candidates = iconUrls(html, base).take(MAX_TRIES) + URL(base, "/favicon.ico")
        val icon = candidates.distinctBy { it.toString() }
            .firstNotNullOfOrNull { runCatching { loadIcon(it) }.getOrNull() }
        return SiteInfo(title, icon)
    }

    /** Icônes déclarées par la page, de la plus grande à la plus petite. */
    private fun iconUrls(html: String, base: URL): List<URL> =
        LINK_TAG.findAll(html).mapNotNull { match ->
            val tag = match.value
            val rels = attribute(tag, "rel").orEmpty().lowercase().split(Regex("\\s+"))
            val touch = rels.any { it.startsWith("apple-touch-icon") }
            if ("icon" !in rels && !touch) return@mapNotNull null
            val href = attribute(tag, "href") ?: return@mapNotNull null
            val url = runCatching { https(URL(base, unescape(href).trim())) }.getOrNull() ?: return@mapNotNull null
            val size = attribute(tag, "sizes")?.lowercase()?.split(Regex("\\s+"))
                ?.mapNotNull { it.substringBefore('x').toIntOrNull() }?.maxOrNull()
                ?: if (touch) 180 else 16
            url to size
        }.sortedByDescending { it.second }.map { it.first }.toList()

    private fun attribute(tag: String, name: String): String? =
        Regex("\\s$name\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", RegexOption.IGNORE_CASE)
            .find(tag)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }

    /** Retourne null si le format n'est pas lisible par Android (SVG par exemple). */
    private fun loadIcon(url: URL): Bitmap? = get(url) { _, body ->
        val bytes = body.readAtMost(MAX_ICON)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth !in 1..MAX_ICON_PX || bounds.outHeight !in 1..MAX_ICON_PX) null
        else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    private fun <T> get(url: URL, block: (HttpURLConnection, InputStream) -> T): T {
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            // Sans cela, Android envoie le modèle du téléphone, et certains sites refusent.
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android; Mobile) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36")
            return conn.inputStream.use { block(conn, it) }
        } finally {
            conn.disconnect()
        }
    }

    /** Android bloque les connexions http non chiffrées : on tente la version https. */
    private fun https(url: URL): URL =
        if (url.protocol == "http") URL("https", url.host, if (url.port == 80) -1 else url.port, url.file) else url

    private fun decode(bytes: ByteArray, contentType: String?): String {
        val name = HEADER_CHARSET.find(contentType.orEmpty())?.groupValues?.get(1)
            ?: META_CHARSET.find(String(bytes, Charsets.ISO_8859_1))?.groupValues?.get(1)
        val charset = name?.let { runCatching { Charset.forName(it) }.getOrNull() } ?: Charsets.UTF_8
        return String(bytes, charset)
    }

    private fun unescape(text: String): String = Html.fromHtml(text, Html.FROM_HTML_MODE_LEGACY).toString()

    private fun InputStream.readAtMost(max: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (out.size() < max) {
            val n = read(buffer, 0, minOf(buffer.size, max - out.size()))
            if (n < 0) break
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }
}
