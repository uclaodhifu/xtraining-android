package com.kaigreen.xtraining.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path

/**
 * 练到的肌肉示意图（1:1 移植 iOS DataWall.swift 的 BodyFigure）：
 * - 100 × 200 坐标系 SVG 路径解析绘制
 * - 主练部位 level = 1.0，辅助部位 level = 0.35；练背显示背面
 * - 供练完小结（PR 4）与开始训练第二页（PR 6）共用
 */
object BodyFigurePaths {
    private val frontSpecs: List<Pair<String?, String>> = listOf(
        null to "M 50,3 C 55,3 58,7 58,13 C 58,19 55,23 50,23 C 45,23 42,19 42,13 C 42,7 45,3 50,3 Z",
        null to "M 20,72 C 23,72 26,73 27,75 C 25,82 22,90 19,97 C 17,98 15,98 14,97 C 15,88 17,80 20,72 Z",
        null to "M 80,72 C 77,72 74,73 73,75 C 75,82 78,90 81,97 C 83,98 85,98 86,97 C 85,88 83,80 80,72 Z",
        null to "M 37,186 C 40,185 43,185 45,186 L 46,192 C 42,193 38,193 35,192 Z",
        null to "M 63,186 C 60,185 57,185 55,186 L 54,192 C 58,193 62,193 65,192 Z",
        null to "M 46,23 L 54,23 L 56,31 L 44,31 Z",
        "肩" to "M 37,31 C 29,29 21,33 20,41 C 19,46 20,50 22,53 C 25,46 30,41 38,37 Z",
        "肩" to "M 63,31 C 71,29 79,33 80,41 C 81,46 80,50 78,53 C 75,46 70,41 62,37 Z",
        "胸" to "M 49,34 C 44,33 40,35 38,38 C 34,42 33,48 34,53 C 38,57 44,57 49,55 Z",
        "胸" to "M 51,34 C 56,33 60,35 62,38 C 66,42 67,48 66,53 C 62,57 56,57 51,55 Z",
        "手臂" to "M 21,55 C 23,51 27,49 31,51 C 32,58 30,65 27,70 C 24,71 22,70 21,68 C 20,63 20,59 21,55 Z",
        "手臂" to "M 79,55 C 77,51 73,49 69,51 C 68,58 70,65 73,70 C 76,71 78,70 79,68 C 80,63 80,59 79,55 Z",
        "腹肌" to "M 34,57 C 36,58 38,60 39,62 L 40,86 C 37,84 35,80 35,76 C 34,70 34,63 34,57 Z",
        "腹肌" to "M 66,57 C 64,58 62,60 61,62 L 60,86 C 63,84 65,80 65,76 C 66,70 66,63 66,57 Z",
        "腹肌" to "M 41,58 C 44,58 47,58 49,58 L 49,66 L 41,66 Z",
        "腹肌" to "M 59,58 C 56,58 53,58 51,58 L 51,66 L 59,66 Z",
        "腹肌" to "M 41,68 L 49,68 L 49,76 L 41,76 Z",
        "腹肌" to "M 59,68 L 51,68 L 51,76 L 59,76 Z",
        "腹肌" to "M 41,78 L 49,78 L 49,90 C 46,89 43,87 41,85 Z",
        "腹肌" to "M 59,78 L 51,78 L 51,90 C 54,89 57,87 59,85 Z",
        "腿" to "M 35,92 C 40,93 46,97 48,103 C 49,113 48,125 46,135 C 44,140 41,142 38,141 C 35,135 33,125 33,113 C 33,105 33,98 35,92 Z",
        "腿" to "M 65,92 C 60,93 54,97 52,103 C 51,113 52,125 54,135 C 56,140 59,142 62,141 C 65,135 67,125 67,113 C 67,105 67,98 65,92 Z",
        "腿" to "M 36,148 C 39,146 43,146 45,148 C 46,158 45,170 44,180 C 42,184 39,184 38,181 C 36,170 35,158 36,148 Z",
        "腿" to "M 64,148 C 61,146 57,146 55,148 C 54,158 55,170 56,180 C 58,184 61,184 62,181 C 64,170 65,158 64,148 Z"
    )

