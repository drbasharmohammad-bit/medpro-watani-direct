package sy.medpro.watani.ui.host

import android.content.Context
import android.widget.Toast
import com.google.firebase.auth.FirebaseAuth
import sy.medpro.watani.notify.ReminderScheduler
import sy.medpro.watani.ui.notify.SensorSystemPrefs
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.viewmodel.AppTab
import sy.medpro.watani.ui.viewmodel.MainViewModel

internal fun drawerTitleAction(
    title: String,
    state: DrawerActionState,
    context: Context,
    viewModel: MainViewModel,
    deps: DrawerActionDeps
) {
    val themeMode = state.themeMode
    val girlMode = state.girlMode
    if (title == "الوضع الليلي") {
        // تبديل مباشر للوضع الليلي (بأمر الدكتور، نوفمبر 2026):
        // يحل محل شاشة «إعدادات وسجل الإشعارات» التي لم يكن
        // فيها سوى هذا المفتاح. الدرج يبقى مفتوحًا ليرى
        // الطالب أثر التبديل فورًا، ومستمع التفضيلات أعلاه
        // يطبّق السمة مباشرة.
        deps.applyThemeMode(
            if (themeMode == ThemeMode.DARK) ThemeMode.LIGHT else ThemeMode.DARK
        )
    } else if (title == "حماية العين والوضعية") {
        // نظام الحساسات (أمر المالك 2026-12-14): مفتاح واحد
        // للنظام كله — حماية العين (قرب + استراحة)، وضعية
        // الرقبة، والهزّ للإبلاغ. بلا كاميرا وبلا مايك وبلا
        // أذونات. جهاز بلا حسّاس قرب: الباقي يعمل، ويُقال
        // ذلك بصراحة بدل وعد كاذب بتنبيه القرب.
        val target = !SensorSystemPrefs.isEnabled(context)
        SensorSystemPrefs.setEnabled(context, target)
        if (target) {
            val message = if (SensorSystemPrefs.hasProximitySensor(context)) {
                "اشتغل نظام الحساسات: حماية عين ووضعية رقبة وهزّ للإبلاغ عن سؤال"
            } else {
                "اشتغل، بس جهازك ما فيه حسّاس قرب فتنبيه القرب وحده ما بيشتغل عليه"
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    } else if (title == "اهتزاز عند الخطأ") {
        // اهتزاز خفيف عند إجابة خاطئة — مفتاحه مستقل وحده
        // عن نظام الحساسات (أمر المالك 2026-12-14).
        SensorSystemPrefs.setWrongAnswerHapticEnabled(
            context,
            !SensorSystemPrefs.isWrongAnswerHapticEnabled(context)
        )
    } else if (title == "Girl") {
        // وضع «Girl» (1.2.66): طبقة مظهر
        // وردية — تبديل فوري وقابل للعكس من
        // نفس المنتقي، والدرج يبقى مفتوحًا
        // لترى الطالبة التغيّر على التطبيق كله.
        // 1.2.77: إطفاء الوضع يلغي منبّهي العناية
        // فورًا — تذكيرا الماء والنوم يخصّان وضع
        // البنات فقط، ولا يرنّان في الوضع العادي.
        deps.applyThemeMode(if (girlMode) ThemeMode.LIGHT else ThemeMode.GIRL)
        if (girlMode) ReminderScheduler.rescheduleAll(context)
    } else {
        deps.onCloseDrawer()
        if (title == "تسجيل الخروج") {
            drawerSignOutAction(viewModel)
        } else if (title == "المريض الافتراضي") {
            deps.onDrawerScreenChange(null)
            viewModel.setTab(AppTab.CASES)
        } else if (title == "الاشتراك وتفعيل الحساب") {
        drawerActivationAction(title, context, deps)
        } else if (sy.medpro.watani.data.ToolGate.byTitle(title) != null) {
            // 1.2.82: the merged «أخطائي» is a gated tool like
            // the old Anki entry was (10 free opens, then
            // activation) — the generic branch decides it, and
            // the legacy Anki/bank/history titles resolve to the
            // same tool through ToolGate's alias map.
            deps.openToolOrDrawer(title)
        } else {
            deps.onDrawerScreenChange(title)
        }
    }
}

private fun drawerActivationAction(
    title: String,
    context: Context,
    deps: DrawerActionDeps
) {
            // 1.2.71 paywall package
            // (the doctor's order): the
            // drawer's activation entry
            // opens the payment page —
            // the Library model — for a
            // student who is not
            // activated yet; the account
            // screen stays for an
            // activated student (status
            // + remove-activation live
            // there). Policy:
            // ActivationEntryPolicy.
            when (
                sy.medpro.watani.data.ActivationEntryPolicy.target(
                    sy.medpro.watani.data.WorkerActivationApi.isActivated(context)
                )
            ) {
                sy.medpro.watani.data.ActivationEntryTarget.PAYMENT_PAGE -> {
                    deps.onPaymentPage()
                }
                sy.medpro.watani.data.ActivationEntryTarget.ACCOUNT_SCREEN ->
                    deps.onDrawerScreenChange(title)
            }
}

private fun drawerSignOutAction(viewModel: sy.medpro.watani.ui.viewmodel.MainViewModel) {
            // AuthStateListener above refreshes currentUser;
            // since build 1.2.3 (doctor's order) signing
            // out returns the app to the Google sign-in
            // gate at entry — there is no signed-out
            // browsing anymore.
            // Activation is NOT cleared here (Nov 2026
            // fix): it is stored per account, so signing
            // back in with the same account keeps it,
            // while a different account finds no token
            // and must activate itself. The old M2 wipe
            // made every sign-out lose the activation.
            FirebaseAuth.getInstance().signOut()
            viewModel.refreshDownloadedSections()
}
