package com.auralis.app.extensions.builtin

import android.content.Context
import android.util.Log
import com.auralis.app.extensions.repo.FileRepository.Companion.getExtensionsFileDir
import java.io.File

/**
 * Copies bundled extension APKs from the assets/extensions/ folder
 * into the app's internal extensions directory so that [FileRepository]
 * picks them up automatically — no manual install required.
 *
 * Call [installIfNeeded] once during Application.onCreate().
 */
object BundledExtensionInstaller {

    private const val TAG = "BundledExtInstaller"
    private const val ASSETS_DIR = "extensions"
    private const val PREFS_NAME = "bundled_extensions"

    /**
     * List of APK file-names placed inside assets/extensions/.
     * Add every bundled extension here.
     */
    private val BUNDLED_APKS = listOf(
        "saavan.eapk"
    )

    /**
     * For each bundled APK, copy it to the extensions directory
     * if it hasn't been copied yet (tracked via SharedPreferences).
     */
    fun installIfNeeded(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val extDir = context.getExtensionsFileDir()

        for (apkName in BUNDLED_APKS) {
            val installedVersion = prefs.getString(apkName, null)
            val currentVersion = getAssetVersion(context, apkName)

            if (installedVersion == currentVersion) {
                Log.d(TAG, "Bundled extension '$apkName' already installed (v$currentVersion)")
                continue
            }

            try {
                val dest = File(extDir, apkName)
                context.assets.open("$ASSETS_DIR/$apkName").use { input ->
                    dest.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                dest.setWritable(false)
                prefs.edit().putString(apkName, currentVersion).apply()
                Log.i(TAG, "Installed bundled extension: $apkName (v$currentVersion)")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to install bundled extension: $apkName", e)
            }
        }
    }

    /**
     * Use the APK file size from assets as a simple version fingerprint.
     * When you update the APK in assets the size will change triggering a re-copy.
     */
    private fun getAssetVersion(context: Context, apkName: String): String {
        return try {
            val fd = context.assets.openFd("$ASSETS_DIR/$apkName")
            val size = fd.length
            fd.close()
            size.toString()
        } catch (_: Exception) {
            "unknown"
        }
    }
}
