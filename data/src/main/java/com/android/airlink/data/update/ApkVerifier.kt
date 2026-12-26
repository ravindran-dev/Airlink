package com.android.airlink.data.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject

/** Android's installer has the final say. This gives a clear message before it opens. */
class ApkVerifier @Inject constructor(@ApplicationContext private val context: Context) {

    val installedVersionCode: Long
        get() = PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))

    /** What is wrong with [apk], or null when it can replace this app. */
    fun findProblem(apk: File): String? {
        val packages = context.packageManager
        val update = packages.getPackageArchiveInfo(apk.path, signatureFlag) ?: return "The download was damaged. Try again."
        if (update.packageName != context.packageName) return "The download isn’t AirLink."
        if (PackageInfoCompat.getLongVersionCode(update) <= installedVersionCode) return "This version is already installed."
        val expected = packages.getPackageInfo(context.packageName, signatureFlag).signers()
        val found = update.signers()
        // Some Android versions can't read the signatures of a file. The installer still checks them.
        if (found.isNotEmpty() && found != expected) {
            return "This update was signed with a different key, so it can’t replace the installed app."
        }
        return null
    }

    @Suppress("DEPRECATION")
    private val signatureFlag =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES
        else PackageManager.GET_SIGNATURES

    @Suppress("DEPRECATION")
    private fun PackageInfo.signers(): Set<Signature> {
        val found = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) signingInfo?.apkContentsSigners else signatures
        return found.orEmpty().toSet()
    }
}
