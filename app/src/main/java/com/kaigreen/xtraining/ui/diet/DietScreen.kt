package com.kaigreen.xtraining.ui.diet

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.data.BarcodeLookupResult
import com.kaigreen.xtraining.data.BuiltinSeedData
import com.kaigreen.xtraining.data.OcrNutritionResult
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.UiState
import com.kaigreen.xtraining.ui.theme.*
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 饮食与补剂中心：4 个子分页（今日 / 食物库 / 目标 / 补剂），支持 HorizontalPager 左右滑动切换
 * 支持扫条码（ML Kit + OFF 代理/直连）和拍配料表（ML Kit 中文离线 OCR + GB 28050 正则解析）
 */
@Composable
fun DietScreen(
    state: UiState,
    initialTab: Int = 0,
    onBack: () -> Unit,
    onAddMealEntry: (name: String, per100: Nutrition, grams: Double, meal: DietMeal, foodId: String?, source: String, unitLabel: String?) -> Unit,
    onDeleteMealEntry: (String) -> Unit,
    onSaveFood: (FoodItem) -> Unit,
    onDeleteFood: (String) -> Unit = {},
    onUpdateGoal: (DietGoal) -> Unit,
    onLookupBarcode: suspend (String, Boolean) -> BarcodeLookupResult,
    onSaveSupplement: (Supplement) -> Unit,
    onDeleteSupplement: (String) -> Unit,
    onToggleSupplement: (Supplement) -> Unit,
    onDismissDietUndo: () -> Unit = {}
) {
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    val pagerState = rememberPagerState(initialPage = initialTab.coerceIn(0, 3), pageCount = { 4 })
    val scope = rememberCoroutineScope()

    var portionFood by remember { mutableStateOf<FoodItem?>(null) }
    var portionMeal by remember { mutableStateOf(DietMeal.defaultForHour()) }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var showLabelScanner by remember { mutableStateOf(false) }
    var showManualFoodDialog by remember { mutableStateOf(false) }
    var showAddSuppDialog by remember { mutableStateOf(false) }
    var pendingOcrResult by remember { mutableStateOf<OcrNutritionResult?>(null) }
    var pendingBarcodeForOcr by remember { mutableStateOf<String?>(null) }
    var scanNotice by remember { mutableStateOf<String?>(null) }

    BackHandler {
        when {
            portionFood != null -> portionFood = null
            showBarcodeScanner -> showBarcodeScanner = false
            showLabelScanner -> showLabelScanner = false
            pendingOcrResult != null -> {
                pendingOcrResult = null
                pendingBarcodeForOcr = null
            }
            showManualFoodDialog -> showManualFoodDialog = false
            showAddSuppDialog -> showAddSuppDialog = false
            else -> onBack()
        }
    }

    val tabNames = if (isZh) listOf("今日", "食物库", "目标", "补剂") else listOf("Today", "Foods", "Goal", "Supps")

    AmbientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // 顶栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalIconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = if (isZh) "返回" else "Back", modifier = Modifier.size(20.dp))
                    }
                    Text(
                        text = if (isZh) "饮食与补剂" else "Diet & Supplements",
                        color = p.textPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                FilledIconButton(
                    onClick = {
                        if (pagerState.currentPage == 3) showAddSuppDialog = true
                        else showManualFoodDialog = true
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = if (isZh) "添加" else "Add", modifier = Modifier.size(20.dp))
                }
            }

            // 4 分段条（Pixel M3 SegmentedButton）
            PixelSegmentedRow(
                options = tabNames,
                selectedIndex = pagerState.currentPage,
                onSelect = { idx -> scope.launch { pagerState.animateScrollToPage(idx) } },
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 10.dp)
            )

            scanNotice?.let { msg ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(p.accent.copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(msg, color = p.accent, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = null,
                        tint = p.accent,
                        modifier = Modifier.size(16.dp).clickable { scanNotice = null }
                    )
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (page) {
                    0 -> DietTodayTab(
                        state = state,
                        onScanBarcode = { showBarcodeScanner = true },
                        onScanLabel = { showLabelScanner = true },
                        onManualAdd = { showManualFoodDialog = true },
                        onPickMealToAdd = { meal ->
                            portionMeal = meal
                            scope.launch { pagerState.animateScrollToPage(1) }
                        },
                        onDeleteEntry = onDeleteMealEntry
                    )
                    1 -> DietLibraryTab(
                        state = state,
                        onPickFood = { food -> portionFood = food },
                        onDeleteFood = onDeleteFood
                    )
                    2 -> DietGoalTab(
                        state = state,
                        onUpdateGoal = onUpdateGoal
                    )
                    3 -> SupplementsTab(
                        state = state,
                        onToggleTaken = onToggleSupplement,
                        onAddSupplement = { showAddSuppDialog = true },
                        onMoveSlot = { supp, slot -> onSaveSupplement(supp.copy(slot = slot)) },
                        onDeleteSupplement = onDeleteSupplement
                    )
                }
            }
        }
        UndoBar(
            item = state.dietUndoItem,
            onDismiss = onDismissDietUndo,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        )
    }

    // 份量刻度尺弹窗
    portionFood?.let { food ->
        PortionPickerSheet(
            food = food,
            initialMeal = portionMeal,
            onDismiss = { portionFood = null },
            onConfirm = { grams, meal ->
                onAddMealEntry(food.name, food.per, grams, meal, food.id, food.source, food.unitName)
                portionFood = null
            }
        )
    }

    // 条码扫描弹窗（CameraX + ML Kit Barcode + OFF 代理/直连）
    if (showBarcodeScanner) {
        BarcodeScannerDialog(
            onDismiss = { showBarcodeScanner = false },
            onCodeDetected = { code ->
                showBarcodeScanner = false
                scope.launch {
                    scanNotice = if (isZh) "正在查询条码 $code..." else "Looking up barcode $code..."
                    when (val res = onLookupBarcode(code, isZh)) {
                        is BarcodeLookupResult.Found -> {
                            scanNotice = null
                            onSaveFood(res.food)
                            portionFood = res.food
                        }
                        is BarcodeLookupResult.NotFound -> {
                            pendingBarcodeForOcr = code
                            scanNotice = if (isZh) "未收录条码 $code，请直接拍营养成分表" else "Barcode $code not found. Scan nutrition label instead"
                            showLabelScanner = true
                        }
                        is BarcodeLookupResult.NetworkError -> {
                            pendingBarcodeForOcr = code
                            scanNotice = if (isZh) "条码查询网络异常，可改拍营养成分表离线识别" else "Network error. Use offline label scan"
                            showLabelScanner = true
                        }
                    }
                }
            }
        )
    }

    // 拍营养成分表/配料表弹窗（CameraX + ML Kit 中文离线 OCR）
    if (showLabelScanner) {
        NutritionLabelScannerDialog(
            onDismiss = { showLabelScanner = false },
            onParsed = { ocr ->
                showLabelScanner = false
                pendingOcrResult = ocr
            }
        )
    }

    // OCR 结果确认与微调弹窗
    pendingOcrResult?.let { ocr ->
        OcrConfirmDialog(
            result = ocr,
            barcode = pendingBarcodeForOcr,
            onDismiss = {
                pendingOcrResult = null
                pendingBarcodeForOcr = null
            },
            onConfirm = { food ->
                onSaveFood(food)
                pendingOcrResult = null
                pendingBarcodeForOcr = null
                portionFood = food
            }
        )
    }

    // 手动创建食物弹窗
    if (showManualFoodDialog) {
        ManualFoodDialog(
            onDismiss = { showManualFoodDialog = false },
            onSave = { food ->
                onSaveFood(food)
                showManualFoodDialog = false
                portionFood = food
            }
        )
    }

    // 添加补剂弹窗
    if (showAddSuppDialog) {
        AddSupplementDialog(
            onDismiss = { showAddSuppDialog = false },
            onSave = { supp ->
                onSaveSupplement(supp)
                showAddSuppDialog = false
            }
        )
    }
}

