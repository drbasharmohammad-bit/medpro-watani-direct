package sy.medpro.watani.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.library.libAccentText

@Composable
internal fun DawraCompleteNote(totalForDawra: Int) {
    LibCard(modifier = Modifier.fillMaxWidth()) {
        Text(sy.medpro.watani.data.tr("كل مواد البنك منزّلة عندك — الدورة مكتملة بـ$totalForDawra سؤالًا."),
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = libAccentText(),
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
internal fun DawraSubjectsHeader() {
    Text(sy.medpro.watani.data.tr("الأسئلة حسب المادة:"),
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        color = MaterialTheme.colorScheme.primary
    )
}

/** The per-subject count rows of the detail screen. */
internal fun LazyListScope.dawraSubjectItems(perSubject: List<Pair<String, Int>>) {
    items(perSubject) { (subjectName, count) ->
        LibCard(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp, max = 76.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(sy.medpro.watani.data.tr(subjectName),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(sy.medpro.watani.data.tr("($count سؤال)"),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }
    }
}

@Composable
internal fun DawraNoQuestionsNote() {
    Text(sy.medpro.watani.data.tr("لا توجد أسئلة من هذه الدورة بالمواد المنزّلة عندك."),
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f)
    )
}
