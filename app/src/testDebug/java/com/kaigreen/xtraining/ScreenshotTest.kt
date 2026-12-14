package com.kaigreen.xtraining

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.kaigreen.xtraining.data.*
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.service.RestTimerState
import com.kaigreen.xtraining.ui.RootScreen
import com.kaigreen.xtraining.ui.UiState
import com.kaigreen.xtraining.ui.diet.DietScreen
import com.kaigreen.xtraining.ui.theme.XTrainingTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 6 个核心页面 × 白天/夜间 = 12 张真实 Jetpack Compose 渲染截图（Roborazzi + Robolectric Native Graphics）
 * 输出目录：app/screenshots/ 下的 PNG 文件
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

        val todayWorkout = Workout(
            id = "demo-today",
            date = today,
            parts = listOf("胸", "肩"),
            exercises = listOf(
                Exercise(
                    name = "卧推",
                    sets = listOf(
                        SetRow(w = "85", r = "10"),
                        SetRow(w = "85", r = "8+2")
                    )
                ),
                Exercise(
                    name = "上斜卧推",
                    sets = listOf(
                        SetRow(w = "65", r = "10"),
                        SetRow(w = "65", r = "9")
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
                ),
                Exercise(
                    name = "蝴蝶机夹胸",
                    sets = listOf(
                        SetRow(w = "45", r = "12"),
                        SetRow(w = "45", r = "12")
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
            workouts = listOf(todayWorkout, oldWorkout1, oldWorkout2),
            weights = weights,
            mealEntries = meals,
            supplements = supps,
            intakeLogs = logs,
            settings = UserSettings(
                nickname = "KaiGreen",
                globalLb = false,
                cycle = cycle,
                perExerciseUnit = true,
                exerciseUnits = mapOf("蝴蝶机夹胸" to "lb"),
                followedRaces = setOf("hj-spring-2027", "arnold-classic-2027")
            ),
            health = HealthSnapshot(
                state = HealthConnectionState.CONNECTED,
                todaySteps = 9420,
                lastNightSleep = SleepNight(today, 7 * 3600 + 36 * 60, null, null),
                sleep7Nights = listOf(420, 445, 410, 470, 455, 430, 456).mapIndexed { i, m ->
                    SleepNight(Day.add(today, i - 6), m * 60L, null, null)
                },
                restingHeartRateBpm = 56
            ),
            activeDraft = todayWorkout,
            restTimer = RestTimerState(running = true, totalSec = 120, remainingSec = 84, exerciseName = "卧推")
        )
    }

    private fun captureRootTab(tab: Int, dark: Boolean, filename: String) {
        val st = demoState()
        composeRule.setContent {
            XTrainingTheme(forceDark = dark, forceChinese = true) {
                RootScreen(
                    state = st,
                    chosenParts = listOf("胸", "肩"),
                    initialTab = tab,
                    enableLivePolling = false,
                    onTogglePart = {},
                    onSelectCycleDay = {},
                    onToggleRest = {},
                    onFinishToday = {},
                    onPrepareDraft = {},
                    onEditWorkout = {},
                    onUpdateDraft = {},
                    onSaveDraft = {},
                    onSetExerciseUnit = { _, _ -> },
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
                    onUpdateNickname = {},
                    onSetGlobalLb = {},
                    onSetPerExerciseUnit = {},
                    onSetAppearance = {},
                    onSetSkin = {},
                    onSetCycle = {},
                    onSetAutoRest = {},
                    onSetReminder = { _, _, _ -> },
                    onConnectHealth = {},
                    onExportBackupFile = {},
                    onImportBackupFile = {},
                    onPasteBackupJson = {},
                    onClearToast = {}
                )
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

    @Test fun shot01_home_light() = captureRootTab(0, dark = false, "01-home-light.png")
    @Test fun shot01_home_dark() = captureRootTab(0, dark = true, "01-home-dark.png")

    @Test fun shot02_log_light() = captureRootTab(1, dark = false, "02-log-light.png")
    @Test fun shot02_log_dark() = captureRootTab(1, dark = true, "02-log-dark.png")

    @Test fun shot03_progress_light() = captureRootTab(2, dark = false, "03-progress-light.png")
    @Test fun shot03_progress_dark() = captureRootTab(2, dark = true, "03-progress-dark.png")

    @Test fun shot04_diet_light() = captureDiet(dark = false, "04-diet-light.png")
    @Test fun shot04_diet_dark() = captureDiet(dark = true, "04-diet-dark.png")

    @Test fun shot05_races_light() = captureRootTab(3, dark = false, "05-races-light.png")
    @Test fun shot05_races_dark() = captureRootTab(3, dark = true, "05-races-dark.png")

    @Test fun shot06_me_light() = captureRootTab(4, dark = false, "06-me-light.png")
    @Test fun shot06_me_dark() = captureRootTab(4, dark = true, "06-me-dark.png")
}
