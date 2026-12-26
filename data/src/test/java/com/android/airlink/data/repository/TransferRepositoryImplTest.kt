package com.android.airlink.data.repository

import android.content.ContentResolver
import android.content.Context
import android.net.Network
import android.net.Uri
import android.os.Environment
import com.android.airlink.core.crypto.Base64Compat
import com.android.airlink.core.crypto.CryptoEngineImpl
import com.android.airlink.core.sockets.connection.SecureChannel
import com.android.airlink.core.sockets.protocol.AckPayload
import com.android.airlink.core.sockets.protocol.CompletePayload
import com.android.airlink.core.sockets.protocol.FileMetadataPayload
import com.android.airlink.core.sockets.protocol.PacketType
import com.android.airlink.core.sockets.protocol.StartTransferPayload
import com.android.airlink.core.storage.prefs.EncryptedPrefs
import com.android.airlink.data.apps.InstalledApps
import com.android.airlink.data.connection.NearbyConnectionCoordinator
import com.android.airlink.data.transfer.MAX_PREVIEW_BYTES
import com.android.airlink.data.transfer.Previews
import com.android.airlink.domain.model.Device
import com.android.airlink.domain.model.PickedFile
import com.android.airlink.domain.model.TransferJob
import com.android.airlink.domain.model.TransferRecord
import com.android.airlink.domain.model.TransferStatus
import com.android.airlink.domain.model.VisibilityMode
import com.android.airlink.domain.repository.DiscoveryRepository
import com.android.airlink.domain.repository.HistoryRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.SocketFactory

/** Runs the real transfer code over local sockets; only Android and the radio layer are faked. */
class TransferRepositoryImplTest {

    companion object {
        private const val RECEIVE_PORT = 8888
        private const val FILE_URI = "content://files/photo"
        private val content = ByteArray(300_000) { (it % 251).toByte() }
        private val crypto = CryptoEngineImpl()
        private val history = CopyOnWriteArrayList<TransferRecord>()
        private val downloads: File = Files.createTempDirectory("airlink").toFile()
        private val coordinator = mockk<NearbyConnectionCoordinator>(relaxed = true)
        private val prefs = mockk<EncryptedPrefs>(relaxed = true)
        private val preview = ByteArray(200) { it.toByte() }
        private val apps = mockk<InstalledApps> {
            every { describe("com.example") } returns PickedFile("Example.apks", content.size.toLong())
            every { open("com.example") } answers { ByteArrayInputStream(content) }
        }
        private val previews = mockk<Previews> { coEvery { load(any()) } returns preview }
        private lateinit var repository: TransferRepositoryImpl

        // One instance for all tests: it listens on a fixed port.
        @BeforeClass
        @JvmStatic
        fun createRepository() {
            mockkStatic(Uri::class, Environment::class)
            every { Uri.parse(any()) } answers {
                mockk { every { scheme } returns "file"; every { lastPathSegment } returns "photo.jpg" }
            }
            every { Uri.fromFile(any()) } answers { mockk() }
            every { Environment.getExternalStoragePublicDirectory(any()) } returns downloads

            val resolver = mockk<ContentResolver> {
                every { getType(any()) } returns "image/jpeg"
                // No size column, as with some cloud providers.
                every { openInputStream(any()) } answers { ByteArrayInputStream(content) }
            }
            val context = mockk<Context> { every { contentResolver } returns resolver }
            every { prefs.getDeviceId() } returns "me"
            every { prefs.getDeviceName() } returns "My phone"
            val historyRepository = mockk<HistoryRepository> {
                coEvery { insertRecord(any()) } answers { history += firstArg<TransferRecord>() }
            }
            val maya = Device("maya", "Maya", "Pixel 9", "", "", 1, bleAddress = "AA:BB")
            val discovery = mockk<DiscoveryRepository>(relaxed = true) {
                every { observeNearbyDevices() } returns flowOf(listOf(maya))
            }
            repository = TransferRepositoryImpl(context, crypto, prefs, coordinator, historyRepository, discovery, apps, previews)
        }
    }

    // As scanned from a QR code: no Bluetooth address.
    private val scannedMaya = Device("maya", "Maya", "Pixel 9", "", "", 1)

    @Before
    fun reset() {
        history.clear()
        downloads.listFiles()?.forEach { it.delete() }
        every { prefs.getVisibilityMode() } returns VisibilityMode.EVERYONE
    }

    // ---- Sending

    @Test
    fun sendsAFileToAPhoneScannedByQrCode() = test {
        val received = java.io.ByteArrayOutputStream()
        val statuses = send { channel, start ->
            channel.ack(start.jobId, true)
            while (received.size() < content.size) received.write(channel.readEncryptedBytes(PacketType.FILE_CHUNK))
            channel.readJson(PacketType.VERIFY, FileMetadataPayload.serializer())
            channel.ack(start.jobId, true)
            channel.readJson(PacketType.COMPLETE, CompletePayload.serializer())
        }
        assertEquals(TransferStatus.SUCCESS, statuses.last().status)
        assertTrue(statuses.any { it.status == TransferStatus.WAITING_FOR_ACCEPT })
        assertArrayEquals(content, received.toByteArray())
        assertEquals(content.size.toLong(), awaitHistory().fileSize)
    }

