package com.example.data.local

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

object ReceiptStorage {
  fun persistReceiptImage(context: Context, sourceUri: Uri): String? {
    return try {
      val receiptsDir = File(context.filesDir, "receipts").apply { mkdirs() }
      val destFile = File(receiptsDir, "receipt_${System.currentTimeMillis()}.jpg")
      context.contentResolver.openInputStream(sourceUri)?.use { input ->
        FileOutputStream(destFile).use { output ->
          input.copyTo(output)
        }
      } ?: return null
      Uri.fromFile(destFile).toString()
    } catch (_: Exception) {
      null
    }
  }
}
