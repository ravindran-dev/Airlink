package com.android.airlink.core.notification

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.android.airlink.core.logging.AirLinkLogger
import com.android.airlink.domain.model.TransferJob
import com.android.airlink.domain.model.TransferStatus
import com.android.airlink.domain.repository.TransferRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import javax.inject.Inject

@AndroidEntryPoint
class FileTransferService : Service() {

    @Inject
    lateinit var transferRepository: TransferRepository

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)
    private var activeJobCollector: Job? = null

    companion object {
        private const val TAG = "FileTransferService"
        const val CHANNEL_ID = "airlink_transfers_channel"
        const val NOTIFICATION_ID = 2026
        
        const val ACTION_ACCEPT = "com.android.airlink.ACTION_ACCEPT"
        const val ACTION_REJECT = "com.android.airlink.ACTION_REJECT"
        const val ACTION_CANCEL = "com.android.airlink.ACTION_CANCEL"
        const val EXTRA_JOB_ID = "extra_job_id"

        fun start(context: Context) {
            val intent = Intent(context, FileTransferService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, FileTransferService::class.java)
            context.stopService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, createInitialNotification())
        observeActiveTransfers()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.action?.let { action ->
            val jobId = intent.getStringExtra(EXTRA_JOB_ID)
            if (jobId != null) {
                when (action) {
                    ACTION_ACCEPT -> {
                        AirLinkLogger.d(TAG, "Accepted transfer $jobId via notification")
                        serviceScope.launch { transferRepository.acceptTransfer(jobId) }
                    }
                    ACTION_REJECT -> {
                        AirLinkLogger.d(TAG, "Rejected transfer $jobId via notification")
                        serviceScope.launch { transferRepository.rejectTransfer(jobId) }
                    }
                    ACTION_CANCEL -> {
                        AirLinkLogger.d(TAG, "Cancelled transfer $jobId via notification")
                        serviceScope.launch { transferRepository.cancelTransfer(jobId) }
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun observeActiveTransfers() {
        activeJobCollector = serviceScope.launch {
            // We combine incoming transfer request and active transfers list
            transferRepository.observeActiveTransfers().collectLatest { jobs ->
                val activeJob = jobs.firstOrNull { 
                    it.status == TransferStatus.TRANSFERRING ||
                    it.status == TransferStatus.PREPARING ||
                    it.status == TransferStatus.WAITING_FOR_ACCEPT
                }
                
                if (activeJob != null) {
                    updateNotification(activeJob)
                } else {
                    // Check for finished or empty list
                    val latestFinishedJob = jobs.firstOrNull {
                        it.status == TransferStatus.SUCCESS ||
                        it.status == TransferStatus.FAILED ||
                        it.status == TransferStatus.CANCELLED
                    }
                    if (latestFinishedJob != null) {
                        showFinishedNotification(latestFinishedJob)
                    }
                }
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "AirLink Active Transfers",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows progress and controls for active P2P transfers"
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun createInitialNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("AirLink")
            .setContentText("Ready to share files")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateNotification(job: TransferJob) {
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        when (job.status) {
            TransferStatus.WAITING_FOR_ACCEPT -> {
                val acceptIntent = Intent(this, FileTransferService::class.java).apply {
                    action = ACTION_ACCEPT
                    putExtra(EXTRA_JOB_ID, job.id)
                }
                val acceptPendingIntent = PendingIntent.getService(this, 1, acceptIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

                val rejectIntent = Intent(this, FileTransferService::class.java).apply {
                    action = ACTION_REJECT
                    putExtra(EXTRA_JOB_ID, job.id)
                }
                val rejectPendingIntent = PendingIntent.getService(this, 2, rejectIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

                builder.setContentTitle("Incoming Transfer")
                    .setContentText("Files from ${job.device.name} (${formatSize(job.totalSizeBytes)})")
                    .addAction(android.R.drawable.checkbox_on_background, "Accept", acceptPendingIntent)
                    .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Decline", rejectPendingIntent)
            }
            TransferStatus.PREPARING -> {
                builder.setContentTitle("Preparing Transfer")
                    .setContentText("Connecting to ${job.device.name}...")
                    .setProgress(100, 0, true)
            }
            TransferStatus.TRANSFERRING -> {
                val cancelIntent = Intent(this, FileTransferService::class.java).apply {
                    action = ACTION_CANCEL
                    putExtra(EXTRA_JOB_ID, job.id)
                }
                val cancelPendingIntent = PendingIntent.getService(this, 3, cancelIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

                val speedMb = job.speedBytesPerSecond / (1024 * 1024)
                val percent = (job.progress * 100).toInt()
                
                builder.setContentTitle(if (job.direction == com.android.airlink.domain.model.TransferDirection.SEND) "Sending Files" else "Receiving Files")
                    .setContentText("${job.fileNames.firstOrNull() ?: "File"} - $percent% (${String.format("%.1f", speedMb)} MB/s)")
                    .setProgress(100, percent, false)
                    .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelPendingIntent)
            }
            else -> {
                builder.setContentTitle("AirLink")
                    .setContentText("Processing...")
            }
        }

        notificationManager.notify(NOTIFICATION_ID, builder.build())
    }

    private fun showFinishedNotification(job: TransferJob) {
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)

        when (job.status) {
            TransferStatus.SUCCESS -> {
                builder.setContentTitle("Transfer Successful")
                    .setContentText("Successfully transferred ${job.fileNames.size} files")
            }
            TransferStatus.FAILED -> {
                builder.setContentTitle("Transfer Failed")
                    .setContentText(job.error ?: "An error occurred during transfer")
            }
            TransferStatus.CANCELLED -> {
                builder.setContentTitle("Transfer Cancelled")
                    .setContentText("Transfer was cancelled by user")
            }
            else -> return
        }

        // Use a unique ID for finished notifications so they don't overwrite the foreground one
        notificationManager.notify(NOTIFICATION_ID + 1, builder.build())
    }

    private fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val exp = (Math.log(bytes.toDouble()) / Math.log(1024.0)).toInt()
        val pre = "KMGTPE"[exp - 1]
        return String.format("%.1f %sB", bytes / Math.pow(1024.0, exp.toDouble()), pre)
    }

    override fun onDestroy() {
        activeJobCollector?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
