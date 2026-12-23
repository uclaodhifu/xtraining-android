package com.kaigreen.xtraining.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kaigreen.xtraining.data.AppSkin
import com.kaigreen.xtraining.data.AppearanceMode
import com.kaigreen.xtraining.data.BarcodeLookupResult
import com.kaigreen.xtraining.data.CardioIntervalConfig
import com.kaigreen.xtraining.data.CardioMode
import com.kaigreen.xtraining.data.CardioSportKind
import com.kaigreen.xtraining.data.HabitKind
import com.kaigreen.xtraining.data.HealthConnectionState
import com.kaigreen.xtraining.data.MoodEntry
import com.kaigreen.xtraining.data.RestVoiceMode
import com.kaigreen.xtraining.data.globe.PreciseLocationResult
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.cardio.CardioSessionScreen
import com.kaigreen.xtraining.ui.diet.DietScreen
import com.kaigreen.xtraining.ui.exlib.ExerciseDetailOverlay
import com.kaigreen.xtraining.ui.exlib.ExerciseLibScreen
import com.kaigreen.xtraining.ui.globe.*
import com.kaigreen.xtraining.ui.home.HomeScreen
import com.kaigreen.xtraining.ui.home.ManualSleepBottomSheet
import com.kaigreen.xtraining.ui.home.XiaomiStepGuideDialog
import com.kaigreen.xtraining.ui.log.LogWorkoutBottomSheet
import com.kaigreen.xtraining.ui.log.WorkoutSummaryOverlay
import com.kaigreen.xtraining.ui.me.CycleEditorModal
import com.kaigreen.xtraining.ui.me.MeScreen
import com.kaigreen.xtraining.ui.progress.ProgressScreen
import com.kaigreen.xtraining.ui.start.StartTrainingScreen
import com.kaigreen.xtraining.ui.theme.*
import kotlinx.coroutines.launch

/**
 * 根容器（v1.1）：
 * - 5 Tab HorizontalPager 顺序严格对齐 iOS RootView.swift：首页 / 赛事 / 热门 / 进步 / 我
 * - 保留 1.0 液态玻璃可拖动浮动底栏（仅更新第 3 格为「热门」）
 * - 训练记录改为 B2 底部弹出全屏面板（ModalBottomSheet），不再横向滑走页面
 */
