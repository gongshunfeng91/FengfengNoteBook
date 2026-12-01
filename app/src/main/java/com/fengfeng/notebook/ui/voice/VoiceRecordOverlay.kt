package com.fengfeng.notebook.ui.voice

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.sin

private val DragThreshold = 80f
private val WechatGreen = Color(0xFF95EC69)
private val SlideGray = Color(0xFFB8B8B8)
private val SlideActive = Color(0xFF6FCF62)

private object OvalShape : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline = Outline.Generic(
        Path().apply {
            addOval(Rect(0f, 0f, size.width, size.height))
        },
    )
}

@Composable
fun VoiceRecordOverlay(dragX: Float) {
    val cancelActive = dragX <= -DragThreshold
    val transcribeActive = dragX >= DragThreshold
    val actionText = when {
        cancelActive -> "松开 取消"
        transcribeActive -> "松开 编辑"
        else -> "松开 发送"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.52f))
            .clickable(enabled = true, onClick = {}),
    ) {
        WaveformBubble(modifier = Modifier.align(Alignment.Center))

        Text(
            text = actionText,
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = 44.dp),
        )

        SlideZones(
            cancelActive = cancelActive,
            transcribeActive = transcribeActive,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(96.dp)
                .offset(y = (-64).dp),
        )
    }
}

@Composable
private fun WaveformBubble(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "voice_wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "voice_wave_phase",
    )

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            color = WechatGreen,
            shape = RoundedCornerShape(16.dp),
            shadowElevation = 4.dp,
        ) {
            Canvas(modifier = Modifier.size(width = 148.dp, height = 48.dp)) {
                val centerY = size.height / 2
                for (i in -8..8) {
                    val x = size.width / 2 + i * 8.dp.toPx()
                    val height = (7 + 14 * abs(sin(phase + i * 0.55f))).dp.toPx()
                    drawLine(
                        color = Color(0xFF3B3B3B),
                        start = Offset(x, centerY - height / 2),
                        end = Offset(x, centerY + height / 2),
                        strokeWidth = 2.dp.toPx(),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .offset(y = (-6).dp)
                .size(14.dp)
                .rotate(45f)
                .background(WechatGreen, RoundedCornerShape(2.dp)),
        )
    }
}

@Composable
private fun SlideZones(
    cancelActive: Boolean,
    transcribeActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val leftColor = (if (cancelActive) SlideActive else SlideGray).copy(alpha = 0.6f)
    val rightColor = (if (transcribeActive) SlideActive else SlideGray).copy(alpha = 0.6f)

    Column(modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth().height(96.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(96.dp)
                    .rotate(-8f)
                    .background(leftColor, OvalShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "取消",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(96.dp)
                    .rotate(8f)
                    .background(rightColor, OvalShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "编辑",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}
