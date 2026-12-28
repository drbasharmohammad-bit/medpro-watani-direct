package sy.medpro.watani.ui.newtools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sy.medpro.watani.data.AudioSection
import sy.medpro.watani.data.SectionAudioDownloads
import sy.medpro.watani.data.SectionAudioState
import sy.medpro.watani.ui.theme.MaroonInk

/**
 * Owner rule 2026-12-13 — the player is FIXED from the first
 * moment: same card, same place at the top of the case,
 * whether the audio is ready or still downloading. While it
 * downloads the card says «عم يتحمّل الصوت» with the section
 * progress — the player never pops in suddenly, and there
 * is never a silent wait or a tiny loading line to miss.
 * Section audio downloads as ONE background download on
 * section entry (see SectionAudioDownloads); the banner
 * below shows that progress in the section list.
 */

private const val BYTES_PER_MB = 1024.0 * 1024.0

/** «45 من 172 ميغا» — section download size in plain Arabic. */
internal fun sectionSizeLabel(state: SectionAudioState): String {
    val doneMb = (state.doneBytes / BYTES_PER_MB).toInt()
    val totalMb = (state.totalBytes / BYTES_PER_MB).toInt()
    return if (totalMb > 0) "$doneMb من $totalMb ميغا" else ""
}

/**
 * The fixed player card before the audio is ready: same
 * maroon/gold card as [AudioPlayerCard], disabled play
 * button, «عم يتحمّل الصوت» + progress while downloading,
 * and a clear retry when the download failed.
 */
@Composable
@Suppress("LongParameterList", "LongMethod")
internal fun NarrationPlayerPlaceholder(
    theme: NewToolTheme,
    title: String,
    section: AudioSection,
    failed: Boolean,
    onRetry: () -> Unit
) {
    val states by SectionAudioDownloads.state.collectAsStateWithLifecycle()
    val sectionState = states[section] ?: SectionAudioState()
    val downloading = sectionState.downloading
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(24.dp), clip = false)
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(theme.accent, theme.accent.copy(alpha = 0.78f))
                )
            )
            .border(1.dp, theme.gold.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = null,
                    tint = theme.gold,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = sy.medpro.watani.data.tr(title),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(text = sy.medpro.watani.data.tr(when {
                        failed && !downloading -> "ما اكتمل التحميل"
                        downloading -> "عم يتحمّل الصوت"
                        else -> "عم يتحمّل الصوت"
                    }),
                    color = Color.White.copy(alpha = 0.85f),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (downloading || !failed) {
                        CircularProgressIndicator(
                            color = theme.gold,
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 3.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.6f),
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = sy.medpro.watani.data.tr(if (failed && !downloading) {
                            "الصوت ما تحمّل — تحقق من الاتصال وحاول مجدداً"
                        } else {
                            "عم يتحمّل الصوت… أول ما يجهز بيشتغل من هون"
                        }),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    val sizeLabel = sectionSizeLabel(sectionState)
                    if (sizeLabel.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(text = sy.medpro.watani.data.tr("أصوات القسم كلها: $sizeLabel"),
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 12.sp
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Ltr
            ) {
                LinearProgressIndicator(
                    progress = { sectionState.fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = theme.gold,
                    trackColor = Color.White.copy(alpha = 0.25f)
                )
            }
            if (failed && !downloading) {
                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(theme.gold)
                        .clickable { onRetry() }
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Text(text = sy.medpro.watani.data.tr("أعد المحاولة"),
                        color = MaroonInk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

/**
 * Section-list banner: the one background download of all
 * the section's audio — progress while it runs, a retry on
 * failure, and nothing once every sound is on the device
 * (the list then simply works offline).
 */
@Composable
@Suppress("LongMethod")
internal fun SectionAudioDownloadBanner(
    theme: NewToolTheme,
    section: AudioSection
) {
    val context = LocalContext.current
    val states by SectionAudioDownloads.state.collectAsStateWithLifecycle()
    val sectionState = states[section] ?: SectionAudioState()
    if (sectionState.complete) return
    if (!sectionState.downloading && !sectionState.failed) return
    AudioCard(theme = theme) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = null,
                    tint = theme.accent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = sy.medpro.watani.data.tr(if (sectionState.failed) {
                        "ما اكتمل تحميل أصوات القسم"
                    } else {
                        "عم تتحمّل أصوات القسم كلها…"
                    }),
                    color = theme.paperText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            val sizeLabel = sectionSizeLabel(sectionState)
            Text(text = sy.medpro.watani.data.tr("تحميلة واحدة وبعدها كل الحالات بتشتغل دون اتصال" +
                    if (sizeLabel.isNotEmpty()) " — $sizeLabel" else ""),
                color = theme.mutedOnDark,
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Ltr
            ) {
                LinearProgressIndicator(
                    progress = { sectionState.fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = theme.accent,
                    trackColor = theme.outline.copy(alpha = 0.3f)
                )
            }
            if (sectionState.failed) {
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(theme.accent)
                        .clickable {
                            SectionAudioDownloads.retry(context, section)
                        }
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Text(text = sy.medpro.watani.data.tr("أكمل التحميل"),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}
