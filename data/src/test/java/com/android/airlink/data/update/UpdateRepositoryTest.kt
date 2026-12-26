package com.android.airlink.data.update

import android.content.Context
import com.android.airlink.domain.model.UpdateState
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread
import kotlin.random.Random

/** Runs the updater against a local stand-in for GitHub. */
class UpdateRepositoryTest {

    @get:Rule
    val cache = TemporaryFolder()

    private val apk = Random(1).nextBytes(700_000)
    private val server = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
    private val base get() = "http://127.0.0.1:${server.localPort}"
    private val verifier = mockk<ApkVerifier>()
    private val ranges = mutableListOf<String?>()

    private var tag: String? = "v1.2.0"
    private var listedSize = apk.size
    private var failuresLeft = 0
    private var supportsRanges = true

    private lateinit var repository: UpdateRepositoryImpl
    private lateinit var answering: Thread

    @Before
    fun setUp() {
        answering = thread(isDaemon = true) {
            // Ends when the socket is closed.
            runCatching { while (true) server.accept().use { runCatching { answer(it) } } }
        }
        every { verifier.installedVersionCode } returns 1_001_000
        every { verifier.findProblem(any()) } returns null
        val context = mockk<Context> { every { cacheDir } returns cache.root }
        repository = UpdateRepositoryImpl(context, ReleaseClient("$base/latest", retryDelayMs = 1), verifier)
    }

    @After
    fun stopServer() {
        server.close()
        // Until its thread ends, a closed server can still answer one more request.
        answering.join(5_000)
    }

    private fun answer(socket: Socket) {
        val lines = socket.getInputStream().bufferedReader().lineSequence().takeWhile { it.isNotEmpty() }.toList()
        val range = lines.firstOrNull { it.startsWith("Range: ") }?.removePrefix("Range: ")
        val output = socket.getOutputStream()
        fun head(status: String, length: Int, extra: String = "") =
            output.write("HTTP/1.1 $status\r\nContent-Length: $length\r\nConnection: close\r\n$extra\r\n".toByteArray())

        if (lines.first().startsWith("GET /latest")) {
            val body = tag?.let {
                """{"tag_name":"$it","body":"- Faster","draft":false,"assets":[{"name":"notes.txt","size":1,"url":"x"},""" +
                    """{"name":"AirLink.apk","size":$listedSize,"url":"$base/apk"}]}"""
            }.orEmpty().toByteArray()
            head(if (tag == null) "404 Not Found" else "200 OK", body.size)
            output.write(body)
            return
        }
        ranges += range
        val from = range?.takeIf { supportsRanges }?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
        if (from > 0) {
            head("206 Partial Content", apk.size - from, "Content-Range: bytes $from-${apk.size - 1}/${apk.size}\r\n")
        } else {
            head("200 OK", apk.size)
        }
        // A failure promises everything, then hangs up halfway.
        val until = if (failuresLeft-- > 0) 300_000 else apk.size
        output.write(apk, from, until - from)
        output.flush()
    }

    private val files get() = File(cache.root, "updates").list().orEmpty().toList()

    @Test
    fun versionCodes() {
        assertEquals(1_002_003L, versionCodeOf("v1.2.3"))
        assertEquals(2_000_000L, versionCodeOf("2.0.0"))
        listOf("v1.2", "nightly", "v1.2.3-beta", "v1.1000.0", "").forEach { assertNull(it, versionCodeOf(it)) }
    }

    @Test
    fun onlyNewerReleasesAreOffered() = runBlocking {
        for (other in listOf("v1.1.0", "v1.0.9", "v2.0.0-beta", null)) {
            tag = other
            repository.check()
            assertEquals("$other", UpdateState.UpToDate, repository.state.value)
        }
        tag = "v1.2.0"
        repository.check()
        val update = (repository.state.value as UpdateState.Available).update
        assertEquals("1.2.0", update.versionName)
        assertEquals("- Faster", update.notes)
    }

    @Test
    fun downloadCarriesOnAfterALostConnection() = runBlocking {
        failuresLeft = 1
        repository.check()
        repository.download()
        val ready = repository.state.value as UpdateState.Ready
        assertArrayEquals(apk, File(ready.apkPath).readBytes())
        assertEquals(2, ranges.size)
        assertTrue("resumed: ${ranges[1]}", ranges[1]!!.startsWith("bytes="))
        assertEquals(listOf("AirLink-1.2.0.apk"), files)
    }

    @Test
    fun startsOverWhenTheServerCannotResume() = runBlocking {
        failuresLeft = 1
        supportsRanges = false
        repository.check()
        repository.download()
        assertArrayEquals(apk, File((repository.state.value as UpdateState.Ready).apkPath).readBytes())
    }

    @Test
    fun anUpdateThatCannotBeInstalledIsRemoved() = runBlocking {
        every { verifier.findProblem(any()) } returns "Wrong key"
        repository.check()
        repository.download()
        assertEquals("Wrong key", (repository.state.value as UpdateState.Failed).message)
        assertTrue(files.isEmpty())
    }

    @Test
    fun aFileLargerThanAnnouncedIsRefused() = runBlocking {
        listedSize = 400_000
        repository.check()
        repository.download()
        assertTrue(repository.state.value is UpdateState.Failed)
        assertFalse("AirLink-1.2.0.apk" in files)
    }

    @Test
    fun offlineIsReportedAndOldFilesAreCleanedUp() = runBlocking {
        repository.check()
        repository.download()
        val later = UpdateRepositoryImpl(mockk { every { cacheDir } returns cache.root }, ReleaseClient("$base/latest", 1), verifier)
        every { verifier.installedVersionCode } returns 1_002_000
        later.check()
        assertEquals(UpdateState.UpToDate, later.state.value)
        assertTrue(files.isEmpty())

        stopServer()
        later.check()
        assertEquals(UpdateState.CheckFailed, later.state.value)
    }
}
