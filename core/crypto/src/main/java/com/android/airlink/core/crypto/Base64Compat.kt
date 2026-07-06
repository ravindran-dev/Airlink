package com.android.airlink.core.crypto

object Base64Compat {
    fun encode(data: ByteArray): String {
        return try {
            val clazz = Class.forName("android.util.Base64")
            val method = clazz.getMethod("encodeToString", ByteArray::class.java, Int::class.javaPrimitiveType)
            method.invoke(null, data, 2) as String // 2 is android.util.Base64.NO_WRAP
        } catch (e: Exception) {
            java.util.Base64.getEncoder().encodeToString(data)
        }
    }

    fun decode(data: String): ByteArray {
        return try {
            val clazz = Class.forName("android.util.Base64")
            val method = clazz.getMethod("decode", String::class.java, Int::class.javaPrimitiveType)
            method.invoke(null, data, 2) as ByteArray // 2 is android.util.Base64.NO_WRAP
        } catch (e: Exception) {
            java.util.Base64.getDecoder().decode(data)
        }
    }
}
