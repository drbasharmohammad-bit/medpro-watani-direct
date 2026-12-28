@file:Suppress("MagicNumber", "LongMethod") // layout literals

package sy.medpro.watani.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.ThmanyahFontFamily
import java.io.File

/**
 * «ملفاتي» (1.2.93, owner's order): every personal PDF
 * the student opened through our reader, kept in the side
 * drawer. Files and their dashboard writings live ONLY on this
 * device (personal_pdfs, keyed by fingerprint) — no sync, no
 * upload. Tapping reopens the file in our reader with its
 * saved writings exactly as left.
 */
@Composable
internal fun PersonalFilesScreen(
    onBack: () -> Unit,
    onReaderFullscreenChange: ((Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    var files by remember {
        mutableStateOf(ExternalPdfImporter.listSaved(context))
    }
    var opened by remember { mutableStateOf<ImportedPdf?>(null) }
    var confirmDeletePath by remember { mutableStateOf<String?>(null) }
    BackHandler { if (opened != null) opened = null else onBack() }
    opened?.let { pdf ->
        Box(Modifier.fillMaxSize()) {
            PdfViewerScreen(
                PdfViewerArgs(
                    pdfFile = pdf.file,
                    title = pdf.title,
                    onBack = { opened = null },
                    onFullscreenChange = onReaderFullscreenChange
                )
            )
        }
        return
    }
    Column(
        Modifier.fillMaxSize().background(Color(0xFFFBF6EC))
            .statusBarsPadding().navigationBarsPadding()
            .padding(20.dp)
            .semantics { contentDescription = sy.medpro.watani.data.tr("ملفاتي") }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(sy.medpro.watani.data.tr("رجوع"),
                Modifier.clip(RoundedCornerShape(50))
                    .background(Color.White)
                    .clickable { onBack() }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                fontFamily = ThmanyahFontFamily, fontSize = 14.sp,
                fontWeight = FontWeight.Bold, color = MaroonPrimary
            )
            Spacer(Modifier.padding(horizontal = 6.dp))
            Column {
                Text(sy.medpro.watani.data.tr("ملفاتي"),
                    fontFamily = ThmanyahFontFamily, fontSize = 20.sp,
                    fontWeight = FontWeight.Bold, color = MaroonPrimary
                )
                Text(sy.medpro.watani.data.tr("ملفاتك وكتاباتك عليها محفوظة على جهازك فقط، بلا مزامنة"),
                    fontFamily = ThmanyahFontFamily, fontSize = 12.sp,
                    color = MaroonPrimary.copy(alpha = 0.7f)
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        if (files.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(sy.medpro.watani.data.tr("لم تفتح أي ملف بقارئنا بعد — افتح أي PDF من ملفاتك " +
                        "بـ«فتح بواسطة ميد برو» وسيظهر هنا مع كتاباتك عليه."),
                    fontFamily = ThmanyahFontFamily, fontSize = 15.sp,
                    color = MaroonPrimary.copy(alpha = 0.8f),
                    modifier = Modifier.padding(24.dp)
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(files, key = { it.file.absolutePath }) { pdf ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White)
                            .clickable { opened = pdf }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(sy.medpro.watani.data.tr(pdf.title),
                                fontFamily = ThmanyahFontFamily,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaroonPrimary, maxLines = 2,
                                overflow = androidx.compose.ui.text.style
                                    .TextOverflow.Ellipsis
                            )
                            Text(sy.medpro.watani.data.tr("${(pdf.file.length() / 1024).coerceAtLeast(1)} كيلوبايت — اضغط للفتح بكتاباتك"),
                                fontFamily = ThmanyahFontFamily,
                                fontSize = 12.sp,
                                color = MaroonPrimary.copy(alpha = 0.65f)
                            )
                        }
                        Text(sy.medpro.watani.data.tr(if (confirmDeletePath == pdf.file.absolutePath) {
                                "تأكيد الحذف؟"
                            } else {
                                "حذف"
                            }),
                            Modifier.clip(RoundedCornerShape(50))
                                .background(Color(0xFFF3E8D8))
                                .clickable {
                                    if (confirmDeletePath ==
                                        pdf.file.absolutePath
                                    ) {
                                        ExternalPdfImporter.deleteSaved(pdf)
                                        confirmDeletePath = null
                                        files = ExternalPdfImporter
                                            .listSaved(context)
                                    } else {
                                        confirmDeletePath =
                                            pdf.file.absolutePath
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                            fontFamily = ThmanyahFontFamily,
                            fontSize = 13.sp, color = MaroonPrimary
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(sy.medpro.watani.data.tr("الخصوصية: ملفاتك الشخصية لا تغادر جهازك أبدًا."),
            fontFamily = ThmanyahFontFamily, fontSize = 12.sp,
            color = GoldAccent
        )
    }
}
