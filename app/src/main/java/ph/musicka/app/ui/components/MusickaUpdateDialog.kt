package ph.musicka.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ph.musicka.app.data.UpdateChecker
import ph.musicka.app.ui.theme.MusickaBackgroundDeep
import ph.musicka.app.ui.theme.MusickaMutedText
import ph.musicka.app.ui.theme.MusickaSurface
import ph.musicka.app.ui.theme.MusickaSurfaceVariant
import ph.musicka.app.ui.theme.MusickaViolet

/**
 * Sleek dark-themed dialog presenting a MusickaPH update with changelog and
 * safe APK download action. Honors [UpdateChecker.RemoteUpdate.forceUpdate].
 */
@Composable
fun MusickaUpdateDialog(
    update: UpdateChecker.RemoteUpdate,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = { if (!update.forceUpdate) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !update.forceUpdate,
            dismissOnClickOutside = !update.forceUpdate,
        ),
    ) {
        val shape = RoundedCornerShape(24.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(MusickaSurface)
                .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
                .padding(22.dp),
        ) {
            Text(
                text = "Update Available",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "MusickaPH v${update.versionName}" +
                    if (update.forceUpdate) " · Required" else "",
                style = MaterialTheme.typography.bodyMedium,
                color = MusickaViolet,
                fontWeight = FontWeight.SemiBold,
            )

            if (update.changelog.isNotBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MusickaSurfaceVariant)
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                ) {
                    Text(
                        text = update.changelog.trim(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MusickaMutedText,
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                if (!update.forceUpdate) {
                    TextButton(onClick = onDismiss) {
                        Text("Later", color = MusickaMutedText)
                    }
                }
                Button(
                    onClick = onDownload,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = MusickaBackgroundDeep,
                    ),
                ) {
                    Text(
                        text = "Download Update",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