@Composable
fun RootScreen(
    state: UiState,
    chosenParts: List<String>,
    initialTab: Int = 0,
    enableLivePolling: Boolean = true,
    enableAutoDialogs: Boolean = true,
    onTogglePart: (String) -> Unit,
    onSelectCycleDay: (Int) -> Unit,
    onToggleRest: () -> Unit,
    onFinishToday: () -> Unit,
    onOpenNewOrTodayLogSheet: () -> Unit,
    onStartWorkoutFromPlan: (List<String>, List<Exercise>) -> Unit = { _, _ -> onOpenNewOrTodayLogSheet() },
    onStartCardioSession: (CardioSportKind, CardioMode, Int, CardioIntervalConfig) -> Unit = { _, _, _, _ -> },
    onToggleCardioPause: () -> Unit = {},
    onFinishCardioAndSave: (CardioSportKind, Int, String) -> Unit = { _, _, _ -> },
    onDiscardCardioSession: () -> Unit = {},
    onManualSaveCardio: (CardioSportKind, Int) -> Unit = { _, _ -> },
    onEditWorkout: (Workout) -> Unit,
    onDismissLogSheet: () -> Unit,
    onSaveAndCloseLogSheet: () -> Unit,
    onDeleteWorkout: (String) -> Unit,
    onClearRestoredDraft: () -> Unit,
    onUpdateDraft: ((Workout) -> Workout) -> Unit,
    onToggleSetDone: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onDeleteSetWithUndo: (String, String) -> Unit = { _, _ -> },
    onDeleteExerciseWithUndo: (String) -> Unit = {},
    onDismissLogUndo: () -> Unit = {},
    onConsumeScrollToExercise: () -> Unit = {},
    onSetCustomPart: (String, String) -> Unit = { _, _ -> },
    onStartTimedRun: (String, String, String, Int) -> Unit = { _, _, _, _ -> },
    onResetTimedRun: () -> Unit = {},
    onStopTimedRun: () -> Unit = {},
    onSetTimedExercise: (String, Boolean) -> Unit = { _, _ -> },
    onOpenReadOnlySummary: (Workout) -> Unit = {},
    onOpenExerciseInLog: (String) -> Unit = {},
    onAddWater: (Int) -> Unit = {},
    onCheckSupplementFromHome: (Supplement) -> Unit = {},
    onDismissHomeUndo: () -> Unit = {},
    onSaveHomeLayout: (String, String) -> Unit = { _, _ -> },
    onSaveMood: (MoodEntry) -> Unit = {},
    onSaveHabitLayout: (String, String) -> Unit = { _, _ -> },
    onRequestExtraHabitHcPermission: (HabitKind) -> Unit = {},
    onReturnFromSummaryToEdit: () -> Unit = {},
    onUpdateSummaryMood: (Int?) -> Unit = {},
    onUpdateSummaryNote: (String) -> Unit = {},
    onConfirmSummary: () -> Unit = {},
    onSetExerciseUnit: (String, Boolean) -> Unit,
    onSetPlateConfig: (String, PlateCfg?) -> Unit,
    onSetExerciseTarget: (String, Double?) -> Unit,
    onTriggerAutoRest: (Exercise, Int, SetRow) -> Unit,
    onStartRest: (Int, String) -> Unit,
    onSelectRestPreset: (Int) -> Unit,
    onAdjustRest: (Int) -> Unit,
    onStopRest: () -> Unit,
    onLogWeightKg: (Double, String) -> Unit,
    onDeleteWeight: (String) -> Unit,
    onAddMealEntry: (String, Nutrition, Double, DietMeal, String?, String, String?) -> Unit,
    onDeleteMealEntry: (String) -> Unit,
    onSaveFood: (FoodItem) -> Unit,
    onDeleteFood: (String) -> Unit = {},
    onUpdateDietGoal: (DietGoal) -> Unit,
    onLookupBarcode: suspend (String, Boolean) -> BarcodeLookupResult,
    onSaveSupplement: (Supplement) -> Unit,
    onDeleteSupplement: (String) -> Unit,
    onToggleSupplement: (Supplement) -> Unit,
    onDismissDietUndo: () -> Unit = {},
    onDismissProgressUndo: () -> Unit = {},
    onToggleFollowRace: (String) -> Unit,
    onRefreshLive: () -> Unit,
    onRefreshDouyinRank: (Boolean) -> Unit,
    onUpdateNickname: (String) -> Unit,
    onSetGlobalLb: (Boolean) -> Unit,
    onSetPerExerciseUnit: (Boolean) -> Unit,
    onSetAppearance: (AppearanceMode) -> Unit,
    onSetSkin: (AppSkin) -> Unit,
    onSetCycle: (Cycle) -> Unit,
    onSetAutoRest: (Boolean) -> Unit,
    onSetRestVibrate: (Boolean) -> Unit = {},
    onSetRestVoiceMode: (RestVoiceMode) -> Unit = {},
    onSetReminder: (Boolean, Int, Int) -> Unit,
    onTapHealthData: () -> Unit,
    onSaveManualSleep: (String, Long, Long, Int, Int) -> Unit,
    onDeleteManualSleep: (String) -> Unit,
    onSaveManualRhr: (Int) -> Unit,
    onMarkXiaomiStepTipShown: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onExportBackupFile: () -> Unit,
    onImportBackupFile: () -> Unit,
    onPasteBackupJson: (String) -> Unit,
    onClearData: (Boolean, Boolean, Boolean, (ClearDataUndoSnapshot) -> Unit) -> Unit,
    onRestoreClearedData: (ClearDataUndoSnapshot) -> Unit,
    onClearToast: () -> Unit,
    onShowToast: (String) -> Unit = {},
    onOpenLogSheetWithGym: (GymRef) -> Unit = {},
    onRefreshGlobe: (Boolean) -> Unit = {},
    onMarkGlobeSeen: () -> Unit = {},
    onClearGlobeBadKeyError: () -> Unit = {},
    onSetGlobePublic: (Boolean) -> Unit = {},
    onSetGlobeShareOption: (Int) -> Unit = {},
    onAgreeCommunityGuidelines: () -> Unit = {},
    onSetLifterChar: (LifterChar) -> Unit = {},
    onRequestLocationPermission: () -> Unit = {},
    onRequestFineLocationPermission: ((Boolean) -> Unit) -> Unit = {},
    onFetchFreshPreciseLocation: suspend () -> PreciseLocationResult = { PreciseLocationResult.NeedsFinePermission },
    onReverseGeocodeCity: suspend (Double, Double) -> String = { _, _ -> "" },
    onRequestPickGymPhotoGallery: (String) -> Unit = {},
    onRequestTakeGymPhotoCamera: (String) -> Unit = {},
    onFixGymLocation: suspend (String, Double, Double, String) -> Boolean = { _, _, _, _ -> false },
    onSubmitUgcReport: suspend (UgcReportTarget, ReportReason) -> Boolean = { _, _ -> false },
    onBlockUgcUser: (String, String) -> Unit = { _, _ -> },
    onUnblockUgcUser: (String) -> Unit = {},
    onDeleteMyGlobeData: suspend () -> Boolean = { false },
    onFetchUserToday: suspend (String) -> TodayItem? = { null },
    staticGlobeSpinDeg: Double? = null
) {
    val isZh = LocalIsChinese.current
    val pagerState = rememberPagerState(initialPage = initialTab.coerceIn(0, 3), pageCount = { 4 })
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var showDietOverlay by remember { mutableStateOf(false) }
    var showGlobeOverlay by remember { mutableStateOf(false) }
    var showStartOverlay by remember { mutableStateOf(false) }
    val startOverlayState = rememberSaveableStateHolder()
    LaunchedEffect(showStartOverlay) {
        // 真正离开开始训练页后，下次进来重新按今天的计划选
        if (!showStartOverlay) startOverlayState.removeState("start")
    }
    var showCardioOverlay by remember { mutableStateOf(false) }
    var openGymPageId by remember { mutableStateOf<String?>(null) }
    var openExerciseDetail by remember { mutableStateOf<ExerciseInfo?>(null) }
    var showLifterPicker by remember { mutableStateOf(false) }
    var showTrainingShareSheet by remember { mutableStateOf(false) }
    var showBlockedUsersSheet by remember { mutableStateOf(false) }
    var showGuidelinesSheet by remember { mutableStateOf(false) }
    var dietInitialTab by remember { mutableIntStateOf(0) }
    var progressSubTab by remember { mutableIntStateOf(0) }
    var showCycleEditor by remember { mutableStateOf(false) }
    var showManualSleepSheet by remember { mutableStateOf(false) }
    var showXiaomiGuideDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            onClearToast()
        }
    }

    // 国行手机首次启用硬件计步时自动弹一次小米/红米自启动设置提示
    LaunchedEffect(state.health.state, state.settings.xiaomiStepTipShown, enableAutoDialogs) {
        if (enableAutoDialogs &&
            state.health.state == HealthConnectionState.PHONE_SENSOR &&
            !state.settings.xiaomiStepTipShown
        ) {
            showXiaomiGuideDialog = true
        }
    }

    // v1.3 底栏 4 格对齐最新 iOS：首页 / 动作库 / 进步 / 我（赛事与热门由 FeatureFlags 关闭并保留代码）
    val navItems = remember(isZh) {
        listOf(
            NavTabItem(0, if (isZh) "首页" else "Home", Icons.Rounded.Home),
            NavTabItem(1, if (isZh) "动作库" else "Library", Icons.Rounded.MenuBook),
            NavTabItem(2, if (isZh) "进步" else "Progress", Icons.Rounded.ShowChart),
            NavTabItem(3, if (isZh) "我" else "Me", Icons.Rounded.Person)
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            openExerciseDetail != null -> {
                ExerciseDetailOverlay(
                    info = openExerciseDetail!!,
                    state = state,
                    onBack = { openExerciseDetail = null },
                    staticFrameIndex = if (staticGlobeSpinDeg != null) 0 else null
                )
            }

            showCardioOverlay -> {
                CardioSessionScreen(
                    sessionState = state.cardioSession,
                    lastUsedSport = state.lastCardioSport,
                    onStartSession = onStartCardioSession,
                    onTogglePause = onToggleCardioPause,
                    onFinishAndSave = onFinishCardioAndSave,
                    onDiscardSession = onDiscardCardioSession,
                    onManualSaveCardio = onManualSaveCardio,
                    onBack = { showCardioOverlay = false }
                )
            }

            showStartOverlay -> startOverlayState.SaveableStateProvider("start") {
                StartTrainingScreen(
                    state = state,
                    initialParts = chosenParts,
                    onStartWorkout = { parts, exercises ->
                        showStartOverlay = false
                        onStartWorkoutFromPlan(parts, exercises)
                    },
                    onOpenCardio = { showCardioOverlay = true },
                    onToggleRest = onToggleRest,
                    onOpenCycleEditor = { showCycleEditor = true },
                    onInspectExercise = { info -> openExerciseDetail = info },
                    onBack = { showStartOverlay = false }
                )
            }

            openGymPageId != null -> {
                GymPageScreen(
                    gymId = openGymPageId!!,
                    gymState = state.gymState,
                    onBack = { openGymPageId = null },
                    onRefresh = onRefreshGlobe,
                    onCheckInHere = { ref ->
                        onOpenLogSheetWithGym(ref)
                    },
                    onAgreeGuidelines = onAgreeCommunityGuidelines,
                    onRequestPickPhotoFromGallery = onRequestPickGymPhotoGallery,
                    onRequestTakePhotoWithCamera = onRequestTakeGymPhotoCamera,
                    onRequestLocationPermission = onRequestLocationPermission,
                    onRequestFineLocationPermission = onRequestFineLocationPermission,
                    onFetchFreshPreciseLocation = onFetchFreshPreciseLocation,
                    onOpenAppSettings = onOpenAppSettings,
                    onFixGymLocation = onFixGymLocation,
                    onSubmitReport = onSubmitUgcReport,
                    onBlockUser = onBlockUgcUser,
                    onShowToast = onShowToast
                )
            }

            showGlobeOverlay -> {
                GlobeScreen(
                    gymState = state.gymState,
                    onClose = { showGlobeOverlay = false },
                    onRefresh = onRefreshGlobe,
                    onMarkSeen = onMarkGlobeSeen,
                    onOpenGymPage = { id -> openGymPageId = id },
                    onFetchUserToday = onFetchUserToday,
                    onSubmitReport = onSubmitUgcReport,
                    onBlockUser = onBlockUgcUser,
                    onShowToast = onShowToast,
                    onClearBadKeyError = onClearGlobeBadKeyError
                )
            }

            showDietOverlay -> {
                DietScreen(
                    state = state,
                    initialTab = dietInitialTab,
                    onBack = { showDietOverlay = false },
                    onAddMealEntry = onAddMealEntry,
                    onDeleteMealEntry = onDeleteMealEntry,
                    onSaveFood = onSaveFood,
                    onDeleteFood = onDeleteFood,
                    onUpdateGoal = onUpdateDietGoal,
                    onLookupBarcode = onLookupBarcode,
                    onSaveSupplement = onSaveSupplement,
                    onDeleteSupplement = onDeleteSupplement,
                    onToggleSupplement = onToggleSupplement,
                    onDismissDietUndo = onDismissDietUndo
                )
            }

            else -> {
                AmbientBackdrop {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        when (page) {
                            0 -> HomeScreen(
                                state = state,
                                chosenParts = chosenParts,
                                onTogglePart = onTogglePart,
                                onSelectCycleDay = onSelectCycleDay,
                                onToggleRest = onToggleRest,
                                onStartOrContinue = {
                                    if (state.cardioSession.active && !state.hasDraft) {
                                        showCardioOverlay = true
                                    } else {
                                        onOpenNewOrTodayLogSheet()
                                    }
                                },
                                onOpenStartPage = {
                                    if (state.cardioSession.active && !state.hasDraft) {
                                        showCardioOverlay = true
                                    } else {
                                        showStartOverlay = true
                                    }
                                },
                                onOpenReadOnlySummary = onOpenReadOnlySummary,
                                onOpenExerciseInLog = onOpenExerciseInLog,
                                onFinishToday = onFinishToday,
                                onOpenCycleEditor = { showCycleEditor = true },
                                onOpenWeight = {
                                    progressSubTab = 1
                                    scope.launch { pagerState.animateScrollToPage(2) }
                                },
                                onOpenDiet = {
                                    dietInitialTab = 0
                                    showDietOverlay = true
                                },
                                onOpenSupplements = {
                                    dietInitialTab = 3
                                    showDietOverlay = true
                                },
                                onOpenProgress = {
                                    progressSubTab = 0
                                    scope.launch { pagerState.animateScrollToPage(2) }
                                },
                                onTapStepsCard = onTapHealthData,
                                onTapSleepCard = { showManualSleepSheet = true },
                                onEditWorkout = onEditWorkout,
                                onAddWater = onAddWater,
                                onCheckSupplementFromHome = onCheckSupplementFromHome,
                                onDismissHomeUndo = onDismissHomeUndo,
                                onSaveHomeLayout = onSaveHomeLayout,
                                onSaveMood = onSaveMood,
                                onSaveHabitLayout = onSaveHabitLayout,
                                onRequestExtraHabitHcPermission = onRequestExtraHabitHcPermission,
                                isHomeTabActive = pagerState.currentPage == 0,
                                onOpenGlobe = { showGlobeOverlay = true },
                                staticGlobeSpinDeg = staticGlobeSpinDeg
                            )

                            1 -> ExerciseLibScreen(
                                state = state,
                                onOpenExercise = { info -> openExerciseDetail = info },
                                staticFrameIndex = if (staticGlobeSpinDeg != null) 0 else null
                            )

                            2 -> ProgressScreen(
                                state = state,
                                initialSubTab = progressSubTab,
                                onEditWorkout = onEditWorkout,
                                onSetExerciseTarget = onSetExerciseTarget,
                                onLogWeightKg = onLogWeightKg,
                                onDeleteWeight = onDeleteWeight,
                                onDismissProgressUndo = onDismissProgressUndo
                            )

                            3 -> MeScreen(
                                state = state,
                                onUpdateNickname = onUpdateNickname,
                                onEditWorkout = onEditWorkout,
                                onSetGlobalLb = onSetGlobalLb,
                                onSetPerExerciseUnit = onSetPerExerciseUnit,
                                onSetAppearance = onSetAppearance,
                                onSetSkin = onSetSkin,
                                onOpenCycleEditor = { showCycleEditor = true },
                                onSetAutoRest = onSetAutoRest,
                                onSetRestPreset = onSelectRestPreset,
                                onSetRestVibrate = onSetRestVibrate,
                                onSetRestVoiceMode = onSetRestVoiceMode,
                                onSetReminder = onSetReminder,
                                onTapHealthData = onTapHealthData,
                                onSaveManualRhr = onSaveManualRhr,
                                onOpenXiaomiGuide = { showXiaomiGuideDialog = true },
                                onExportBackupFile = onExportBackupFile,
                                onImportBackupFile = onImportBackupFile,
                                onPasteBackupJson = onPasteBackupJson,
                                onClearData = onClearData,
                                onRestoreClearedData = onRestoreClearedData,
                                onOpenLifterPicker = { showLifterPicker = true },
                                onOpenTrainingShare = { showTrainingShareSheet = true },
                                onOpenBlockedUsers = { showBlockedUsersSheet = true },
                                onOpenCommunityGuidelines = { showGuidelinesSheet = true },
                                onDeleteGlobeData = onDeleteMyGlobeData,
                                onShowToast = onShowToast
                            )
                        }
                    }

                    // 底部悬浮可拖动玻璃底栏（沿用 1.0 样式与交互）
                    FloatingGlassBottomBar(
                        items = navItems,
                        selectedIndex = pagerState.currentPage,
                        onSelect = { idx -> scope.launch { pagerState.animateScrollToPage(idx) } },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 8.dp)
        )
    }

    // B2 从底部弹出的全屏记录训练面板（显示练完小结时暂让位给小结全屏页，点「返回修改」无缝回来）
    if (state.showLogSheet && state.pendingSummary == null) {
        LogWorkoutBottomSheet(
            state = state,
            onDismiss = onDismissLogSheet,
            onSaveAndClose = onSaveAndCloseLogSheet,
            onDeleteWorkout = onDeleteWorkout,
            onClearRestoredDraft = onClearRestoredDraft,
            onUpdateDraft = onUpdateDraft,
            onToggleSetDone = onToggleSetDone,
            onDeleteSetWithUndo = onDeleteSetWithUndo,
            onDeleteExerciseWithUndo = onDeleteExerciseWithUndo,
            onDismissLogUndo = onDismissLogUndo,
            onConsumeScrollToExercise = onConsumeScrollToExercise,
            onSetCustomPart = onSetCustomPart,
            onStartTimedRun = onStartTimedRun,
            onResetTimedRun = onResetTimedRun,
            onStopTimedRun = onStopTimedRun,
            onSetTimedExercise = onSetTimedExercise,
            onSetExerciseUnit = onSetExerciseUnit,
            onSetPlateConfig = onSetPlateConfig,
            onTriggerAutoRest = onTriggerAutoRest,
            onStartRest = onStartRest,
            onSelectRestPreset = onSelectRestPreset,
            onAdjustRest = onAdjustRest,
            onStopRest = onStopRest,
            onSetGlobePublic = onSetGlobePublic,
            onAgreeCommunityGuidelines = onAgreeCommunityGuidelines,
            onRequestLocationPermission = onRequestLocationPermission,
            onRequestFineLocationPermission = onRequestFineLocationPermission,
            onFetchFreshPreciseLocation = onFetchFreshPreciseLocation,
            onOpenAppSettings = onOpenAppSettings,
            onShowToast = onShowToast,
            onReverseGeocodeCity = onReverseGeocodeCity,
            onRefreshGlobeIfNeeded = { onRefreshGlobe(false) }
        )
    }

    // 练完小结全屏页（刚练完确认 或 首页只读查看，覆盖在记录面板之上）
    state.pendingSummary?.let { pending ->
        WorkoutSummaryOverlay(
            summary = pending.summary,
            mood = pending.mood,
            note = pending.note,
            globalLb = state.settings.globalLb,
            readOnly = pending.readOnly,
            customPartMap = state.settings.customPartMap,
            onMoodChange = onUpdateSummaryMood,
            onNoteChange = onUpdateSummaryNote,
            onBack = onReturnFromSummaryToEdit,
            onConfirm = onConfirmSummary
        )
    }

    // 打卡地球：我的打卡小人
    if (showLifterPicker) {
        LifterPickerBottomSheet(
            selectedChar = state.gymState.lifterChar,
            onSelectChar = onSetLifterChar,
            onDismiss = { showLifterPicker = false }
        )
    }

    // 打卡地球：训练公开档位
    if (showTrainingShareSheet) {
        TrainingShareBottomSheet(
            isPublic = state.gymState.isPublic,
            shareLevel = state.gymState.shareLevel,
            onSelectOption = onSetGlobeShareOption,
            onDismiss = { showTrainingShareSheet = false }
        )
    }

    // 打卡地球：已屏蔽的用户
    if (showBlockedUsersSheet) {
        BlockedUsersBottomSheet(
            blockedUids = state.gymState.blockedUids,
            blockedNames = state.gymState.blockedNames,
            onUnblock = onUnblockUgcUser,
            onDismiss = { showBlockedUsersSheet = false }
        )
    }

    // 打卡地球：社区规则
    if (showGuidelinesSheet) {
        CommunityGuidelinesBottomSheet(
            onAgree = {
                onAgreeCommunityGuidelines()
                showGuidelinesSheet = false
            },
            onDismiss = { showGuidelinesSheet = false }
        )
    }

    // 分化周期 / 训练计划设置面板
    if (showCycleEditor) {
        CycleEditorModal(
            cycle = state.settings.cycle,
            customPartMap = state.settings.customPartMap,
            onDismiss = { showCycleEditor = false },
            onSave = onSetCycle
        )
    }

    // 手动记录昨晚睡眠面板（归属醒来当天）
    if (showManualSleepSheet) {
        val todaySleep = state.health.sleep7Nights.firstOrNull { it.day == state.today && it.asleepMinutes > 0 }
        ManualSleepBottomSheet(
            day = state.today,
            existing = todaySleep,
            defaultBedMin = state.settings.plannedSleepBedMin,
            defaultWakeMin = state.settings.plannedSleepWakeMin,
            onDismiss = { showManualSleepSheet = false },
            onSave = { startMs, endMs, bedMin, wakeMin ->
                onSaveManualSleep(state.today, startMs, endMs, bedMin, wakeMin)
            },
            onDelete = {
                onDeleteManualSleep(state.today)
            }
        )
    }

    // 小米/红米自启动与省电策略引导弹窗
    if (showXiaomiGuideDialog) {
        XiaomiStepGuideDialog(
            onDismiss = {
                showXiaomiGuideDialog = false
                if (!state.settings.xiaomiStepTipShown) {
                    onMarkXiaomiStepTipShown()
                }
            },
            onOpenAppSettings = {
                if (!state.settings.xiaomiStepTipShown) {
                    onMarkXiaomiStepTipShown()
                }
                onOpenAppSettings()
            }
        )
    }
}
