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

/**
 * X Training Android v1.2 白天与夜间全套 Compose 视觉回归截图（Roborazzi + Robolectric Native Graphics）
 * 覆盖：首页（含大 X 卡与打卡地球首页卡）、记录底部面板（含本次训练地点卡）、选健身房、全屏打卡地球、
 * 健身房主页、像素小人选择、热门视频、进步（含目标线与日期轴）、赛事、饮食、我页（最近训练/健康数据/隐私安全/清空数据）
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class ScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    internal fun demoState(): UiState {
        val today = Day.today
        val prevDay = Day.add(today, -4)
        val prevDay2 = Day.add(today, -8)
        val prevDay3 = Day.add(today, -12)

        val nowMs = System.currentTimeMillis().toDouble()
        val demoGyms = listOf(
            GymInfo(
                id = "g-bj-1",
                name = "铁馆力量中心（朝阳店）",
                city = "北京",
                lat = 39.921,
                lon = 116.455,
                by = "KaiGreen",
                uid = "demo-me",
                total = 186,
                checkins = 14,
                week = 14,
                month = 52,
                top = listOf("胸", "背", "腿"),
                recent = listOf(
                    GymPerson(uid = "demo-me", nick = "KaiGreen", parts = listOf("胸", "肩"), t = nowMs - 12 * 60_000.0, a = "boy"),
                    GymPerson(uid = "u-2", nick = "铁块小王", parts = listOf("腿"), t = nowMs - 45 * 60_000.0, a = "panda"),
                    GymPerson(uid = "u-3", nick = "Maya练背", parts = listOf("背"), t = nowMs - 90 * 60_000.0, a = "girl")
                )
            ),
            GymInfo(
                id = "g-bj-2",
                name = "奥体硬拉俱乐部",
                city = "北京",
                lat = 39.924,
                lon = 116.458,
                by = "Steve",
                uid = "u-4",
                total = 94,
                checkins = 9,
                week = 9,
                month = 31,
                top = listOf("腿", "背"),
                recent = listOf(
                    GymPerson(uid = "u-4", nick = "Steve铁馆", parts = listOf("腿"), t = nowMs - 30 * 60_000.0, a = "bald")
                )
            ),
            GymInfo(
                id = "g-sh-1",
                name = "静安举铁工坊",
                city = "上海",
                lat = 31.230,
                lon = 121.452,
                by = "Leo",
                uid = "u-5",
                total = 215,
                checkins = 18,
                week = 18,
                month = 66,
                top = listOf("胸", "手臂"),
                recent = listOf(
                    GymPerson(uid = "u-5", nick = "Leo卧推", parts = listOf("胸"), t = nowMs - 25 * 60_000.0, a = "cap"),
                    GymPerson(uid = "u-6", nick = "阿杰", parts = listOf("手臂"), t = nowMs - 70 * 60_000.0, a = "robot")
                )
            ),
            GymInfo(
                id = "g-cd-1",
                name = "太古里钢铁健身",
                city = "成都",
                lat = 30.658,
                lon = 104.082,
                by = "老张",
                uid = "u-7",
                total = 132,
                checkins = 11,
                week = 11,
                month = 40,
                top = listOf("背", "肩"),
                recent = listOf(
                    GymPerson(uid = "u-7", nick = "成都大力", parts = listOf("背"), t = nowMs - 55 * 60_000.0, a = "panda")
                )
            ),
            GymInfo(
                id = "g-sz-1",
                name = "南山铁人训练营",
                city = "深圳",
                lat = 22.533,
                lon = 113.930,
                by = "陈教练",
                uid = "u-8",
                total = 160,
                checkins = 12,
                week = 12,
                month = 44,
                top = listOf("胸", "腿"),
                recent = listOf(
                    GymPerson(uid = "u-8", nick = "深蹲狂魔", parts = listOf("腿"), t = nowMs - 40 * 60_000.0, a = "bald")
                )
            )
        )
        val demoWorld = GymWorld(
            t = nowMs,
            weekPeople = 64,
            weekGyms = 5,
            monthPeople = 233,
            monthGyms = 18,
            allPeople = 787,
            gyms = demoGyms
        )
        val demoGymState = GymState(
            world = demoWorld,
            location = LatLon(39.920, 116.453),
            locPermissionGranted = true,
            isPublic = true,
            shareLevel = 2,
            ugcAgreed = true,
            lastGym = demoGyms[0].ref,
            lifterChar = LifterChar.BOY,
            uid = "demo-me",
            seenCount = 10
        )

        val benchSet1 = SetRow(w = "60", r = "10", done = true, tag = "W")
        val benchSet2 = SetRow(w = "85", r = "10", done = true)
        val benchSet3 = SetRow(w = "85", r = "8", done = false)
        val todayWorkout = Workout(
            id = "demo-today",
            date = today,
            parts = listOf("胸", "肩"),
            exercises = listOf(
                Exercise(
                    name = "卧推",
                    setup = "卧推凳平放 · 握距 1.5 倍肩宽",
                    sets = listOf(benchSet1, benchSet2, benchSet3)
                ),
                Exercise(
                    name = "上斜卧推",
                    setup = "座椅 4 档 · 靠背 3 档",
                    sets = listOf(
                        SetRow(w = "70", r = "8", p = listOf(2, 1), done = true),
                        SetRow(w = "70", r = "8", p = listOf(2, 1), done = false)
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
            mood = 4,
            gym = demoGyms[0].ref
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
            activeSetId = benchSet3.localId,
            draftRestoredBanner = false,
            restTimer = RestTimerState(
                running = true,
                totalSec = 90,
                remainingSec = 68,
                exerciseName = "卧推",
                fromTrigger = true,
                nextExerciseId = todayWorkout.exercises[0].localId,
                nextSetId = benchSet3.localId,
                displayExercise = "卧推",
                nextSetLabel = "2",
                nextIndex = 3,
                nextTotal = 3,
                nextWeight = "85 kg",
                nextWeightKg = "85",
                nextReps = 8
            ),
            gymState = demoGymState
        )
    }

    private fun captureRootTab(
        tab: Int,
        dark: Boolean,
        filename: String,
        scrollDownTimes: Int = 0,
        stateOverride: UiState? = null
    ) {
        val st = stateOverride ?: demoState()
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
                    onClearToast = {},
                    staticGlobeSpinDeg = 0.0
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
    private fun captureLogBottomSheet(dark: Boolean, filename: String, scrollDownTimes: Int = 0) {
        val st = demoState()
        composeRule.setContent {
            XTrainingTheme(forceDark = dark, forceChinese = true) {
                Box(modifier = Modifier.fillMaxSize()) {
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
        repeat(scrollDownTimes) {
            composeRule.onRoot().performTouchInput { swipeUp() }
            composeRule.waitForIdle()
        }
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

    @OptIn(ExperimentalMaterial3Api::class)
    private fun captureGymPicker(dark: Boolean, filename: String) {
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
                            .padding(top = 48.dp)
                            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        BottomSheetDefaults.DragHandle()
                        GymPickerSheetContent(
                            selectedGym = st.activeDraft?.gym,
                            gymState = st.gymState,
                            onSelectGym = {},
                            onSetPublic = {},
                            onAgreeGuidelines = {},
                            onRequestLocationPermission = {},
                            onReverseGeocodeCity = { _, _ -> "北京" },
                            onDismiss = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "screenshots/$filename")
    }

    private fun captureGlobeScreen(filename: String, selectedGymId: String? = null) {
        val st = demoState()
        composeRule.setContent {
            XTrainingTheme(forceDark = true, forceChinese = true) {
                GlobeScreen(
                    gymState = st.gymState,
                    onClose = {},
                    onRefresh = {},
                    onMarkSeen = {},
                    onOpenGymPage = {},
                    onFetchUserToday = { null },
                    onSubmitReport = { _, _ -> true },
                    onBlockUser = { _, _ -> },
                    onShowToast = {},
                    onClearBadKeyError = {},
                    initialSelectedGymId = selectedGymId,
                    staticPreviewTimeSec = 0.0
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "screenshots/$filename")
    }

    private fun captureGymPage(dark: Boolean, filename: String) {
        val st = demoState()
        composeRule.setContent {
            XTrainingTheme(forceDark = dark, forceChinese = true) {
                GymPageScreen(
                    gymId = "g-bj-1",
                    gymState = st.gymState,
                    onBack = {},
                    onRefresh = {},
                    onCheckInHere = {},
                    onAgreeGuidelines = {},
                    onRequestPickPhotoFromGallery = {},
                    onRequestTakePhotoWithCamera = {},
                    onRequestLocationPermission = {},
                    onFixGymLocation = { _, _, _, _ -> true },
                    onSubmitReport = { _, _ -> true },
                    onBlockUser = { _, _ -> },
                    onShowToast = {},
                    staticPreview = true
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "screenshots/$filename")
    }

    @OptIn(ExperimentalMaterial3Api::class)
    private fun captureLifterPicker(dark: Boolean, filename: String) {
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
                        LifterPickerSheetContent(
                            selectedChar = st.gymState.lifterChar,
                            onSelectChar = {},
                            onDismiss = {},
                            staticPreviewTimeSec = 0.0
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "screenshots/$filename")
    }

    private fun captureExerciseDetail(dark: Boolean, filename: String) {
        val st = demoState()
        val bench = ExerciseLib.findExact("卧推")!!
        composeRule.setContent {
            XTrainingTheme(forceDark = dark, forceChinese = true) {
                ExerciseDetailOverlay(
                    info = bench,
                    state = st,
                    onBack = {},
                    staticFrameIndex = 0
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "screenshots/$filename")
    }

    @Test fun shot01_home_light() = captureRootTab(0, dark = false, "01-home-light.png")
    @Test fun shot01_home_dark() = captureRootTab(0, dark = true, "01-home-dark.png")

    @Test fun shot02_log_sheet_light() = captureLogBottomSheet(dark = false, "02-log-sheet-light.png")
    @Test fun shot02_log_sheet_dark() = captureLogBottomSheet(dark = true, "02-log-sheet-dark.png")

    // v1.3 4 格底栏：0=首页 / 1=动作库 / 2=进步 / 3=我
    @Test fun shot03_exlib_light() = captureRootTab(1, dark = false, "03-exlib-light.png")
    @Test fun shot03_exlib_dark() = captureRootTab(1, dark = true, "03-exlib-dark.png")

    @Test fun shot04_progress_light() = captureRootTab(2, dark = false, "04-progress-light.png")
    @Test fun shot04_progress_dark() = captureRootTab(2, dark = true, "04-progress-dark.png")

    @Test fun shot05_exlib_detail_light() = captureExerciseDetail(dark = false, "05-exlib-detail-light.png")
    @Test fun shot05_exlib_detail_dark() = captureExerciseDetail(dark = true, "05-exlib-detail-dark.png")

    @Test fun shot06_diet_light() = captureDiet(dark = false, "06-diet-light.png")
    @Test fun shot06_diet_dark() = captureDiet(dark = true, "06-diet-dark.png")

    @Test fun shot07_me_light() = captureRootTab(3, dark = false, "07-me-light.png")
    @Test fun shot07_me_dark() = captureRootTab(3, dark = true, "07-me-dark.png")

    @Test fun shot08_me_settings_light() = captureRootTab(3, dark = false, "08-me-settings-light.png", scrollDownTimes = 4)
    @Test fun shot08_me_settings_dark() = captureRootTab(3, dark = true, "08-me-settings-dark.png", scrollDownTimes = 4)

    @Test fun shot09_home_body_data_light() = captureRootTab(0, dark = false, "09-home-body-data-light.png", scrollDownTimes = 2)
    @Test fun shot09_home_body_data_dark() = captureRootTab(0, dark = true, "09-home-body-data-dark.png", scrollDownTimes = 2)

    @Test fun shot18_home_before_light() {
        val base = demoState()
        val beforeState = base.copy(
            workouts = base.workouts.drop(1),
            hasDraft = false,
            activeDraft = null,
            settings = base.settings.copy(
                waterByDay = mapOf(base.today to 750),
                moodByDay = mapOf(base.today to MoodEntry(base.today, MoodLevel.GOOD, listOf("sleptWell")))
            )
        )
        captureRootTab(0, dark = false, "18-home-before-light.png", stateOverride = beforeState)
    }

    @Test fun shot18_home_before_dark() {
        val base = demoState()
        val beforeState = base.copy(
            workouts = base.workouts.drop(1),
            hasDraft = false,
            activeDraft = null,
            settings = base.settings.copy(
                waterByDay = mapOf(base.today to 750),
                moodByDay = mapOf(base.today to MoodEntry(base.today, MoodLevel.GOOD, listOf("sleptWell")))
            )
        )
        captureRootTab(0, dark = true, "18-home-before-dark.png", stateOverride = beforeState)
    }

    @Test fun shot19_home_after_light() {
        val base = demoState()
        val afterState = base.copy(
            hasDraft = false,
            activeDraft = null,
            settings = base.settings.copy(
                doneDays = setOf(base.today),
                waterByDay = mapOf(base.today to 1250)
            )
        )
        captureRootTab(0, dark = false, "19-home-after-light.png", stateOverride = afterState)
    }

    @Test fun shot19_home_after_dark() {
        val base = demoState()
        val afterState = base.copy(
            hasDraft = false,
            activeDraft = null,
            settings = base.settings.copy(
                doneDays = setOf(base.today),
                waterByDay = mapOf(base.today to 1250)
            )
        )
        captureRootTab(0, dark = true, "19-home-after-dark.png", stateOverride = afterState)
    }

    @Test fun shot10_clear_data_light() = captureClearDataSheet(dark = false, "10-clear-data-light.png")
    @Test fun shot10_clear_data_dark() = captureClearDataSheet(dark = true, "10-clear-data-dark.png")

    // v1.2 打卡地球 5 屏视觉验收截图（白天 / 夜间）
    @Test fun shot11_log_location_light() = captureLogBottomSheet(dark = false, "11-log-location-light.png", scrollDownTimes = 3)
    @Test fun shot11_log_location_dark() = captureLogBottomSheet(dark = true, "11-log-location-dark.png", scrollDownTimes = 3)

    @Test fun shot12_gym_picker_light() = captureGymPicker(dark = false, "12-gym-picker-light.png")
    @Test fun shot12_gym_picker_dark() = captureGymPicker(dark = true, "12-gym-picker-dark.png")

    @Test fun shot13_globe_dark() = captureGlobeScreen("13-globe-dark.png")
    @Test fun shot13_globe_selected_dark() = captureGlobeScreen("13-globe-selected-dark.png", selectedGymId = "g-sh-1")

    @Test fun shot14_gym_page_light() = captureGymPage(dark = false, "14-gym-page-light.png")
    @Test fun shot14_gym_page_dark() = captureGymPage(dark = true, "14-gym-page-dark.png")

    @OptIn(ExperimentalMaterial3Api::class)
    private fun captureTimedLog(dark: Boolean, filename: String) {
        val base = demoState()
        val plankSet1 = SetRow(w = "", r = "60", done = true)
        val plankSet2 = SetRow(w = "", r = "", done = false)
        val plankEx = Exercise(name = "平板支撑", sets = listOf(plankSet1, plankSet2))
        val timedWorkout = Workout(
            id = "demo-timed",
            date = base.today,
            parts = listOf("腹肌"),
            exercises = listOf(plankEx),
            createdAt = (System.currentTimeMillis() - 12 * 60_000L).toDouble()
        )
        val run = ActiveTimedRun(
            exId = plankEx.localId,
            setId = plankSet2.localId,
            exerciseName = "平板支撑",
            startedWallMs = System.currentTimeMillis() - 42_000L,
            startedElapsedMs = 0L,
            targetSec = 60
        )
        val st = base.copy(
            activeDraft = timedWorkout,
            activeTimedRun = run,
            activeSetId = plankSet2.localId,
            restTimer = RestTimerState()
        )
        composeRule.setContent {
            XTrainingTheme(forceDark = dark, forceChinese = true) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                ) {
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
                        onStopRest = {},
                        staticTimedElapsedSec = 42
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "screenshots/$filename")
    }

    private fun captureWorkoutSummary(dark: Boolean, filename: String) {
        val st = demoState()
        val todayW = st.workouts.first().copy(
            createdAt = (System.currentTimeMillis() - 55 * 60_000L).toDouble(),
            editedAt = (System.currentTimeMillis() / 1000L).toDouble()
        )
        val summary = WorkoutSummary.build(
            workout = todayW,
            history = st.workouts.drop(1),
            endSec = todayW.editedAt,
            customPartMap = st.settings.customPartMap,
            timedMap = st.settings.timedMap,
            isLbFor = { st.isLbFor(it) },
            isChinese = true
        )
        composeRule.setContent {
            XTrainingTheme(forceDark = dark, forceChinese = true) {
                WorkoutSummaryOverlay(
                    summary = summary,
                    mood = 4,
                    note = "今天胸肌发力很稳，卧推刷新重量",
                    globalLb = false,
                    readOnly = false,
                    customPartMap = st.settings.customPartMap,
                    onMoodChange = {},
                    onNoteChange = {},
                    onBack = {},
                    onConfirm = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "screenshots/$filename")
    }

    @Test fun shot15_lifter_picker_light() = captureLifterPicker(dark = false, "15-lifter-picker-light.png")
    @Test fun shot15_lifter_picker_dark() = captureLifterPicker(dark = true, "15-lifter-picker-dark.png")

    // v1.3 PR 4 计时动作圆环 + 练完小结视觉验收截图（白天 / 夜间）
    @Test fun shot16_timed_log_light() = captureTimedLog(dark = false, "16-timed-log-light.png")
    @Test fun shot16_timed_log_dark() = captureTimedLog(dark = true, "16-timed-log-dark.png")
    @Test fun shot17_workout_summary_light() = captureWorkoutSummary(dark = false, "17-workout-summary-light.png")
    @Test fun shot17_workout_summary_dark() = captureWorkoutSummary(dark = true, "17-workout-summary-dark.png")

    // v1.3 PR 6 开始训练第二页 / 加动作多选 / 有氧选择与计时圆环（白天 / 夜间）
    private fun captureStartTraining(dark: Boolean, filename: String) {
        val base = demoState()
        val withPlan = base.copy(
            hasDraft = false,
            activeDraft = null,
            settings = base.settings.copy(
                cycle = Cycle(
                    on = true,
                    weekly = true,
                    steps = listOf(
                        listOf("胸", "肩"),
                        listOf("背"),
                        listOf("腿"),
                        emptyList(),
                        listOf("手臂"),
                        listOf("腹肌"),
                        emptyList()
                    ),
                    plans = listOf(
                        listOf(
                            PrepEx("卧推", 4, "6-8"),
                            PrepEx("上斜卧推", 3, "8-12"),
                            PrepEx("蝴蝶机夹胸", 3, "10-15"),
                            PrepEx("平板支撑", 3, "60")
                        ),
                        listOf(PrepEx("高位下拉", 4, "8-12")),
                        listOf(PrepEx("深蹲", 4, "5-8")),
                        emptyList(),
                        listOf(PrepEx("二头弯举", 3, "10-15")),
                        listOf(PrepEx("平板支撑", 3, "60")),
                        emptyList()
                    )
                )
            )
        )
        composeRule.setContent {
            XTrainingTheme(forceDark = dark, forceChinese = true) {
                StartTrainingScreen(
                    state = withPlan,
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
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "screenshots/$filename")
    }

    private fun captureExercisePicker(dark: Boolean, filename: String) {
        val st = demoState()
        composeRule.setContent {
            XTrainingTheme(forceDark = dark, forceChinese = true) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .statusBarsPadding()
                ) {
                    ExercisePickerSheetContent(
                        state = st,
                        selectedParts = listOf("胸"),
                        existingNames = setOf("卧推"),
                        onAddSelected = {},
                        onInspectInfo = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "screenshots/$filename")
    }

    private fun captureCardioPicker(dark: Boolean, filename: String) {
        composeRule.setContent {
            XTrainingTheme(forceDark = dark, forceChinese = true) {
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
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "screenshots/$filename")
    }

    private fun captureCardioRing(dark: Boolean, filename: String) {
        val active = CardioSessionState(
            active = true,
            sessionId = "demo-cardio",
            sport = CardioSportKind.RUN,
            mode = CardioMode.GOAL,
            goalMinutes = 30,
            startedWallMs = System.currentTimeMillis() - 18 * 60_000L
        )
        composeRule.setContent {
            XTrainingTheme(forceDark = dark, forceChinese = true) {
                CardioSessionScreen(
                    sessionState = active,
                    lastUsedSport = CardioSportKind.RUN,
                    onStartSession = { _, _, _, _ -> },
                    onTogglePause = {},
                    onFinishAndSave = { _, _, _ -> },
                    onDiscardSession = {},
                    onManualSaveCardio = { _, _ -> },
                    onBack = {},
                    staticElapsedSec = 18 * 60 + 24
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "screenshots/$filename")
    }

    @Test fun shot20_start_training_light() = captureStartTraining(dark = false, "20-start-training-light.png")
    @Test fun shot20_start_training_dark() = captureStartTraining(dark = true, "20-start-training-dark.png")
    @Test fun shot21_exercise_picker_light() = captureExercisePicker(dark = false, "21-exercise-picker-light.png")
    @Test fun shot21_exercise_picker_dark() = captureExercisePicker(dark = true, "21-exercise-picker-dark.png")
    @Test fun shot22_cardio_flow_light() = captureCardioPicker(dark = false, "22-cardio-flow-light.png")
    @Test fun shot22_cardio_flow_dark() = captureCardioPicker(dark = true, "22-cardio-flow-dark.png")
    @Test fun shot23_cardio_ring_light() = captureCardioRing(dark = false, "23-cardio-ring-light.png")
    @Test fun shot23_cardio_ring_dark() = captureCardioRing(dark = true, "23-cardio-ring-dark.png")
}
