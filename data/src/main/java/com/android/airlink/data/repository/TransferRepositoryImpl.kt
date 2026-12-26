package com.android.airlink.data.repository

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.android.airlink.core.crypto.Base64Compat
import com.android.airlink.core.crypto.CryptoEngine
import com.android.airlink.core.logging.AirLinkLogger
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
import com.android.airlink.data.transfer.TransferProgress
import com.android.airlink.data.transfer.safeFileName
import com.android.airlink.data.transfer.uniqueFile
import com.android.airlink.domain.model.Device
import com.android.airlink.domain.model.PickedFile
import com.android.airlink.domain.model.TransferDirection
import com.android.airlink.domain.model.TransferJob
import com.android.airlink.domain.model.TransferRecord
import com.android.airlink.domain.model.TransferStatus
import com.android.airlink.domain.model.VisibilityMode
import com.android.airlink.domain.model.appPackageOf
import com.android.airlink.domain.repository.DiscoveryRepository
import com.android.airlink.domain.repository.HistoryRepository
import com.android.airlink.domain.repository.TransferRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

@Singleton
class TransferRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cryptoEngine: CryptoEngine,
    private val encryptedPrefs: EncryptedPrefs,
    private val connectionCoordinator: NearbyConnectionCoordinator,
    private val historyRepository: HistoryRepository,
    private val discoveryRepository: DiscoveryRepository,
    private val apps: InstalledApps,
    private val previews: Previews
) : TransferRepository {

    /** What happened to an incoming request while it was on screen. */
    private enum class Answer { ACCEPTED, DECLINED, SENDER_LEFT }

    /** A failure whose message is written for the user. */
    private class TransferException(message: String, cause: Throwable? = null) : Exception(message, cause)

    private val _activeTransfers = MutableStateFlow<List<TransferJob>>(emptyList())

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val pendingAnswers = ConcurrentHashMap<String, CompletableDeferred<Answer>>()
    private val activeSockets = ConcurrentHashMap<String, Socket>()
    private val sendWorkers = ConcurrentHashMap<String, Job>()

    companion object {
        private const val TAG = "TransferRepositoryImpl"
        private const val PORT = 8888
        private const val CHUNK_SIZE = 64 * 1024 // 64KB chunks
        private const val MAX_FILES = 10_000
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val HANDSHAKE_TIMEOUT_MS = 15_000
        // Longest silence tolerated once data should be flowing.
        private const val IDLE_TIMEOUT_MS = 60_000
        private const val PEER_CHECK_MS = 250
        private const val SERVER_RETRY_MS = 3_000L
        private const val FIND_KNOWN_DEVICE_MS = 4_000L
        private const val FIND_NEW_DEVICE_MS = 20_000L
    }

    init {
        startServerSocket()
    }

    override fun observeActiveTransfers(): Flow<List<TransferJob>> = _activeTransfers.asStateFlow()

    override fun observeIncomingTransferRequest(): Flow<TransferJob?> = _activeTransfers
        .map { jobs ->
            jobs.lastOrNull {
                it.direction == TransferDirection.RECEIVE && it.status == TransferStatus.WAITING_FOR_ACCEPT
            }
        }
        .distinctUntilChanged()

    // ---------------------------------------------------------------- Receiving

    private fun startServerSocket() {
        scope.launch {
            while (isActive) {
                try {
                    ServerSocket().use { server ->
                        // Must be set before binding, or a restart can fail with "address in use".
                        server.reuseAddress = true
                        server.bind(InetSocketAddress(PORT))
                        AirLinkLogger.i(TAG, "TCP ServerSocket started on port $PORT")
                        while (isActive) {
                            val socket = server.accept()
                            launch { handleIncomingSocket(socket) }
                        }
                    }
                } catch (e: IOException) {
                    AirLinkLogger.e(e, "TCP ServerSocket stopped, retrying")
                }
                delay(SERVER_RETRY_MS)
            }
        }
    }

    private suspend fun handleIncomingSocket(socket: Socket) {
        connectionCoordinator.incomingSessionStarted()
        var channel: SecureChannel? = null
        var sink: DownloadSink? = null
        var job: TransferJob? = null
        try {
            socket.tcpNoDelay = true
            socket.keepAlive = true
            socket.soTimeout = HANDSHAKE_TIMEOUT_MS
            channel = SecureChannel(socket, cryptoEngine)

            val myProfile = getLocalDeviceProfile()
            val handshakeSuccess = channel.performServerHandshake(
                myDeviceId = myProfile.id,
                myDeviceName = myProfile.name,
                myDeviceModel = myProfile.model,
                appVersion = myProfile.appVersion,
                acceptConnection = encryptedPrefs.getVisibilityMode() != VisibilityMode.HIDDEN
            )
            if (!handshakeSuccess) return

            val remoteDevice = Device(
                id = channel.remoteDeviceId ?: "unknown",
                name = channel.remoteDeviceName ?: "Unknown device",
                model = channel.remoteDeviceModel ?: "",
                publicKeyBase64 = "",
                capabilities = "",
                appVersion = 1
            )

            val start = channel.readJson(PacketType.START_TRANSFER, StartTransferPayload.serializer())
            require(start.fileCount in 1..MAX_FILES) { "Invalid file count ${start.fileCount}" }
            require(_activeTransfers.value.none { it.id == start.jobId }) { "Duplicate job id" }
            val files = List(start.fileCount) {
                channel.readJson(PacketType.FILE_METADATA, FileMetadataPayload.serializer())
                    .let { meta -> meta.copy(fileName = safeFileName(meta.fileName)) }
            }
            require(files.all { it.fileSize >= 0 }) { "Invalid file size" }
            val totalBytes = files.sumOf { it.fileSize }

            val request = TransferJob(
                id = start.jobId,
                device = remoteDevice,
                fileNames = files.map { it.fileName },
                fileSizes = files.map { it.fileSize },
                totalSizeBytes = totalBytes,
                direction = TransferDirection.RECEIVE,
                status = TransferStatus.WAITING_FOR_ACCEPT,
                preview = decodePreview(start.previewBase64)
            )
            job = request
            activeSockets[request.id] = socket

            val answer = awaitAnswer(request, channel)
            if (answer == Answer.SENDER_LEFT) {
                finish(request, TransferStatus.CANCELLED)
                return
            }
            socket.soTimeout = IDLE_TIMEOUT_MS
            channel.writeJson(
                PacketType.ACK,
                AckPayload(accepted = answer == Answer.ACCEPTED, jobId = request.id),
                AckPayload.serializer()
            )
            if (answer == Answer.DECLINED) {
                finish(request, TransferStatus.REJECTED)
                return
            }

            job = request.copy(status = TransferStatus.TRANSFERRING)
            updateJob(job)

            val progress = TransferProgress(totalBytes)
            val savedUris = mutableListOf<String>()

            files.forEachIndexed { index, metadata ->
                val digest = MessageDigest.getInstance("SHA-256")
                val target = openDownloadSink(metadata.fileName, metadata.mimeType)
                sink = target

                var remaining = metadata.fileSize
                while (remaining > 0) {
                    val chunk = channel.readEncryptedBytes(PacketType.FILE_CHUNK)
                    if (chunk.isEmpty() || chunk.size > remaining) {
                        throw TransferException("${metadata.fileName} arrived damaged. Ask for it again.")
                    }
                    target.stream.write(chunk)
                    digest.update(chunk)
                    remaining -= chunk.size
                    if (progress.add(chunk.size)) {
                        job = progress.applyTo(job!!)
                        updateJob(job!!)
                    }
                }
                // Flush before confirming, so a full disk is reported as a failure.
                target.stream.close()

                val verify = channel.readJson(PacketType.VERIFY, FileMetadataPayload.serializer())
                val verified = Base64Compat.encode(digest.digest()) == verify.sha256Base64
                if (verified) {
                    target.finish(true)
                    savedUris += target.uri.toString()
                }
                channel.writeJson(
                    PacketType.ACK,
                    AckPayload(accepted = verified, jobId = request.id, fileIndex = index),
                    AckPayload.serializer()
                )
                if (!verified) {
                    throw TransferException("${metadata.fileName} arrived damaged. Ask for it again.")
                }
                sink = null
                job = progress.applyTo(job!!).copy(filesDone = index + 1, receivedUris = savedUris.toList())
                updateJob(job!!)
            }

            // Every file is already saved and verified, so a missing COMPLETE is not a failure.
            try {
                channel.readJson(PacketType.COMPLETE, CompletePayload.serializer())
            } catch (e: IOException) {
                AirLinkLogger.w(TAG, "Sender left before COMPLETE: ${e.message}")
            }

            updateJob(progress.applyTo(job!!).copy(
                status = TransferStatus.SUCCESS,
                progress = 1f
            ))
            recordFiles(job!!, files.size)
        } catch (e: Exception) {
            AirLinkLogger.e(e, "Error receiving files")
            job?.let { finishWithError(it, e) }
        } finally {
            // Discards a partly written file; does nothing if it was already published.
            sink?.finish(false)
            job?.let { activeSockets.remove(it.id) }
            channel?.close()
            closeQuietly(socket)
            // A lingering Wi-Fi Direct group would make this phone loop back to itself the next
            // time it sends (every group owner uses 192.168.49.1).
            connectionCoordinator.incomingSessionEnded()
        }
    }

    /** Shows the request and waits for an answer, noticing if the sender gives up meanwhile. */
    private suspend fun awaitAnswer(request: TransferJob, channel: SecureChannel): Answer = coroutineScope {
        val answer = CompletableDeferred<Answer>()
        // Registered before the request is published, so a fast tap can't be missed.
        pendingAnswers[request.id] = answer
        updateJob(request)
        try {
            val watcher = launch {
                while (isActive) {
                    if (channel.isPeerGone(PEER_CHECK_MS)) {
                        answer.complete(Answer.SENDER_LEFT)
                        break
                    }
                    delay(50)
                }
            }
            answer.await().also { watcher.cancel() }
        } finally {
            pendingAnswers.remove(request.id)
        }
    }

    // ---------------------------------------------------------------- Sending

    /**
     * The transfer runs in this repository's scope, so its result and history are recorded even if
     * the collector goes away. Collectors stop it explicitly with [cancelTransfer].
     */
    override fun sendFiles(device: Device, fileUris: List<String>): Flow<TransferJob> = flow {
        val initial = TransferJob(
            id = UUID.randomUUID().toString(),
            device = device,
            fileNames = emptyList(),
            totalSizeBytes = 0L,
            direction = TransferDirection.SEND,
            status = TransferStatus.PENDING
        )
        updateJob(initial)

        val worker = scope.launch(start = CoroutineStart.LAZY) { runSend(initial, fileUris) }
        sendWorkers[initial.id] = worker
        worker.invokeOnCompletion { sendWorkers.remove(initial.id) }
        worker.start()

        emitAll(
            _activeTransfers
                .mapNotNull { jobs -> jobs.firstOrNull { it.id == initial.id } }
                .distinctUntilChanged()
                .transformWhile {
                    emit(it)
                    !it.status.isFinished
                }
        )
    }.flowOn(Dispatchers.IO)

    private suspend fun runSend(initial: TransferJob, fileUris: List<String>) {
        val device = initial.device
        var job = initial.copy(status = TransferStatus.PREPARING)
        var channel: SecureChannel? = null
        var socket: Socket? = null
        try {
            updateJob(job)
            val files = fileUris.mapIndexed { index, uri -> describeFile(job.id, index, uri) }
            job = job.copy(
                fileNames = files.map { it.fileName },
                fileSizes = files.map { it.fileSize },
                totalSizeBytes = files.sumOf { it.fileSize }
            )
            updateJob(job)
            val preview = previews.load(fileUris.first())

            val myProfile = getLocalDeviceProfile()

            // Ask the peer (over BLE) to host a Wi-Fi Direct group, join it, and route the socket
            // over that network.
            val connection = connectionCoordinator.establishOutgoing(
                bleAddress = findBleAddress(device),
                myId = myProfile.id,
                myName = myProfile.name
            ) ?: throw TransferException(
                "Couldn't connect to ${device.name}. Keep the phones close, with AirLink open on both."
            )

            socket = connection.network.socketFactory.createSocket()
            activeSockets[job.id] = socket
            coroutineContext.ensureActive()
            socket.connect(InetSocketAddress(connection.host, connection.port), CONNECT_TIMEOUT_MS)
            socket.tcpNoDelay = true
            socket.keepAlive = true
            socket.soTimeout = HANDSHAKE_TIMEOUT_MS
            channel = SecureChannel(socket, cryptoEngine)

            val handshakeSuccess = channel.performClientHandshake(
                myDeviceId = myProfile.id,
                myDeviceName = myProfile.name,
                myDeviceModel = myProfile.model,
                appVersion = myProfile.appVersion
            )
            if (!handshakeSuccess) {
                throw TransferException(
                    if (channel.rejectedByPeer) "${device.name} has receiving turned off."
                    else "Couldn't set up a secure connection to ${device.name}. Try again."
                )
            }
            // Catches a socket that looped back to our own server as well as a wrong phone.
            if (channel.remoteDeviceId != device.id) {
                throw TransferException("Reached a different phone than ${device.name}. Try again.")
            }

            channel.writeJson(
                PacketType.START_TRANSFER,
                StartTransferPayload(job.id, files.size, job.totalSizeBytes, preview?.let(Base64Compat::encode)),
                StartTransferPayload.serializer()
            )
            files.forEach { channel.writeJson(PacketType.FILE_METADATA, it, FileMetadataPayload.serializer()) }

            job = job.copy(status = TransferStatus.WAITING_FOR_ACCEPT)
            updateJob(job)

            // The other person may take as long as they like to answer.
            socket.soTimeout = 0
            if (!channel.readJson(PacketType.ACK, AckPayload.serializer()).accepted) {
                finish(job, TransferStatus.REJECTED)
                return
            }
            socket.soTimeout = IDLE_TIMEOUT_MS

            job = job.copy(status = TransferStatus.TRANSFERRING)
            updateJob(job)

            val progress = TransferProgress(job.totalSizeBytes)
            val buffer = ByteArray(CHUNK_SIZE)
            files.forEachIndexed { index, metadata ->
                val digest = MessageDigest.getInstance("SHA-256")
                var fileBytes = 0L
                openForReading(fileUris[index], metadata.fileName).use { input ->
                    while (true) {
                        val read = readFile(metadata.fileName) { input.read(buffer) }
                        if (read == -1) break
                        if (read == 0) continue
                        coroutineContext.ensureActive()
                        fileBytes += read
                        if (fileBytes > metadata.fileSize) break
                        val chunk = if (read == buffer.size) buffer else buffer.copyOf(read)
                        digest.update(chunk)
                        channel.writeEncryptedBytes(PacketType.FILE_CHUNK, chunk)
                        if (progress.add(read)) {
                            job = progress.applyTo(job)
                            updateJob(job)
                        }
                    }
                }
                if (fileBytes != metadata.fileSize) {
                    throw TransferException("${metadata.fileName} changed while it was being sent. Try again.")
                }

                channel.writeJson(
                    PacketType.VERIFY,
                    metadata.copy(sha256Base64 = Base64Compat.encode(digest.digest())),
                    FileMetadataPayload.serializer()
                )
                if (!channel.readJson(PacketType.ACK, AckPayload.serializer()).accepted) {
                    throw TransferException("${metadata.fileName} arrived damaged. Try again.")
                }
                job = progress.applyTo(job).copy(filesDone = index + 1)
                updateJob(job)
            }

            channel.writeJson(PacketType.COMPLETE, CompletePayload(job.id), CompletePayload.serializer())
            updateJob(progress.applyTo(job).copy(status = TransferStatus.SUCCESS, progress = 1f))
            recordFiles(progress.applyTo(job), files.size)
        } catch (e: Exception) {
            AirLinkLogger.e(e, "Error sending files")
            finishWithError(job, e)
        } finally {
            activeSockets.remove(job.id)
            channel?.close()
            socket?.let(::closeQuietly)
            connectionCoordinator.releaseOutgoing()
        }
    }

    /**
     * Finds the phone's current BLE address. Phones change it regularly, and a phone paired by QR
     * code has none yet, so prefer what the scanner sees right now over what was stored.
     */
    private suspend fun findBleAddress(device: Device): String {
        discoveryRepository.startDiscovery()
        val timeout = if (device.bleAddress == null) FIND_NEW_DEVICE_MS else FIND_KNOWN_DEVICE_MS
        val current = withTimeoutOrNull(timeout) {
            discoveryRepository.observeNearbyDevices()
                .mapNotNull { devices -> devices.firstOrNull { it.id == device.id }?.bleAddress }
                .first()
        }
        return current ?: device.bleAddress ?: throw TransferException(
            "Can't find ${device.name} nearby. Open AirLink on it and check that it's visible."
        )
    }

    // ---------------------------------------------------------------- User actions

    override fun acceptTransfer(jobId: String) {
        pendingAnswers[jobId]?.complete(Answer.ACCEPTED)
    }

    override fun rejectTransfer(jobId: String) {
        pendingAnswers[jobId]?.complete(Answer.DECLINED)
    }

    override fun cancelTransfer(jobId: String) {
        _activeTransfers.update { list ->
            list.map {
                if (it.id == jobId && !it.status.isFinished) it.copy(status = TransferStatus.CANCELLED) else it
            }
        }
        sendWorkers[jobId]?.cancel()
        // Closing the socket interrupts blocking reads and writes, which cancellation can't.
        activeSockets.remove(jobId)?.let { socket -> scope.launch { closeQuietly(socket) } }
    }

    // ---------------------------------------------------------------- Bookkeeping

    /** Publishes [job]. A finished job stays as it is, so late progress can't undo a cancel. */
    private fun updateJob(job: TransferJob) {
        _activeTransfers.update { list ->
            val index = list.indexOfFirst { it.id == job.id }
            when {
                index == -1 -> list + job
                list[index].status.isFinished -> list
                else -> list.toMutableList().apply { set(index, job) }
            }
        }
    }

    private suspend fun finishWithError(job: TransferJob, error: Exception) = finish(
        job.copy(connectionLost = error is IOException && !isStorageFull(error)),
        TransferStatus.FAILED,
        describeFailure(error, job.device.name)
    )

    /** Ends [job] without success, keeping CANCELLED if the user already cancelled it. */
    private suspend fun finish(job: TransferJob, status: TransferStatus, error: String? = null) {
        updateJob(job.copy(status = status, error = error))
        val finalStatus = _activeTransfers.value.firstOrNull { it.id == job.id }?.status ?: status
        if (finalStatus == TransferStatus.SUCCESS) return
        // Files that arrived before the transfer stopped are kept, so they are listed as such.
        recordFiles(job, job.filesDone)
        record(
            job = job,
            status = finalStatus,
            fileName = job.fileNames.drop(job.filesDone).joinToString(", ").ifEmpty { "Unknown file" },
            fileSize = job.totalSizeBytes - job.fileSizes.take(job.filesDone).sum()
        )
    }

    /** Records the first [count] files of [job] as transferred. */
    private suspend fun recordFiles(job: TransferJob, count: Int) {
        repeat(count) { index ->
            record(
                job = job,
                status = TransferStatus.SUCCESS,
                fileName = job.fileNames[index],
                fileSize = job.fileSizes[index],
                durationMs = job.elapsedMs,
                speedBytesPerSecond = job.speedBytesPerSecond,
                storagePath = job.receivedUris.getOrElse(index) { "" }
            )
        }
    }

    // NonCancellable: a cancelled transfer still belongs in the history.
    private suspend fun record(
        job: TransferJob,
        status: TransferStatus,
        fileName: String,
        fileSize: Long,
        durationMs: Long = 0L,
        speedBytesPerSecond: Double = 0.0,
        storagePath: String = ""
    ) = withContext(NonCancellable) {
        try {
            historyRepository.insertRecord(
                TransferRecord(
                    id = UUID.randomUUID().toString(),
                    fileName = fileName,
                    fileSize = fileSize,
                    direction = job.direction,
                    status = status,
                    deviceId = job.device.id,
                    deviceName = job.device.name,
                    timestamp = System.currentTimeMillis(),
                    durationMs = durationMs,
                    speedBytesPerSecond = speedBytesPerSecond,
                    storagePath = storagePath
                )
            )
        } catch (e: Exception) {
            AirLinkLogger.w(TAG, "Failed to record transfer history: ${e.message}")
        }
    }

    private fun describeFailure(error: Exception, deviceName: String): String = when {
        error is TransferException -> error.message.orEmpty()
        isStorageFull(error) -> "There isn't enough free storage."
        error is IOException -> "The connection to $deviceName was lost."
        else -> "Something went wrong with $deviceName. Try again."
    }

    private fun isStorageFull(error: Exception) = error.message?.contains("ENOSPC") == true

    private fun closeQuietly(socket: Socket) {
        try {
            socket.close()
        } catch (e: IOException) {
            AirLinkLogger.w(TAG, "Error closing socket: ${e.message}")
        }
    }

    private fun getLocalDeviceProfile(): Device {
        val keyPair = cryptoEngine.getOrCreateIdentityKeyPair()
        return Device(
            id = encryptedPrefs.getDeviceId(),
            name = encryptedPrefs.getDeviceName(),
            model = Build.MODEL ?: "Android Device",
            publicKeyBase64 = Base64Compat.encode(keyPair.public.encoded),
            capabilities = "P2P,ENC,WIFI_DIRECT,LAN",
            appVersion = 1
        )
    }

    // ---------------------------------------------------------------- Files

    override suspend fun describeFiles(fileUris: List<String>): List<PickedFile> = withContext(Dispatchers.IO) {
        fileUris.map { uri ->
            try {
                queryFile(uri)
            } catch (e: TransferException) {
                // Reported when the transfer starts.
                AirLinkLogger.w(TAG, "Couldn't describe a picked file: ${e.message}")
                PickedFile("File", null)
            }
        }
    }

    override suspend fun loadPreview(fileUri: String): ByteArray? = previews.load(fileUri)

    private fun decodePreview(base64: String?): ByteArray? {
        if (base64 == null || base64.length > MAX_PREVIEW_BYTES * 4 / 3 + 4) return null
        return try {
            Base64Compat.decode(base64)
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    private fun queryFile(uriString: String): PickedFile {
        appPackageOf(uriString)?.let { return readFile("this app") { apps.describe(it) } }
        val uri = Uri.parse(uriString)
        var name: String? = null
        var size: Long? = null
        if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
            readFile("this file") {
                context.contentResolver.query(uri, null, null, null, null)
            }?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameColumn != -1) name = cursor.getString(nameColumn)
                    val sizeColumn = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeColumn != -1 && !cursor.isNull(sizeColumn)) size = cursor.getLong(sizeColumn)
                }
            }
        }
        return PickedFile(
            name = name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file",
            sizeBytes = size?.takeIf { it > 0 }
        )
    }

    private fun describeFile(jobId: String, index: Int, uriString: String): FileMetadataPayload {
        val (fileName, size) = queryFile(uriString)
        return FileMetadataPayload(
            jobId = jobId,
            fileIndex = index,
            fileName = fileName,
            fileSize = size ?: countBytes(uriString, fileName),
            mimeType = mimeTypeOf(uriString, fileName),
            sha256Base64 = "" // Sent after the file, in VERIFY
        )
    }

    private fun mimeTypeOf(uriString: String, fileName: String): String {
        val type = when {
            appPackageOf(uriString) == null -> context.contentResolver.getType(Uri.parse(uriString))
            fileName.endsWith(".apk") -> "application/vnd.android.package-archive"
            else -> null
        }
        return type ?: "application/octet-stream"
    }

    /** Some providers don't report a size. The receiver needs the exact one, so count it. */
    private fun countBytes(uriString: String, fileName: String): Long =
        openForReading(uriString, fileName).use { input ->
            readFile(fileName) {
                val buffer = ByteArray(CHUNK_SIZE)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    total += read
                }
                total
            }
        }

    private fun openForReading(uriString: String, fileName: String) = readFile(fileName) {
        val app = appPackageOf(uriString)
        if (app != null) apps.open(app) else context.contentResolver.openInputStream(Uri.parse(uriString))
    } ?: throw TransferException("Couldn't open $fileName.")

    /** Separates "can't read the file" from connection errors, which are IOExceptions too. */
    private inline fun <T> readFile(fileName: String, block: () -> T): T = try {
        block()
    } catch (e: IOException) {
        throw TransferException("Couldn't read $fileName.", e)
    } catch (e: SecurityException) {
        throw TransferException("AirLink no longer has access to $fileName. Pick it again.", e)
    }

    /**
     * Opens a new file in the public Downloads folder: through MediaStore on Android 10+, directly
     * on older versions. Call [DownloadSink.finish] with true to publish it, or false to discard it.
     */
    private fun openDownloadSink(fileName: String, mimeType: String): DownloadSink {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw TransferException("Couldn't save $fileName to Downloads.")
            val stream = resolver.openOutputStream(uri)
                ?: throw TransferException("Couldn't save $fileName to Downloads.")
            return DownloadSink(stream, uri) { success ->
                if (success) {
                    val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                    resolver.update(uri, done, null, null)
                } else {
                    resolver.delete(uri, null, null)
                }
            }
        }
        @Suppress("DEPRECATION")
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        dir.mkdirs()
        val file = uniqueFile(dir, fileName)
        return DownloadSink(FileOutputStream(file), Uri.fromFile(file)) { success ->
            if (!success) file.delete()
        }
    }

    private class DownloadSink(
        val stream: OutputStream,
        val uri: Uri,
        private val onFinish: (Boolean) -> Unit
    ) {
        private var finished = false

        fun finish(success: Boolean) {
            if (finished) return
            finished = true
            try {
                stream.close()
            } catch (e: IOException) {
                AirLinkLogger.w(TAG, "Error closing download: ${e.message}")
            }
            onFinish(success)
        }
    }
}
