package com.android.airlink.domain.model

/** Installed apps are picked and sent as "app:" followed by their package name. */
private const val APP_PREFIX = "app:"

fun appUri(packageName: String): String = APP_PREFIX + packageName

/** The package name if [uri] stands for an installed app. */
fun appPackageOf(uri: String): String? = uri.takeIf { it.startsWith(APP_PREFIX) }?.removePrefix(APP_PREFIX)

/** One APK, or several in an archive for apps that Google Play delivers in parts. */
fun isAppFile(name: String): Boolean = name.substringAfterLast('.', "").lowercase().let { it == "apk" || it == "apks" }
