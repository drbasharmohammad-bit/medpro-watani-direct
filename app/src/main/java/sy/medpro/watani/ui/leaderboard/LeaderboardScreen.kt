package sy.medpro.watani.ui.leaderboard

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.ui.theme.brandInk

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaderboardScreen(onOpenProfile: (() -> Unit)? = null) {
    val context = LocalContext.current
    val loadState = remember { LeaderboardLoadState() }
    // 1.2.78 — لوحة الصدارة: حالة تحميل مستقلة
    // عن قائمة الصدارة (تُعاد مع كل سحب للتحديث).
    val boardLoadState = remember { DoctorsBoardLoadState() }
    var reloadTrigger by remember { mutableStateOf(0) }
    // تُعاد قراءته مع كل تحديث (سحب/إعادة محاولة) حتى يختفي
    // سطر «لم تحدد جنسك» فور تحديده من الملف الشخصي.
    val userGender = remember(reloadTrigger) { localBoardGender(context) }
    var isRefreshing by remember { mutableStateOf(false) }

    // Your-points header (Nov 2026 leaderboard fix): the server list
    // alone left students wondering whether their own points move at
    // all — the header shows the device's own total (same formula the
    // sync pushes: correct answers x 25) so points visibly move right
    // after a quiz, even before the next server sync lands.
    val vaultStats by OfflineStudyVault.statsFlow.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        OfflineStudyVault.ensureInitialized(context)
    }

    LaunchedEffect(reloadTrigger) {
        // The pull indicator settles when the loads finish, not
        // on an isLoading toggle: a refresh over shown rows never
        // raises isLoading, so the old toggle never fired.
        try {
            loadState.load()
            boardLoadState.load()
        } finally {
            isRefreshing = false
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides sy.medpro.watani.data.AppLanguage.layoutDirection()) {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { isRefreshing = true; reloadTrigger++ },
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
        ) {
            if (loadState.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = brandInk())
                }
            } else {
                LeaderboardList(
                    loadState = loadState,
                    boardLoadState = boardLoadState,
                    userGender = userGender,
                    onOpenProfile = onOpenProfile,
                    totalCorrect = vaultStats.totalCorrect,
                    onRetry = { reloadTrigger++ }
                )
            }
        }
    }
}
