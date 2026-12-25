package ph.musicka.app.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ph.musicka.app.ui.theme.MusickaCyan
import ph.musicka.app.ui.theme.MusickaMutedText
import ph.musicka.app.ui.theme.MusickaSurface
import ph.musicka.app.ui.theme.MusickaViolet

private const val MUSICKAPH_INSTAGRAM_URL = "https://instagram.com/MUSICKAPH"
private const val MUSICKAPH_HANDLE = "@MUSICKAPH"

/**
 * Discreet, clickable "@MUSICKAPH" pill that opens the official Instagram page
 * safely with fallback error handling.
 */
@Composable
fun MusickaBrandTag(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(999.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
        modifier = modifier
            .clip(shape)
            .background(MusickaSurface.copy(alpha = 0.85f))
            .border(
                width = 0.75.dp,
                color = Color.White.copy(alpha = 0.14f),
                shape = shape,
            )
            .clickable { openInstagramProfile(context) }
            .padding(
                horizontal = if (compact) 8.dp else 10.dp,
                vertical = if (compact) 3.dp else 5.dp,
            ),
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 5.dp else 6.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(listOf(MusickaViolet, MusickaCyan)),
                ),
        )
        Text(
            text = MUSICKAPH_HANDLE,
            color = MusickaMutedText,
            fontSize = if (compact) 10.sp else 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
            maxLines = 1,
        )
    }
}

private fun openInstagramProfile(context: Context) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(MUSICKAPH_INSTAGRAM_URL)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "Unable to open Instagram", Toast.LENGTH_SHORT).show()
    } catch (_: Throwable) {
        Toast.makeText(context, "Could not open $MUSICKAPH_INSTAGRAM_URL", Toast.LENGTH_SHORT).show()
    }
}
