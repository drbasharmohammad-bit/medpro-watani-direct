package sy.medpro.watani.ui.girls

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.wataniGirlTheme

/** The share card is a 9:16 portrait card. */
private const val GIRLS_CARD_ASPECT_RATIO: Float = 9f / 16f

/**
 * «بطاقات تحفيزية» (1.2.75) — the surprise cards, Girl mode only.
 *
 * She never previews a card before sharing: one tap draws a random
 * phrase she has NOT seen yet (see [GirlsCardStore]), the rendered
 * card appears, and she shares it as an image. When all 100 have
 * been seen the set resets and the surprise starts over. The preview
 * below IS the exact bitmap that gets shared — rendered by
 * [GirlsCardRenderer], never a separate Compose mock-up.
 */
@Composable
fun GirlsCardsScreen(onBack: () -> Unit) {
    // 1.2.77 self-guard: the drawer route is gated in
    // TipsScreensHost too, but the screen itself must never
    // render outside Girl mode — a stale drawer route can
    // outlive the theme toggle.
    if (!wataniGirlTheme()) {
        GirlsModeUnavailable(title = sy.medpro.watani.data.tr("بطاقات تحفيزية"), onBack = onBack)
        return
    }
    val context = LocalContext.current
    val changes by GirlsCardStore.changes.collectAsStateWithLifecycle()
    var current by remember { mutableStateOf<GirlsPhrase?>(null) }
    val seenCount = remember(changes) { GirlsCardStore.seenCount(context) }

    DrawerScreenScaffold(title = sy.medpro.watani.data.tr("بطاقات تحفيزية"), onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(text = sy.medpro.watani.data.tr("اضغطي زر المفاجأة، فتظهر لكِ بطاقة تحفيزية لم تريها من قبل — شاركيها مع صديقاتك."),
                    fontSize = 14.sp,
                    lineHeight = 22.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                )
            }
            item {
                Text(text = sy.medpro.watani.data.tr("شاهدتِ $seenCount من ${GirlsPhrases.all.size} بطاقات"),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = brandInk()
                )
            }
            item {
                DrawnCardPreview(phrase = current)
            }
            item {
                GirlsCardsActions(
                    hasCard = current != null,
                    onDraw = { current = GirlsCardStore.drawNext(context) },
                    onShare = { current?.let { shareGirlsCardAsImage(context, it) } },
                    onReset = {
                        GirlsCardStore.reset(context)
                        current = null
                    }
                )
            }
        }
    }
}

/** «غير متاح» for the Girls screens outside Girl mode (1.2.77):
 * shown by the gated drawer route and by both screens' own
 * self-guard — the section exists only in Girl mode. */
@Composable
internal fun GirlsModeUnavailable(title: String, onBack: () -> Unit) {
    DrawerScreenScaffold(title = title, onBack = onBack) { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(text = sy.medpro.watani.data.tr("هذا القسم متاح في وضع البنات فقط — فعّلي وضع البنات من الدرج الجانبي لتظهر البطاقات وركن العناية."),
                fontSize = 15.sp,
                lineHeight = 24.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                textAlign = TextAlign.Center
            )
        }
    }
}

/** The draw / share / reset buttons under the card preview. */
@Composable
private fun GirlsCardsActions(
    hasCard: Boolean,
    onDraw: () -> Unit,
    onShare: () -> Unit,
    onReset: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Button(
            onClick = onDraw,
            colors = ButtonDefaults.buttonColors(containerColor = LibColors.Maroon),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Text(text = sy.medpro.watani.data.tr(if (hasCard) "بطاقة مفاجئة أخرى" else "بطاقة مفاجئة"),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = onShare,
            enabled = hasCard,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Text(sy.medpro.watani.data.tr("مشاركة البطاقة"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        TextButton(onClick = onReset) {
            Text(sy.medpro.watani.data.tr("ابدئي من جديد"), fontSize = 13.sp)
        }
    }
}

/** The «your surprise card will appear here» placeholder —
 * shown before the first draw and when the render fails. */
@Composable
private fun DrawnCardPlaceholder() {
    LibCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = sy.medpro.watani.data.tr("بطاقتكِ المفاجئة ستظهر هنا"),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = brandInk(),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = sy.medpro.watani.data.tr("مئة بطاقة بانتظارك — كل ضغطة تكشف واحدة جديدة لم تريها من قبل."),
                fontSize = 13.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                textAlign = TextAlign.Center
            )
        }
    }
}

/** The drawn card, rendered off the main thread exactly as shared. */
@Composable
private fun DrawnCardPreview(phrase: GirlsPhrase?) {
    val context = LocalContext.current
    if (phrase == null) {
        DrawnCardPlaceholder()
        return
    }
    // 1.2.77: the render is guarded — a render failure (e.g.
    // Bitmap allocation under memory pressure) shows the
    // placeholder instead of crashing, like the share path.
    var renderFailed by remember(phrase) { mutableStateOf(false) }
    val bitmap by produceState<Bitmap?>(null, phrase) {
        value = withContext(Dispatchers.Default) {
            runCatching { GirlsCardRenderer.render(context, phrase) }
                .onFailure { renderFailed = true }
                .getOrNull()
        }
    }
    if (renderFailed) {
        DrawnCardPlaceholder()
        return
    }
    val family = GirlsDesigns.familyForPhrase(phrase.id)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        bitmap?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = sy.medpro.watani.data.tr("بطاقة تحفيزية: ${phrase.text}"),
                modifier = Modifier.fillMaxWidth().aspectRatio(GIRLS_CARD_ASPECT_RATIO)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = sy.medpro.watani.data.tr("عائلة ${family.nameAr} • بطاقة ${phrase.id} من ${GirlsPhrases.all.size}"),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
        )
    }
}
