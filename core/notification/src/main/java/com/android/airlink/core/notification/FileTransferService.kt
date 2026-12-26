package com.android.airlink.core.notification

import android.app.ActivityManager
import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.android.airlink.core.logging.AirLinkLogger
import com.android.airlink.domain.format.formatFileCount
import com.android.airlink.domain.format.formatSize
import com.android.airlink.domain.format.formatSpeed
import com.android.airlink.domain.format.formatTimeLeft
import com.android.airlink.domain.format.summarizeNames
import com.android.airlink.domain.model.TransferDirection
import com.android.airlink.domain.model.TransferJob
import com.android.airlink.domain.model.TransferStatus
import com.android.airlink.domain.repository.TransferRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import javax.inject.Inject

@AndroidEntryPoint
class FileTransferService : Service() {

    @Inject
    lateinit var transferRepository: TransferRepository

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)
    private var activeJobCollector: Job? = null
    private val notificationManager by lazy { getSystemService(NotificationManager::class.java) }

    companion object {
        private const val TAG = "FileTransferService"
        const val CHANNEL_ID = "airlink_transfers_channel"
        const val REQUEST_CHANNEL_ID = "airlink_requests_channel"
        const val NOTIFICATION_ID = 2026
        const val FINISHED_NOTIFICATION_ID = NOTIFICATION_ID + 1
        const val REQUEST_NOTIFICATION_ID = NOTIFICATION_ID + 2
        private const val UPDATE_INTERVAL_MS = 500L
        private const val ACCENT = 0xFF0B4FD6.toInt()
        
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
            // Finished before this service started, so already reported or no longer news.
            val reported = transferRepository.observeActiveTransfers().first()
                .filter { it.status.isFinished }.mapTo(mutableSetOf()) { it.id }

            // Conflated and paced: Android drops notification updates that come too quickly, which
            // could lose the last one.
            transferRepository.observeActiveTransfers().conflate().collect { jobs ->
                jobs.filter { it.status.isFinished && reported.add(it.id) }.forEach(::showFinishedNotification)

                val request = jobs.lastOrNull {
                    it.direction == TransferDirection.RECEIVE && it.status == TransferStatus.WAITING_FOR_ACCEPT
                }
                if (request == null) {
                    notificationManager.cancel(REQUEST_NOTIFICATION_ID)
                } else {
                    showRequestNotification(request)
                }

                val running = jobs.lastOrNull { !it.status.isFinished && it != request }
                notificationManager.notify(
                    NOTIFICATION_ID,
                    if (running != null) progressNotification(running) else createInitialNotification()
                )
                delay(UPDATE_INTERVAL_MS)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Transfers",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows how a transfer is going"
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
            // Separate and important, so a request is noticed while another app is open.
            manager.createNotificationChannel(
                NotificationChannel(
                    REQUEST_CHANNEL_ID,
                    "Incoming files",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "Asks before another phone sends you files" }
            )
        }
    }

    private fun builder(channel: String, icon: Int) = NotificationCompat.Builder(this, channel)
        .setSmallIcon(icon)
        .setColor(ACCENT)
        .setContentIntent(openAppIntent())

    private fun createInitialNotification(): Notification = builder(CHANNEL_ID, R.drawable.ic_stat_receive)
        .setContentTitle("Ready to receive")
        .setContentText("Phones nearby can send you files")
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .build()

    /** Opens the app, or brings it forward if it is already open. */
    private fun openAppIntent(): PendingIntent? =
        packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

    private fun actionIntent(requestCode: Int, action: String, jobId: String): PendingIntent =
        PendingIntent.getService(
            this,
            requestCode,
            Intent(this, FileTransferService::class.java).setAction(action).putExtra(EXTRA_JOB_ID, jobId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun showRequestNotification(job: TransferJob) {
        notificationManager.notify(
            REQUEST_NOTIFICATION_ID,
            builder(REQUEST_CHANNEL_ID, R.drawable.ic_stat_receive)
                .setContentTitle("${job.device.name} wants to send you ${formatFileCount(job.fileNames.size)}")
                .setContentText("${formatSize(job.totalSizeBytes)}. ${summarizeNames(job.fileNames)}")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                // The open app already shows the request, and a pop-up would cover it.
                .setSilent(isAppOpen())
                .addAction(0, "Accept", actionIntent(1, ACTION_ACCEPT, job.id))
                .addAction(0, "Decline", actionIntent(2, ACTION_REJECT, job.id))
                .build()
        )
    }

    private fun isAppOpen(): Boolean {
        val state = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(state)
        // With no screen open, this service only gives the app IMPORTANCE_FOREGROUND_SERVICE.
        return state.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    private fun progressNotification(job: TransferJob): Notification {
        val isSending = job.direction == TransferDirection.SEND
        val builder = builder(CHANNEL_ID, if (isSending) R.drawable.ic_stat_send else R.drawable.ic_stat_receive)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "Cancel", actionIntent(3, ACTION_CANCEL, job.id))

        val name = job.device.name
        return when (job.status) {
            TransferStatus.WAITING_FOR_ACCEPT -> builder
                .setContentTitle("Waiting for $name")
                .setContentText("They need to accept the files")
                .setProgress(0, 0, true)
            TransferStatus.TRANSFERRING -> {
                val percent = (job.progress * 100).toInt()
                builder
                    .setContentTitle(if (isSending) "Sending to $name, $percent%" else "Receiving from $name, $percent%")
                    .setContentText(
                        if (job.speedBytesPerSecond > 0) {
                            "${formatSpeed(job.speedBytesPerSecond)}, " +
                                formatTimeLeft(job.timeRemainingSeconds).replaceFirstChar { it.lowercase() }
                        } else {
                            "Starting"
                        }
                    )
                    .setProgress(100, percent, false)
            }
            else -> builder
                .setContentTitle("Connecting to $name")
                .setContentText("Keep the phones close")
                .setProgress(0, 0, true)
        }.build()
    }

    private fun showFinishedNotification(job: TransferJob) {
        val name = job.device.name
        val isSending = job.direction == TransferDirection.SEND
        val files = formatFileCount(job.fileNames.size)
        val (title, text) = when (job.status) {
            TransferStatus.SUCCESS ->
                if (isSending) "Sent $files to $name" to summarizeNames(job.fileNames)
                else "$files from $name" to "Saved to Downloads"
            TransferStatus.FAILED ->
                (if (isSending) "Couldn\u2019t send everything to $name" else "Couldn\u2019t receive everything from $name") to
                    (job.error ?: "Try again.")
            // Whoever declined or cancelled on this phone doesn't need to be told.
            TransferStatus.REJECTED -> if (isSending) "$name declined the files" to "Nothing was sent" else return
            else -> return
        }
        val isSuccess = job.status == TransferStatus.SUCCESS
        val builder = builder(CHANNEL_ID, if (isSuccess) R.drawable.ic_stat_done else R.drawable.ic_stat_problem)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        if (isSuccess && !isSending) builder.addAction(0, "Open Downloads", openDownloadsIntent())

        // A separate ID, because the service keeps updating its own notification.
        notificationManager.notify(FINISHED_NOTIFICATION_ID, builder.build())
    }

    private fun openDownloadsIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        4,
        Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    override fun onDestroy() {
        activeJobCollector?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
