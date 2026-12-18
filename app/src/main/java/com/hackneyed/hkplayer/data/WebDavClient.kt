package com.hackneyed.hkplayer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.net.URLEncoder
import java.util.Base64
import javax.net.ssl.SSLSocketFactory

/**
 * Minimal WebDAV directory listing client (PROPFIND).
 *
 * Uses a raw HTTP/1.1 exchange instead of [java.net.HttpURLConnection]: some
 * runtimes reject non-standard methods like PROPFIND on the standard class,
 * while WebDAV servers are happy with a plain socket request.
 */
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
                .joinToString("/") { encodeSegment(it) }
            val target = if (encodedPath.isEmpty()) "$base/" else "$base/$encodedPath/"

            val (code, body) = request(target, username, password)
            if (code !in 200..299) throw IOException("WebDAV returned HTTP $code")
            parse(body, target)
        }
    }

    private fun request(
        target: String,
        username: String,
        password: String
    ): Pair<Int, String> {
        val uri = URI(target)
        val https = uri.scheme.equals("https", ignoreCase = true)
        val host = uri.host ?: throw IOException("Invalid server URL")
        val port = if (uri.port > 0) uri.port else if (https) 443 else 80
        val raw = Socket()
        raw.connect(InetSocketAddress(host, port), 10_000)
        raw.soTimeout = 20_000
        val socket = if (https) {
            (SSLSocketFactory.getDefault() as SSLSocketFactory)
                .createSocket(raw, host, port, true)
        } else {
            raw
        }
        socket.use {
            val path = uri.rawPath.ifEmpty { "/" } +
                (uri.rawQuery?.let { query -> "?$query" } ?: "")
            val writer = it.getOutputStream().bufferedWriter(Charsets.UTF_8)
            writer.write("PROPFIND $path HTTP/1.1\r\n")
            writer.write("Host: $host${if (uri.port > 0) ":${uri.port}" else ""}\r\n")
            writer.write("Depth: 1\r\n")
            writer.write("Content-Type: application/xml; charset=utf-8\r\n")
            writer.write("Connection: close\r\n")
            if (username.isNotBlank()) {
                val token = Base64.getEncoder().encodeToString("$username:$password".toByteArray())
                writer.write("Authorization: Basic $token\r\n")
            }
            writer.write("\r\n")
            writer.flush()

            val reader = BufferedReader(InputStreamReader(it.getInputStream(), Charsets.UTF_8))
            val statusLine = reader.readLine() ?: throw IOException("Empty response")
            val code = statusLine.split(' ').getOrNull(1)?.toIntOrNull()
                ?: throw IOException("Bad status: $statusLine")
            var contentLength = -1L
            var chunked = false
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                val name = line.substringBefore(':').trim()
                val value = line.substringAfter(':', "").trim()
                when {
                    name.equals("Content-Length", ignoreCase = true) -> {
                        contentLength = value.toLongOrNull() ?: -1L
                    }

                    name.equals("Transfer-Encoding", ignoreCase = true) -> {
                        chunked = value.contains("chunked", ignoreCase = true)
                    }
                }
            }
            val body = when {
                chunked -> readChunked(reader)
                contentLength >= 0 -> readExactly(reader, contentLength)
                else -> reader.readText()
            }
            return code to body
        }
    }

    private fun readExactly(reader: BufferedReader, length: Long): String {
        val buffer = CharArray(length.toInt())
        var read = 0
        while (read < buffer.size) {
            val count = reader.read(buffer, read, buffer.size - read)
            if (count < 0) break
            read += count
        }
        return String(buffer, 0, read)
    }

    private fun readChunked(reader: BufferedReader): String {
        val result = StringBuilder()
        while (true) {
            val sizeLine = reader.readLine() ?: break
            val size = sizeLine.substringBefore(';').trim().toIntOrNull(16) ?: break
            if (size == 0) {
                // Consume the trailing CRLF / trailers.
                while (true) {
                    val trailer = reader.readLine() ?: break
                    if (trailer.isEmpty()) break
                }
                break
            }
            result.append(readExactly(reader, size.toLong()))
            reader.readLine()
        }
        return result.toString()
    }

    private fun encodeSegment(segment: String): String =
        URLEncoder.encode(segment, "UTF-8").replace("+", "%20")

    internal fun parse(xml: String, target: String): List<Entry> {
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
            val name = nameOf(resolved)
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

    private fun nameOf(url: String): String =
        runCatching { URI(url.trimEnd('/')).path.substringAfterLast('/') }
            .getOrDefault(url.trimEnd('/').substringAfterLast('/'))

    private fun normalize(url: String): String =
        runCatching { URI(url).path.trimEnd('/').lowercase() }
            .getOrDefault(url.trimEnd('/').lowercase())
}
