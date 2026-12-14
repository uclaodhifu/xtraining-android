package com.kaigreen.xtraining.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kaigreen.xtraining.data.AppSkin
import com.kaigreen.xtraining.data.AppearanceMode
import com.kaigreen.xtraining.data.BarcodeLookupResult
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.diet.DietScreen
import com.kaigreen.xtraining.ui.home.HomeScreen
import com.kaigreen.xtraining.ui.log.LogScreen
import com.kaigreen.xtraining.ui.me.CycleEditorModal
import com.kaigreen.xtraining.ui.me.MeScreen
import com.kaigreen.xtraining.ui.progress.ProgressScreen
import com.kaigreen.xtraining.ui.races.RacesScreen
import com.kaigreen.xtraining.ui.theme.*
import kotlinx.coroutines.launch

/**
 * 根容器：5 Tab HorizontalPager（首页 / 记录 / 进步 / 赛事 / 我）+ 可拖动液态玻璃浮动底栏
 */
@Composable
fun RootScreen(
    state: UiState,
    chosenParts: List<String>,
    initialTab: Int = 0,
    enableLivePolling: Boolean = true,
    onTogglePart: (String) -> Unit,
    onSelectCycleDay: (Int) -> Unit,
    onToggleRest: () -> Unit,
    onFinishToday: () -> Unit,
    onPrepareDraft: () -> Unit,
    onEditWorkout: (Workout) -> Unit,
    onUpdateDraft: ((Workout) -> Workout) -> Unit,
    onSaveDraft: () -> Unit,
    onSetExerciseUnit: (String, Boolean) -> Unit,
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
    onUpdateDietGoal: (DietGoal) -> Unit,
    onLookupBarcode: suspend (String, Boolean) -> BarcodeLookupResult,
    onSaveSupplement: (Supplement) -> Unit,
    onDeleteSupplement: (String) -> Unit,
    onToggleSupplement: (Supplement) -> Unit,
    onToggleFollowRace: (String) -> Unit,
    onRefreshLive: () -> Unit,
    onUpdateNickname: (String) -> Unit,
    onSetGlobalLb: (Boolean) -> Unit,
    onSetPerExerciseUnit: (Boolean) -> Unit,
    onSetAppearance: (AppearanceMode) -> Unit,
    onSetSkin: (AppSkin) -> Unit,
    onSetCycle: (Cycle) -> Unit,
    onSetAutoRest: (Boolean) -> Unit,
    onSetReminder: (Boolean, Int, Int) -> Unit,
    onConnectHealth: () -> Unit,
    onExportBackupFile: () -> Unit,
    onImportBackupFile: () -> Unit,
    onPasteBackupJson: (String) -> Unit,
    onClearToast: () -> Unit
) {
    val isZh = LocalIsChinese.current
    val pagerState = rememberPagerState(initialPage = initialTab.coerceIn(0, 4), pageCount = { 5 })
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var showDietOverlay by remember { mutableStateOf(false) }
    var dietInitialTab by remember { mutableIntStateOf(0) }
    var progressSubTab by remember { mutableIntStateOf(0) }
    var showCycleEditor by remember { mutableStateOf(false) }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            onClearToast()
        }
    }

    val navItems = remember(isZh) {
        listOf(
            NavTabItem(0, if (isZh) "首页" else "Home", Icons.Rounded.Home),
            NavTabItem(1, if (isZh) "记录" else "Log", Icons.Rounded.FitnessCenter),
            NavTabItem(2, if (isZh) "进步" else "Progress", Icons.Rounded.ShowChart),
            NavTabItem(3, if (isZh) "赛事" else "Races", Icons.Rounded.EmojiEvents),
            NavTabItem(4, if (isZh) "我" else "Me", Icons.Rounded.Person)
        )
    }

    if (showDietOverlay) {
        DietScreen(
            state = state,
            initialTab = dietInitialTab,
            onBack = { showDietOverlay = false },
            onAddMealEntry = onAddMealEntry,
            onDeleteMealEntry = onDeleteMealEntry,
            onSaveFood = onSaveFood,
            onUpdateGoal = onUpdateDietGoal,
            onLookupBarcode = onLookupBarcode,
            onSaveSupplement = onSaveSupplement,
            onDeleteSupplement = onDeleteSupplement,
            onToggleSupplement = onToggleSupplement
        )
    } else {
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
                            onPrepareDraft()
                            scope.launch { pagerState.animateScrollToPage(1) }
                        },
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
                        onConnectHealth = onConnectHealth,
                        onEditWorkout = { w ->
                            onEditWorkout(w)
                            scope.launch { pagerState.animateScrollToPage(1) }
                        }
                    )

                    1 -> LogScreen(
                        state = state,
                        onEnsureDraft = onPrepareDraft,
                        onUpdateDraft = onUpdateDraft,
                        onSaveDraft = onSaveDraft,
                        onSetExerciseUnit = onSetExerciseUnit,
                        onTriggerAutoRest = onTriggerAutoRest,
                        onStartRest = onStartRest,
                        onSelectRestPreset = onSelectRestPreset,
                        onAdjustRest = onAdjustRest,
                        onStopRest = onStopRest
                    )

                    2 -> ProgressScreen(
                        state = state,
                        initialSubTab = progressSubTab,
                        onLogWeightKg = onLogWeightKg,
                        onDeleteWeight = onDeleteWeight
                    )

                    3 -> RacesScreen(
                        state = state,
                        onToggleFollow = onToggleFollowRace,
                        onRefreshLive = onRefreshLive,
                        enableLivePolling = enableLivePolling
                    )

                    4 -> MeScreen(
                        state = state,
                        onUpdateNickname = onUpdateNickname,
                        onSetGlobalLb = onSetGlobalLb,
                        onSetPerExerciseUnit = onSetPerExerciseUnit,
                        onSetAppearance = onSetAppearance,
                        onSetSkin = onSetSkin,
                        onOpenCycleEditor = { showCycleEditor = true },
                        onSetAutoRest = onSetAutoRest,
                        onSetReminder = onSetReminder,
                        onConnectHealth = onConnectHealth,
                        onExportBackupFile = onExportBackupFile,
                        onImportBackupFile = onImportBackupFile,
                        onPasteBackupJson = onPasteBackupJson
                    )
                }
            }

            // 底部悬浮可拖动玻璃底栏
            FloatingGlassBottomBar(
                items = navItems,
                selectedIndex = pagerState.currentPage,
                onSelect = { idx -> scope.launch { pagerState.animateScrollToPage(idx) } },
                modifier = Modifier.align(Alignment.BottomCenter)
            )

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 8.dp)
            )
        }
    }

    if (showCycleEditor) {
        CycleEditorModal(
            cycle = state.settings.cycle,
            onDismiss = { showCycleEditor = false },
            onSave = onSetCycle
        )
    }
}
