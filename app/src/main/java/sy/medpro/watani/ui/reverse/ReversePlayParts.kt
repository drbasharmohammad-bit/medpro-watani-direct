package sy.medpro.watani.ui.reverse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.ReverseFeatureDto
import sy.medpro.watani.data.ReverseOptionDto
import sy.medpro.watani.data.ReverseRoundDto
import sy.medpro.watani.ui.theme.brandInk

// Wave 5 cluster 5 batch 5.2: the per-feature status blocks and
// the presented-features card of the three reverse plays, split
// out of ReverseTrainerScreen.kt (same package); verbatim
// moves; behaviour unchanged.

@Composable
internal fun BuildFeatureStatus(feature: ReverseFeatureDto, isSelected: Boolean) {
    Spacer(modifier = Modifier.height(6.dp))
    val status = when {
        feature.isBelonging() && isSelected -> "✓ أصبتها — تنتمي للتشخيص"
        feature.isBelonging() -> "فاتتك — تنتمي للتشخيص"
        isSelected -> "✗ دخيلة اخترتها — تنتمي إلى: ${feature.belongsTo ?: "الشبيه"}"
        else -> "✓ تركتها — دخيلة تنتمي إلى: ${feature.belongsTo ?: "الشبيه"}"
    }
    Text(status, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = brandInk())
    feature.why?.let {
        Spacer(modifier = Modifier.height(4.dp))
        Text(it, fontSize = 13.sp)
    }
}

@Composable
internal fun BuildMissedCard(missedDiscriminating: List<ReverseFeatureDto>) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = brandInk())
                Spacer(modifier = Modifier.width(8.dp))
                Text(sy.medpro.watani.data.tr("فجوات حاسمة — سمات مميِّزة فاتتك"), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            missedDiscriminating.forEach { feature ->
                Text(sy.medpro.watani.data.tr("• ${feature.text ?: ""}"), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                feature.why?.let { Text(it, fontSize = 13.sp) }
            }
        }
    }
}

@Composable
internal fun IntruderFeatureStatus(feature: ReverseFeatureDto, isCorrectIndex: Boolean) {
    Spacer(modifier = Modifier.height(6.dp))
    val status = when {
        isCorrectIndex -> "✓ هذه هي الدخيلة — تنتمي إلى: ${feature.belongsTo ?: "الشبيه"}"
        else -> "تنتمي للتشخيص"
    }
    Text(status, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = brandInk())
    feature.why?.let {
        Spacer(modifier = Modifier.height(4.dp))
        Text(it, fontSize = 13.sp)
    }
}

@Composable
internal fun CompletePresentedCard(round: ReverseRoundDto, finished: Boolean) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(sy.medpro.watani.data.tr("السمات المعروضة"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
            round.presentedFeatures.orEmpty().forEach { presented ->
                Text(sy.medpro.watani.data.tr("• ${presented.text ?: ""}"), fontSize = 14.sp)
                if (finished) {
                    presented.why?.let { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)) }
                }
            }
            round.missingSlot?.let {
                Spacer(modifier = Modifier.height(4.dp))
                Text(sy.medpro.watani.data.tr("المحور الناقص: $it"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = brandInk())
            }
        }
    }
}

@Composable
internal fun CompleteOptionStatus(option: ReverseOptionDto) {
    Spacer(modifier = Modifier.height(6.dp))
    val verdictLabel = when (option.verdict) {
        ReverseVerdicts.KEY -> "✓ السمة الحاسمة (+5)"
        ReverseVerdicts.TRUE_WEAK -> "صحيحة لكن غير حاسمة (+2)"
        else -> "سمة الشبيه (0)"
    }
    Text(sy.medpro.watani.data.tr(verdictLabel), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = brandInk())
    option.why?.let {
        Spacer(modifier = Modifier.height(4.dp))
        Text(it, fontSize = 13.sp)
    }
}
