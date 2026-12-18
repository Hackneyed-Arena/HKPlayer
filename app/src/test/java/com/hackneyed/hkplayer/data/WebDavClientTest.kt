package com.hackneyed.hkplayer.data

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WebDavClientTest {

    private val multistatus = """
        <?xml version="1.0" encoding="utf-8"?>
        <D:multistatus xmlns:D="DAV:">
          <D:response>
            <D:href>/dav/</D:href>
            <D:propstat><D:prop><D:resourcetype><D:collection/></D:resourcetype></D:prop></D:propstat>
          </D:response>
          <D:response>
            <D:href>/dav/Sub/</D:href>
            <D:propstat><D:prop><D:resourcetype><D:collection/></D:resourcetype></D:prop></D:propstat>
          </D:response>
          <D:response>
            <D:href>/dav/Movie%20One.mp4</D:href>
            <D:propstat><D:prop><D:resourcetype/>
              <D:getcontentlength>1234</D:getcontentlength>
            </D:prop></D:propstat>
          </D:response>
          <D:response>
            <D:href>/dav/Movie%20One.srt</D:href>
            <D:propstat><D:prop><D:resourcetype/>
              <D:getcontentlength>99</D:getcontentlength>
            </D:prop></D:propstat>
          </D:response>
        </D:multistatus>
    """.trimIndent()

    @Test
    fun listsAndResolvesEntries() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        var seenMethod = ""
        server.createContext("/dav") { exchange ->
            seenMethod = exchange.requestMethod
            val body = multistatus.toByteArray()
            exchange.sendResponseHeaders(207, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val port = server.address.port
            val entries = WebDavClient
                .list("http://127.0.0.1:$port/dav", "", "", "")
                .getOrThrow()

            assertEquals("PROPFIND", seenMethod)
            // Directories first, then files by name.
            assertEquals(listOf("Sub", "Movie One.mp4", "Movie One.srt"), entries.map { it.name })
            assertTrue(entries.first().isDirectory)
            assertEquals(
                "http://127.0.0.1:$port/dav/Movie%20One.mp4",
                entries[1].url
            )
            assertEquals(1234L, entries[1].sizeBytes)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun sendsBasicAuthWhenCredentialsAreSet() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        var auth: String? = null
        server.createContext("/dav") { exchange ->
            auth = exchange.requestHeaders.getFirst("Authorization")
            val body = multistatus.toByteArray()
            exchange.sendResponseHeaders(207, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val port = server.address.port
            WebDavClient.list("http://127.0.0.1:$port/dav", "", "user", "pass").getOrThrow()
            assertTrue(auth?.startsWith("Basic ") == true)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun httpErrorBecomesFailure() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/dav") { exchange ->
            exchange.sendResponseHeaders(501, -1)
            exchange.close()
        }
        server.start()
        try {
            val port = server.address.port
            val result = WebDavClient.list("http://127.0.0.1:$port/dav", "", "", "")
            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull()?.message?.contains("501") == true)
        } finally {
            server.stop(0)
        }
    }
}
