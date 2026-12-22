package com.kaigreen.xtraining.ui.log

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.UiState
import com.kaigreen.xtraining.ui.exlib.ExerciseThumbImage
import com.kaigreen.xtraining.ui.theme.*
import java.util.Locale

/**
 * 加动作选择器纯逻辑层（PR 6.2，可单测）：
 * - 历史自定义动作 + 内置 40 动作 + 部位库合并候选集
 * - 判重严格按名字完全相同（trim 后相等），绝不用 contains：「史密斯卧推」绝不被「卧推」吞掉
 * - 支持按点击顺序多选
 */
object ExercisePickerLogic {
    fun buildCandidates(workouts: List<Workout>): List<String> {
        val seen = LinkedHashSet<String>()
        val out = mutableListOf<String>()
        // 1. 40 个标准动作库优先
        ExerciseLib.all.forEach { if (seen.add(it.name)) out.add(it.name) }
        // 2. 用户以前自己加过的动作
        workouts.flatMap { it.exercises }
            .map { it.name.trim() }
            .filter { it.isNotEmpty() }
            .forEach { if (seen.add(it)) out.add(it) }
        // 3. 其余部位词典动作
        Parts.library.values.flatten().forEach { if (seen.add(it)) out.add(it) }
        return out
    }

    /** 精确名字判重（绝不使用 substring contains） */
    fun isAlreadyAdded(name: String, existingNames: Set<String>): Boolean {
        val target = name.trim()
        return existingNames.any { it.trim() == target }
    }

    fun filter(
        candidates: List<String>,
        query: String,
        filterPart: String,
        customPartMap: Map<String, String> = emptyMap()
    ): List<String> {
        val q = query.trim().lowercase(Locale.US)
        return candidates.filter { name ->
            val part = Parts.of(name, customPartMap)
            val matchesPart = filterPart == "全部" || part == filterPart
            if (!matchesPart) return@filter false
            if (q.isEmpty()) return@filter true
            val info = ExerciseLib.findExact(name)
            name.lowercase(Locale.US).contains(q) ||
                (info?.enName?.lowercase(Locale.US)?.contains(q) == true) ||
                (info?.equipmentZh?.lowercase(Locale.US)?.contains(q) == true) ||
                (info?.equipmentEn?.lowercase(Locale.US)?.contains(q) == true)
        }
    }

    fun canCreateCustom(query: String, candidates: List<String>): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return false
        return candidates.none { it.trim().equals(trimmed, ignoreCase = true) }
    }

    /** 切换多选，严格保持点选顺序 */
    fun toggleSelection(selectedOrder: List<String>, name: String): List<String> {
        return if (name in selectedOrder) selectedOrder - name else selectedOrder + name
    }
}

