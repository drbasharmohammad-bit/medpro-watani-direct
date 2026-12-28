package sy.medpro.watani.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * Phase-2 hardening (Nov 2026): min-version enforcement.
 *
 * The gateway exposes the minimum supported versionCode as
 * `minVersion` from GET /v1/config (app_config key `min_version` on
 * the Worker; verified live — the endpoint answers
 * {"paymentMode":…,"maintenance":…,"minVersion":<int>,"welcomeMessage":…}).
 *
 * Rules (doctor's constraints):
 *  - The last successfully fetched value is persisted (in the
 *    encrypted activation prefs, via [WorkerActivationApi]) and is
 *    re-checked at every cold start and after every successful fetch.
 *  - A user who has NEVER learned a value is never blocked offline.
 *  - A user whose last known value is above their versionCode stays
 *    blocked offline too — the stored value decides, not the network.
 *  - Supported versions are never blocked, so the offline daily entry
 *    of a signed-in user keeps working exactly as before.
 */
object AppVersionGate {

    /** This build's versionCode from PackageInfo (never a hardcoded
     * copy of the Gradle value, so the gate cannot drift from the
     * installed build). */
    fun currentVersionCode(context: Context): Long {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
        } catch (_: Exception) {
            0L
        }
    }

    /** Pure decision (unit-tested): blocked only when a value was
     * learned (knownMin > 0) and this build is below it. */
    fun isBlocked(currentVersionCode: Long, knownMinVersion: Int): Boolean =
        knownMinVersion > 0 && currentVersionCode > 0L && currentVersionCode < knownMinVersion.toLong()

    /** Synchronous check from the persisted last-known value — safe
     * at cold start, online or offline. */
    fun isUpdateRequired(context: Context): Boolean =
        // الافتراضي اختياري: لا حظر إلا بمفتاح إجبار صريح
        // من السيرفر (appUpdateMode=forced).
        UpdateModeStore.isAppForced(context) &&
            isBlocked(currentVersionCode(context), WorkerActivationApi.knownMinVersion(context))

    /** Fetches GET /v1/config, persists a learned minVersion, and
     * returns the resulting block state. On any failure the persisted
     * state decides (offline semantics above). */
    suspend fun refreshFromServer(context: Context): Boolean {
        val config = WorkerActivationApi.fetchAppConfig()
        val min = config?.optInt("minVersion", 0) ?: 0
        if (min > 0) WorkerActivationApi.saveKnownMinVersion(context, min)
        // Build 1.2.28: the same fetch also learns the update-APK
        // URL (`apkUrl`) so the block screen can download the new
        // build itself; the value is allow-listed before storage.
        val apkUrl = config?.optString("apkUrl", "") ?: ""
        if (apkUrl.isNotBlank()) WorkerActivationApi.saveKnownApkUrl(context, apkUrl)
        // Build 1.2.53: the same fetch also learns the section
        // switches (`sectionSwitches`) — the admin panel's remote
        // open/activated/locked states. A config without the field
        // (older gateway) leaves the stored switches untouched.
        SectionSwitchStore.updateFromConfig(context, config)
        // بوابة الأدوات (1.2.54): حد الاستخدامات المجانية من نفس
        // الاستجابة — غياب الحقل يبقي المخزَّن كما هو.
        ToolsLimitStore.updateFromConfig(context, config)
        // وضع الدفع (1.2.79): نفس الجلبة تتعلّم `paymentMode` —
        // غياب الحقل يبقي المخزَّن كما هو، وقيمة غير معروفة
        // تُرفض؛ الافتراضي عند غياب أي قيمة «مدفوع» (آمن).
        PaymentModeStore.updateFromConfig(context, config)
        // الشهر الوطني المجاني (1.2.79): نفس الجلبة تتعلّم
        // `freeNationalUntil` (نهاية النافذة بالميلي ثانية) —
        // غياب الحقل أو فساده يبقي المخزَّن كما هو.
        FreeNationalStore.updateFromConfig(context, config)
        // وضع الصيانة (1.2.79): نفس الجلبة تتعلّم `maintenance`
        // — غياب الحقل يبقي المخزَّن كما هو؛ الافتراضي عند
        // غياب أي قيمة «يعمل» (لا حظر دون علم).
        MaintenanceStore.updateFromConfig(context, config)
        // مفاتيح إجبار/اختياري التحديث (تطبيق + بيانات).
        UpdateModeStore.updateFromConfig(context, config)
        // سعر التفعيل (1.2.61): نفس الجلبة تتعلّم `activationPrice`
        // لعرضه ببطاقة الاشتراك — غياب الحقل أو فساده يبقي آخر
        // قيمة معروفة كما هي، ولا يُمسّ أي منطق تفعيل.
        ActivationPrices.parse(config)?.let {
            WorkerActivationApi.saveKnownActivationPrice(context, it)
        }
        // «شو الجديد» (1.2.70، الحزمة A1): نفس الجلبة تتعلّم
        // `releaseNotes` — غياب الحقل يبقي المخزَّن كما هو، وحضوره
        // بقيمة فارغة/فاسدة يمسحه (مسح المالك من اللوحة).
        ReleaseNotesStore.updateFromConfig(context, config)
        // المظهر الموسمي (1.2.68): نفس الجلبة تتعلّم `seasonalPack`
        // وتُجهّز أصوله بالخلفية — طبقة مظهر فقط؛ أي فشل هنا لا
        // يمسّ بوابة الإصدار ولا الدخول إطلاقًا.
        SeasonalPackStore.updateFromConfig(context, config)
        SeasonalPackStore.refreshAssets(context)
        // الأيقونة الموسمية (1.2.70، الحزمة A3): نفس الجلبة تحسم
        // أي alias أيقونة مفعّل — مدخل نافذ بعلم iconSeasonal
        // صريح ⇒ الموسمية، وكل حالة أخرى (بما فيها انتهاء
        // النافذة) ⇒ الأصلية. الشعار الرسمي نفسه لا يُمسّ.
        LauncherIconSwitcher.applyFromStoredPack(context)
        return isUpdateRequired(context)
    }
}
