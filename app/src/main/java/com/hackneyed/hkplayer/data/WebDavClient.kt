package com.hackneyed.hkplayer.data

import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** Minimal WebDAV directory listing client (PROPFIND). */
object WebDavClient {

    data class Entry(
        val name: String,
        val url: String,
        val isDirectory: Boolean,
        val sizeBytes: Long
    )

    suspend fun list(
        baseUrl: String,
        path: String,
        username: String,
        password: String
    ): Result<List<Entry>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl.trimEnd('/')
            val encodedPath = path.split('/')
                .filter { it.isNotBlank() }
                .joinToString("/") { Uri.encode(it) }
            val target = if (encodedPath.isEmpty()) "$base/" else "$base/$encodedPath/"

            val connection = URL(target).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "PROPFIND"
                connection.setRequestProperty("Depth", "1")
                connection.setRequestProperty("Content-Type", "application/xml; charset=utf-8")
                if (username.isNotBlank()) {
                    val token = Base64.encodeToString(
                        "$username:$password".toByteArray(),
                        Base64.NO_WRAP
                    )
                    connection.setRequestProperty("Authorization", "Basic $token")
                }
                connection.connectTimeout = 10_000
                connection.readTimeout = 20_000
                val code = connection.responseCode
                if (code !in 200..299) {
                    throw IOException("WebDAV returned HTTP $code")
                }
                val xml = connection.inputStream.bufferedReader().use { it.readText() }
                parse(xml, target)
            } finally {
                connection.disconnect()
            }
        }
    }

    private fun parse(xml: String, target: String): List<Entry> {
        val responseRegex = Regex(
            "<[^>]*response[^>]*>(.*?)</[^>]*response>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val hrefRegex = Regex(
            "<[^>]*href[^>]*>(.*?)</[^>]*href>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val sizeRegex = Regex(
            "<[^>]*getcontentlength[^>]*>(\\d+)<",
            RegexOption.IGNORE_CASE
        )
        val targetKey = normalize(target)
        return responseRegex.findAll(xml).mapNotNull { match ->
            val block = match.groupValues[1]
            val href = hrefRegex.find(block)?.groupValues?.get(1)?.trim() ?: return@mapNotNull null
            val resolved = resolve(target, href)
            if (normalize(resolved) == targetKey) return@mapNotNull null
            val isDirectory = block.contains("collection", ignoreCase = true)
            val name = Uri.decode(resolved.trimEnd('/').substringAfterLast('/'))
            if (name.isBlank()) return@mapNotNull null
            Entry(
                name = name,
                url = resolved,
                isDirectory = isDirectory,
                sizeBytes = sizeRegex.find(block)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            )
        }
            .distinctBy { it.url }
            .sortedWith(compareByDescending<Entry> { it.isDirectory }.thenBy { it.name.lowercase() })
            .toList()
    }

    private fun resolve(base: String, href: String): String =
        if (href.startsWith("http://") || href.startsWith("https://")) {
            href
        } else {
            runCatching { URI(base).resolve(href).toString() }.getOrDefault(href)
        }

    private fun normalize(url: String): String =
        Uri.decode(url).trimEnd('/').lowercase()
}