    @Test
    fun sendsAnInstalledAppWithItsPicture() = test {
        var offered: StartTransferPayload? = null
        val statuses = send("app:com.example") { channel, start ->
            offered = start
            channel.ack(start.jobId, true)
            var left = content.size
            while (left > 0) left -= channel.readEncryptedBytes(PacketType.FILE_CHUNK).size
            channel.readJson(PacketType.VERIFY, FileMetadataPayload.serializer())
            channel.ack(start.jobId, true)
            channel.readJson(PacketType.COMPLETE, CompletePayload.serializer())
        }
        assertEquals(TransferStatus.SUCCESS, statuses.last().status)
        assertEquals(listOf("Example.apks"), statuses.last().fileNames)
        assertArrayEquals(preview, Base64Compat.decode(offered!!.previewBase64!!))
    }

    @Test
    fun declinedTransferEnds() = test {
        val statuses = send { channel, start -> channel.ack(start.jobId, false) }
        assertEquals(TransferStatus.REJECTED, statuses.last().status)
        assertEquals(TransferStatus.REJECTED, awaitHistory().status)
    }

    @Test
    fun cancellingWhileWaitingIsNotAFailure() = test {
        val statuses = send { channel, start ->
            repository.cancelTransfer(start.jobId)
            assertTrue(channel.isPeerGone(5_000))
        }
        assertEquals(TransferStatus.CANCELLED, statuses.last().status)
        assertEquals(TransferStatus.CANCELLED, awaitHistory().status)
    }

    @Test
    fun lostConnectionFailsWithAReason() = test {
        val statuses = send { channel, _ -> channel.close() }
        assertEquals(TransferStatus.FAILED, statuses.last().status)
        assertEquals("The connection to Maya was lost.", statuses.last().error)
    }

    // ---- Receiving

    @Test
    fun receivesAFileWithoutTrustingItsName() = test {
        val sender = connectAsSender()
        val jobId = sender.offer("../../photo.jpg")
        awaitStatus(jobId, TransferStatus.WAITING_FOR_ACCEPT)
        repository.acceptTransfer(jobId)
        sender.sendContent(jobId)
        awaitStatus(jobId, TransferStatus.SUCCESS)
        assertArrayEquals(content, File(downloads, "photo.jpg").readBytes())
        sender.close()
    }

    @Test
    fun showsThePreviewButNotAnOversizedOne() = test {
        for ((sent, shown) in listOf(preview to true, ByteArray(MAX_PREVIEW_BYTES + 100) to false)) {
            val sender = connectAsSender()
            val jobId = sender.offer("photo.jpg", preview = Base64Compat.encode(sent))
            awaitStatus(jobId, TransferStatus.WAITING_FOR_ACCEPT)
            val job = repository.observeActiveTransfers().first().first { it.id == jobId }
            assertEquals(shown, job.preview?.contentEquals(sent) == true)
            assertEquals(shown, job.preview != null)
            sender.close()
        }
    }

    @Test
    fun requestDisappearsWhenTheSenderLeaves() = test {
        val sender = connectAsSender()
        val jobId = sender.offer("photo.jpg")
        awaitStatus(jobId, TransferStatus.WAITING_FOR_ACCEPT)
        sender.close()
        awaitStatus(jobId, TransferStatus.CANCELLED)
    }

    @Test
    fun oneFailureLeavesOtherTransfersAlone() = test {
        val broken = connectAsSender()
        val healthy = connectAsSender()
        val brokenId = broken.offer("broken.jpg")
        val healthyId = healthy.offer("healthy.jpg")
        listOf(brokenId, healthyId).forEach {
            awaitStatus(it, TransferStatus.WAITING_FOR_ACCEPT)
            repository.acceptTransfer(it)
            awaitStatus(it, TransferStatus.TRANSFERRING)
        }
        broken.close()
        awaitStatus(brokenId, TransferStatus.FAILED)
        healthy.sendContent(healthyId)
        awaitStatus(healthyId, TransferStatus.SUCCESS)
        assertFalse("partial file is removed", File(downloads, "broken.jpg").exists())
        healthy.close()
    }

