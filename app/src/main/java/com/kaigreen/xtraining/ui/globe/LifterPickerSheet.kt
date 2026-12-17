package com.kaigreen.xtraining.ui.globe

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.model.LiftKind
import com.kaigreen.xtraining.model.LifterChar
import com.kaigreen.xtraining.ui.theme.*
import kotlinx.coroutines.delay

/**
 * 「我 → 我的打卡小人」选择面板（对齐 iOS LifterPicker 与需求第 7 节）：
 * - 6 个人物 3 列网格（Ace / Maya / Titan / Cap / Panda / Bot；第一版不做照片当头）
 * - 选中描边 + 右上 ✓
 * - 底部深色舞台实时预览 6 个动作（深蹲 / 秀肌肉 / 开合跳 / 挥手 / 跳 / 跑）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LifterPickerBottomSheet(
    selectedChar: LifterChar,
    onSelectChar: (LifterChar) -> Unit,
    onDismiss: () -> Unit,
    staticPreviewTimeSec: Double? = null
) {
    val cs = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        LifterPickerSheetContent(
            selectedChar = selectedChar,
            onSelectChar = onSelectChar,
            onDismiss = onDismiss,
            staticPreviewTimeSec = staticPreviewTimeSec
        )
    }
}

@Composable
fun LifterPickerSheetContent(
    selectedChar: LifterChar,
    onSelectChar: (LifterChar) -> Unit,
    onDismiss: () -> Unit,
    staticPreviewTimeSec: Double? = null
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val context = LocalContext.current
    val view = LocalView.current

    val reduceMotion = remember(context) { GlobeLandLoader.isReduceMotion(context) }
    var timeSec by remember { mutableDoubleStateOf(staticPreviewTimeSec ?: 0.0) }
    val animate = staticPreviewTimeSec == null && !reduceMotion

    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        val startMs = System.currentTimeMillis()
        while (true) {
            delay(80L)
            timeSec = (System.currentTimeMillis() - startMs) / 1000.0
        }
    }

    val effectiveTime = staticPreviewTimeSec ?: if (reduceMotion) 0.0 else timeSec
    val chars = LifterChar.selectable

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isZh) "我的打卡小人" else "My Avatar",
                color = cs.onSurface,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = onDismiss) {
                Text(if (isZh) "完成" else "Done")
            }
        }

        Text(
            text = if (isZh) "你选中的像素小人会站在你在打卡地球上打卡的健身房里。"
            else "Your chosen avatar stands at the gyms you check in to on Gym Globe.",
            color = cs.onSurfaceVariant,
            fontSize = 13.sp
        )

        // 3 列网格：6 个角色
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            chars.chunked(3).forEachIndexed { rowIdx, row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    row.forEachIndexed { colIdx, c ->
                        val flatIdx = rowIdx * 3 + colIdx
                        val isSelected = c == selectedChar
                        val shape = RoundedCornerShape(20.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(shape)
                                .background(cs.surfaceContainer)
                                .border(
                                    width = if (isSelected) 2.5.dp else 0.dp,
                                    color = if (isSelected) cs.primary else Color.Transparent,
                                    shape = shape
                                )
                                .clickable {
                                    Haptics.tap(view)
                                    onSelectChar(c)
                                }
                                .padding(vertical = 10.dp, horizontal = 6.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(78.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(cs.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    PixelLifterView(
                                        kind = LiftKind.all[flatIdx % LiftKind.all.size],
                                        char = c,
                                        timeSec = effectiveTime + flatIdx * 0.4,
                                        size = 56.dp,
                                        reduceMotion = reduceMotion || staticPreviewTimeSec != null
                                    )
                                }
                                Text(
                                    text = c.displayName(isZh),
                                    color = cs.onSurface,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                                Text(
                                    text = c.desc(isZh),
                                    color = cs.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 底部深色动作舞台：6 个动作预览
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF1B1F3B), Color(0xFF05060F))))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (isZh) "${selectedChar.displayName(true)} 会根据你今天练的部位在地球上做对应动作"
                else "${selectedChar.displayName(false)} performs moves based on the muscles you trained",
                color = Color(0xFFA5A8C2),
                fontSize = 12.sp
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                LiftKind.all.forEach { k ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        PixelLifterView(
                            kind = k,
                            char = selectedChar,
                            timeSec = effectiveTime,
                            size = 40.dp,
                            reduceMotion = reduceMotion || staticPreviewTimeSec != null
                        )
                        Text(
                            text = k.displayName(isZh),
                            color = Color(0xFFC9CBE0),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
