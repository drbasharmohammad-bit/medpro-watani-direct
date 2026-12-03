package sy.medpro.watani.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import java.io.File

// Catch convention: T8 documented keep — the model case: Log.e is already emitted and the result is fail-closed false.
@Suppress("TooGenericExceptionCaught")
object DeviceIntegrityCheck {
    private const val TAG = "DeviceIntegrityCheck"

    sealed class IntegrityResult {
        data object Safe : IntegrityResult()
        data class Compromised(val reason: String) : IntegrityResult()
    }

    fun checkDeviceIntegrity(context: Context): IntegrityResult {
        if (isEmulator()) return IntegrityResult.Compromised("جهاز افتراضي")
        if (isRooted()) return IntegrityResult.Compromised("جهاز مجذور")
        if (hasAttachedDebugger()) return IntegrityResult.Compromised("معالج معلق")
        if (!isSignatureValid(context)) return IntegrityResult.Compromised("توقيع غير صحيح")

        return IntegrityResult.Safe
    }

    private fun isEmulator(): Boolean {
        return (Build.FINGERPRINT.contains("generic") ||
                Build.FINGERPRINT.contains("unknown") ||
                Build.MODEL.contains("google_sdk") ||
                Build.MODEL.contains("Emulator") ||
                Build.DEVICE.contains("generic") ||
                Build.DEVICE.contains("google_sdk") ||
                Build.HARDWARE.contains("ranchu") ||
                Build.PRODUCT.contains("sdk_google") ||
                Build.PRODUCT.contains("google_sdk"))
    }

    private fun isRooted(): Boolean {
        val rootIndicators = listOf(
            "/system/app/Superuser.apk",
            "/system/xbin/su",
            "/system/bin/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/system/sd/xbin/su",
            "/system/xbin/daemonsu",
            "/cache/su",
            "/data/su",
            "/dev/com.koushikdutta.superuser.daemon/"
        )

        for (indicator in rootIndicators) {
            if (File(indicator).exists()) {
                return true
            }
        }

        // Audit fix (21 Nov 2026, SEC-C6): the old fallback EXECUTED
        // `su` — on devices with an interactive root manager that
        // could hang the library download or pop a root prompt from
        // an education app, and it contradicted the documented
        // RootBlock doctrine («never EXECUTES su»). File indicators
        // above are the whole check now.
        return false
    }

    private fun hasAttachedDebugger(): Boolean {
        return android.os.Debug.isDebuggerConnected()
    }

    private fun isSignatureValid(context: Context): Boolean {
        // Presence-only LOCAL check (the real pinned-signature
        // verification lives in TamperCheck, whose pin was filled by
        // the 21 Nov 2026 audit from the stable release cert —
        // ApkSigningPin). This legacy helper only asserts the app
        // carries some signature.
        return try {
            val packageManager = context.packageManager
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            }

            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageInfo.signingInfo?.apkContentsSigners
            } else {
                packageInfo.signatures
            }
            signatures?.isNotEmpty() == true
        } catch (e: Exception) {
            Log.e(TAG, "Signature validation error: ${e.message}")
            false
        }
    }

    fun getBlockMessage(result: IntegrityResult.Compromised): String {
        return when {
            result.reason.contains("افتراضي") -> "التطبيق لا يعمل على أجهزة افتراضية"
            result.reason.contains("مجذور") -> "التطبيق لا يعمل على أجهزة مجذورة"
            result.reason.contains("معالج") -> "يُكتشف معالج معلق"
            result.reason.contains("توقيع") -> "توقيع التطبيق غير واضح (غير موقّع أو لا يمكن التحقق منه)"
            else -> "لا يمكن الوصول إلى محتوى محمي: جهاز غير آمن"
        }
    }
}