    private val backSpecs: List<Pair<String?, String>> = listOf(
        null to "M 50,3 C 55,3 58,7 58,13 C 58,19 55,23 50,23 C 45,23 42,19 42,13 C 42,7 45,3 50,3 Z",
        null to "M 20,72 C 23,72 26,73 27,75 C 25,82 22,90 19,97 C 17,98 15,98 14,97 C 15,88 17,80 20,72 Z",
        null to "M 80,72 C 77,72 74,73 73,75 C 75,82 78,90 81,97 C 83,98 85,98 86,97 C 85,88 83,80 80,72 Z",
        null to "M 37,186 C 40,185 43,185 45,186 L 46,192 C 42,193 38,193 35,192 Z",
        null to "M 63,186 C 60,185 57,185 55,186 L 54,192 C 58,193 62,193 65,192 Z",
        "背" to "M 50,24 C 47,28 42,31 37,33 C 42,36 47,42 50,50 C 53,42 58,36 63,33 C 58,31 53,28 50,24 Z",
        "肩" to "M 36,34 C 28,32 21,35 20,43 C 19,47 20,51 22,53 C 25,46 30,41 36,38 Z",
        "肩" to "M 64,34 C 72,32 79,35 80,43 C 81,47 80,51 78,53 C 75,46 70,41 64,38 Z",
        "背" to "M 48,51 C 44,45 39,40 35,40 C 32,46 32,56 34,64 C 38,72 43,78 48,82 Z",
        "背" to "M 52,51 C 56,45 61,40 65,40 C 68,46 68,56 66,64 C 62,72 57,78 52,82 Z",
        "手臂" to "M 21,55 C 23,51 27,49 31,51 C 32,58 30,65 27,70 C 24,71 22,70 21,68 C 20,63 20,59 21,55 Z",
        "手臂" to "M 79,55 C 77,51 73,49 69,51 C 68,58 70,65 73,70 C 76,71 78,70 79,68 C 80,63 80,59 79,55 Z",
        null to "M 49,84 C 45,83 41,81 38,79 L 38,86 C 42,88 46,88 49,88 Z",
        null to "M 51,84 C 55,83 59,81 62,79 L 62,86 C 58,88 54,88 51,88 Z",
        "腿" to "M 49,90 C 43,88 37,89 34,93 C 32,99 33,105 37,108 C 42,110 46,109 49,106 Z",
        "腿" to "M 51,90 C 57,88 63,89 66,93 C 68,99 67,105 63,108 C 58,110 54,109 51,106 Z",
        "腿" to "M 35,111 C 40,112 45,112 48,111 C 48,121 47,131 45,140 C 43,144 39,144 37,141 C 35,132 34,121 35,111 Z",
        "腿" to "M 65,111 C 60,112 55,112 52,111 C 52,121 53,131 55,140 C 57,144 61,144 63,141 C 65,132 66,121 65,111 Z",
        "腿" to "M 36,148 C 39,145 43,145 45,148 C 47,156 46,166 44,176 C 42,181 39,181 37,177 C 35,168 34,157 36,148 Z",
        "腿" to "M 64,148 C 61,145 57,145 55,148 C 53,156 54,166 56,176 C 58,181 61,181 63,177 C 65,168 66,157 64,148 Z"
    )

    internal sealed class Cmd {
        data class Move(val x: Float, val y: Float) : Cmd()
        data class Line(val x: Float, val y: Float) : Cmd()
        data class Cubic(
            val c1x: Float, val c1y: Float,
            val c2x: Float, val c2y: Float,
            val x: Float, val y: Float
        ) : Cmd()
        data object Close : Cmd()
    }

    internal val frontParsed: List<Pair<String?, List<Cmd>>> by lazy {
        frontSpecs.map { it.first to parseCommands(it.second) }
    }
    internal val backParsed: List<Pair<String?, List<Cmd>>> by lazy {
        backSpecs.map { it.first to parseCommands(it.second) }
    }

    private fun parseCommands(d: String): List<Cmd> {
        val out = mutableListOf<Cmd>()
        val nums = mutableListOf<Pair<Float, Float>>()
        var cmd = ""

        fun flush() {
            when (cmd) {
                "M" -> nums.firstOrNull()?.let { out.add(Cmd.Move(it.first, it.second)) }
                "L" -> nums.forEach { out.add(Cmd.Line(it.first, it.second)) }
                "C" -> {
                    var i = 0
                    while (i + 2 < nums.size) {
                        out.add(
                            Cmd.Cubic(
                                nums[i].first, nums[i].second,
                                nums[i + 1].first, nums[i + 1].second,
                                nums[i + 2].first, nums[i + 2].second
                            )
                        )
                        i += 3
                    }
                }
            }
            nums.clear()
        }

        for (token in d.split(' ')) {
            if (token.isEmpty()) continue
            if (token[0].isLetter()) {
                flush()
                cmd = token
                if (cmd == "Z") out.add(Cmd.Close)
            } else {
                val xy = token.split(',')
                if (xy.size == 2) {
                    val x = xy[0].toFloatOrNull()
                    val y = xy[1].toFloatOrNull()
                    if (x != null && y != null) nums.add(x to y)
                }
            }
        }
        flush()
        return out
    }

    internal fun buildScaledPath(cmds: List<Cmd>, sx: Float, sy: Float): Path {
        val path = Path()
        for (c in cmds) {
            when (c) {
                is Cmd.Move -> path.moveTo(c.x * sx, c.y * sy)
                is Cmd.Line -> path.lineTo(c.x * sx, c.y * sy)
                is Cmd.Cubic -> path.cubicTo(
                    c.c1x * sx, c.c1y * sy,
                    c.c2x * sx, c.c2y * sy,
                    c.x * sx, c.y * sy
                )
                Cmd.Close -> path.close()
            }
        }
        return path
    }
}

@Composable
fun BodyFigureCanvas(
    back: Boolean,
    partLevel: (String) -> Double,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    val cs = MaterialTheme.colorScheme
    val baseMuscle = Color.Gray.copy(alpha = 0.20f)
    val baseBody = cs.onSurface.copy(alpha = 0.10f)
    val shapes = if (back) BodyFigurePaths.backParsed else BodyFigurePaths.frontParsed

    Canvas(modifier = modifier) {
        val sx = size.width / 100f
        val sy = size.height / 200f
        for ((part, cmds) in shapes) {
            val path = BodyFigurePaths.buildScaledPath(cmds, sx, sy)
            if (part != null) {
                val lvl = partLevel(part).coerceIn(0.0, 1.0)
                drawPath(path = path, color = baseMuscle)
                if (lvl > 0.0) {
                    val alpha = (0.22 + 0.78 * lvl).toFloat().coerceIn(0f, 1f)
                    drawPath(path = path, color = accentColor.copy(alpha = alpha))
                }
            } else {
                drawPath(path = path, color = baseBody)
            }
        }
    }
}
