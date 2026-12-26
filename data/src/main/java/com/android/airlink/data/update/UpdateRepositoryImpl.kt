package com.android.airlink.data.update

import android.content.Context
import com.android.airlink.domain.model.AppUpdate
import com.android.airlink.domain.model.UpdateState
import com.android.airlink.domain.repository.UpdateRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import timber.log.Timber
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UpdateRepositoryImpl @Inject constructor(
    @ApplicationContext context: Context,
    private val client: ReleaseClient,
    private val verifier: ApkVerifier
) : UpdateRepository {

    // The same folder as in app/src/main/res/xml/update_paths.xml.
    private val folder = File(context.cacheDir, "updates")
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Unknown)
    override val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val busy = Mutex()
    private var found: Pair<AppUpdate, Release.Asset>? = null

    override suspend fun check() {
        if (_state.value is UpdateState.Ready || !busy.tryLock()) return
        val before = _state.value
        try {
            _state.value = UpdateState.Checking
            val release = client.latest()
            val version = release?.let { versionCodeOf(it.tag) }
            val apk = release?.apk
            if (version == null || apk == null || version <= verifier.installedVersionCode) {
                found = null
                keepOnly(null)
                _state.value = UpdateState.UpToDate
            } else {
                val update = AppUpdate(release.tag.removePrefix("v"), release.body.orEmpty().trim(), apk.size)
                found = update to apk
                keepOnly(update)
                _state.value = UpdateState.Available(update)
            }
        } catch (e: CancellationException) {
            _state.value = before
            throw e
        } catch (e: IOException) {
            checkFailed(e)
        } catch (e: SerializationException) {
            checkFailed(e)
        } finally {
            busy.unlock()
        }
    }

    private fun checkFailed(e: Exception) {
        Timber.w(e, "Update check failed")
        // An update found earlier can still be downloaded.
        _state.value = found?.let { UpdateState.Available(it.first) } ?: UpdateState.CheckFailed
    }

    override suspend fun download() {
        val (update, asset) = found ?: return
        if (!busy.tryLock()) return
        try {
            _state.value = UpdateState.Downloading(update, 0f)
            val apk = apkFile(update)
            val problem = withContext(Dispatchers.IO) {
                folder.mkdirs()
                if (apk.length() != asset.size) {
                    client.download(asset, partialFile(update), apk) { _state.value = UpdateState.Downloading(update, it) }
                }
                verifier.findProblem(apk).also { if (it != null) apk.delete() }
            }
            _state.value = if (problem == null) UpdateState.Ready(update, apk.path) else UpdateState.Failed(update, problem)
        } catch (e: CancellationException) {
            _state.value = UpdateState.Available(update)
            throw e
        } catch (e: IOException) {
            Timber.w(e, "Update download failed")
            _state.value = UpdateState.Failed(update, "The download stopped. Check your internet connection and try again.")
        } finally {
            busy.unlock()
        }
    }

    private fun apkFile(update: AppUpdate) = File(folder, "AirLink-${update.versionName}.apk")
    private fun partialFile(update: AppUpdate) = File(folder, "AirLink-${update.versionName}.apk.part")

    /** Removes the files of updates that were installed or replaced by a newer one. */
    private suspend fun keepOnly(update: AppUpdate?) = withContext(Dispatchers.IO) {
        val keep = update?.let { setOf(apkFile(it), partialFile(it)) }.orEmpty()
        folder.listFiles()?.filter { it !in keep }?.forEach { it.delete() }
    }
}
