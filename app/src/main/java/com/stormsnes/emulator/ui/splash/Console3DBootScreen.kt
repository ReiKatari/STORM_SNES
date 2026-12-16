package com.stormsnes.emulator.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import com.stormsnes.emulator.R
import com.stormsnes.emulator.ui.common.stormAllSystemBarsPadding
import com.stormsnes.emulator.ui.theme.SpaceGrotesk
import com.stormsnes.emulator.ui.theme.WatermelonMono
import kotlinx.coroutines.delay

@Composable
fun Console3DBootScreen(
    statusText: String = stringResource(R.string.boot_initializing),
    onFinished: () -> Unit,
) {
    val revealAnim = remember { Animatable(0f) }
    val fadeOutAnim = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        revealAnim.animateTo(1f, animationSpec = tween(750, easing = FastOutSlowInEasing))
        delay(950)
        fadeOutAnim.animateTo(0f, animationSpec = tween(350, easing = FastOutSlowInEasing))
        onFinished()
    }

    val infiniteTransition = rememberInfiniteTransition(label = "snes_3d_boot")
    val spinY by infiniteTransition.animateFloat(
        initialValue = -16f,
        targetValue = 16f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "spin_y",
    )
    val tiltX by infiniteTransition.animateFloat(
        initialValue = 6f,
        targetValue = -4f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "tilt_x",
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "led_pulse",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(fadeOutAnim.value)
            .clickable { onFinished() }
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF131D36),
                        Color(0xFF080C16),
                        Color(0xFF04050A),
                    ),
                    radius = 1200f,
                )
            )
            .stormAllSystemBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(24.dp),
        ) {
            // 3D Rotating 4-Button SNES / Super Famicom Console Silhouette
            Box(
                modifier = Modifier
                    .width(322.dp)
                    .height(184.dp)
                    .graphicsLayer {
                        rotationY = spinY
                        rotationX = tiltX
                        scaleX = 0.85f + 0.15f * revealAnim.value
                        scaleY = 0.85f + 0.15f * revealAnim.value
                        cameraDistance = 14f * density
                    },
                contentAlignment = Alignment.Center,
            ) {
                // Top L / R Shoulder Triggers
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp)
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(14.dp)
                            .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                            .background(Color(0xFF1E293B))
                            .border(
                                1.dp,
                                Color(0xFF00E5FF).copy(alpha = 0.5f),
                                RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("L", color = Color(0xFF94A3B8), fontFamily = WatermelonMono, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(14.dp)
                            .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                            .background(Color(0xFF1E293B))
                            .border(
                                1.dp,
                                Color(0xFFA855F7).copy(alpha = 0.55f),
                                RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("R", color = Color(0xFF94A3B8), fontFamily = WatermelonMono, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Main Contoured SNES / Super Famicom Body
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(172.dp)
                        .align(Alignment.BottomCenter)
                        .shadow(28.dp, RoundedCornerShape(42.dp), spotColor = Color(0xFF00E5FF))
                        .clip(RoundedCornerShape(42.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF2E2A5E), Color(0xFF1A1838), Color(0xFF0F172A)),
                                start = Offset(0f, 0f),
                                end = Offset(322f, 172f),
                            )
                        )
                        .border(
                            width = 1.8.dp,
                            brush = Brush.linearGradient(
                                colors = listOf(Color(0xFF00E5FF), Color(0xFF8B5CF6), Color(0xFF38BDF8)),
                            ),
                            shape = RoundedCornerShape(42.dp),
                        )
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        // Left Sculpted Cross D-Pad + Angled Select/Start Pills
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.width(62.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF0B0E17))
                                    .border(1.2.dp, Color(0x5500E5FF), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Canvas(modifier = Modifier.size(30.dp)) {
                                    val arm = size.width * 0.34f
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    drawRoundRect(
                                        Color(0xFF94A3B8),
                                        Offset(cx - arm / 2f, 0f),
                                        Size(arm, size.height),
                                        CornerRadius(3f, 3f),
                                    )
                                    drawRoundRect(
                                        Color(0xFF94A3B8),
                                        Offset(0f, cy - arm / 2f),
                                        Size(size.width, arm),
                                        CornerRadius(3f, 3f),
                                    )
                                    drawCircle(Color(0xFF475569), radius = arm * 0.34f, center = Offset(cx, cy))
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    Modifier
                                        .size(width = 18.dp, height = 5.dp)
                                        .graphicsLayer { rotationZ = -26f }
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Color(0xFF64748B)),
                                )
                                Box(
                                    Modifier
                                        .size(width = 18.dp, height = 5.dp)
                                        .graphicsLayer { rotationZ = -26f }
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Color(0xFF64748B)),
                                )
                            }
                        }

                        // Center Recessed CRT / Wide Display with STORM Lightning Glow
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(128.dp)
                                .padding(horizontal = 8.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF06080F))
                                .border(1.4.dp, Color(0xFF00E5FF).copy(alpha = 0.65f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val w = size.width
                                val h = size.height
                                drawRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(Color(0xFF091B34), Color(0xFF141132), Color(0xFF050A14)),
                                    )
                                )
                                val cx = w / 2f
                                val cy = h / 2f
                                val bolt = Path().apply {
                                    moveTo(cx + 8f, cy - 30f)
                                    lineTo(cx - 18f, cy + 2f)
                                    lineTo(cx - 2f, cy + 2f)
                                    lineTo(cx - 9f, cy + 30f)
                                    lineTo(cx + 18f, cy - 3f)
                                    lineTo(cx + 2f, cy - 3f)
                                    close()
                                }
                                drawPath(
                                    path = bolt,
                                    brush = Brush.linearGradient(
                                        colors = listOf(Color(0xFF00E5FF), Color(0xFFFFFFFF), Color(0xFFA855F7)),
                                    ),
                                )
                                drawPath(
                                    path = bolt,
                                    color = Color(0xFF00E5FF).copy(alpha = 0.55f * pulse),
                                    style = Stroke(width = 2.5f),
                                )
                            }
                            Text(
                                text = "SNES  |  SUPER FAMICOM  |  MSU-1",
                                color = Color(0xFF94A3B8),
                                fontFamily = WatermelonMono,
                                fontSize = 7.5.sp,
                                letterSpacing = 0.8.sp,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 6.dp),
                            )
                        }

                        // Right Power LED + Authentic 4-Button SNES Diamond (X / Y / A / B)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.width(64.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF00E676).copy(alpha = pulse))
                                    .shadow(6.dp, CircleShape, spotColor = Color(0xFF00E676)),
                            )
                            Spacer(Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF0B0E17).copy(alpha = 0.72f))
                                    .border(1.dp, Color(0x3394A3B8), CircleShape)
                                    .padding(3.dp),
                            ) {
                                // Top: X
                                SnesDiamondKeyCap(
                                    label = "X",
                                    accent = Color(0xFF3B82F6),
                                    modifier = Modifier.align(Alignment.TopCenter),
                                )
                                // Left: Y
                                SnesDiamondKeyCap(
                                    label = "Y",
                                    accent = Color(0xFF10B981),
                                    modifier = Modifier.align(Alignment.CenterStart),
                                )
                                // Right: A
                                SnesDiamondKeyCap(
                                    label = "A",
                                    accent = Color(0xFFFF2E55),
                                    modifier = Modifier.align(Alignment.CenterEnd),
                                )
                                // Bottom: B
                                SnesDiamondKeyCap(
                                    label = "B",
                                    accent = Color(0xFFFACC15),
                                    modifier = Modifier.align(Alignment.BottomCenter),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(28.dp))

            Text(
                text = "STORM SNES",
                color = Color.White,
                fontFamily = SpaceGrotesk,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 2.2.sp,
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = statusText,
                color = Color(0xFF94A3B8),
                fontFamily = WatermelonMono,
                fontSize = 11.sp,
            )

            Spacer(Modifier.height(16.dp))

            LinearProgressIndicator(
                progress = revealAnim.value,
                color = Color(0xFF00E5FF),
                backgroundColor = Color(0xFF1E293B),
                modifier = Modifier
                    .width(200.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
            )
        }
    }
}

@Composable
private fun SnesDiamondKeyCap(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(16.dp)
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.28f))
            .border(1.1.dp, accent, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}
