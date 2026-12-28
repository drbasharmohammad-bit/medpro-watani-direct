package sy.medpro.watani.ui.security

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.BlockedMessageInk
import sy.medpro.watani.ui.theme.MaroonPrimary

/**
 * Whole-app root block screen (doctor's order, build 1.2.8): the ONLY
 * UI a rooted device ever sees. Rendered from MainActivity.onCreate
 * on a dedicated path — no ViewModel, no sign-in, no content of any
 * kind is created or fetched behind it. The single action closes the
 * app. Styled after UpdateRequiredGate (maroon + card).
 */
@Composable
fun RootBlockedScreen(onClose: () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides sy.medpro.watani.data.AppLanguage.layoutDirection()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaroonPrimary)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Block,
                        contentDescription = null,
                        tint = MaroonPrimary,
                        modifier = Modifier.size(56.dp),
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(text = sy.medpro.watani.data.tr("جهاز مروّت"),
                        fontSize = 22.sp, lineHeight = 33.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaroonPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(text = sy.medpro.watani.data.tr("لا يعمل التطبيق على الأجهزة المروّتة حفاظًا على أمان المحتوى"),
                        fontSize = 16.sp,
                        color = BlockedMessageInk,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = onClose,
                        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = sy.medpro.watani.data.tr("إغلاق"), fontSize = 16.sp, color = Color.White)
                    }
                }
            }
        }
    }
}
