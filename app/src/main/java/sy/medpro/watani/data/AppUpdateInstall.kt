package sy.medpro.watani.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

/**
 * Install family of the in-app updater (Wave 5 cluster 5 batch
 * 5.3: extracted verbatim from [AppUpdate] for the
 * TooManyFunctions cure — the pure helpers stay in [AppUpdate],
 * the download family lives in [AppUpdateDownload], the trust
 * family in [AppUpdateTrust]).
 */
object AppUpdateInstall {

    /** Android 8+: sideload installs need the per-app «install
     * unknown apps» grant; older versions install directly. */
    fun canInstallPackages(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    /** Opens the system settings page where the user grants this
     * app the install permission (one-time). */
    fun installPermissionIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** The system installer over the current build (same cert). */
    fun installIntent(context: Context, apk: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
