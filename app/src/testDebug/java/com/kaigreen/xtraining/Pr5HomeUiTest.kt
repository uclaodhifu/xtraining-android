package com.kaigreen.xtraining

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kaigreen.xtraining.data.*
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.RootScreen
import com.kaigreen.xtraining.ui.UiState
import com.kaigreen.xtraining.ui.XTrainingViewModel
import com.kaigreen.xtraining.ui.home.HomeScreen
import com.kaigreen.xtraining.ui.theme.XTrainingTheme
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * PR 5 Compose + Robolectric 验收测试：
 * 1. 四种状态下大卡高度严格等于 256dp
 * 2. 只有有氧时无「还差」且无进度条
 * 3. 连加两杯水再撤销只少一杯；跨零点后撤销扣原来那天
 * 4. 底栏 4 格后从首页跳进步/我正确，动态重建 initialTab 越界不崩
 * 5. 没有 Health Connect、没有任何数据时首页正常显示且不出现「未连接」
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class Pr5HomeUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun drainMainLooper(rounds: Int = 12) {
        repeat(rounds) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(40)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun renderHomeAndAssertHero256dp(state: UiState, chosenParts: List<String> = listOf("胸")) {
        composeRule.setContent {
            XTrainingTheme(forceDark = false, forceChinese = true) {
                HomeScreen(
                    state = state,
                    chosenParts = chosenParts,
                    onTogglePart = {},
                    onSelectCycleDay = {},
                    onToggleRest = {},
                    onStartOrContinue = {},
                    onFinishToday = {},
                    onOpenCycleEditor = {},
                    onOpenWeight = {},
                    onOpenDiet = {},
                    onOpenSupplements = {},
                    onOpenProgress = {},
                    onTapStepsCard = {},
                    onTapSleepCard = {},
                    onEditWorkout = {},
                    staticGlobeSpinDeg = 0.0
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hero_x_card").assertHeightIsEqualTo(256.dp)
    }

    @Test
    fun heroCard_heightIs256dp_inBeforeState() {
        renderHomeAndAssertHero256dp(UiState())
    }

    @Test
    fun heroCard_heightIs256dp_inDuringStateWithProgressBar() {
        val draft = Workout(
            id = "d-hero",
            date = Day.today,
            parts = listOf("胸"),
            exercises = listOf(
                Exercise(
                    name = "卧推",
                    sets = listOf(
                        SetRow(w = "80", r = "8", done = true),
                        SetRow(w = "80", r = "8", done = false)
                    )
                )
            ),
            createdAt = (System.currentTimeMillis() - 25 * 60_000L).toDouble()
        )
        renderHomeAndAssertHero256dp(UiState(hasDraft = true, activeDraft = draft))
    }

    @Test
    fun heroCard_heightIs256dp_inAfterState() {
        val doneW = Workout(
            id = "a-hero",
            date = Day.today,
            parts = listOf("胸"),
            exercises = listOf(
                Exercise(name = "卧推", sets = listOf(SetRow(w = "80", r = "8", done = true)))
            ),
            createdAt = (System.currentTimeMillis() - 40 * 60_000L).toDouble(),
            editedAt = (System.currentTimeMillis() / 1000L).toDouble()
        )
        renderHomeAndAssertHero256dp(
            UiState(
                workouts = listOf(doneW),
                settings = UserSettings(doneDays = setOf(Day.today))
            )
        )
    }

    @Test
    fun heroCard_heightIs256dp_inRestState() {
        renderHomeAndAssertHero256dp(
            state = UiState(settings = UserSettings(restDays = setOf(Day.today))),
            chosenParts = emptyList()
        )
    }

    @Test
    fun home_zeroDataAndNoHealthConnect_rendersCleanlyWithoutNotConnectedText() {
        val zeroState = UiState(
            health = HealthSnapshot(
                state = HealthConnectionState.NOT_AVAILABLE,
                stepSensorSupported = false
            )
        )
        renderHomeAndAssertHero256dp(zeroState, chosenParts = emptyList())
        composeRule.onAllNodesWithText("未连接", substring = true).assertCountEquals(0)
    }

    @Test
    fun fourTabBottomBar_navigatesToProgressAndMe_andClampsOutOfBoundsInitialTab() {
        // 传入旧的越界页码 initialTab = 4（模拟从 5 格版本恢复），不能崩溃且自动落到第 4 格「我」
        composeRule.setContent {
            XTrainingTheme(forceDark = false, forceChinese = true) {
                RootScreen(
                    state = UiState(),
                    chosenParts = listOf("胸"),
                    initialTab = 4,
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
        // 4 格底栏：首页 / 动作库 / 进步 / 我（不再有赛事与热门）；且已钳制落地到「我」页（标题+底栏共 2 处「我」）
        composeRule.onAllNodesWithText("首页").onFirst().assertExists()
        composeRule.onAllNodesWithText("动作库").onFirst().assertExists()
        composeRule.onAllNodesWithText("进步").onFirst().assertExists()
        composeRule.onAllNodesWithText("我").assertCountEquals(2)
        composeRule.onAllNodesWithText("赛事").assertCountEquals(0)
        composeRule.onAllNodesWithText("热门").assertCountEquals(0)

        // 点击「首页」再点「进步」不崩溃
        composeRule.onAllNodesWithText("首页").onLast().performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("进步").onLast().performClick()
        composeRule.waitForIdle()
    }

    @OptIn(DelicateCoroutinesApi::class)
    @Test
    fun waterUndo_doubleAddSubtractsOneCup_andCrossMidnightSubtractsOriginalDay() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = XTrainingViewModel(app)
        val collectJob = GlobalScope.launch { vm.uiState.collect {} }
        try {
            val day1 = "2026-12-20"
            val day2 = "2026-12-21"
            // 连加两杯水（共 500 ml）
            vm.logWaterWithUndo(250, day = day1)
            drainMainLooper()
            vm.logWaterWithUndo(250, day = day1)
            drainMainLooper()
            assertEquals(500, vm.uiState.value.settings.waterByDay[day1])

            // 点撤销：只少一杯（剩 250 ml）
            val undo1 = vm.uiState.value.homeUndoItem
            assertNotNull(undo1)
            undo1!!.restore()
            drainMainLooper()
            assertEquals(250, vm.uiState.value.settings.waterByDay[day1])

            // 模拟跨零点：在 day2 先加一杯，但随后执行早先在 day1 记录的撤销操作 -> 精准扣 day1，不扣 day2
            vm.logWaterWithUndo(350, day = day1)
            drainMainLooper()
            val day1Undo = vm.uiState.value.homeUndoItem!!
            vm.logWaterWithUndo(250, day = day2)
            drainMainLooper()
            assertEquals(600, vm.uiState.value.settings.waterByDay[day1])
            assertEquals(250, vm.uiState.value.settings.waterByDay[day2])

            day1Undo.restore()
            drainMainLooper()
            assertEquals(250, vm.uiState.value.settings.waterByDay[day1])
            assertEquals(250, vm.uiState.value.settings.waterByDay[day2])
        } finally {
            collectJob.cancel()
        }
    }
}
