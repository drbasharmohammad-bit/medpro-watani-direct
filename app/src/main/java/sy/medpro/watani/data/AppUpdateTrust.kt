package sy.medpro.watani.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import sy.medpro.watani.security.ApkSigningPin
import java.io.File
import java.security.MessageDigest

/**
 * Trust family of the in-app updater (Wave 5 cluster 5 batch 5.3:
 * extracted verbatim from [AppUpdate] for the TooManyFunctions
 * cure — the stream/download family lives in [AppUpdateDownload],
 * the install intents in [AppUpdateInstall]). A completed download
 * is handed to the installer ONLY when [isTrustedApk] passes: the
 * signing certificate must match the pinned release certificate
 * ([ApkSigningPin]) AND the archive must be strictly newer than
 * the installed build.
 */
object AppUpdateTrust {

    /** SHA-256 (lowercase hex) of the signing certificate of an APK
     * file on disk, read through PackageManager's archive info;
     * null when the file is not a readable APK or carries no
     * signature. */
    fun archiveCertSha256(context: Context, apk: File): String? {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    apk.absolutePath,
                    PackageManager.PackageInfoFlags.of(
                        PackageManager.GET_SIGNING_CERTIFICATES.toLong()
                    )
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(
                    apk.absolutePath,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(
                    apk.absolutePath,
                    PackageManager.GET_SIGNATURES
                )
            }
            val certs = when {
                info == null -> null
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ->
                    info.signingInfo?.apkContentsSigners
                else -> @Suppress("DEPRECATION") info.signatures
            }
            certs?.firstOrNull()?.let { first ->
                MessageDigest.getInstance("SHA-256")
                    .digest(first.toByteArray())
                    .joinToString("") { "%02x".format(it) }
            }
        } catch (_: Exception) {
            null
        }
    }

    /** versionCode of an APK file on disk via PackageManager's
     * archive info; null when unreadable. */
    fun archiveVersionCode(context: Context, apk: File): Long? {
        return try {
            val info = context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)
                ?: return null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
        } catch (_: Exception) {
            null
        }
    }

    /** versionCode of the installed build; null when its package
     * info cannot be read (the archive is then never trusted —
     * the same fail-closed verdict the inline read produced). */
    private fun installedVersionCode(context: Context): Long? = try {
        val own = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            own.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            own.versionCode.toLong()
        }
    } catch (_: Exception) {
        null
    }

    /** True only when [apk] is signed with the pinned release
     * certificate ([ApkSigningPin]) AND its versionCode is strictly
     * greater than the installed build's (D1). An unreadable or
     * unsigned file is NOT trusted. */
    fun isTrustedApk(context: Context, apk: File): Boolean {
        val certOk = archiveCertSha256(context, apk)
            ?.equals(ApkSigningPin.SHA256, ignoreCase = true) == true
        val archiveCode = archiveVersionCode(context, apk)
        val installedCode = installedVersionCode(context)
        return certOk && archiveCode != null && installedCode != null &&
            AppUpdate.isNewerThanInstalled(archiveCode, installedCode)
    }
}
