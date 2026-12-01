package com.example.data.util

import java.security.MessageDigest
import java.security.SecureRandom
import java.text.NumberFormat
import java.util.Locale

object SecurityUtils {
    private val secureRandom = SecureRandom()

    fun generateSaltHex(byteLength: Int = 16): String {
        val bytes = ByteArray(byteLength)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hashPassword(password: String, saltHex: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = "$saltHex:$password".toByteArray(Charsets.UTF_8)
        var hash = digest.digest(input)
        // Iterative stretching to resist brute-force attempts
        repeat(1000) {
            digest.reset()
            hash = digest.digest(hash + saltHex.toByteArray(Charsets.UTF_8))
        }
        return hash.joinToString("") { "%02x".format(it) }
    }

    fun verifyPassword(password: String, saltHex: String, expectedHash: String): Boolean {
        val computed = hashPassword(password, saltHex)
        return MessageDigest.isEqual(
            computed.toByteArray(Charsets.UTF_8),
            expectedHash.toByteArray(Charsets.UTF_8)
        )
    }

    fun generateOtp(): String {
        val code = 100_000 + secureRandom.nextInt(900_000)
        return code.toString()
    }

    fun maskMobile(mobile: String): String {
        val clean = mobile.filter { it.isDigit() }
        return if (clean.length >= 4) "******${clean.takeLast(4)}" else "******0000"
    }

    fun isValidIndianMobile(mobile: String): Boolean {
        return mobile.matches(Regex("^[0-9]{10}$"))
    }
}

object FormatUtils {
    private val inrFormat = NumberFormat.getNumberInstance(Locale("en", "IN"))

    fun formatInr(amount: Long): String = "₹${inrFormat.format(amount)}"
}
