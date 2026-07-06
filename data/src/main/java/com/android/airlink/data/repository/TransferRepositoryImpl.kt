package com.android.airlink.data.repository

import android.content.ContentValues
import android.content.Context
import android.content.ContentResolver
import android.net.Uri
import android.provider.MediaStore
import android.os.Build
import android.os.Environment
import android.provider.OpenableColumns
import com.android.airlink.core.crypto.Base64Compat
import com.android.airlink.core.crypto.CryptoEngine
import com.android.airlink.core.logging.AirLinkLogger
import com.android.airlink.core.sockets.connection.SecureChannel
import com.android.airlink.data.connection.NearbyConnectionCoordinator
import com.android.airlink.core.sockets.protocol.*
import com.android.airlink.core.storage.prefs.EncryptedPrefs
import com.android.airlink.domain.model.*
import com.android.airlink.domain.repository.HistoryRepository
import com.android.airlink.domain.repository.TransferRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TransferRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cryptoEngine: CryptoEngine,
    private val encryptedPrefs: EncryptedPrefs,
    private val connectionCoordinator: NearbyConnectionCoordinator,
    private val historyRepository: HistoryRepository
) : TransferRepository {

    private val _activeTransfers = MutableStateFlow<List<TransferJob>>(emptyList())
    private val _incomingRequest = MutableStateFlow<TransferJob?>(null)
    
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var serverSocket: ServerSocket? = null
    private var isServerRunning = false
    
    private val pendingResponses = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private val activeChannels = ConcurrentHashMap<String, SecureChannel>()

    companion object {
        private const val TAG = "TransferRepositoryImpl"
        private const val PORT = 8888
        private const val CHUNK_SIZE = 64 * 1024 // 64KB chunks
    }

    init {
        startServerSocket()
    }

    override fun observeActiveTransfers(): Flow<List<TransferJob>> = _activeTransfers.asStateFlow()

    override fun observeIncomingTransferRequest(): Flow<TransferJob?> = _incomingRequest.asStateFlow()

    private fun startServerSocket() {
        if (isServerRunning) return
        isServerRunning = true
        scope.launch {
            try {
                serverSocket = ServerSocket(PORT).apply {
                    reuseAddress = true
                }
                AirLinkLogger.i(TAG, "TCP ServerSocket started on port $PORT")
                while (isActive && isServerRunning) {
                    val socket = serverSocket?.accept() ?: break
                    launch { handleIncomingSocket(socket) }
                }
            } catch (e: Exception) {
                AirLinkLogger.e(e, "Error in TCP ServerSocket loop")
            } finally {
                isServerRunning = false
            }
        }
    }

    private suspend fun handleIncomingSocket(socket: Socket) {
        var channel: SecureChannel? = null
        var currentSink: DownloadSink? = null
        var remoteDeviceForHistory: Device? = null
        val sessionStart = System.currentTimeMillis()
        try {
            channel = SecureChannel(socket, cryptoEngine)
            val myProfile = getLocalDeviceProfile()
            
            // 1. Handshake
            val handshakeSuccess = channel.performServerHandshake(
                myDeviceId = myProfile.id,
                myDeviceName = myProfile.name,
                myDeviceModel = myProfile.model,
                appVersion = myProfile.appVersion,
                acceptConnection = true
            )
            
            if (!handshakeSuccess) {
                channel.close()
                return
            }

            val remoteDevice = Device(
                id = channel.remoteDeviceId ?: "unknown",
                name = channel.remoteDeviceName ?: "Unknown Device",
                model = channel.remoteDeviceModel ?: "Unknown Model",
                publicKeyBase64 = "",
                capabilities = "",
                appVersion = 1
            )
            remoteDeviceForHistory = remoteDevice

            // 2. Read START_TRANSFER
            val startPayload = channel.readJson(PacketType.START_TRANSFER, StartTransferPayload.serializer())
            val jobId = startPayload.jobId
            activeChannels[jobId] = channel
            
            // 3. Read FILE_METADATA for all files
            val fileList = mutableListOf<FileMetadataPayload>()
            for (i in 0 until startPayload.fileCount) {
                val metadata = channel.readJson(PacketType.FILE_METADATA, FileMetadataPayload.serializer())
                fileList.add(metadata)
            }

            val fileNames = fileList.map { it.fileName }
            
            var job = TransferJob(
                id = jobId,
                device = remoteDevice,
                fileNames = fileNames,
                totalSizeBytes = startPayload.totalSizeBytes,
                direction = TransferDirection.RECEIVE,
                status = TransferStatus.WAITING_FOR_ACCEPT
            )
            updateJob(job)
            _incomingRequest.value = job

            // 4. Wait for Accept/Reject
            val deferred = CompletableDeferred<Boolean>()
            pendingResponses[jobId] = deferred
            
            val accepted = deferred.await()
            pendingResponses.remove(jobId)

            channel.writeJson(
                PacketType.ACK,
                AckPayload(accepted = accepted, jobId = jobId),
                AckPayload.serializer()
            )

            if (!accepted) {
                job = job.copy(status = TransferStatus.REJECTED)
                updateJob(job)
                recordHistory(
                    fileName = fileNames.joinToString(", "),
                    fileSize = startPayload.totalSizeBytes,
                    direction = TransferDirection.RECEIVE,
                    status = TransferStatus.REJECTED,
                    device = remoteDevice,
                    durationMs = System.currentTimeMillis() - sessionStart,
                    speedBytesPerSecond = 0.0,
                    storagePath = ""
                )
                channel.close()
                activeChannels.remove(jobId)
                return
            }

            job = job.copy(status = TransferStatus.TRANSFERRING)
            updateJob(job)
            _incomingRequest.value = null

            // 5. Read chunks and write to files (via MediaStore Downloads on Android 10+)
            var totalBytesRead = 0L
            val startTime = System.currentTimeMillis()
            val savedUris = mutableListOf<String>()

            for (i in 0 until startPayload.fileCount) {
                val metadata = fileList[i]
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                val sink = openDownloadSink(metadata.fileName, metadata.mimeType)
                currentSink = sink
                
                sink.stream.use { fos ->
                    var fileBytesRead = 0L
                    while (fileBytesRead < metadata.fileSize) {
                        val chunk = channel.readEncryptedBytes(PacketType.FILE_CHUNK)
                        fos.write(chunk)
                        digest.update(chunk)
                        fileBytesRead += chunk.size
                        totalBytesRead += chunk.size
                        
                        // Calculate stats
                        val elapsedMs = System.currentTimeMillis() - startTime
                        val speed = if (elapsedMs > 0) (totalBytesRead.toDouble() / (elapsedMs.toDouble() / 1000.0)) else 0.0
                        val progress = if (startPayload.totalSizeBytes > 0) (totalBytesRead.toFloat() / startPayload.totalSizeBytes.toFloat()) else 0.0f
                        val remainingBytes = startPayload.totalSizeBytes - totalBytesRead
                        val remainingSec = if (speed > 0) (remainingBytes.toDouble() / speed).toLong() else 0L

                        job = job.copy(
                            bytesTransferred = totalBytesRead,
                            progress = progress,
                            speedBytesPerSecond = speed,
                            timeRemainingSeconds = remainingSec,
                            status = TransferStatus.TRANSFERRING
                        )
                        updateJob(job)
                    }
                }
                
                // Read VERIFY hash and compare with the digest computed while writing
                val verifyPayload = channel.readJson(PacketType.VERIFY, FileMetadataPayload.serializer())
                val localHashBase64 = Base64Compat.encode(digest.digest())
                
                val verified = localHashBase64 == verifyPayload.sha256Base64
                channel.writeJson(
                    PacketType.ACK,
                    AckPayload(accepted = verified, jobId = jobId, fileIndex = i),
                    AckPayload.serializer()
                )
                
                // Finalize the download entry (or delete it on checksum mismatch)
                sink.finish(verified)
                currentSink = null
                if (verified) sink.uri?.let { savedUris.add(it.toString()) }

                if (!verified) {
                    throw IllegalStateException("Checksum verification failed for ${metadata.fileName}")
                }
            }

            // Read COMPLETE
            channel.readJson(PacketType.COMPLETE, CompletePayload.serializer())
            job = job.copy(status = TransferStatus.SUCCESS, progress = 1.0f, receivedUris = savedUris)
            updateJob(job)
            AirLinkLogger.i(TAG, "Receive job $jobId completed successfully!")

            val totalDurationMs = System.currentTimeMillis() - sessionStart
            val overallSpeed = if (totalDurationMs > 0) (totalBytesRead.toDouble() / (totalDurationMs / 1000.0)) else 0.0
            fileList.forEachIndexed { i, metadata ->
                recordHistory(
                    fileName = metadata.fileName,
                    fileSize = metadata.fileSize,
                    direction = TransferDirection.RECEIVE,
                    status = TransferStatus.SUCCESS,
                    device = remoteDevice,
                    durationMs = totalDurationMs,
                    speedBytesPerSecond = overallSpeed,
                    storagePath = savedUris.getOrElse(i) { "" }
                )
            }

        } catch (e: Exception) {
            AirLinkLogger.e(e, "Error receiving file over TCP socket")
            // Discard any partially written download
            try { currentSink?.finish(false) } catch (_: Exception) {}
            // Mark active job failed
            var failedJob: TransferJob? = null
            _activeTransfers.update { list ->
                list.map {
                    if (it.status == TransferStatus.TRANSFERRING) {
                        val updated = it.copy(status = TransferStatus.FAILED, error = e.localizedMessage)
                        failedJob = updated
                        updated
                    } else it
                }
            }
            val device = remoteDeviceForHistory
            if (device != null) {
                recordHistory(
                    fileName = failedJob?.fileNames?.joinToString(", ") ?: "Unknown file",
                    fileSize = failedJob?.totalSizeBytes ?: 0L,
                    direction = TransferDirection.RECEIVE,
                    status = TransferStatus.FAILED,
                    device = device,
                    durationMs = System.currentTimeMillis() - sessionStart,
                    speedBytesPerSecond = 0.0,
                    storagePath = ""
                )
            }
        } finally {
            channel?.close()
            socket.close()
            // Tear down the Wi-Fi Direct group we hosted for this session. A lingering group
            // would make this phone loop back to itself the next time IT tries to send
            // (every group owner uses 192.168.49.1).
            connectionCoordinator.tearDownHostedGroup()
        }
    }

    override fun sendFiles(device: Device, fileUris: List<String>): Flow<TransferJob> = flow {
        val jobId = UUID.randomUUID().toString()
        val sessionStart = System.currentTimeMillis()

        var job = TransferJob(
            id = jobId,
            device = device,
            fileNames = fileUris.map { getFileName(it) },
            totalSizeBytes = fileUris.sumOf { getFileSize(it) },
            direction = TransferDirection.SEND,
            status = TransferStatus.PENDING
        )
        
        emit(job)
        updateJob(job)

        var socket: Socket? = null
        var channel: SecureChannel? = null
        
        try {
            job = job.copy(status = TransferStatus.PREPARING)
            emit(job)
            updateJob(job)

            val myProfile = getLocalDeviceProfile()

            // Establish the Wi-Fi data channel: ask the peer (over BLE) to host a Wi-Fi Direct
            // group, join it, and route the socket over that network.
            val connection = connectionCoordinator.establishOutgoing(
                bleAddress = device.bleAddress,
                myId = myProfile.id,
                myName = myProfile.name
            ) ?: throw IllegalStateException("Could not establish a Wi-Fi connection to ${device.name}. Make sure it is nearby and awake.")

            // Connect TCP Socket over the joined peer-to-peer network
            socket = connection.network.socketFactory.createSocket(connection.host, connection.port)
            channel = SecureChannel(socket, cryptoEngine)
            activeChannels[jobId] = channel

            // Handshake
            val handshakeSuccess = channel.performClientHandshake(
                myDeviceId = myProfile.id,
                myDeviceName = myProfile.name,
                myDeviceModel = myProfile.model,
                appVersion = myProfile.appVersion
            )

            if (!handshakeSuccess) {
                throw IllegalStateException("Secure Handshake failed")
            }

            // Guard against loopback: if the peer identifies as ourselves, the socket looped
            // back to our own server (e.g. routing anomaly) — never "send files to yourself".
            if (channel.remoteDeviceId == myProfile.id) {
                throw IllegalStateException("Connection looped back to this device. Please try again.")
            }

            // Send START_TRANSFER
            channel.writeJson(
                PacketType.START_TRANSFER,
                StartTransferPayload(jobId = jobId, fileCount = fileUris.size, totalSizeBytes = job.totalSizeBytes),
                StartTransferPayload.serializer()
            )

            // Collect file metadata
            val fileMetaList = fileUris.mapIndexed { idx, uriStr ->
                val name = getFileName(uriStr)
                val size = getFileSize(uriStr)
                val mime = context.contentResolver.getType(Uri.parse(uriStr)) ?: "application/octet-stream"
                FileMetadataPayload(
                    jobId = jobId,
                    fileIndex = idx,
                    fileName = name,
                    fileSize = size,
                    mimeType = mime,
                    sha256Base64 = "" // Hash generated after sending
                )
            }

            // Send FILE_METADATA list
            fileMetaList.forEach {
                channel.writeJson(PacketType.FILE_METADATA, it, FileMetadataPayload.serializer())
            }

            // Read ACK response
            val ack = channel.readJson(PacketType.ACK, AckPayload.serializer())
            if (!ack.accepted) {
                job = job.copy(status = TransferStatus.REJECTED)
                emit(job)
                updateJob(job)
                recordHistory(
                    fileName = job.fileNames.joinToString(", "),
                    fileSize = job.totalSizeBytes,
                    direction = TransferDirection.SEND,
                    status = TransferStatus.REJECTED,
                    device = device,
                    durationMs = System.currentTimeMillis() - sessionStart,
                    speedBytesPerSecond = 0.0,
                    storagePath = ""
                )
                return@flow
            }

            job = job.copy(status = TransferStatus.TRANSFERRING)
            emit(job)
            updateJob(job)

            // Send chunks
            var totalBytesSent = 0L
            val startTime = System.currentTimeMillis()
            val buffer = ByteArray(CHUNK_SIZE)

            for (i in 0 until fileUris.size) {
                val uriStr = fileUris[i]
                val metadata = fileMetaList[i]
                val uri = Uri.parse(uriStr)
                
                var fileBytesSent = 0L
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                
                context.contentResolver.openInputStream(uri).use { inputStream ->
                    if (inputStream == null) throw java.io.FileNotFoundException("Could not open input stream for $uriStr")
                    
                    var bytesRead: Int
                    while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                        // Check cancel state
                        val activeJob = _activeTransfers.value.firstOrNull { it.id == jobId }
                        if (activeJob?.status == TransferStatus.CANCELLED) {
                            channel.writeJson(PacketType.CANCEL, CancelPayload(jobId, "User cancelled"), CancelPayload.serializer())
                            throw CancellationException("Transfer cancelled by user")
                        }

                        val chunkData = if (bytesRead == CHUNK_SIZE) buffer else buffer.copyOfRange(0, bytesRead)
                        digest.update(chunkData)
                        
                        channel.writeEncryptedBytes(PacketType.FILE_CHUNK, chunkData)
                        fileBytesSent += bytesRead
                        totalBytesSent += bytesRead
                        
                        // Calculate metrics
                        val elapsedMs = System.currentTimeMillis() - startTime
                        val speed = if (elapsedMs > 0) (totalBytesSent.toDouble() / (elapsedMs.toDouble() / 1000.0)) else 0.0
                        val progress = if (job.totalSizeBytes > 0) (totalBytesSent.toFloat() / job.totalSizeBytes.toFloat()) else 0.0f
                        val remainingBytes = job.totalSizeBytes - totalBytesSent
                        val remainingSec = if (speed > 0) (remainingBytes.toDouble() / speed).toLong() else 0L

                        job = job.copy(
                            bytesTransferred = totalBytesSent,
                            progress = progress,
                            speedBytesPerSecond = speed,
                            timeRemainingSeconds = remainingSec
                        )
                        emit(job)
                        updateJob(job)
                    }
                }

                // Send VERIFY hash
                val fileHashBase64 = Base64Compat.encode(digest.digest())
                channel.writeJson(
                    PacketType.VERIFY,
                    metadata.copy(sha256Base64 = fileHashBase64),
                    FileMetadataPayload.serializer()
                )

                // Read verification ACK
                val verifyAck = channel.readJson(PacketType.ACK, AckPayload.serializer())
                if (!verifyAck.accepted) {
                    throw IllegalStateException("Receiver verification failed for ${metadata.fileName}")
                }
            }

            // Send COMPLETE
            channel.writeJson(PacketType.COMPLETE, CompletePayload(jobId), CompletePayload.serializer())
            job = job.copy(status = TransferStatus.SUCCESS, progress = 1.0f)
            emit(job)
            updateJob(job)

            val totalDurationMs = System.currentTimeMillis() - sessionStart
            val overallSpeed = if (totalDurationMs > 0) (totalBytesSent.toDouble() / (totalDurationMs / 1000.0)) else 0.0
            fileMetaList.forEach { metadata ->
                recordHistory(
                    fileName = metadata.fileName,
                    fileSize = metadata.fileSize,
                    direction = TransferDirection.SEND,
                    status = TransferStatus.SUCCESS,
                    device = device,
                    durationMs = totalDurationMs,
                    speedBytesPerSecond = overallSpeed,
                    storagePath = ""
                )
            }

        } catch (e: Exception) {
            AirLinkLogger.e(e, "Error sending file over TCP socket")
            val finalStatus = if (e is CancellationException) TransferStatus.CANCELLED else TransferStatus.FAILED
            job = job.copy(status = finalStatus, error = e.localizedMessage)
            emit(job)
            updateJob(job)
            recordHistory(
                fileName = job.fileNames.joinToString(", "),
                fileSize = job.totalSizeBytes,
                direction = TransferDirection.SEND,
                status = finalStatus,
                device = device,
                durationMs = System.currentTimeMillis() - sessionStart,
                speedBytesPerSecond = 0.0,
                storagePath = ""
            )
        } finally {
            channel?.close()
            socket?.close()
            activeChannels.remove(jobId)
            connectionCoordinator.releaseOutgoing()
        }
    }.flowOn(Dispatchers.IO)

    override fun acceptTransfer(jobId: String) {
        pendingResponses[jobId]?.complete(true)
    }

    override fun rejectTransfer(jobId: String) {
        pendingResponses[jobId]?.complete(false)
    }

    override fun cancelTransfer(jobId: String) {
        _activeTransfers.update { list ->
            list.map {
                if (it.id == jobId) it.copy(status = TransferStatus.CANCELLED) else it
            }
        }
        activeChannels[jobId]?.close()
        activeChannels.remove(jobId)
    }

    private suspend fun recordHistory(
        fileName: String,
        fileSize: Long,
        direction: TransferDirection,
        status: TransferStatus,
        device: Device,
        durationMs: Long,
        speedBytesPerSecond: Double,
        storagePath: String
    ) {
        try {
            historyRepository.insertRecord(
                TransferRecord(
                    id = UUID.randomUUID().toString(),
                    fileName = fileName,
                    fileSize = fileSize,
                    direction = direction,
                    status = status,
                    deviceId = device.id,
                    deviceName = device.name,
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

    private fun updateJob(job: TransferJob) {
        _activeTransfers.update { list ->
            val index = list.indexOfFirst { it.id == job.id }
            if (index == -1) {
                list + job
            } else {
                list.toMutableList().apply { set(index, job) }
            }
        }
    }

    private suspend fun getLocalDeviceProfile(): Device {
        val keyPair = cryptoEngine.getOrCreateIdentityKeyPair()
        val pubKeyBase64 = Base64Compat.encode(keyPair.public.encoded)
        return Device(
            id = encryptedPrefs.getDeviceId(),
            name = encryptedPrefs.getDeviceName(),
            model = Build.MODEL ?: "Android Device",
            publicKeyBase64 = pubKeyBase64,
            capabilities = "P2P,ENC,WIFI_DIRECT,LAN",
            appVersion = 1
        )
    }

    private fun getFileName(uriString: String): String {
        val uri = Uri.parse(uriString)
        if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index != -1) return cursor.getString(index)
                }
            }
        }
        return uri.path?.substringAfterLast('/') ?: "unknown_file"
    }

    private fun getFileSize(uriString: String): Long {
        val uri = Uri.parse(uriString)
        if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (index != -1) return cursor.getLong(index)
                }
            }
        }
        return 0L
    }

    /**
     * Opens a sink into the public Downloads collection. On Android 10+ this goes through
     * MediaStore (scoped storage compliant); older versions write directly to the Downloads dir.
     * Call [DownloadSink.finish] with true to publish the file, or false to discard it.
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
                ?: throw IllegalStateException("Could not create Downloads entry for $fileName")
            val stream = resolver.openOutputStream(uri)
                ?: throw IllegalStateException("Could not open output stream for $fileName")
            return DownloadSink(stream, uri) { success ->
                if (success) {
                    val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                    resolver.update(uri, done, null, null)
                } else {
                    resolver.delete(uri, null, null)
                }
            }
        } else {
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, fileName)
            return DownloadSink(FileOutputStream(file), Uri.fromFile(file)) { success ->
                if (!success) file.delete()
            }
        }
    }

    private class DownloadSink(
        val stream: OutputStream,
        val uri: Uri?,
        private val onFinish: (Boolean) -> Unit
    ) {
        private var finished = false

        fun finish(success: Boolean) {
            if (finished) return
            finished = true
            try {
                stream.close()
            } catch (_: Exception) {
            }
            onFinish(success)
        }
    }
}
