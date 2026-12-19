package com.kitsuneeesan.ruju

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform

internal val WUDHU_ILLUSTRATED_POSES = setOf(
    Pose.W_HANDS, Pose.W_MOUTH, Pose.W_FACE, Pose.W_ARMS, Pose.W_HEAD, Pose.W_FEET, Pose.W_ORDER,
)

private fun DrawScope.outline(color: Color, width: Float = 3.5f, draw: Path.() -> Unit) {
    drawPath(Path().apply(draw), color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drop(x: Float, y: Float, color: Color) {
    drawPath(Path().apply {
        moveTo(x, y - 5)
        cubicTo(x - 2, y - 1, x - 4, y + 1, x - 3, y + 3)
        cubicTo(x - 2, y + 6, x + 2, y + 6, x + 3, y + 3)
        cubicTo(x + 4, y + 1, x + 2, y - 1, x, y - 5)
        close()
    }, color)
}

/** Close-up illustrations show the part being washed or wiped. */
@Composable
internal fun WudhuIllustration(pose: Pose, modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val s = size.minDimension / 120f
        val water = color.copy(alpha = .7f)
        withTransform({
            translate((size.width - 120 * s) / 2, (size.height - 120 * s) / 2)
            scale(s, s, Offset.Zero)
        }) {
            when (pose) {
                Pose.W_HANDS -> {
                    // Faucet, stream and two hands beneath it.
                    outline(color) {
                        moveTo(18f, 27f); lineTo(51f, 27f); quadraticTo(60f, 27f, 60f, 36f)
                        lineTo(60f, 40f); lineTo(48f, 40f); lineTo(48f, 36f); lineTo(18f, 36f)
                        moveTo(34f, 27f); lineTo(34f, 19f); lineTo(45f, 19f)
                    }
                    drop(51f, 48f, water); drop(61f, 53f, water)
                    outline(color) {
                        moveTo(16f, 88f); lineTo(39f, 75f); lineTo(53f, 62f)
                        quadraticTo(58f, 58f, 61f, 62f); lineTo(51f, 75f)
                        lineTo(72f, 64f); quadraticTo(77f, 63f, 77f, 68f)
                        lineTo(60f, 84f); lineTo(42f, 94f); lineTo(24f, 104f)
                        moveTo(104f, 88f); lineTo(84f, 78f); lineTo(68f, 79f)
                        moveTo(96f, 104f); lineTo(79f, 96f); lineTo(57f, 92f)
                    }
                }
                Pose.W_MOUTH, Pose.W_FACE -> {
                    outline(color) {
                        moveTo(34f, 48f); cubicTo(34f, 19f, 48f, 14f, 60f, 14f)
                        cubicTo(77f, 14f, 87f, 27f, 86f, 48f)
                        cubicTo(85f, 69f, 74f, 84f, 60f, 87f)
                        cubicTo(45f, 84f, 34f, 68f, 34f, 48f)
                        moveTo(53f, 91f); lineTo(51f, 103f); lineTo(28f, 111f)
                        moveTo(67f, 91f); lineTo(69f, 103f); lineTo(92f, 111f)
                    }
                    outline(color, 2.5f) {
                        moveTo(43f, 44f); lineTo(51f, 44f)
                        moveTo(69f, 44f); lineTo(77f, 44f)
                        moveTo(60f, 46f); lineTo(56f, 59f); lineTo(63f, 59f)
                        moveTo(52f, 69f); quadraticTo(60f, 73f, 68f, 69f)
                    }
                    if (pose == Pose.W_FACE) {
                        drop(23f, 39f, water); drop(98f, 43f, water)
                        drop(28f, 68f, water); drop(94f, 72f, water)
                    } else {
                        drop(91f, 56f, water)
                        outline(color) {
                            moveTo(103f, 101f); lineTo(91f, 82f); lineTo(77f, 76f)
                            quadraticTo(72f, 75f, 73f, 80f); lineTo(85f, 90f)
                            moveTo(92f, 110f); lineTo(79f, 99f); lineTo(69f, 87f)
                        }
                    }
                }
                Pose.W_ARMS -> {
                    outline(color) {
                        moveTo(18f, 88f); lineTo(42f, 62f); lineTo(77f, 37f)
                        lineTo(89f, 26f); quadraticTo(94f, 24f, 93f, 30f)
                        lineTo(87f, 39f); lineTo(104f, 31f)
                        quadraticTo(109f, 31f, 106f, 36f); lineTo(89f, 50f)
                        lineTo(58f, 79f); lineTo(37f, 105f)
                        moveTo(43f, 63f); quadraticTo(50f, 68f, 57f, 79f)
                    }
                    drop(62f, 36f, water); drop(51f, 46f, water); drop(39f, 51f, water)
                }
                Pose.W_HEAD -> {
                    outline(color) {
                        moveTo(35f, 59f); cubicTo(29f, 28f, 44f, 15f, 61f, 15f)
                        cubicTo(82f, 15f, 90f, 30f, 88f, 49f)
                        lineTo(95f, 61f); lineTo(87f, 64f)
                        quadraticTo(83f, 82f, 68f, 84f); lineTo(67f, 100f)
                        moveTo(43f, 75f); lineTo(40f, 100f); lineTo(24f, 110f)
                        moveTo(68f, 100f); lineTo(89f, 110f)
                    }
                    outline(color) {
                        moveTo(17f, 65f); lineTo(26f, 39f); lineTo(42f, 20f)
                        lineTo(58f, 11f); quadraticTo(62f, 12f, 59f, 17f)
                        lineTo(48f, 27f); lineTo(36f, 46f)
                    }
                    drop(73f, 9f, water); drop(86f, 16f, water)
                    outline(water, 2f) { moveTo(40f, 34f); quadraticTo(59f, 23f, 78f, 29f) }
                }
                Pose.W_FEET -> {
                    outline(color) {
                        moveTo(49f, 14f); lineTo(45f, 60f)
                        quadraticTo(43f, 75f, 34f, 84f); lineTo(19f, 94f)
                        quadraticTo(14f, 100f, 25f, 102f); lineTo(59f, 102f)
                        quadraticTo(71f, 101f, 68f, 92f); lineTo(64f, 79f)
                        lineTo(70f, 14f)
                    }
                    drop(83f, 53f, water); drop(94f, 66f, water); drop(80f, 75f, water)
                    outline(water, 2.5f) { moveTo(75f, 105f); lineTo(104f, 105f) }
                }
                Pose.W_ORDER -> {
                    for (i in 0..2) {
                        val x = 24f + i * 36
                        drawCircle(color, 12f, Offset(x, 58f), style = Stroke(3f))
                        drop(x, 57f, water)
                        if (i < 2) outline(water, 2.5f) {
                            moveTo(x + 13, 58f); lineTo(x + 22, 58f)
                            moveTo(x + 19, 54f); lineTo(x + 23, 58f); lineTo(x + 19, 62f)
                        }
                    }
                }
                else -> Unit
            }
        }
    }
}
