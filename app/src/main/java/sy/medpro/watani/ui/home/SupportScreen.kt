package sy.medpro.watani.ui.home

import android.content.Context
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sy.medpro.watani.ui.library.libGoldTint

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.SupportFavorites
import sy.medpro.watani.data.SupportMessage
import sy.medpro.watani.data.SupportMessages
import sy.medpro.watani.ui.share.shareTipAsImage
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.theme.ThmanyahFontFamily
import sy.medpro.watani.ui.theme.brandInk

private const val FILTER_ALL = "الكل"
private const val FILTER_FAVORITES = "المفضلة"

/** شاشة «رسائل دعم وطمأنينة»: بنك الدعم كاملًا مع تصفية بالتصنيف أو المفضلة. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupportScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { SupportFavorites.init(context) }
    val favorites by SupportFavorites.favorites.collectAsStateWithLifecycle()
    var selectedFilter by remember { mutableStateOf(FILTER_ALL) }

    val filterOptions = listOf(FILTER_ALL) + SupportMessages.categories.map { it.title } + FILTER_FAVORITES
    val visibleMessages = remember(selectedFilter, favorites) {
        when {
            selectedFilter == FILTER_ALL -> SupportMessages.all
            selectedFilter == FILTER_FAVORITES -> SupportMessages.all.filter { favorites.contains(it.id) }
            else -> {
                val categoryId = SupportMessages.categories.firstOrNull { it.title == selectedFilter }?.id
                SupportMessages.all.filter { it.categoryId == categoryId }
            }
        }
    }

    DrawerScreenScaffold(title = sy.medpro.watani.data.tr("رسائل دعم وطمأنينة"), onBack = onBack) { padding ->
        CenteredContent(maxWidth = 720.dp) {
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 16.dp)
        ) {
            item {
                SupportFilterRow(filterOptions, selectedFilter) { selectedFilter = it }
            }
            if (visibleMessages.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                        Text(sy.medpro.watani.data.tr("لا توجد رسائل مفضلة بعد — اضغط القلب على أي رسالة لحفظها هنا."),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                }
            } else {
                items(visibleMessages, key = { it.id }) { message ->
                    SupportMessageCard(context, message, favorites.contains(message.id))
                }
            }
        }
        // تذييل التنويه الثابت: خارج قائمة الرسائل، مرئي دائمًا أسفل
        // الشاشة أثناء التصفّح (لا يُكتشف إلا بنهاية التمرير).
        SupportDisclaimerFooter()
        }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SupportFilterRow(
    filterOptions: List<String>,
    selectedFilter: String,
    onSelect: (String) -> Unit
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(filterOptions) { option ->
            FilterChip(
                selected = selectedFilter == option,
                onClick = { onSelect(option) },
                label = { Text(option, fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = LibColors.Maroon,
                    selectedLabelColor = Color.White
                )
            )
        }
    }
}

@Composable
private fun SupportMessageCard(
    context: Context,
    message: SupportMessage,
    isFavorite: Boolean
) {
    LibCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            SupportMessageCardHeader(context, message, isFavorite)
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = sy.medpro.watani.data.tr(message.text),
                fontFamily = ThmanyahFontFamily,
                fontSize = 18.sp,
                lineHeight = 27.sp
            )
        }
    }
}

@Composable
private fun SupportMessageCardHeader(
    context: Context,
    message: SupportMessage,
    isFavorite: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            color = libGoldTint(),
            shape = MaterialTheme.shapes.extraSmall
        ) {
            Text(
                text = SupportMessages.categoryTitle(message.categoryId),
                color = brandInk(),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
        Row {
            IconButton(onClick = { shareTipAsImage(context, message) }) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = sy.medpro.watani.data.tr("مشاركة الرسالة كصورة"),
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                )
            }
            IconButton(onClick = { SupportFavorites.toggle(context, message.id) }) {
                Icon(
                    imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = if (isFavorite) "إزالة من المفضلة" else "إضافة إلى المفضلة",
                    tint = if (isFavorite) brandInk() else
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                )
            }
        }
    }
}

@Composable
private fun SupportDisclaimerFooter() {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = SupportMessages.DISCLAIMER,
            fontSize = 12.sp,
            lineHeight = 19.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )
    }
}
