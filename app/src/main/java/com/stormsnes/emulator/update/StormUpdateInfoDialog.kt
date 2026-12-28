package com.stormsnes.emulator.update

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.BuildConfig
import com.stormsnes.emulator.R
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.WatermelonMono
import com.stormsnes.emulator.ui.theme.watermelon

enum class StormUpdateInfoMode {
    UP_TO_DATE,
    ERROR,
}

@Composable
fun StormUpdateInfoDialog(
    mode: StormUpdateInfoMode,
    message: String? = null,
    onRetry: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val colors = watermelon
    val cleanVer = BuildConfig.VERSION_NAME.trim().removePrefix("v").removePrefix("V")
    val isError = mode == StormUpdateInfoMode.ERROR
    val accent = if (isError) colors.red else colors.green

    StormUpdateDialogCardShell(
        onDismiss = onDismiss,
        title = stringResource(if (isError) R.string.update_error_title else R.string.update_up_to_date_title),
        subtitle = if (!isError) "STORM SNES $cleanVer" else null,
        icon = if (isError) Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle,
        iconTint = accent,
        maxWidth = 460.dp,
        colors = colors,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (!isError) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(colors.green.copy(alpha = 0.14f))
                        .border(1.dp, colors.green.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "STORM SNES $cleanVer",
                        color = colors.green,
                        fontFamily = WatermelonMono,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            val bodyText = if (isError) {
                message?.takeIf { it.isNotBlank() } ?: stringResource(R.string.update_error_default)
            } else {
                stringResource(R.string.update_up_to_date_msg, cleanVer)
            }
            Text(
                text = bodyText,
                color = colors.text2,
                fontFamily = SpaceGrotesk,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (isError && onRetry != null) {
                    SecondaryActionButton(
                        text = stringResource(R.string.update_dialog_retry),
                        colors = colors,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            onRetry()
                        },
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(colors.green)
                        .clickable(onClick = onDismiss)
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.ok),
                        color = Color(0xFF07131A),
                        fontFamily = SpaceGrotesk,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