    @Test
    fun filesThatArrivedBeforeAFailureAreKept() = test {
        val sender = connectAsSender()
        val jobId = sender.offer("first.jpg", "second.jpg")
        awaitStatus(jobId, TransferStatus.WAITING_FOR_ACCEPT)
        repository.acceptTransfer(jobId)
        assertTrue(sender.readJson(PacketType.ACK, AckPayload.serializer()).accepted)
        sender.sendFile(jobId)
        sender.close()
        awaitStatus(jobId, TransferStatus.FAILED)

        val job = repository.observeActiveTransfers().first().first { it.id == jobId }
        assertEquals(1, job.filesDone)
        assertTrue(job.connectionLost)
        assertArrayEquals(content, File(downloads, "first.jpg").readBytes())
        while (history.size < 2) delay(20)
        assertEquals(
            listOf("first.jpg" to TransferStatus.SUCCESS, "second.jpg" to TransferStatus.FAILED),
            history.map { it.fileName to it.status }
        )
        assertEquals(content.size.toLong(), history.last().fileSize)
    }

    @Test
    fun hiddenPhoneRefusesConnections() = test {
        every { prefs.getVisibilityMode() } returns VisibilityMode.HIDDEN
        val sender = SecureChannel(connect(), crypto)
        assertFalse(sender.performClientHandshake("maya", "Maya", "Pixel 9", 1))
        assertTrue(sender.rejectedByPeer)
        sender.close()
    }

    // ---- Helpers

    private fun test(block: suspend CoroutineScope.() -> Unit) = runBlocking(Dispatchers.IO) {
        withTimeout(20_000, block)
    }

    /** Sends one file to a fake receiver, which takes over once it has read the offer. */
    private suspend fun CoroutineScope.send(
        uri: String = FILE_URI,
        receiver: suspend (SecureChannel, StartTransferPayload) -> Unit
    ): List<TransferJob> = ServerSocket(0).use { server ->
        val network = mockk<Network> { every { socketFactory } returns SocketFactory.getDefault() }
        // Only the address found by scanning works; the scanned code has none.
        coEvery { coordinator.establishOutgoing("AA:BB", any(), any()) } returns
            NearbyConnectionCoordinator.OutgoingConnection(network, "localhost", server.localPort)
        val peer = async {
            val channel = SecureChannel(server.accept(), crypto)
            assertTrue(channel.performServerHandshake("maya", "Maya", "Pixel 9", 1))
            val start = channel.readJson(PacketType.START_TRANSFER, StartTransferPayload.serializer())
            channel.readJson(PacketType.FILE_METADATA, FileMetadataPayload.serializer())
            receiver(channel, start)
            channel.close()
        }
        repository.sendFiles(scannedMaya, listOf(uri)).toList().also { peer.await() }
    }

    private suspend fun connect(): Socket {
        while (true) {
            try {
                return Socket("localhost", RECEIVE_PORT)
            } catch (_: java.net.ConnectException) {
                delay(50) // The server is still starting.
            }
        }
    }

    private suspend fun connectAsSender() = SecureChannel(connect(), crypto).also {
        assertTrue(it.performClientHandshake("maya", "Maya", "Pixel 9", 1))
    }

    private fun SecureChannel.offer(vararg names: String, preview: String? = null): String {
        val jobId = UUID.randomUUID().toString()
        writeJson(
            PacketType.START_TRANSFER,
            StartTransferPayload(jobId, names.size, names.size * content.size.toLong(), preview),
            StartTransferPayload.serializer()
        )
        names.forEach { writeJson(PacketType.FILE_METADATA, metadata(jobId, it), FileMetadataPayload.serializer()) }
        return jobId
    }

    private fun SecureChannel.sendContent(jobId: String) {
        assertTrue(readJson(PacketType.ACK, AckPayload.serializer()).accepted)
        sendFile(jobId)
        writeJson(PacketType.COMPLETE, CompletePayload(jobId), CompletePayload.serializer())
    }

    private fun SecureChannel.sendFile(jobId: String) {
        content.asIterable().chunked(64 * 1024).forEach { writeEncryptedBytes(PacketType.FILE_CHUNK, it.toByteArray()) }
        val hash = Base64Compat.encode(MessageDigest.getInstance("SHA-256").digest(content))
        writeJson(PacketType.VERIFY, metadata(jobId, "x").copy(sha256Base64 = hash), FileMetadataPayload.serializer())
        assertTrue(readJson(PacketType.ACK, AckPayload.serializer()).accepted)
    }

    private fun metadata(jobId: String, name: String) =
        FileMetadataPayload(jobId, 0, name, content.size.toLong(), "image/jpeg", "")

    private fun SecureChannel.ack(jobId: String, accepted: Boolean) =
        writeJson(PacketType.ACK, AckPayload(accepted, jobId), AckPayload.serializer())

    private suspend fun awaitStatus(jobId: String, status: TransferStatus) {
        repository.observeActiveTransfers().first { jobs -> jobs.any { it.id == jobId && it.status == status } }
    }

    private suspend fun awaitHistory(): TransferRecord {
        while (history.isEmpty()) delay(20)
        return history.single()
    }
}
