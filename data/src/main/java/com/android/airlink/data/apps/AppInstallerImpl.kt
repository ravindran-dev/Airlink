package com.android.airlink.data.apps

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.android.airlink.domain.repository.AppInstaller
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppInstallerImpl @Inject constructor(@ApplicationContext private val context: Context) : AppInstaller {

    private companion object {
        const val ACTION_RESULT = "com.android.airlink.INSTALL_RESULT"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val installer get() = context.packageManager.packageInstaller
    private val results = mutableMapOf<Int, CompletableDeferred<Int>>()
    private var running: Job? = null

    init {
        // Lives as long as the process, like this singleton.
        ContextCompat.registerReceiver(context, object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = onResult(intent)
        }, IntentFilter(ACTION_RESULT), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun install(uris: List<String>) {
        // A question the user walked away from never gets an answer, so start over.
        running?.cancel()
        running = scope.launch { uris.forEach { installOne(Uri.parse(it)) } }
    }

    private suspend fun installOne(uri: Uri) {
        val message = try {
            val id = withContext(Dispatchers.IO) { prepare(uri) }
            val result = CompletableDeferred<Int>()
            results[id] = result
            try {
                installer.openSession(id).use { it.commit(resultSender(id)) }
                describe(result.await())
            } finally {
                results.remove(id)
            }
        } catch (e: IOException) {
            Timber.w(e, "Couldn't read the app")
            "That app can’t be read. It may have been moved or deleted."
        } catch (e: SecurityException) {
            Timber.w(e, "Not allowed to install")
            "This phone doesn’t allow installing apps from AirLink."
        }
        if (message != null) Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    /** Copies the app into a new install session. */
    private fun prepare(uri: Uri): Int {
        val id = installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
        try {
            installer.openSession(id).use { session ->
                val source = context.contentResolver.openInputStream(uri) ?: throw IOException("Can't open $uri")
                BufferedInputStream(source).use { input ->
                    var count = 0
                    fun add(part: InputStream) = session.openWrite("part${count++}.apk", 0, -1).use { output ->
                        part.copyTo(output, 256 * 1024)
                        session.fsync(output)
                    }
                    if (isArchive(uri)) {
                        val zip = ZipInputStream(input)
                        generateSequence { zip.nextEntry }.filter { it.name.endsWith(".apk") }.forEach { _ -> add(zip) }
                    } else {
                        add(input)
                    }
                    if (count == 0) throw IOException("No app inside")
                }
            }
            return id
        } catch (e: Exception) {
            installer.abandonSession(id)
            throw e
        }
    }

    /** An APK is a zip too, but starts with its own files instead of other APKs. */
    private fun isArchive(uri: Uri): Boolean {
        val source = context.contentResolver.openInputStream(uri) ?: throw IOException("Can't open $uri")
        return ZipInputStream(BufferedInputStream(source)).use { zip ->
            try {
                zip.nextEntry?.name?.endsWith(".apk") == true
            } catch (e: ZipException) {
                // Some APKs can only be read from their end. Android reads them that way.
                false
            }
        }
    }

    private fun resultSender(id: Int) = PendingIntent.getBroadcast(
        context, id,
        Intent(ACTION_RESULT).setPackage(context.packageName),
        // The system adds the result to it.
        PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
    ).intentSender

    private fun onResult(intent: Intent) {
        val result = results[intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)] ?: return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status != PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Timber.i("Install finished: $status ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
            result.complete(status)
            return
        }
        val question = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
        try {
            context.startActivity(question?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: throw ActivityNotFoundException())
        } catch (e: ActivityNotFoundException) {
            result.complete(PackageInstaller.STATUS_FAILURE)
        }
    }

    /** What to tell the user, or null if Android already did or there is nothing to say. */
    private fun describe(status: Int): String? = when (status) {
        PackageInstaller.STATUS_SUCCESS -> "App installed"
        PackageInstaller.STATUS_FAILURE_ABORTED -> null
        PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "This app was made for a different kind of phone."
        PackageInstaller.STATUS_FAILURE_CONFLICT -> "A different version of this app is already installed."
        PackageInstaller.STATUS_FAILURE_STORAGE -> "There isn’t enough free storage."
        PackageInstaller.STATUS_FAILURE_BLOCKED -> "This phone blocked the app."
        else -> "The app couldn’t be installed."
    }
}