@Composable
private fun DietTodayTab(
    state: UiState,
    onScanBarcode: () -> Unit,
    onScanLabel: () -> Unit,
    onManualAdd: () -> Unit,
    onPickMealToAdd: (DietMeal) -> Unit,
    onDeleteEntry: (String) -> Unit
) {
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    val swipeGroup = rememberSwipeGroupState()
    val eaten = state.todayNutrition
    val target = state.todayDietTarget
    val diff = (target.kcal - eaten.kcal).roundToInt()
    val progress = if (target.kcal > 0) (eaten.kcal / target.kcal).toFloat().coerceIn(0f, 1f) else 0f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 今日热量与三大营养素总览卡
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = if (diff >= 0) (if (isZh) "还可吃" else "Remaining") else (if (isZh) "已超出" else "Over"),
                        color = p.textSecondary,
                        fontSize = 13.sp
                    )
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = abs(diff).toString(),
                            color = if (diff >= 0) XtColors.tileForeground("diet", p.isDark) else p.trendDown,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("kcal", color = p.textSecondary, fontSize = 14.sp, modifier = Modifier.padding(bottom = 6.dp))
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${eaten.kcal.roundToInt()} / ${target.kcal.roundToInt()} kcal",
                        color = p.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    if (state.settings.dietGoal.splitByTraining) {
                        Text(
                            text = state.todayTrainingTier.label(isZh),
                            color = p.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                color = if (diff >= 0) p.accent else p.trendDown,
                trackColor = p.inputBg
            )

            Spacer(Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MacroMiniBar(if (isZh) "蛋白质" else "Protein", eaten.protein, target.protein, Color(0xFF30D158), Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                MacroMiniBar(if (isZh) "碳水" else "Carbs", eaten.carb, target.carb, Color(0xFF64D2FF), Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                MacroMiniBar(if (isZh) "脂肪" else "Fat", eaten.fat, target.fat, Color(0xFFFF9F0A), Modifier.weight(1f))
            }
        }

        // 快捷录入：扫条码 / 拍配料表 / 手动记
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassPillButton(
                text = if (isZh) "扫条码" else "Barcode",
                icon = Icons.Rounded.QrCodeScanner,
                onClick = onScanBarcode,
                modifier = Modifier.weight(1f)
            )
            GlassPillButton(
                text = if (isZh) "拍配料表" else "Scan Label",
                icon = Icons.Rounded.DocumentScanner,
                onClick = onScanLabel,
                modifier = Modifier.weight(1f)
            )
            GlassPillButton(
                text = if (isZh) "手动记" else "Manual",
                icon = Icons.Rounded.Edit,
                onClick = onManualAdd,
                modifier = Modifier.weight(1f)
            )
        }

        // 四餐分组列表
        DietMeal.entries.forEach { meal ->
            val entries = state.todayMealEntries.filter { it.meal == meal }
            val mealKcal = entries.sumOf { it.total.kcal }.roundToInt()
            GlassCard(cornerRadius = 24.dp, padding = 14.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = meal.label(isZh),
                            color = p.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (mealKcal > 0) {
                            Text(
                                text = "$mealKcal kcal",
                                color = p.textSecondary,
                                fontSize = 13.sp,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                    Text(
                        text = if (isZh) "+ 添加" else "+ Add",
                        color = p.accent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onPickMealToAdd(meal) }
                    )
                }

                if (entries.isEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (isZh) "还没有记录" else "Nothing logged yet",
                        color = p.textTertiary,
                        fontSize = 13.sp
                    )
                } else {
                    Spacer(Modifier.height(8.dp))
                    entries.forEachIndexed { idx, entry ->
                        if (idx > 0) GlassDivider(modifier = Modifier.padding(vertical = 8.dp))
                        SwipeToDeleteRow(
                            rowId = "meal-${entry.id}",
                            groupState = swipeGroup,
                            deleteActionLabel = if (isZh) "删除这条饮食记录" else "Delete meal entry",
                            onDelete = { onDeleteEntry(entry.id) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    painter = painterResource(FoodArtMapper.drawableFor(entry.name)),
                                    contentDescription = null,
                                    modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.name,
                                        color = p.textPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val weightTxt = entry.unitLabel ?: "${WU.fmtNum(entry.grams)}g"
                                    Text(
                                        text = "$weightTxt · P ${WU.fmtNum(entry.total.protein)} · C ${WU.fmtNum(entry.total.carb)} · F ${WU.fmtNum(entry.total.fat)}",
                                        color = p.textSecondary,
                                        fontSize = 12.sp,
                                        style = TextStyle(fontFeatureSettings = "tnum")
                                    )
                                }
                                Text(
                                    text = "${entry.total.kcal.roundToInt()}",
                                    color = p.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                                IconButton(
                                    onClick = { onDeleteEntry(entry.id) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = if (isZh) "删除" else "Delete",
                                        tint = p.textTertiary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MacroMiniBar(label: String, cur: Double, target: Double, color: Color, modifier: Modifier) {
    val p = LocalXtPalette.current
    val ratio = if (target > 0) (cur / target).toFloat().coerceIn(0f, 1f) else 0f
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = p.textSecondary, fontSize = 12.sp)
        Text(
            text = "${cur.roundToInt()} / ${target.roundToInt()}g",
            color = p.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
            color = color,
            trackColor = p.inputBg
        )
    }
}

@Composable
private fun DietLibraryTab(
    state: UiState,
    onPickFood: (FoodItem) -> Unit,
    onDeleteFood: (String) -> Unit
) {
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    val swipeGroup = rememberSwipeGroupState()
    var query by remember { mutableStateOf("") }

    val customIds = remember(state.foods) { state.foods.map { it.id }.toSet() }
    val customMatches = remember(query, state.foods) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) state.foods else state.foods.filter { it.name.lowercase().contains(q) }
    }
    val builtinMatches = remember(query, state.builtinFoods) {
        BuiltinSeedData.searchFoods(query, state.builtinFoods).take(60).map { it.toFoodItem() }
    }
    val combined = remember(customMatches, builtinMatches) { customMatches + builtinMatches }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(if (isZh) "搜索鸡胸肉、米饭、蛋白粉..." else "Search chicken, rice, whey...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(combined, key = { it.id }) { food ->
                val isCustom = food.id in customIds
                SwipeToDeleteRow(
                    rowId = "food-${food.id}",
                    groupState = swipeGroup,
                    enabled = isCustom,
                    shape = RoundedCornerShape(20.dp),
                    deleteActionLabel = if (isZh) "删除自定义食物" else "Delete custom food",
                    onDelete = { onDeleteFood(food.id) }
                ) {
                    GlassCard(
                        cornerRadius = 20.dp,
                        padding = 12.dp,
                        onClick = { onPickFood(food) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(FoodArtMapper.drawableFor(food.name)),
                                contentDescription = null,
                                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = food.name,
                                    color = p.textPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "100g · P ${WU.fmtNum(food.per.protein)}g · C ${WU.fmtNum(food.per.carb)}g · F ${WU.fmtNum(food.per.fat)}g",
                                    color = p.textSecondary,
                                    fontSize = 12.sp,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                            Text(
                                text = "${food.per.kcal.roundToInt()} kcal",
                                color = p.accent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                            if (isCustom) {
                                IconButton(
                                    onClick = { onDeleteFood(food.id) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = if (isZh) "删除" else "Delete",
                                        tint = p.textTertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DietGoalTab(
    state: UiState,
    onUpdateGoal: (DietGoal) -> Unit
) {
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    val goal = state.settings.dietGoal
    var kcalText by remember(goal.kcal) { mutableStateOf(goal.kcal.roundToInt().toString()) }
    var proteinText by remember(goal.protein) { mutableStateOf(goal.protein?.roundToInt()?.toString() ?: "") }
    val resolved = state.todayDietTarget

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        GlassCard {
            Text(
                text = if (isZh) "每日热量与营养素目标" else "Daily Nutrition Goal",
                color = p.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = kcalText,
                onValueChange = {
                    val f = WU.filterWeightInput(it)
                    kcalText = f
                    f.toDoubleOrNull()?.takeIf { v -> v >= 800.0 }?.let { v ->
                        onUpdateGoal(goal.copy(kcal = v))
                    }
                },
                label = { Text(if (isZh) "基准热量 (kcal)" else "Base Calories (kcal)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = proteinText,
                onValueChange = {
                    val f = WU.filterWeightInput(it)
                    proteinText = f
                    val v = f.toDoubleOrNull()?.takeIf { x -> x > 0.0 }
                    onUpdateGoal(goal.copy(protein = v))
                },
                label = { Text(if (isZh) "蛋白质目标 (g，留空按体重×1.6自动算)" else "Protein (g, blank = weight x 1.6)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isZh) "按训练日/休息日自动浮动" else "Split by Training / Rest Day",
                        color = p.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (isZh) "腿背 +200 · 上肢 +50 · 有氧 -50 · 休息 -250" else "Leg/Back +200 · Upper +50 · Rest -250",
                        color = p.textSecondary,
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = goal.splitByTraining,
                    onCheckedChange = { onUpdateGoal(goal.copy(splitByTraining = it)) }
                )
            }
            GlassDivider(modifier = Modifier.padding(vertical = 12.dp))
            Text(
                text = if (isZh) "今日生效目标：${resolved.kcal.roundToInt()} kcal · 蛋白 ${resolved.protein.roundToInt()}g · 碳水 ${resolved.carb.roundToInt()}g · 脂肪 ${resolved.fat.roundToInt()}g"
                else "Today's Target: ${resolved.kcal.roundToInt()} kcal · P ${resolved.protein.roundToInt()}g · C ${resolved.carb.roundToInt()}g · F ${resolved.fat.roundToInt()}g",
                color = p.accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }
    }
}

@Composable
private fun SupplementsTab(
    state: UiState,
    onToggleTaken: (Supplement) -> Unit,
    onAddSupplement: () -> Unit,
    onMoveSlot: (Supplement, SupplementSlot) -> Unit,
    onDeleteSupplement: (String) -> Unit
) {
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    val swipeGroup = rememberSwipeGroupState()
    val active = state.supplements.filter { it.active }
    val takenIds = state.intakeLogs
        .filter { it.date == state.today && it.status == IntakeStatus.taken }
        .map { it.supplementId }
        .toSet()
    val conflicts = remember(active) { SupplementRules.detectConflicts(active) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 吸收冲突提示（铁/钙/锌同服）
        conflicts.forEach { conflict ->
            GlassCard(surfaceColor = p.trendDown.copy(alpha = 0.12f)) {
                Text(
                    text = if (isZh) conflict.messageZh else conflict.messageEn,
                    color = p.trendDown,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(8.dp))
                val targetSupp = active.firstOrNull { it.name == conflict.suppNameB }
                if (targetSupp != null) {
                    Text(
                        text = if (isZh) "一键移至${conflict.suggestedSlot.label(true)}" else "Move to ${conflict.suggestedSlot.label(false)}",
                        color = p.accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { onMoveSlot(targetSupp, conflict.suggestedSlot) }
                    )
                }
            }
        }

        if (active.isEmpty()) {
            GlassCard {
                Text(
                    text = if (isZh) "补剂柜还是空的" else "Your supplements cabinet is empty",
                    color = p.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (isZh) "添加维生素 D3、鱼油、肌酸、蛋白粉等，按时段打卡并自动检测吸收冲突"
                    else "Add Vitamin D3, Fish Oil, Creatine or Whey to track daily intake",
                    color = p.textSecondary,
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(14.dp))
                AccentCapsuleButton(
                    text = if (isZh) "添加第一款补剂" else "Add Supplement",
                    onClick = onAddSupplement,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            SupplementSlot.entries.forEach { slot ->
                val list = active.filter { it.slot == slot }
                if (list.isEmpty()) return@forEach
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(slot.label(isZh), color = p.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(slot.timeText(isZh), color = p.textTertiary, fontSize = 12.sp)
                    }
                    GlassCard(cornerRadius = 24.dp, padding = 14.dp) {
                        list.forEachIndexed { idx, supp ->
                            if (idx > 0) GlassDivider(modifier = Modifier.padding(vertical = 10.dp))
                            val taken = supp.id in takenIds
                            SwipeToDeleteRow(
                                rowId = "supp-${supp.id}",
                                groupState = swipeGroup,
                                deleteActionLabel = if (isZh) "删除补剂及打卡记录" else "Delete supplement",
                                onDelete = { onDeleteSupplement(supp.id) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .clickable { onToggleTaken(supp) }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = supp.name,
                                            color = p.textPrimary,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        val desc = buildString {
                                            append("${WU.fmtNum(supp.dose)} ${supp.perServing}")
                                            if (supp.note.isNotBlank()) append(" · ${supp.note}")
                                            supp.remaining?.let { rem ->
                                                append(if (isZh) " · 剩 $rem" else " · $rem left")
                                            }
                                        }
                                        Text(desc, color = p.textSecondary, fontSize = 13.sp)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(
                                            onClick = { onDeleteSupplement(supp.id) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = if (isZh) "删除" else "Delete",
                                                tint = p.textTertiary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(if (taken) p.accent else Color.Transparent)
                                                .border(
                                                    width = 1.5.dp,
                                                    color = if (taken) p.accent else p.textTertiary,
                                                    shape = CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (taken) {
                                                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PortionPickerSheet(
    food: FoodItem,
    initialMeal: DietMeal,
    onDismiss: () -> Unit,
    onConfirm: (Double, DietMeal) -> Unit
) {
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    var grams by remember(food.id) { mutableDoubleStateOf(food.unitGrams ?: 100.0) }
    var meal by remember { mutableStateOf(initialMeal) }
    val scaled = food.per.scaled(grams)

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = p.card) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(food.name, color = p.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)

            // 餐次选择
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DietMeal.entries.forEach { m ->
                    GlassPillButton(
                        text = m.label(isZh),
                        selected = meal == m,
                        onClick = { meal = m },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 实时营养预览
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = "${grams.roundToInt()} g",
                    color = p.accent,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                Text(
                    text = "${scaled.kcal.roundToInt()} kcal · P ${WU.fmtNum(scaled.protein)} · C ${WU.fmtNum(scaled.carb)} · F ${WU.fmtNum(scaled.fat)}",
                    color = p.textSecondary,
                    fontSize = 13.sp,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }

            // 横向可拖动刻度尺（5..1000g）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(p.inputBg)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures { _, dragAmount ->
                            grams = (grams - dragAmount * 0.6).coerceIn(5.0, 1000.0)
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val centerX = size.width / 2f
                    val stepPx = 10.dp.toPx()
                    val cur = grams.roundToInt()
                    for (g in (cur - 25)..(cur + 25)) {
                        if (g < 5 || g > 1000) continue
                        val x = centerX + (g - cur) * stepPx
                        val h = when {
                            g % 10 == 0 -> 26.dp.toPx()
                            g % 5 == 0 -> 18.dp.toPx()
                            else -> 10.dp.toPx()
                        }
                        drawLine(
                            color = p.textSecondary.copy(alpha = if (g % 10 == 0) 0.7f else 0.35f),
                            start = Offset(x, size.height),
                            end = Offset(x, size.height - h),
                            strokeWidth = if (g % 10 == 0) 2.dp.toPx() else 1.2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    // 中央强调色竖针
                    drawLine(
                        color = p.accent,
                        start = Offset(centerX, 6.dp.toPx()),
                        end = Offset(centerX, size.height),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // 4 个快捷份量预设
            val presets = buildList {
                add(50.0 to "50g")
                add(100.0 to "100g")
                if (food.unitGrams != null && food.unitName != null) {
                    add(food.unitGrams to "1 ${food.unitName}")
                } else {
                    add(150.0 to "150g")
                }
                add(200.0 to "200g")
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                presets.forEach { (g, lbl) ->
                    GlassPillButton(
                        text = lbl,
                        selected = abs(grams - g) < 1.0,
                        onClick = { grams = g },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            AccentCapsuleButton(
                text = if (isZh) "记入${meal.label(true)}" else "Log to ${meal.label(false)}",
                onClick = { onConfirm(grams.roundToInt().toDouble(), meal) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ManualFoodDialog(
    onDismiss: () -> Unit,
    onSave: (FoodItem) -> Unit
) {
    val isZh = LocalIsChinese.current
    var name by remember { mutableStateOf("") }
    var kcal by remember { mutableStateOf("") }
    var protein by remember { mutableStateOf("") }
    var carb by remember { mutableStateOf("") }
    var fat by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isZh) "手动添加食物（每 100g）" else "Add Food (per 100g)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(if (isZh) "食物名称" else "Name") }, singleLine = true)
                OutlinedTextField(value = kcal, onValueChange = { kcal = WU.filterWeightInput(it) }, label = { Text("kcal") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = protein, onValueChange = { protein = WU.filterWeightInput(it) }, label = { Text(if (isZh) "蛋白g" else "P") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(value = carb, onValueChange = { carb = WU.filterWeightInput(it) }, label = { Text(if (isZh) "碳水g" else "C") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(value = fat, onValueChange = { fat = WU.filterWeightInput(it) }, label = { Text(if (isZh) "脂肪g" else "F") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val n = name.trim().ifEmpty { if (isZh) "自定义食物" else "Custom Food" }
                val k = kcal.toDoubleOrNull() ?: 0.0
                onSave(
                    FoodItem(
                        name = n,
                        per = Nutrition(
                            kcal = k,
                            protein = protein.toDoubleOrNull() ?: 0.0,
                            fat = fat.toDoubleOrNull() ?: 0.0,
                            carb = carb.toDoubleOrNull() ?: 0.0
                        ),
                        source = if (isZh) "手动" else "Manual"
                    )
                )
            }) { Text(if (isZh) "下一步选份量" else "Next") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isZh) "取消" else "Cancel") } }
    )
}

@Composable
private fun OcrConfirmDialog(
    result: OcrNutritionResult,
    barcode: String?,
    onDismiss: () -> Unit,
    onConfirm: (FoodItem) -> Unit
) {
    val isZh = LocalIsChinese.current
    var name by remember { mutableStateOf(result.guessedName) }
    var kcal by remember { mutableStateOf(WU.fmtNum(result.per100.kcal)) }
    var protein by remember { mutableStateOf(WU.fmtNum(result.per100.protein)) }
    var carb by remember { mutableStateOf(WU.fmtNum(result.per100.carb)) }
    var fat by remember { mutableStateOf(WU.fmtNum(result.per100.fat)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isZh) "识别结果（已换算每 100g）" else "Scanned Nutrition (per 100g)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = buildString {
                        append(result.basisLabel)
                        result.displayKJ?.let { append(" · ${it.roundToInt()} kJ ÷ 4.184") }
                    },
                    fontSize = 12.sp
                )
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(if (isZh) "食物名称" else "Name") }, singleLine = true)
                OutlinedTextField(value = kcal, onValueChange = { kcal = WU.filterWeightInput(it) }, label = { Text("kcal / 100g") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = protein, onValueChange = { protein = WU.filterWeightInput(it) }, label = { Text(if (isZh) "蛋白" else "P") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = carb, onValueChange = { carb = WU.filterWeightInput(it) }, label = { Text(if (isZh) "碳水" else "C") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = fat, onValueChange = { fat = WU.filterWeightInput(it) }, label = { Text(if (isZh) "脂肪" else "F") }, singleLine = true, modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(
                    FoodItem(
                        name = name.trim().ifEmpty { if (isZh) "扫描食物" else "Scanned Food" },
                        per = Nutrition(
                            kcal = kcal.toDoubleOrNull() ?: 0.0,
                            protein = protein.toDoubleOrNull() ?: 0.0,
                            fat = fat.toDoubleOrNull() ?: 0.0,
                            carb = carb.toDoubleOrNull() ?: 0.0
                        ),
                        unitName = result.unitName,
                        unitGrams = result.unitGrams,
                        source = if (isZh) "拍照" else "Label Scan",
                        barcode = barcode
                    )
                )
            }) { Text(if (isZh) "保存并选份量" else "Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isZh) "取消" else "Cancel") } }
    )
}

@Composable
private fun AddSupplementDialog(
    onDismiss: () -> Unit,
    onSave: (Supplement) -> Unit
) {
    val isZh = LocalIsChinese.current
    var name by remember { mutableStateOf("") }
    var dose by remember { mutableStateOf("1") }
    var unit by remember { mutableStateOf(if (isZh) "粒" else "cap") }
    var note by remember { mutableStateOf("") }
    var slot by remember { mutableStateOf(SupplementSlot.breakfast) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isZh) "添加补剂" else "Add Supplement") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(if (isZh) "补剂名称（如 肌酸、鱼油、维生素D3）" else "Name (e.g. Creatine, Fish Oil)") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = dose, onValueChange = { dose = WU.filterWeightInput(it) }, label = { Text(if (isZh) "每次剂量" else "Dose") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text(if (isZh) "单位" else "Unit") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(if (isZh) "备注（如 2000 IU）" else "Note") }, singleLine = true)
                Text(if (isZh) "服用时段" else "Time Slot", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SupplementSlot.entries.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { s ->
                                GlassPillButton(
                                    text = s.label(isZh),
                                    selected = slot == s,
                                    onClick = { slot = s },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val n = name.trim().ifEmpty { return@TextButton }
                onSave(
                    Supplement(
                        name = n,
                        dose = dose.toDoubleOrNull() ?: 1.0,
                        perServing = unit.trim().ifEmpty { "粒" },
                        slot = slot,
                        note = note.trim(),
                        nutrition = SupplementRules.presetNutritionForSupplement(n)
                    )
                )
            }) { Text(if (isZh) "添加" else "Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isZh) "取消" else "Cancel") } }
    )
}
