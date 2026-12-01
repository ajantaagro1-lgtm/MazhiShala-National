package com.example.data

import java.security.MessageDigest

object SecurityUtils {
    const val DEFAULT_ADMIN_PASSWORD = "9784"
    const val BOOTSTRAP_ADMIN_EMAIL = "ajantaagro1@gmail.com"

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun sanitizeId(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        return cleaned.take(120).ifBlank { "doc_${System.currentTimeMillis()}" }
    }
}
