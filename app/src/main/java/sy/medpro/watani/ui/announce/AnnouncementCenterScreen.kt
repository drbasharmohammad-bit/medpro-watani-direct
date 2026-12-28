package sy.medpro.watani.ui.announce

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.Announcement
import sy.medpro.watani.data.AnnouncementStore
import sy.medpro.watani.data.Announcements
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.lineColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * مركز الإعلانات (بناء 1.2.70، الحزمة A2): قائمة إعلانات
 * الإدارة فوق GET /v1/notifications القائم نفسه — الأحدث
 * أولًا، والمنتهي مستبعَد خادميًا أصلًا. حالة المقروء محلية
 * بالكامل ([AnnouncementStore]: مجموعة معرّفات مقروءة + آخر
 * معرّف مقروء).
 *
 * أوف لاين: الشاشة تُبذَر من آخر قائمة محفوظة محليًا وتُعرض
 * كما هي إن فشل الجلب — بلا جدار خطأ وبلا حالة تحميل تحجبها.
 * فتح إعلان يوسمه مقروءًا ويوسّع نصّه.
 *
 * [loader] is the fetch seam (Layer-3 tests inject a scripted
 * one); production passes nothing and the store's live fetch
 * of the real endpoint is used.
 */
@Composable
fun AnnouncementCenterScreen(
    onBack: () -> Unit,
    loader: (suspend () -> List<Announcement>?)? = null
) {
    val context = LocalContext.current
    var items by remember { mutableStateOf(AnnouncementStore.cached(context)) }
    var readIds by remember { mutableStateOf(AnnouncementStore.readIds(context)) }
    var expandedId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(Unit) {
        val fresh = if (loader != null) {
            loader()
        } else {
            AnnouncementStore.fetchRemote()
        }
        if (fresh != null) {
            AnnouncementStore.saveCache(context, fresh)
            items = fresh
        }
        // فشل الجلب (أوف لاين): تبقى القائمة المحفوظة معروضة.
    }

    DrawerScreenScaffold(title = sy.medpro.watani.data.tr("مركز الإعلانات"), onBack = onBack) { padding ->
        if (items.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text(sy.medpro.watani.data.tr("لا توجد إعلانات بعد"),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    val read = Announcements.isRead(item.id, readIds)
                    AnnouncementCard(
                        item = item,
                        read = read,
                        expanded = expandedId == item.id,
                        onClick = {
                            if (!read) {
                                AnnouncementStore.markRead(context, item.id)
                                readIds = AnnouncementStore.readIds(context)
                            }
                            expandedId = if (expandedId == item.id) null else item.id
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AnnouncementCard(
    item: Announcement,
    read: Boolean,
    expanded: Boolean,
    onClick: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, lineColor()),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!read) {
                    Surface(
                        shape = CircleShape,
                        color = GoldAccent,
                        modifier = Modifier.size(9.dp)
                    ) {}
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(sy.medpro.watani.data.tr(item.title),
                    fontWeight = if (read) FontWeight.Normal else FontWeight.Bold,
                    fontSize = 15.sp,
                    color = brandInk(),
                    modifier = Modifier.weight(1f)
                )
            }
            if (item.createdAtMs > 0L) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    SimpleDateFormat("yyyy/MM/dd", Locale.US)
                        .format(Date(item.createdAtMs)),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                item.body,
                fontSize = 13.5.sp,
                lineHeight = 21.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (expanded) Int.MAX_VALUE else 2
            )
        }
    }
}
