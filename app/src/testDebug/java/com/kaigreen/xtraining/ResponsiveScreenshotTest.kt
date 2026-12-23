package com.kaigreen.xtraining

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.kaigreen.xtraining.data.*
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.RootScreen
import com.kaigreen.xtraining.ui.UiState
import com.kaigreen.xtraining.ui.log.LogSheetContent
import com.kaigreen.xtraining.ui.start.StartTrainingScreen
import com.kaigreen.xtraining.ui.theme.XTrainingTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

internal fun responsiveDemoState(): UiState {
    val today = Day.today
    val w = Workout(
        id = "resp-today",
        date = today,
        parts = listOf("胸", "肩"),
        exercises = listOf(
            Exercise(
                name = "卧推",
                sets = listOf(
                    SetRow("60", "10", done = true, tag = "W"),
                    SetRow("85", "8", done = true),
                    SetRow("85", "8", done = false)
                )
            ),
            Exercise(name = "平板支撑", sets = listOf(SetRow("", "60", done = true)))
        ),
        createdAt = (System.currentTimeMillis() - 25 * 60_000L).toDouble()
    )
    return UiState(
        workouts = listOf(w),
        hasDraft = true,
        activeDraft = w,
        settings = UserSettings(
            cycle = Cycle(
                on = true,
                weekly = true,
                steps = listOf(listOf("胸", "肩"), listOf("背"), listOf("腿"), emptyList(), listOf("手臂"), emptyList(), emptyList()),
                plans = listOf(
                    listOf(PrepEx("卧推", 4, "6-8"), PrepEx("蝴蝶机夹胸", 3, "10-15"), PrepEx("平板支撑", 3, "60")),
                    listOf(PrepEx("高位下拉", 4, "8-12")),
                    listOf(PrepEx("深蹲", 4, "5-8")),
                    emptyList(),
                    listOf(PrepEx("二头弯举", 3, "10-15")),
                    emptyList(),
                    emptyList()
                )
            ),
            waterByDay = mapOf(today to 750),
            moodByDay = mapOf(today to MoodEntry(today, MoodLevel.GOOD))
        ),
        health = HealthSnapshot(
            state = HealthConnectionState.PHONE_SENSOR,
            todaySteps = 8420,
            lastNightSleep = SleepNight(today, 7 * 3600 + 30 * 60, null, null)
        )
    )
}

/**
 * 验收清单 #14：360dp 窄屏截图回归（确认顶栏字标、4 格底栏、大卡、记录行无截断重叠）
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class NarrowScreen360ScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun shot24_home_w360dp() {
        val st = responsiveDemoState()
        composeRule.setContent {
            XTrainingTheme(forceDark = false, forceChinese = true) {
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
                    onClearToast = {},
                    staticGlobeSpinDeg = 0.0
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "screenshots/24-home-w360dp.png")
    }

    @Test
    fun shot25_log_w360dp() {
        val st = responsiveDemoState()
        composeRule.setContent {
            XTrainingTheme(forceDark = false, forceChinese = true) {
                Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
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
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "screenshots/25-log-w360dp.png")
    }
}

/**
 * 验收清单 #14：最大字号（1.5x）截图回归（确认大字号下首页、开始训练页无截断重叠）
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class LargeFontScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun shot26_home_large_font() {
        val st = responsiveDemoState().copy(hasDraft = false, activeDraft = null)
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.5f)) {
                XTrainingTheme(forceDark = false, forceChinese = true) {
                    RootScreen(
                        state = st,
                        chosenParts = listOf("胸"),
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
                        onClearToast = {},
                        staticGlobeSpinDeg = 0.0
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "screenshots/26-home-large-font.png")
    }

    @Test
    fun shot27_start_training_large_font() {
        val st = responsiveDemoState().copy(hasDraft = false, activeDraft = null)
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.5f)) {
                XTrainingTheme(forceDark = false, forceChinese = true) {
                    StartTrainingScreen(
                        state = st,
                        initialParts = listOf("胸", "肩"),
                        onStartWorkout = { _, _ -> },
                        onOpenCardio = {},
                        onToggleRest = {},
                        onOpenCycleEditor = {},
                        onInspectExercise = {},
                        onBack = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "screenshots/27-start-training-large-font.png")
    }
}
