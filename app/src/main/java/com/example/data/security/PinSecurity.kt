package com.example.data.security

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

object PinSecurity {
  private const val SALT_BYTES = 16
  private val random = SecureRandom()

  fun hashPin(pin: String): String {
    val salt = ByteArray(SALT_BYTES)
    random.nextBytes(salt)
    val saltEncoded = Base64.encodeToString(salt, Base64.NO_WRAP)
    val digest = sha256(saltEncoded, pin)
    return "$saltEncoded:$digest"
  }

  fun verifyPin(enteredPin: String, storedHash: String): Boolean {
    if (storedHash.isBlank()) return false
    val parts = storedHash.split(":")
    if (parts.size != 2) {
      // Backward compatibility for legacy plaintext PINs stored before hashing
      return enteredPin == storedHash
    }
    val saltEncoded = parts[0]
    val expectedDigest = parts[1]
    val actualDigest = sha256(saltEncoded, enteredPin)
    return MessageDigest.isEqual(
      expectedDigest.toByteArray(Charsets.UTF_8),
      actualDigest.toByteArray(Charsets.UTF_8)
    )
  }

  fun isHashed(storedValue: String): Boolean {
    val parts = storedValue.split(":")
    return parts.size == 2 && parts[0].isNotBlank() && parts[1].length == 64
  }

  private fun sha256(salt: String, pin: String): String {
    val md = MessageDigest.getInstance("SHA-256")
    val bytes = md.digest("$salt:$pin".toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }
  }
}