/**
 * 加动作多选面板（PR 6.2，对照 iOS ExercisePickerSheet.swift 与 3-add.jpg）：
 * - 搜索 + 部位筛选 + 两列图网格（使用 ExerciseThumbImage，库外显示部位首字）
 * - 多选按点选顺序标号 1/2/3；已在训练里显示「已加」（精确名字判重）
 * - 搜不到时可直接用输入名字新建；底部「加到今天的训练 · N 个」
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisePickerBottomSheet(
    state: UiState,
    selectedParts: List<String>,
    existingNames: Set<String>,
    onDismiss: () -> Unit,
    onAddSelected: (List<String>) -> Unit,
    onInspectInfo: (ExerciseInfo) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        ExercisePickerSheetContent(
            state = state,
            selectedParts = selectedParts,
            existingNames = existingNames,
            onAddSelected = { names ->
                onAddSelected(names)
                onDismiss()
            },
            onInspectInfo = onInspectInfo
        )
    }
}

@Composable
fun ExercisePickerSheetContent(
    state: UiState,
    selectedParts: List<String>,
    existingNames: Set<String>,
    onAddSelected: (List<String>) -> Unit,
    onInspectInfo: (ExerciseInfo) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current

    var query by remember { mutableStateOf("") }
    var filterPart by remember { mutableStateOf(selectedParts.firstOrNull() ?: "全部") }
    var selectedOrder by remember { mutableStateOf<List<String>>(emptyList()) }

    val allCandidates = remember(state.workouts) {
        ExercisePickerLogic.buildCandidates(state.workouts)
    }
    val filtered = remember(query, filterPart, allCandidates, state.settings.customPartMap) {
        ExercisePickerLogic.filter(allCandidates, query, filterPart, state.settings.customPartMap)
    }
    val showCreateCustom = remember(query, allCandidates) {
        ExercisePickerLogic.canCreateCustom(query, allCandidates)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 420.dp, max = 640.dp)
            .padding(horizontal = 16.dp)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = if (isZh) "加动作" else "Add Exercises",
            color = cs.onSurface,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(if (isZh) "搜索中英文动作或输入新名字" else "Search or create exercise") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )

        // 搜不到时提供新建入口
        if (showCreateCustom) {
            val trimmed = query.trim()
            val alreadyPicked = trimmed in selectedOrder
            GlassCard(
                cornerRadius = 16.dp,
                padding = 12.dp,
                surfaceColor = cs.primaryContainer,
                onClick = {
                    Haptics.tap(view)
                    selectedOrder = ExercisePickerLogic.toggleSelection(selectedOrder, trimmed)
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.AddCircleOutline, contentDescription = null, tint = cs.onPrimaryContainer)
                        Text(
                            text = if (isZh) "新建「$trimmed」" else "Create \"$trimmed\"",
                            color = cs.onPrimaryContainer,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (alreadyPicked) {
                        Text(
                            text = if (isZh) "已选" else "Selected",
                            color = cs.onPrimaryContainer,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 部位筛选
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            (listOf("全部") + Parts.all).forEach { part ->
                val label = if (part == "全部") (if (isZh) "全部" else "All") else DataVocab.partLabel(part, isZh)
                PixelFilterChip(
                    text = label,
                    selected = filterPart == part,
                    onClick = { filterPart = part }
                )
            }
        }

        // 两列图多选网格
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(filtered, key = { it }) { name ->
                val alreadyInWorkout = ExercisePickerLogic.isAlreadyAdded(name, existingNames)
                val orderIndex = selectedOrder.indexOf(name)
                val isSelected = orderIndex >= 0
                val part = Parts.of(name, state.settings.customPartMap)
                val info = ExerciseLib.findExact(name)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (isSelected) cs.primaryContainer else cs.surfaceContainer)
                        .then(
                            if (isSelected) Modifier.border(1.5.dp, cs.primary, RoundedCornerShape(18.dp))
                            else Modifier
                        )
                        .clickable {
                            Haptics.tap(view)
                            selectedOrder = ExercisePickerLogic.toggleSelection(selectedOrder, name)
                        }
                        .padding(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            ExerciseThumbImage(
                                exerciseName = name,
                                part = part,
                                size = 82.dp,
                                cornerRadius = 14.dp,
                                animate = false,
                                staticFrameIndex = 0
                            )
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(cs.primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${orderIndex + 1}",
                                        color = cs.onPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else if (alreadyInWorkout) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .clip(CircleShape)
                                        .background(cs.surfaceContainerHigh)
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (isZh) "已加" else "Added",
                                        color = cs.onSurfaceVariant,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            if (info != null) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .clickable { onInspectInfo(info) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Info,
                                        contentDescription = if (isZh) "查看要领" else "Info",
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = DataVocab.exerciseDisplayName(name, isZh),
                            color = if (isSelected) cs.onPrimaryContainer else cs.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (part != null) {
                            Text(
                                text = DataVocab.partLabel(part, isZh),
                                color = if (isSelected) cs.onPrimaryContainer.copy(alpha = 0.78f) else cs.onSurfaceVariant,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // 底部主按钮：加到今天的训练 · N 个
        AccentCapsuleButton(
            text = if (selectedOrder.isEmpty()) {
                if (isZh) "选好动作后点此加入" else "Select exercises to add"
            } else {
                if (isZh) "加到今天的训练 · ${selectedOrder.size} 个" else "Add to Workout · ${selectedOrder.size}"
            },
            enabled = selectedOrder.isNotEmpty(),
            height = 50.dp,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                Haptics.success(view)
                onAddSelected(selectedOrder)
            }
        )
    }
}
