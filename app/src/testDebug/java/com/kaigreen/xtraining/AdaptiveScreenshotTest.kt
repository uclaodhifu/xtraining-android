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
import com.kaigreen.xtraining.data.globe.*
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.service.RestTimerState
import com.kaigreen.xtraining.ui.RootScreen
import com.kaigreen.xtraining.ui.UiState
import com.kaigreen.xtraining.ui.cardio.CardioSessionScreen
import com.kaigreen.xtraining.ui.diet.DietScreen
import com.kaigreen.xtraining.ui.exlib.ExerciseDetailOverlay
import com.kaigreen.xtraining.ui.globe.*
import com.kaigreen.xtraining.ui.log.ExercisePickerSheetContent
import com.kaigreen.xtraining.ui.log.LogSheetContent
import com.kaigreen.xtraining.ui.log.WorkoutSummary
import com.kaigreen.xtraining.ui.log.WorkoutSummaryOverlay
import com.kaigreen.xtraining.ui.me.ClearDataSheetContent
import com.kaigreen.xtraining.ui.start.StartTrainingScreen
import com.kaigreen.xtraining.ui.theme.XTrainingTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/**
 * 英文 / 360dp 窄屏 / 大字号截图回归：同一批页面换语言、宽度、字号各拍一遍，看有没有截断和重叠。
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class AdaptiveScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val rich by lazy { ScreenshotTest().demoState() }

    private fun shot(
        name: String,
        dark: Boolean = false,
        chinese: Boolean = true,
        fontScale: Float = 1f,
        scrollDownTimes: Int = 0,
        content: @Composable () -> Unit
    ) {
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                XTrainingTheme(forceDark = dark, forceChinese = chinese) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
                }
            }
        }
        composeRule.waitForIdle()
        repeat(scrollDownTimes) {
            composeRule.onRoot().performTouchInput { swipeUp() }
            composeRule.waitForIdle()
        }
        composeRule.onRoot().captureRoboImage(filePath = "screenshots/$name.png")
    }

    @Composable
    private fun Root(tab: Int, st: UiState = rich, parts: List<String> = listOf("胸", "肩")) {
        RootScreen(
            state = st,
            chosenParts = parts,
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
            onClearToast = {},
            staticGlobeSpinDeg = 0.0
        )
    }

    @Composable
    private fun Log(st: UiState = rich) {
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

    @Composable
    private fun Start() {
        StartTrainingScreen(
            state = responsiveDemoState().copy(hasDraft = false, activeDraft = null),
            initialParts = listOf("胸", "肩"),
            onStartWorkout = { _, _ -> },
            onOpenCardio = {},
            onToggleRest = {},
            onOpenCycleEditor = {},
            onInspectExercise = {},
            onBack = {}
        )
    }

    @Composable
    private fun Summary(chinese: Boolean) {
        val nowMs = System.currentTimeMillis()
        val w = rich.workouts.first().copy(createdAt = (nowMs - 55 * 60_000L).toDouble(), editedAt = nowMs / 1000.0)
        WorkoutSummaryOverlay(
            summary = WorkoutSummary.build(
                workout = w,
                history = rich.workouts.drop(1),
                endSec = w.editedAt,
                customPartMap = rich.settings.customPartMap,
                timedMap = rich.settings.timedMap,
                isLbFor = { rich.isLbFor(it) },
                isChinese = chinese
            ),
            mood = 4,
            note = "",
            globalLb = false,
            readOnly = false,
            customPartMap = rich.settings.customPartMap,
            onMoodChange = {},
            onNoteChange = {},
            onBack = {},
            onConfirm = {}
        )
    }

    @Composable
    private fun Cardio() {
        CardioSessionScreen(
            sessionState = CardioSessionState(),
            lastUsedSport = CardioSportKind.RUN,
            onStartSession = { _, _, _, _ -> },
            onTogglePause = {},
            onFinishAndSave = { _, _, _ -> },
            onDiscardSession = {},
            onManualSaveCardio = { _, _ -> },
            onBack = {}
        )
    }

    // 英文
    @Test fun shot30_home_en() = shot("30-home-en", chinese = false) { Root(0) }
    @Test fun shot30_log_en() = shot("30-log-en", chinese = false) { Log() }
    @Test fun shot30_progress_en() = shot("30-progress-en", chinese = false) { Root(2) }
    @Test fun shot30_progress_en_scrolled() = shot("30-progress-en-2", chinese = false, scrollDownTimes = 1) { Root(2) }
    @Test fun shot30_me_en() = shot("30-me-en", chinese = false) { Root(3) }
    @Test fun shot30_start_en() = shot("30-start-en", chinese = false) { Start() }
    @Test fun shot30_summary_en() = shot("30-summary-en", chinese = false) { Summary(false) }
    @Test fun shot30_cardio_en() = shot("30-cardio-en", chinese = false) { Cardio() }

    // 360dp 窄屏
    @Test @Config(qualifiers = "w360dp-h780dp-xhdpi")
    fun shot31_home_360_dark() = shot("31-home-360-dark", dark = true) { Root(0) }
    @Test @Config(qualifiers = "w360dp-h780dp-xhdpi")
    fun shot31_log_360_dark() = shot("31-log-360-dark", dark = true) { Log() }
    @Test @Config(qualifiers = "w360dp-h780dp-xhdpi")
    fun shot31_start_360_dark() = shot("31-start-360-dark", dark = true) { Start() }
    @Test @Config(qualifiers = "w360dp-h780dp-xhdpi")
    fun shot31_summary_360_dark() = shot("31-summary-360-dark", dark = true) { Summary(true) }
    @Test @Config(qualifiers = "w360dp-h780dp-xhdpi")
    fun shot31_home_360_en() = shot("31-home-360-en", chinese = false) { Root(0) }
    @Test @Config(qualifiers = "w360dp-h780dp-xhdpi")
    fun shot31_log_360_en() = shot("31-log-360-en", chinese = false) { Log() }

    // 大字号
    @Test fun shot32_log_font15() = shot("32-log-font15", fontScale = 1.5f) { Log() }
    @Test fun shot32_summary_font15_dark() = shot("32-summary-font15-dark", dark = true, fontScale = 1.5f) { Summary(true) }
    @Test fun shot32_home_font20() = shot("32-home-font20", fontScale = 2f) { Root(0) }
    @Test fun shot32_log_font20_dark() = shot("32-log-font20-dark", dark = true, fontScale = 2f) { Log() }
    @Test fun shot32_start_font20() = shot("32-start-font20", fontScale = 2f) { Start() }

    // 首页大卡：休息日
    @Test fun shot33_home_rest_day() = shot("33-home-rest-day") {
        Root(0, rich.copy(
            hasDraft = false,
            activeDraft = null,
            workouts = rich.workouts.filter { it.date != Day.today },
            settings = rich.settings.copy(restDays = rich.settings.restDays + Day.today)
        ), parts = emptyList())
    }
}
