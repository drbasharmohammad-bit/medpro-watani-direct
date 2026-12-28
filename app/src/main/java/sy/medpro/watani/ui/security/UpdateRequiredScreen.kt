package sy.medpro.watani.ui.security

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.launch
import sy.medpro.watani.data.AppUpdate
import sy.medpro.watani.data.downloadFraction
import sy.medpro.watani.data.downloadPercent
import sy.medpro.watani.data.AppUpdateDownload
import sy.medpro.watani.data.AppUpdateInstall
import sy.medpro.watani.data.WorkerActivationApi
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

// Wave5-C4 named constant (value unchanged).

/**
 * Phase-2 hardening (Nov 2026): the min-version block screen. Shown
 * instead of the whole app UI when the installed versionCode is below
 * the gateway's `minVersion` (see data/AppVersionGate for the exact
 * offline semantics). Arabic, explicit, and with no path around it —
 * an outdated build must not reach restricted content.
 *
 * Build 1.2.28 (doctor's order): the screen now carries a «تحميل
 * التحديث وتثبيته» button — the student no longer hunts for the new
 * build on Telegram. The button downloads the new APK from the fixed
 * update address (data/AppUpdate; learned from GET /v1/config or the
 * built-in fallback) with a progress bar, then hands it to the
 * system installer, which installs it OVER this build (same signing
 * certificate — no data loss). On Android 8+ the first run detours
 * once through the system «install unknown apps» settings page for
 * this app; afterwards the button installs directly.
 *
 * Build 1.2.32: the download goes through [AppUpdate]'s hardened
 * candidate downloader — it tries the known update addresses in
 * order (config URL, content host, GitHub mirror), resuming the
 * kept partial and retrying with backoff, so a network that
 * throttles one host can still complete the update through
 * another. The manual «إعادة المحاولة» button remains as the
 * last resort.
 */
private enum class UpdatePhase { Idle, Downloading, Downloaded, Error }

@Composable
fun UpdateRequiredScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf(UpdatePhase.Idle) }
    var progress by remember { mutableStateOf(0f) }
    var downloadedFile by remember { mutableStateOf<File?>(null) }
    var needsPermission by remember { mutableStateOf(false) }

    fun launchInstall(file: File) {
        if (AppUpdateInstall.canInstallPackages(context)) {
            needsPermission = false
            try {
                context.startActivity(AppUpdateInstall.installIntent(context, file))
            } catch (_: Exception) {
            }
        } else {
            // One-time detour: the system page where the user allows
            // this app to install packages; the button then installs.
            needsPermission = true
            try {
                context.startActivity(AppUpdateInstall.installPermissionIntent(context))
            } catch (_: Exception) {
            }
        }
    }

    fun startDownload() {
        phase = UpdatePhase.Downloading
        progress = 0f
        scope.launch {
            try {
                val file = AppUpdateDownload.downloadApkFromCandidates(
                    context,
                    WorkerActivationApi.knownApkUrls(context)
                ) { downloaded, total ->
                    // سقف 99٪: الـ100 بعد اكتمال ملف التحديث فعلياً.
                    if (total > 0) progress = downloadFraction(downloaded, total)
                }
                downloadedFile = file
                phase = UpdatePhase.Downloaded
                launchInstall(file)
            } catch (_: Exception) {
                phase = UpdatePhase.Error
            }
        }
    }

    UpdateRequiredBody(
        phase = phase,
        progress = progress,
        needsPermission = needsPermission,
        onRetry = { startDownload() },
        onInstall = { downloadedFile?.let { launchInstall(it) } }
    )

}

@Composable
private fun UpdateRequiredHeader() {
    Icon(
        Icons.Default.SystemUpdate,
        contentDescription = null,
        tint = brandInk(),
        modifier = Modifier.size(72.dp)
    )
    Spacer(modifier = Modifier.height(24.dp))
    Text(sy.medpro.watani.data.tr("يلزم تحديث التطبيق"),
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp, lineHeight = 36.sp,
        color = brandInk(),
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(12.dp))
    Text(sy.medpro.watani.data.tr("هذه النسخة من التطبيق قديمة ولم تعد مدعومة. حمّل النسخة الجديدة من هنا وستُثبّت فوق نسختك الحالية " +
            "مباشرة — دون أن تفقد أيًّا من بياناتك أو تقدّمك."),
        fontSize = 15.sp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
        textAlign = TextAlign.Center
    )
}

@Composable
private fun UpdatePhaseContent(
    phase: UpdatePhase,
    progress: Float,
    needsPermission: Boolean,
    onRetry: () -> Unit,
    onInstall: () -> Unit
) {
    when (phase) {
        UpdatePhase.Downloading -> UpdateDownloadingContent(progress)
        UpdatePhase.Error -> UpdateErrorContent(onRetry)
        UpdatePhase.Downloaded -> UpdateDownloadedContent(needsPermission, onInstall)
        UpdatePhase.Idle -> UpdateIdleContent(onRetry)
    }
}

@Composable
private fun UpdateDownloadingContent(progress: Float) {
    LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primary
    )
    Spacer(modifier = Modifier.height(10.dp))
    Text(sy.medpro.watani.data.tr("جاري تحميل التحديث... ${downloadPercent(progress)}٪"),
        fontSize = 13.5.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun UpdateErrorContent(onRetry: () -> Unit) {
    Text(sy.medpro.watani.data.tr("تعذّر تحميل التحديث — تحقق من اتصالك بالإنترنت وحاول مجددًا."),
        fontSize = 13.5.sp,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(14.dp))
    Button(
        onClick = onRetry,
        modifier = Modifier.fillMaxWidth().height(54.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
        shape = RoundedCornerShape(percent = 50)
    ) {
        Text(sy.medpro.watani.data.tr("إعادة المحاولة"),
            fontFamily = NotoKufiFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = Color.White
        )
    }
}

@Composable
private fun UpdateDownloadedContent(needsPermission: Boolean, onInstall: () -> Unit) {
    if (needsPermission) {
        Text(sy.medpro.watani.data.tr("فعّل خيار «تثبيت التطبيقات» لتطبيق Med Pro من صفحة الإعدادات التي فُتحت لك، ثم ارجع واضغط الزرّ من جديد ليبدأ التثبيت."),
            fontSize = 13.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(14.dp))
    }
    Button(
        onClick = onInstall,
        modifier = Modifier.fillMaxWidth().height(54.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
        shape = RoundedCornerShape(percent = 50)
    ) {
        Text(sy.medpro.watani.data.tr("تثبيت التحديث الآن"),
            fontFamily = NotoKufiFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = Color.White
        )
    }
}

@Composable
private fun UpdateIdleContent(onStart: () -> Unit) {
    Button(
        onClick = onStart,
        modifier = Modifier.fillMaxWidth().height(54.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
        shape = RoundedCornerShape(percent = 50)
    ) {
        Text(sy.medpro.watani.data.tr("تحميل التحديث وتثبيته"),
            fontFamily = NotoKufiFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = Color.White
        )
    }
}

@Composable
private fun UpdateRequiredBody(
    phase: UpdatePhase,
    progress: Float,
    needsPermission: Boolean,
    onRetry: () -> Unit,
    onInstall: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        UpdateRequiredHeader()
        Spacer(modifier = Modifier.height(28.dp))

        UpdatePhaseContent(
            phase = phase,
            progress = progress,
            needsPermission = needsPermission,
            onRetry = onRetry,
            onInstall = onInstall
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(sy.medpro.watani.data.tr("أو حمّل أحدث نسخة من قناة Med Pro الرسمية على تيليجرام."),
            fontSize = 12.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
