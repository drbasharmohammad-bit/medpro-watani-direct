package sy.medpro.watani.ui.drawer

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import sy.medpro.watani.data.ContactLinks
import sy.medpro.watani.data.ContactLinksStore
import sy.medpro.watani.data.GuideEnvelope
import sy.medpro.watani.data.GuideInfoDto
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

// Wave 5 cluster 5 batch 5.2: ContactScreen split out of
// AllDrawerScreens.kt (same package); the channels card, the
// support card and the guide-error card are child composables
// in this file — verbatim moves; behaviour unchanged.

// The screen's guide-pack state and its two guide operations
// (reloadGuide / loadGuide bodies, verbatim) grouped in one
// holder so the screen body itself stays small.
internal class ContactGuideState(
    private val context: Context,
    private val scope: kotlinx.coroutines.CoroutineScope
) {
    var guideEnvelope by mutableStateOf<GuideEnvelope?>(null)
    var guideLoadFailed by mutableStateOf(false)

    fun reloadGuide() {
        scope.launch {
            val env = loadGuideEnvelopeFromDisk(context)
            guideEnvelope = env
            guideLoadFailed = env == null
        }
    }

    fun loadGuide() {
        scope.launch {
            if (WataniRepository(context).getGuideEnvelope() == null) {
                // F6: hand the first download to the process-level
                // manager — the observers reload the card from disk
                // the moment it lands (or settle the failure flag),
                // and leaving this screen no longer kills the transfer.
                PackDownloadManager.startDownload(context, "guide.json")
            } else {
                reloadGuide()
            }
        }
    }
}

@Composable
fun ContactScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val contactLinks by ContactLinksStore.links.collectAsStateWithLifecycle()
    // Sweep fix M-4: link failures are surfaced to the student
    // instead of being swallowed silently.
    var linkError by remember { mutableStateOf<String?>(null) }
    val guide = remember { ContactGuideState(context, scope) }
    val guideEnvelope = guide.guideEnvelope

    LaunchedEffect(Unit) {
        ContactLinksStore.refresh(context)
        guide.loadGuide()
    }

    GuidePackObservers(
        envelopeLoaded = guideEnvelope != null,
        onReload = { guide.reloadGuide() },
        onFailure = { guide.guideLoadFailed = true }
    )

    val openLink: (String) -> Unit = { url ->
        linkError = if (openContactLink(context, url)) null
            else "تعذّر فتح الرابط — تحقق من الاتصال وحاول مجددًا."
    }

    DrawerScreenScaffold(title = "التواصل مع الإدارة والدعم الفني", onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { ContactChannelsCard(links = contactLinks, onOpenLink = openLink) }
            if (linkError != null) {
                item {
                    Text(linkError!!, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                }
            }
            val info = guideEnvelope?.info
            if (info != null) {
                item {
                    ContactSupportCard(info = info) {
                        linkError = if (openSupportEmail(context, info.adminEmail)) null
                            else "تعذّر فتح تطبيق البريد — لا يوجد تطبيق بريد مُثبَّت على هذا الجهاز."
                    }
                }
            }
            if (info == null && guide.guideLoadFailed) {
                item {
                    ContactGuideErrorCard {
                        guide.guideLoadFailed = false
                        guide.loadGuide()
                    }
                }
            }
        }
    }
}

// Audit fix (21 Nov 2026, SEC-P2): gateway-supplied contact
// links are opened only through the ExternalLinkPolicy allowlist
// (https + Telegram hosts) — a poisoned config value can no
// longer push an arbitrary scheme/deep link out of the app.
// Returns false when the link was refused or no app could
// handle it (the caller then shows the visible error, sweep
// fix M-4 — same behaviour as TelegramLinkScreen).
internal fun openContactLink(context: Context, url: String): Boolean {
    if (!sy.medpro.watani.data.ExternalLinkPolicy.isAllowed(url)) return false
    return try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        true
    } catch (_: Exception) {
        false
    }
}

