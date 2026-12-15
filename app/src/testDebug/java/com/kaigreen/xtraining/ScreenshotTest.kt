package com.kaigreen.xtraining

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.kaigreen.xtraining.data.*
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.service.RestTimerState
import com.kaigreen.xtraining.ui.RootScreen
import com.kaigreen.xtraining.ui.UiState
import com.kaigreen.xtraining.ui.diet.DietScreen
import com.kaigreen.xtraining.ui.log.LogSheetContent
import com.kaigreen.xtraining.ui.me.ClearDataSheetContent
import com.kaigreen.xtraining.ui.theme.XTrainingTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * X Training Android v1.1 白天与夜间全套 Compose 视觉回归截图（Roborazzi + Robolectric Native Graphics）
 * 覆盖：首页、记录底部面板、热门视频、进步（含目标线与日期轴）、赛事、饮食、我页（含最近训练、健康数据、清空数据）
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class ScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun demoState(): UiState {
        val today = Day.today
        val prevDay = Day.add(today, -4)
        val prevDay2 = Day.add(today, -8)
        val prevDay3 = Day.add(today, -12)

        val todayWorkout = Workout(
            id = "demo-today",
            date = today,
            parts = listOf("胸", "肩"),
            exercises = listOf(
                Exercise(
                    name = "卧推",
                    setup = "卧推凳平放 · 握距 1.5 倍肩宽",
                    sets = listOf(
                        SetRow(w = "85", r = "10"),
                        SetRow(w = "85", r = "8+2")
                    )
                ),
                Exercise(
                    name = "上斜卧推",
                    setup = "座椅 4 档 · 靠背 3 档",
                    sets = listOf(
                        SetRow(w = "70", r = "8", p = listOf(2, 1)),
                        SetRow(w = "70", r = "8", p = listOf(2, 1))
                    )
                ),
                Exercise(
                    name = "蝴蝶机夹胸",
                    sets = listOf(
                        SetRow(w = "50", r = "12"),
                        SetRow(w = "50", r = "12")
                    )
                )
            ),
            note = "卧推手感很稳，胸肌拉伸到位",
            mood = 4
        )
        val oldWorkout1 = Workout(
            id = "demo-prev1",
            date = prevDay,
            parts = listOf("胸", "肩"),
            exercises = listOf(
                Exercise(
                    name = "卧推",
                    sets = listOf(
                        SetRow(w = "80", r = "10"),
                        SetRow(w = "80", r = "10")
                    )
                ),
                Exercise(
                    name = "上斜卧推",
                    sets = listOf(
                        SetRow(w = "67.5", r = "10"),
                        SetRow(w = "65", r = "10")
                    )
                )
            )
        )
        val oldWorkout2 = Workout(
            id = "demo-prev2",
            date = prevDay2,
            parts = listOf("背", "腿"),
            exercises = listOf(
                Exercise(name = "高位下拉", sets = listOf(SetRow(w = "65", r = "10"), SetRow(w = "65", r = "10"))),
                Exercise(name = "深蹲", sets = listOf(SetRow(w = "110", r = "8"), SetRow(w = "110", r = "8")))
            )
        )
        val oldWorkout3 = Workout(
            id = "demo-prev3",
            date = prevDay3,
            parts = listOf("胸"),
            exercises = listOf(
                Exercise(name = "卧推", sets = listOf(SetRow(w = "75", r = "10"), SetRow(w = "77.5", r = "9")))
            )
        )

        val weights = listOf(
            WeightRow(Day.add(today, -12), 81.4),
            WeightRow(Day.add(today, -9), 81.1),
            WeightRow(Day.add(today, -6), 80.7),
            WeightRow(Day.add(today, -3), 80.5),
            WeightRow(today, 80.2)
        )

        val meals = listOf(
            MealEntry(day = today, meal = DietMeal.breakfast, name = "即食燕麦片", grams = 60.0, total = Nutrition(226.0, 7.9, 3.9, 40.6)),
            MealEntry(day = today, meal = DietMeal.breakfast, name = "鸡蛋（全蛋）", grams = 100.0, total = Nutrition(144.0, 13.3, 8.8, 2.8)),
            MealEntry(day = today, meal = DietMeal.lunch, name = "鸡胸肉（水煮/煎）", grams = 200.0, total = Nutrition(330.0, 62.0, 7.2, 0.0)),
            MealEntry(day = today, meal = DietMeal.lunch, name = "白米饭（熟）", grams = 220.0, total = Nutrition(255.0, 5.7, 0.7, 57.0)),
            MealEntry(day = today, meal = DietMeal.snack, name = "乳清蛋白粉", grams = 30.0, total = Nutrition(117.0, 23.4, 1.5, 2.4))
        )

        val supps = listOf(
            Supplement(id = "s1", name = "维生素 D3", dose = 2.0, perServing = "粒", slot = SupplementSlot.breakfast, note = "2000 IU"),
            Supplement(id = "s2", name = "鱼油", dose = 2.0, perServing = "粒", slot = SupplementSlot.breakfast, note = "EPA+DHA"),
            Supplement(id = "s3", name = "一水肌酸", dose = 5.0, perServing = "g", slot = SupplementSlot.postWorkout),
            Supplement(id = "s4", name = "甘氨酸镁", dose = 200.0, perServing = "mg", slot = SupplementSlot.bedtime)
        )
        val logs = listOf(
            IntakeLog(date = today, supplementId = "s1", status = IntakeStatus.taken),
            IntakeLog(date = today, supplementId = "s2", status = IntakeStatus.taken)
        )

        val cycle = Cycle(
            on = true,
            steps = listOf(listOf("胸", "肩"), listOf("背"), listOf("腿"), emptyList()),
            start = Cycle.startFor(0, today)
        )

        return UiState(
            workouts = listOf(todayWorkout, oldWorkout1, oldWorkout2, oldWorkout3),
            weights = weights,
            mealEntries = meals,
            supplements = supps,
            intakeLogs = logs,
            settings = UserSettings(
                nickname = "KaiGreen",
                globalLb = false,
                cycle = cycle,
                perExerciseUnit = true,
                restPresetSec = 90,
                exerciseUnits = mapOf("蝴蝶机夹胸" to "lb"),
                plateConfigs = mapOf("上斜卧推" to PlateCfg(pegs = 2, kg = 20.0, base = 10.0)),
                exerciseTargets = mapOf("卧推" to 85.0),
                xiaomiStepTipShown = true,
                followedRaces = setOf("hj-spring-2027", "arnold-classic-2027")
            ),
            health = HealthSnapshot(
                state = HealthConnectionState.PHONE_SENSOR,
                stepSensorSupported = true,
                stepPermissionGranted = true,
                todaySteps = 9420,
                lastNightSleep = SleepNight(today, 7 * 3600 + 36 * 60, null, null),
                sleep7Nights = listOf(420, 445, 410, 470, 455, 430, 456).mapIndexed { i, m ->
                    SleepNight(Day.add(today, i - 6), m * 60L, null, null)
                },
                restingHeartRateBpm = 56
            ),
            hasDraft = true,
            activeDraft = todayWorkout,
            draftRestoredBanner = true,
            restTimer = RestTimerState(running = true, totalSec = 90, remainingSec = 68, exerciseName = "卧推")
        )
    }

    private fun captureRootTab(tab: Int, dark: Boolean, filename: String, scrollDownTimes: Int = 0) {
        val st = demoState()
        composeRule.setContent {
            XTrainingTheme(forceDark = dark, forceChinese = true) {
                RootScreen(
                    state = st,
                    chosenParts = listOf("胸", "肩"),
                    initialTab = tab,
                    enableLivePolling = false,
                    enableAutoDialogs = false,
                    onTogglePart = {},
                    onSelectCycleDay = {},
                    onToggleRest = {},
                    onFinishToday = {},
                    onOpenNewOrTodayLogSheet = {},
                    onEditWorkout = {},
                    onDismissLogSheet = {},
                    onSaveAndCloseLogSheet = {},
                    onDeleteWorkout = {},
                    onClearRestoredDraft = {},
                    onUpdateDraft = {},
                    onSetExerciseUnit = { _, _ -> },
                    onSetPlateConfig = { _, _ -> },
                    onSetExerciseTarget = { _, _ -> },
                    onTriggerAutoRest = { _, _, _ -> },
                    onStartRest = { _, _ -> },
                    onSelectRestPreset = {},
                    onAdjustRest = {},
                    onStopRest = {},
                    onLogWeightKg = { _, _ -> },
                    onDeleteWeight = {},
                    onAddMealEntry = { _, _, _, _, _, _, _ -> },
                    onDeleteMealEntry = {},
                    onSaveFood = {},
                    onUpdateDietGoal = {},
                    onLookupBarcode = { code, _ -> BarcodeLookupResult.NotFound(code) },
                    onSaveSupplement = {},
                    onDeleteSupplement = {},
                    onToggleSupplement = {},
                    onToggleFollowRace = {},
                    onRefreshLive = {},
                    onRefreshDouyinRank = {},
                    onUpdateNickname = {},
                    onSetGlobalLb = {},
                    onSetPerExerciseUnit = {},
                    onSetAppearance = {},
                    onSetSkin = {},
                    onSetCycle = {},
                    onSetAutoRest = {},
                    onSetReminder = { _, _, _ -> },
                    onTapHealthData = {},
                    onSaveManualSleep = { _, _, _, _, _ -> },
                    onDeleteManualSleep = {},
                    onSaveManualRhr = {},
                    onMarkXiaomiStepTipShown = {},
                    onOpenAppSettings = {},
                    onExportBackupFile = {},
                    onImportBackupFile = {},
                    onPasteBackupJson = {},
                    onClearData = { _, _, _, _ -> },
                    onRestoreClearedData = {},
                    onClearToast = {}
                )
            }
        }
        composeRule.waitForIdle()
        repeat(scrollDownTimes) {
            composeRule.onRoot().performTouchInput { swipeUp() }
            composeRule.waitForIdle()
        }
        composeRule.onRoot().captureRoboImage(filePath = "screenshots/$filename")
    }

    @OptIn(ExperimentalMaterial3Api::class)
    private fun captureLogBottomSheet(dark: Boolean, filename: String) {
        val st = demoState()
        composeRule.setContent {
            XTrainingTheme(forceDark = dark, forceChinese = true) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // 底部露出 52dp 首页 + 半透明遮罩（还原 B2 全屏 ModalBottomSheet 视觉）
                    RootScreen(
                        state = st,
                        chosenParts = listOf("胸", "肩"),
                        initialTab = 0,
                        enableLivePolling = false,
                        enableAutoDialogs = false,
                        onTogglePart = {},
                        onSelectCycleDay = {},
                        onToggleRest = {},
                        onFinishToday = {},
                        onOpenNewOrTodayLogSheet = {},
                        onEditWorkout = {},
                        onDismissLogSheet = {},
                        onSaveAndCloseLogSheet = {},
                        onDeleteWorkout = {},
                        onClearRestoredDraft = {},
                        onUpdateDraft = {},
                        onSetExerciseUnit = { _, _ -> },
                        onSetPlateConfig = { _, _ -> },
                        onSetExerciseTarget = { _, _ -> },
                        onTriggerAutoRest = { _, _, _ -> },
                        onStartRest = { _, _ -> },
                        onSelectRestPreset = {},
                        onAdjustRest = {},
                        onStopRest = {},
                        onLogWeightKg = { _, _ -> },
                        onDeleteWeight = {},
                        onAddMealEntry = { _, _, _, _, _, _, _ -> },
                        onDeleteMealEntry = {},
                        onSaveFood = {},
                        onUpdateDietGoal = {},
                        onLookupBarcode = { code, _ -> BarcodeLookupResult.NotFound(code) },
                        onSaveSupplement = {},
                        onDeleteSupplement = {},
                        onToggleSupplement = {},
                        onToggleFollowRace = {},
                        onRefreshLive = {},
                        onRefreshDouyinRank = {},
                        onUpdateNickname = {},
                        onSetGlobalLb = {},
                        onSetPerExerciseUnit = {},
                        onSetAppearance = {},
                        onSetSkin = {},
                        onSetCycle = {},
                        onSetAutoRest = {},
                        onSetReminder = { _, _, _ -> },
                        onTapHealthData = {},
                        onSaveManualSleep = { _, _, _, _, _ -> },
                        onDeleteManualSleep = {},
                        onSaveManualRhr = {},
                        onMarkXiaomiStepTipShown = {},
                        onOpenAppSettings = {},
                        onExportBackupFile = {},
                        onImportBackupFile = {},
                        onPasteBackupJson = {},
                        onClearData = { _, _, _, _ -> },
                        onRestoreClearedData = {},
                        onClearToast = {}
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f))
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 52.dp)
                            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                            .background(MaterialTheme.colorScheme.background),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        BottomSheetDefaults.DragHandle()
                        LogSheetContent(
                            state = st,
                            onDismiss = {},
                            onSaveAndClose = {},
                            onDeleteWorkout = {},
                            onClearRestoredDraft = {},
                            onUpdateDraft = {},
                            onSetExerciseUnit = { _, _ -> },
                            onSetPlateConfig = { _, _ -> },
                            onTriggerAutoRest = { _, _, _ -> },
                            onStartRest = { _, _ -> },
                            onSelectRestPreset = {},
                            onAdjustRest = {},
                            onStopRest = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "screenshots/$filename")
    }

    private fun captureDiet(dark: Boolean, filename: String) {
        val st = demoState()
        composeRule.setContent {
            XTrainingTheme(forceDark = dark, forceChinese = true) {
                DietScreen(
                    state = st,
                    initialTab = 0,
                    onBack = {},
                    onAddMealEntry = { _, _, _, _, _, _, _ -> },
                    onDeleteMealEntry = {},
                    onSaveFood = {},
                    onUpdateGoal = {},
                    onLookupBarcode = { code, _ -> BarcodeLookupResult.NotFound(code) },
                    onSaveSupplement = {},
                    onDeleteSupplement = {},
                    onToggleSupplement = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "screenshots/$filename")
    }

    @OptIn(ExperimentalMaterial3Api::class)
    private fun captureClearDataSheet(dark: Boolean, filename: String) {
        val st = demoState()
        composeRule.setContent {
            XTrainingTheme(forceDark = dark, forceChinese = true) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.42f))
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        BottomSheetDefaults.DragHandle()
                        ClearDataSheetContent(
                            workoutCount = st.workouts.size,
                            weightCount = st.weights.size,
                            onDismiss = {},
                            onExportBackupFile = {},
                            onClearData = { _, _, _, _ -> },
                            onRestoreClearedData = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "screenshots/$filename")
    }

    @Test fun shot01_home_light() = captureRootTab(0, dark = false, "01-home-light.png")
    @Test fun shot01_home_dark() = captureRootTab(0, dark = true, "01-home-dark.png")

    @Test fun shot02_log_sheet_light() = captureLogBottomSheet(dark = false, "02-log-sheet-light.png")
    @Test fun shot02_log_sheet_dark() = captureLogBottomSheet(dark = true, "02-log-sheet-dark.png")

    @Test fun shot03_hot_light() = captureRootTab(2, dark = false, "03-hot-light.png")
    @Test fun shot03_hot_dark() = captureRootTab(2, dark = true, "03-hot-dark.png")

    @Test fun shot04_progress_light() = captureRootTab(3, dark = false, "04-progress-light.png")
    @Test fun shot04_progress_dark() = captureRootTab(3, dark = true, "04-progress-dark.png")

    @Test fun shot05_races_light() = captureRootTab(1, dark = false, "05-races-light.png")
    @Test fun shot05_races_dark() = captureRootTab(1, dark = true, "05-races-dark.png")

    @Test fun shot06_diet_light() = captureDiet(dark = false, "06-diet-light.png")
    @Test fun shot06_diet_dark() = captureDiet(dark = true, "06-diet-dark.png")

    @Test fun shot07_me_light() = captureRootTab(4, dark = false, "07-me-light.png")
    @Test fun shot07_me_dark() = captureRootTab(4, dark = true, "07-me-dark.png")

    @Test fun shot08_me_settings_light() = captureRootTab(4, dark = false, "08-me-settings-light.png", scrollDownTimes = 3)
    @Test fun shot08_me_settings_dark() = captureRootTab(4, dark = true, "08-me-settings-dark.png", scrollDownTimes = 3)

    @Test fun shot09_home_body_data_light() = captureRootTab(0, dark = false, "09-home-body-data-light.png", scrollDownTimes = 2)
    @Test fun shot09_home_body_data_dark() = captureRootTab(0, dark = true, "09-home-body-data-dark.png", scrollDownTimes = 2)

    @Test fun shot10_clear_data_light() = captureClearDataSheet(dark = false, "10-clear-data-light.png")
    @Test fun shot10_clear_data_dark() = captureClearDataSheet(dark = true, "10-clear-data-dark.png")
}
