package com.auralis.app.ui.extensions

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.net.toFile
import com.auralis.app.MainActivity.Companion.getMainActivity
import com.auralis.app.R
import com.auralis.app.extensions.InstallationUtils.getTempFile
import com.auralis.app.utils.ContextUtils.getTempFile
import java.io.File

class ExtensionOpenerActivity : Activity() {
    override fun onStart() {
        super.onStart()
        val uri = intent.data

        // Validate file extension — reject non-extension files early
        val fileName = uri?.let { getFileName(it) }
        if (fileName != null && !fileName.endsWith(".eapk", ignoreCase = true)
            && !fileName.endsWith(".apk", ignoreCase = true)
        ) {
            Toast.makeText(this, getString(R.string.could_not_find_the_file), Toast.LENGTH_SHORT)
                .show()
            finish()
            return
        }

        val file = runCatching {
            when (uri?.scheme) {
                "content" -> getTempFile(uri)
                "file" -> getTempFile(uri.toFile())
                else -> null
            }
        }.getOrNull()

        if (file == null) Toast.makeText(
            this, getString(R.string.could_not_find_the_file), Toast.LENGTH_SHORT
        ).show()

        finish()
        val startIntent = Intent(this, getMainActivity())
        startIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startIntent.data = file?.let { Uri.fromFile(it) }
        startActivity(startIntent)
    }

    private fun getFileName(uri: Uri): String? {
        if (uri.scheme == "content") {
            val cursor = contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val nameIndex = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0) return it.getString(nameIndex)
                }
            }
        }
        return uri.lastPathSegment
    }

    private fun getTempFile(file: File): File {
        val tempFile = getTempFile()
        file.copyTo(tempFile)
        return tempFile
    }
}