// Sweep fix M-4: the mailto intent was the only unguarded
// startActivity on this screen — on a device with no mail app
// it threw ActivityNotFoundException. Returns false in that
// case so the caller can show the visible error.
internal fun openSupportEmail(context: Context, adminEmail: String?): Boolean {
    return try {
        val uriStr = "mailto:$adminEmail"
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse(uriStr))
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }
}

@Composable
internal fun ContactChannelsCard(links: ContactLinks, onOpenLink: (String) -> Unit) {
    // Split in two so the empty-links check stays a simple condition.
    val noPrimaryLinks = links.supportBot.isBlank() && links.wataniChannel.isBlank()
    val noSocialLinks = links.medproChannel.isBlank() && links.instagram.isBlank()
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("قنوات التواصل الرسمية", fontWeight = FontWeight.Bold, color = brandInk(), fontSize = 16.sp)
            Spacer(modifier = Modifier.height(16.dp))
            ContactPrimaryLinks(links = links, onOpenLink = onOpenLink)
            ContactSocialLinks(links = links, onOpenLink = onOpenLink)
            if (noPrimaryLinks && noSocialLinks) {
                // Sweep fix M-5: never render an unexplained
                // empty channels card.
                Text("لا توجد روابط تواصل متاحة حاليًا — تُحدَّث الروابط من إدارة التطبيق.", fontSize = 13.sp)
            }
        }
    }
}

@Composable
internal fun ContactPrimaryLinks(links: ContactLinks, onOpenLink: (String) -> Unit) {
    if (links.supportBot.isNotBlank()) {
        Button(
            shape = MaterialTheme.shapes.medium,
            onClick = { onOpenLink(links.supportBot) },
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.SupportAgent, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("بوت الدعم الفني")
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
    if (links.wataniChannel.isNotBlank()) {
        OutlinedButton(
            border = BorderStroke(1.dp, brandInk()),
            shape = MaterialTheme.shapes.medium,
            onClick = { onOpenLink(links.wataniChannel) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Send, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("القناة الرسمية")
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
internal fun ContactSocialLinks(links: ContactLinks, onOpenLink: (String) -> Unit) {
    if (links.medproChannel.isNotBlank()) {
        OutlinedButton(
            border = BorderStroke(1.dp, brandInk()),
            shape = MaterialTheme.shapes.medium,
            onClick = { onOpenLink(links.medproChannel) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Send, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("منصة Med Pro SY")
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
    if (links.instagram.isNotBlank()) {
        OutlinedButton(
            border = BorderStroke(1.dp, brandInk()),
            shape = MaterialTheme.shapes.medium,
            onClick = { onOpenLink(links.instagram) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.CameraAlt, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("إنستغرام")
        }
    }
}

@Composable
internal fun ContactSupportCard(info: GuideInfoDto, onEmailClick: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("قنوات الدعم الرسمي", fontWeight = FontWeight.Bold, color = brandInk(), fontSize = 16.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Text(info.supportMessage ?: "تواصل معنا عبر القنوات الرسمية أدناه:", fontSize = 13.sp)
            if (!info.adminEmail.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(
                    border = BorderStroke(1.dp, brandInk()),
                    shape = MaterialTheme.shapes.medium,
                    onClick = onEmailClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Email, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("راسلنا عبر البريد الإلكتروني")
                }
            }
        }
    }
}

@Composable
internal fun ContactGuideErrorCard(onRetry: () -> Unit) {
    // Sweep fix M-5: a failed guide load used to make the
    // support card vanish with no explanation.
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("تعذّر تحميل قنوات الدعم الرسمي — تحقق من الاتصال.", fontSize = 13.sp)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                border = BorderStroke(1.dp, brandInk()),
                shape = MaterialTheme.shapes.medium,
                onClick = onRetry,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("إعادة المحاولة")
            }
        }
    }
}
