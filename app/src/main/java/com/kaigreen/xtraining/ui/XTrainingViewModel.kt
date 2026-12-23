package com.kaigreen.xtraining.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kaigreen.xtraining.data.*
import com.kaigreen.xtraining.data.globe.*
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.service.CardioTimerService
import com.kaigreen.xtraining.service.CycleReminderWorker
import com.kaigreen.xtraining.service.RestTimerService
import com.kaigreen.xtraining.service.RestTimerState
import com.kaigreen.xtraining.service.StepSampleWorker
import com.kaigreen.xtraining.ui.log.EntryFlowLogic
import com.kaigreen.xtraining.ui.log.WorkoutSummary
import com.kaigreen.xtraining.ui.theme.UndoItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.max

/** 练完小结弹窗状态（支持刚练完确认与首页只读查看两种模式） */
data class PendingSummaryState(
    val workout: Workout,
    val summary: WorkoutSummary,
    val mood: Int?,
    val note: String,
    val readOnly: Boolean
)

/** 清空数据后在弹窗关闭前可供一键撤销的快照（C9 + v1.3 喝水/心情/计时映射/首页与习惯布局） */
data class ClearDataUndoSnapshot(
    val workouts: List<Workout>,
    val weights: List<WeightRow>,
    val restDays: Set<String>,
    val doneDays: Set<String>,
    val waterByDay: Map<String, Int> = emptyMap(),
    val moodByDay: Map<String, MoodEntry> = emptyMap(),
    val timedMap: Map<String, Boolean> = emptyMap(),
    val homeOrderRaw: String = "",
    val homeHiddenRaw: String = "",
    val habitOrderRaw: String = "",
    val habitHiddenRaw: String = "",
    val clearedWorkouts: Boolean = true,
    val clearedWeights: Boolean = true,
    val clearedDays: Boolean = true,
    val draft: Workout? = null,
    val cardioSession: CardioSessionState? = null
)

data class UiState(
    val workouts: List<Workout> = emptyList(),
    val weights: List<WeightRow> = emptyList(),
    val foods: List<FoodItem> = emptyList(),
    val builtinFoods: List<BuiltinFood> = BuiltinSeedData.builtinFoods,
    val mealEntries: List<MealEntry> = emptyList(),
    val supplements: List<Supplement> = emptyList(),
    val intakeLogs: List<IntakeLog> = emptyList(),
    val settings: UserSettings = UserSettings(),
    val health: HealthSnapshot = HealthSnapshot(),
    val events: List<RaceEvent> = BuiltinSeedData.fallbackEvents,
    val liveStatus: Map<String, LiveInfo> = emptyMap(),
    val science: ScienceDoc = BuiltinSeedData.fallbackScience,
    val douyinRank: DouyinRankPayload = defaultDouyinRankPayload(),
    val douyinRankRefreshing: Boolean = false,
    val restTimer: RestTimerState = RestTimerState(),
    val cardioSession: CardioSessionState = CardioSessionState(),
    val lastCardioSport: CardioSportKind = CardioSportKind.RUN,
    val pickedParts: List<String>? = null,
    val hasDraft: Boolean = false,
    val activeDraft: Workout? = null,
    val activeTimedRun: ActiveTimedRun? = null,
    val editingExistingOriginal: Workout? = null,
    val pendingSummary: PendingSummaryState? = null,
    val activeSetId: String? = null,
    val logUndoItem: UndoItem? = null,
    val homeUndoItem: UndoItem? = null,
    val dietUndoItem: UndoItem? = null,
    val progressUndoItem: UndoItem? = null,
    val scrollToExerciseId: String? = null,
    val draftRestoredBanner: Boolean = false,
    val showLogSheet: Boolean = false,
    val autoRestBanner: String? = null,
    val toastMessage: String? = null,
    val gymState: GymState = GymState()
) {
    val today: String get() = Day.today

    val isEditingExisting: Boolean get() = editingExistingOriginal != null

    val todaysWorkouts: List<Workout>
        get() = workouts.filter { it.date == today && it.exercises.isNotEmpty() }

    val latestWeight: WeightRow? get() = weights.lastOrNull()

    val streakDays: Int
        get() {
            val days = workouts.filter { it.exercises.isNotEmpty() }.map { it.date }.toHashSet()
            if (days.isEmpty()) return 0
            var cursor = if (today in days) today else Day.add(today, -1)
            var count = 0
            while (cursor in days) {
                count++
                cursor = Day.add(cursor, -1)
            }
            return count
        }

    val sets7Days: Int
        get() = workouts
            .filter { Day.between(it.date, today) in 0..6 }
            .sumOf { AutoRest.doneSetCount(it, settings.customPartMap) }

    val weekDaysTrained: Int
        get() {
            val mon = Day.weekStart(today)
            return workouts
                .filter { it.date >= mon && it.date <= today && it.exercises.isNotEmpty() }
                .map { it.date }
                .distinct()
                .size
        }

    val todayMealEntries: List<MealEntry>
        get() = mealEntries.filter { it.day == today }

    val todayNutrition: Nutrition
        get() = todayMealEntries.fold(Nutrition()) { acc, item -> acc + item.total }

    val todayTrainingTier: DietTrainingTier
        get() {
            val parts = todaysWorkouts.flatMap { it.parts }.ifEmpty {
                pickedParts ?: if (settings.cycle.on) settings.cycle.stepFor(today) else emptyList()
            }
            return DietTrainingTier.fromParts(parts)
        }

    val todayDietTarget: Nutrition
        get() = settings.dietGoal.resolvedTargets(todayTrainingTier, latestWeight?.kg ?: health.latestWeightKg)

    fun previousSets(exerciseName: String, beforeDay: String = today, skipWorkoutId: String? = null): List<SetRow>? {
        return AutoRest.previousSets(workouts, exerciseName, beforeDay, skipWorkoutId, settings.customPartMap)
    }

    fun allTimeBestBefore(exerciseName: String, beforeDay: String = today, skipWorkoutId: String? = null): Double? {
        return workouts
            .filter { it.id != skipWorkoutId && it.date < beforeDay }
            .flatMap { w -> performed(w, exerciseName) }
            .mapNotNull { ProgressJudge.best(it)?.weight }
            .filter { it > 0.0 }
            .maxOrNull()
    }

    private fun performed(w: Workout, exerciseName: String): List<List<SetRow>> =
        w.exercises.filter { it.name == exerciseName }
            .map { AutoRest.performedSets(it, w, settings.customPartMap) }

    /** 这个动作以前每次做完的组（旧 → 新）；记录页、首页共用 */
    fun historySetsAsc(exerciseName: String, beforeDay: String = today, skipWorkoutId: String? = null): List<List<SetRow>> =
        workouts
            .filter { it.id != skipWorkoutId && it.date < beforeDay }
            .sortedWith(compareBy<Workout> { it.date }.thenBy { it.createdAt })
            .mapNotNull { w -> performed(w, exerciseName).firstOrNull { it.isNotEmpty() } }

    /** 之前已连续退步、这次按计划减载：各页都不算退步 */
    fun deloadPlanned(exerciseName: String, beforeDay: String = today, skipWorkoutId: String? = null): Boolean =
        ProgressJudge.deloadDue(historySetsAsc(exerciseName, beforeDay, skipWorkoutId).map { ProgressJudge.best(it) })

    fun isLbFor(exerciseName: String): Boolean =
        WU.isLbForExercise(exerciseName, settings.globalLb, settings.perExerciseUnit, settings.exerciseUnits)

    fun topPR(): Triple<String, Double, String>? {
        val bestByEx = mutableMapOf<String, Pair<Double, String>>()
        for (w in workouts.sortedBy { it.date }) {
            for (ex in w.exercises) {
                if (ex.isCardio(settings.customPartMap) ||
                    TimedExercise.isTimed(ex.name, settings.timedMap, settings.customPartMap) ||
                    ex.name.isBlank()
                ) continue
                val b = ProgressJudge.best(AutoRest.performedSets(ex, w, settings.customPartMap))?.weight ?: 0.0
                if (b <= 0.0) continue
                val old = bestByEx[ex.name]
                if (old == null || b > old.first + 0.001) {
                    bestByEx[ex.name] = b to w.date
                }
            }
        }
        val pinned = settings.prPinned?.let { name -> bestByEx[name]?.let { Triple(name, it.first, it.second) } }
        if (pinned != null) return pinned
        return bestByEx.entries
            .sortedWith(compareByDescending<Map.Entry<String, Pair<Double, String>>> { it.value.second }.thenByDescending { it.value.first })
            .firstOrNull()
            ?.let { Triple(it.key, it.value.first, it.value.second) }
    }

    companion object {
        private val rankJson = Json { ignoreUnknownKeys = true; isLenient = true }
        fun defaultDouyinRankPayload(): DouyinRankPayload =
            runCatching { rankJson.decodeFromString(DouyinRankPayload.serializer(), DouyinRankLogic.defaultDouyinRankJSON) }
                .getOrDefault(DouyinRankPayload())
    }
}

class XTrainingViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.get(application)
    private val dao = db.dao()
    private val settingsStore = SettingsStore(application)
    private val activeWorkoutRepo = ActiveWorkoutRepository.get(application)
    val healthRepo = HealthConnectRepo(application)
    val gymStore = GymStore(
        context = application,
        scope = viewModelScope,
        nicknameProvider = { uiState.value.settings.nickname },
        customPartMapProvider = { uiState.value.settings.customPartMap },
        isLbForProvider = { ex -> uiState.value.isLbFor(ex) }
    )

    private val rankCachePrefs = application.getSharedPreferences("xt_douyin_rank_cache", Application.MODE_PRIVATE)
    private val rankJson = Json { ignoreUnknownKeys = true; isLenient = true }

    private val _builtinFoods = MutableStateFlow(BuiltinSeedData.builtinFoods)
    private val _events = MutableStateFlow(BuiltinSeedData.fallbackEvents)
    private val _liveStatus = MutableStateFlow<Map<String, LiveInfo>>(emptyMap())
    private val _science = MutableStateFlow(BuiltinSeedData.fallbackScience)
    private val _douyinRank = MutableStateFlow(loadInitialDouyinRank())
    private val _douyinRankRefreshing = MutableStateFlow(false)
    private var lastDouyinRefreshMs: Long = 0L

    private val _hcRaw = MutableStateFlow(HealthSnapshot())
    private val _pickedParts = MutableStateFlow<List<String>?>(null)
    private val _editingOriginal = MutableStateFlow<Workout?>(null)
    private val _draftRestoredBanner = MutableStateFlow(false)
    private val _showLogSheet = MutableStateFlow(false)
    private val _autoRestBanner = MutableStateFlow<String?>(null)
    private val _toastMessage = MutableStateFlow<String?>(null)
    private val _lastDoneExerciseId = MutableStateFlow<String?>(null)
    private val _lastRestTrigger = MutableStateFlow<EntryFlowLogic.RestTrigger?>(null)
    private val _autoRestFired = MutableStateFlow<Set<String>>(emptySet())
    private val _logUndoItem = MutableStateFlow<UndoItem?>(null)
    private val _homeUndoItem = MutableStateFlow<UndoItem?>(null)
    private val _dietUndoItem = MutableStateFlow<UndoItem?>(null)
    private val _progressUndoItem = MutableStateFlow<UndoItem?>(null)
    private val _lastCardioSport = MutableStateFlow(CardioTimerService.readLastUsedSport(application))
    private val _scrollToExerciseId = MutableStateFlow<String?>(null)
    private val _pendingSummary = MutableStateFlow<PendingSummaryState?>(null)

    private var draftSaveJob: Job? = null
    private var restSyncJob: Job? = null
    private var scrollToExJob: Job? = null
    private var isCommittingSummary: Boolean = false
    private val committedCardioSessionIds = HashSet<String>()

    private val dbCombined = combine(
        dao.observeWorkouts().mapWorkouts(),
        dao.observeWeights().mapWeights(),
        dao.observeFoods().mapFoods(),
        dao.observeMealEntries().mapMealEntries(),
        dao.observeSupplements().mapSupplements()
    ) { workouts, weights, foods, meals, supps ->
        DbBundle(workouts, weights, foods, meals, supps)
    }

    private val healthCombined: Flow<HealthSnapshot> = combine(
        _hcRaw,
        dao.observeStepSamples(),
        dao.observeManualSleeps(),
        dao.observeManualRhr()
    ) { hc, samples, sleeps, rhrs ->
        HealthSnapshotMerger.merge(
            hcSnapshot = hc,
            stepSensorSupported = healthRepo.isStepSensorSupported(),
            stepPermissionGranted = healthRepo.isActivityRecognitionGranted(),
            stepSamples = samples.map { StepSample(it.epochMs, it.counter) },
            manualSleeps = sleeps,
            manualRhrs = rhrs
        )
    }

    private val remoteCombined = combine(
        _builtinFoods,
        _events,
        _liveStatus,
        _science,
        combine(_douyinRank, _douyinRankRefreshing) { r, f -> r to f }
    ) { bFoods, events, live, science, rankPair ->
        RemoteBundle(bFoods, events, live, science, rankPair.first, rankPair.second)
    }

    private val extraUndosAndCardio = combine(
        _dietUndoItem,
        _progressUndoItem,
        CardioTimerService.state,
        _lastCardioSport
    ) { dietU, progU, cardioS, lastSport ->
        ExtraUndoCardioBundle(dietU, progU, cardioS, lastSport)
    }

    private val flowTracking = combine(
        _lastDoneExerciseId,
        _lastRestTrigger,
        _autoRestFired,
        combine(_logUndoItem, _homeUndoItem, extraUndosAndCardio) { logU, homeU, ex -> Triple(logU, homeU, ex) },
        combine(_scrollToExerciseId, activeWorkoutRepo.activeTimedRun, _pendingSummary) { scrollEx, timedRun, summary ->
            Triple(scrollEx, timedRun, summary)
        }
    ) { lastEx, trig, fired, undos, extra ->
        FlowTrackBundle(
            lastDoneExerciseId = lastEx,
            lastRestTrigger = trig,
            autoRestFired = fired,
            logUndoItem = undos.first,
            homeUndoItem = undos.second,
            dietUndoItem = undos.third.dietUndo,
            progressUndoItem = undos.third.progressUndo,
            cardioSession = undos.third.cardioSession,
            lastCardioSport = undos.third.lastCardioSport,
            scrollToExerciseId = extra.first,
            activeTimedRun = extra.second,
            pendingSummary = extra.third
        )
    }

    private val logSheetOverlay = combine(
        _pickedParts,
        activeWorkoutRepo.hasDraft,
        activeWorkoutRepo.activeDraft,
        _editingOriginal,
        combine(
            combine(_draftRestoredBanner, _showLogSheet, _autoRestBanner, _toastMessage, RestTimerService.state) { restB, show, autoR, toast, timer ->
                SubOverlay(restB, show, autoR, toast, timer)
            },
            flowTracking
        ) { sub, track -> sub to track }
    ) { picked, hasD, draft, orig, subAndTrack ->
        val (sub, track) = subAndTrack
        OverlayBundle(
            picked = picked,
            hasDraft = hasD,
            draft = draft,
            editingOriginal = orig,
            draftRestoredBanner = sub.restored,
            showLogSheet = sub.showSheet,
            banner = sub.autoBanner,
            toast = sub.toast,
            rest = sub.timer,
            track = track
        )
    }

    val uiState: StateFlow<UiState> = combine(
        dbCombined,
        dao.observeIntakeLogs().mapIntakeLogs(),
        settingsStore.settingsFlow,
        combine(healthCombined, remoteCombined, gymStore.state) { h, r, g -> Triple(h, r, g) },
        logSheetOverlay
    ) { dbB, logs, settings, hrg, ov ->
        val activeSetId = ov.draft?.let { d ->
            EntryFlowLogic.currentActiveSetId(
                exercises = d.exercises,
                lastDoneExerciseId = ov.track.lastDoneExerciseId,
                trigger = ov.track.lastRestTrigger,
                autoRestFired = ov.track.autoRestFired,
                customPartMap = settings.customPartMap
            )
        }
        UiState(
            workouts = dbB.workouts,
            weights = dbB.weights,
            foods = dbB.foods,
            builtinFoods = hrg.second.builtinFoods,
            mealEntries = dbB.meals,
            supplements = dbB.supplements,
            intakeLogs = logs,
            settings = settings,
            health = hrg.first,
            events = hrg.second.events,
            liveStatus = hrg.second.live,
            science = hrg.second.science,
            douyinRank = hrg.second.douyinRank,
            douyinRankRefreshing = hrg.second.douyinRefreshing,
            restTimer = ov.rest,
            cardioSession = ov.track.cardioSession,
            lastCardioSport = ov.track.lastCardioSport,
            pickedParts = ov.picked,
            hasDraft = ov.hasDraft,
            activeDraft = ov.draft,
            activeTimedRun = ov.track.activeTimedRun,
            editingExistingOriginal = ov.editingOriginal,
            pendingSummary = ov.track.pendingSummary,
            activeSetId = activeSetId,
            logUndoItem = ov.track.logUndoItem,
            homeUndoItem = ov.track.homeUndoItem,
            dietUndoItem = ov.track.dietUndoItem,
            progressUndoItem = ov.track.progressUndoItem,
            scrollToExerciseId = ov.track.scrollToExerciseId,
            draftRestoredBanner = ov.draftRestoredBanner,
            showLogSheet = ov.showLogSheet,
            autoRestBanner = ov.banner,
            toastMessage = ov.toast,
            gymState = hrg.third
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState())

    init {
        CardioTimerService.restoreIfNeeded(application)
        viewModelScope.launch {
            CardioTimerService.pendingNotificationFinish.collect { req ->
                if (req != null && CardioTimerService.claimFinish(req.sessionId)) {
                    var saved = false
                    try {
                        // 先存进训练，再清掉磁盘上的待办
                        finishCardioAndSave(req.sport, req.elapsedSec, req.sessionId, req.day)?.join()
                        CardioTimerService.consumeNotificationFinish(getApplication())
                        saved = true
                    } finally {
                        // 存到一半界面被销毁：放回去，下次打开再存
                        if (!saved) CardioTimerService.releaseFinish(req.sessionId)
                    }
                }
            }
        }
        refreshHealthAndSampleSteps()
        refreshRemoteFeeds()
        gymStore.refreshAsync(force = false)
        if (gymStore.hasCoarseLocationPermission()) {
            gymStore.locateOnce()
        }
    }

    private data class DbBundle(
        val workouts: List<Workout>,
        val weights: List<WeightRow>,
        val foods: List<FoodItem>,
        val meals: List<MealEntry>,
        val supplements: List<Supplement>
    )

    private data class RemoteBundle(
        val builtinFoods: List<BuiltinFood>,
        val events: List<RaceEvent>,
        val live: Map<String, LiveInfo>,
        val science: ScienceDoc,
        val douyinRank: DouyinRankPayload,
        val douyinRefreshing: Boolean
    )

    private data class SubOverlay(
        val restored: Boolean,
        val showSheet: Boolean,
        val autoBanner: String?,
        val toast: String?,
        val timer: RestTimerState
    )

    private data class ExtraUndoCardioBundle(
        val dietUndo: UndoItem?,
        val progressUndo: UndoItem?,
        val cardioSession: CardioSessionState,
        val lastCardioSport: CardioSportKind
    )

    private data class FlowTrackBundle(
        val lastDoneExerciseId: String?,
        val lastRestTrigger: EntryFlowLogic.RestTrigger?,
        val autoRestFired: Set<String>,
        val logUndoItem: UndoItem?,
        val homeUndoItem: UndoItem?,
        val dietUndoItem: UndoItem?,
        val progressUndoItem: UndoItem?,
        val cardioSession: CardioSessionState,
        val lastCardioSport: CardioSportKind,
        val scrollToExerciseId: String?,
        val activeTimedRun: ActiveTimedRun?,
        val pendingSummary: PendingSummaryState?
    )

    private data class OverlayBundle(
        val picked: List<String>?,
        val hasDraft: Boolean,
        val draft: Workout?,
        val editingOriginal: Workout?,
        val draftRestoredBanner: Boolean,
        val showLogSheet: Boolean,
        val banner: String?,
        val toast: String?,
        val rest: RestTimerState,
        val track: FlowTrackBundle
    )

    private fun loadInitialDouyinRank(): DouyinRankPayload {
        val cached = rankCachePrefs.getString("json", null)
        if (!cached.isNullOrBlank()) {
            runCatching { rankJson.decodeFromString(DouyinRankPayload.serializer(), cached) }
                .getOrNull()
                ?.takeIf { it.items.isNotEmpty() }
                ?.let { return it }
        }
        return UiState.defaultDouyinRankPayload()
    }

    // ---- Health Connect + Phone Step Counter + Manual Sleep & RHR ----

    fun refreshHealthAndSampleSteps() {
        viewModelScope.launch {
            val hc = healthRepo.loadHealthConnectRaw()
            _hcRaw.value = hc
            if (hc.state != HealthConnectionState.CONNECTED &&
                healthRepo.isStepSensorSupported() &&
                healthRepo.isActivityRecognitionGranted()
            ) {
                StepSampleWorker.ensureScheduled(getApplication())
                healthRepo.samplePhoneStepsAndStore(dao)
            }
        }
    }

    fun saveManualSleep(day: String, startEpochMs: Long, endEpochMs: Long, bedMin: Int, wakeMin: Int) {
        viewModelScope.launch {
            dao.upsertManualSleep(ManualSleepEntity(day = day, startEpochMs = startEpochMs, endEpochMs = endEpochMs))
            settingsStore.setPlannedSleepWindow(bedMin, wakeMin)
        }
    }

    fun deleteManualSleep(day: String) {
        viewModelScope.launch { dao.deleteManualSleep(day) }
    }

    fun saveManualRhr(bpm: Int, day: String = Day.today) {
        if (bpm !in 30..200) return
        viewModelScope.launch { dao.upsertManualRhr(ManualRhrEntity(day = day, bpm = bpm)) }
    }

    fun markXiaomiStepTipShown() {
        viewModelScope.launch { settingsStore.markXiaomiStepTipShown() }
    }

    // ---- Remote Feeds & Douyin Rank (10 min throttle) ----

    fun refreshRemoteFeeds() {
        viewModelScope.launch {
            if (FeatureFlags.racesTab) {
                launch { EventsCdn.fetchEvents()?.events?.takeIf { it.isNotEmpty() }?.let { _events.value = it } }
                launch { _liveStatus.value = EventsCdn.fetchLiveStatus() }
            }
            launch { EventsCdn.fetchScience()?.let { _science.value = it } }
            launch { EventsCdn.fetchBuiltinFoods()?.takeIf { it.isNotEmpty() }?.let { _builtinFoods.value = it } }
            if (FeatureFlags.hotTab) {
                launch { refreshDouyinRank(force = false) }
            }
        }
    }

    fun refreshDouyinRank(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && lastDouyinRefreshMs > 0 && now - lastDouyinRefreshMs < 600_000L) return
        viewModelScope.launch {
            _douyinRankRefreshing.value = true
            try {
                val fetched = EventsCdn.fetchDouyinRank()
                if (fetched != null) {
                    lastDouyinRefreshMs = System.currentTimeMillis()
                    _douyinRank.value = fetched.second
                    rankCachePrefs.edit().putString("json", fetched.first).apply()
                }
            } finally {
                _douyinRankRefreshing.value = false
            }
        }
    }

    fun refreshLiveStatus() {
        viewModelScope.launch { _liveStatus.value = EventsCdn.fetchLiveStatus() }
    }

    fun clearToast() { _toastMessage.value = null }
    fun showToast(msg: String) { _toastMessage.value = msg }

    // ---- Home & Cycle ----

    fun togglePickedPart(part: String) {
        val st = uiState.value
        val cur = (st.pickedParts ?: resolvedChosenParts(st)).toMutableList()
        if (part in cur) cur.remove(part) else cur.add(part)
        _pickedParts.value = Parts.sortParts(cur)
    }

    fun selectCycleStepAsToday(stepIndex: Int) {
        viewModelScope.launch {
            val c = uiState.value.settings.cycle
            settingsStore.setCycle(c.copy(start = Cycle.startFor(stepIndex)))
            _pickedParts.value = null
        }
    }

    fun toggleTodayRest() {
        viewModelScope.launch {
            val today = Day.today
            val isRest = today in uiState.value.settings.restDays
            settingsStore.toggleRestDay(today, !isRest)
            if (!isRest) _pickedParts.value = null
        }
    }

    fun setTodayDone(done: Boolean) {
        viewModelScope.launch { settingsStore.setDoneDay(Day.today, done) }
    }

    fun resolvedChosenParts(st: UiState): List<String> {
        st.pickedParts?.let { return it }
        val cy = st.settings.cycle
        if (cy.on && (cy.isWeekly || cy.start.isNotBlank())) {
            return cy.effectiveParts(cy.index(st.today), st.settings.customPartMap)
        }
        val todayParts = st.todaysWorkouts.flatMap { it.parts }
        return if (todayParts.isNotEmpty()) Parts.sortParts(todayParts) else emptyList()
    }

    // ---- Bottom Sheet Workout Logging + Auto Draft (C1) + Edit Existing (C2) ----

    fun refreshActiveDraftFromDisk() {
        val loaded = activeWorkoutRepo.refreshFromDisk(Day.today)
        if (_editingOriginal.value != null) return
        if (loaded != null) {
            seedAutoRestFired(loaded, uiState.value.settings.customPartMap)
            restoreFlowAnchors(loaded)
        } else if (activeWorkoutRepo.activeDraft.value == null) {
            // 草稿已过期或已保存：不留一个编辑不了的空面板
            _showLogSheet.value = false
        }
    }

    /** 恢复草稿时让高亮继续跟着休息条 / 通知里的「下一组」，而不是跳回第一个没做完的动作 */
    private fun restoreFlowAnchors(draft: Workout) {
        val ids = draft.exercises.map { it.localId }.toSet()
        val rest = RestTimerService.state.value
        if (rest.active && rest.fromTrigger && rest.nextExerciseId in ids) {
            if (_lastRestTrigger.value?.setId != rest.pendingUncheckedSetId || rest.pendingUncheckedSetId == null) {
                _lastRestTrigger.value = null
            }
            _lastDoneExerciseId.value = rest.nextExerciseId
            return
        }
        if (_lastDoneExerciseId.value !in ids) _lastDoneExerciseId.value = null
        if (_lastRestTrigger.value?.exId !in ids) _lastRestTrigger.value = null
    }

    fun consumeScrollToExercise() {
        _scrollToExerciseId.value = null
    }

    fun dismissLogUndo() {
        _logUndoItem.value = null
    }

    fun dismissHomeUndo() {
        _homeUndoItem.value = null
    }

    /** 首页记喝水（只存本机；支持跨零点精准撤销回原来那天，连加两杯再撤销只扣最后一杯） */
    fun logWaterWithUndo(ml: Int, day: String = Day.today) {
        if (ml <= 0) return
        val capturedDay = day
        val isZh = Locale.getDefault().language.startsWith("zh")
        viewModelScope.launch { settingsStore.addWater(capturedDay, ml) }
        _homeUndoItem.value = UndoItem(
            message = if (isZh) "已记喝水 +$ml ml" else "Logged +$ml ml water",
            restore = {
                viewModelScope.launch { settingsStore.addWater(capturedDay, -ml) }
            }
        )
    }

    /** 首页「今天还差」直接勾选补剂（支持撤销：把打卡记录、剩余量、对应饮食记录一起还原） */
    fun takeSupplementFromHomeWithUndo(supp: Supplement, day: String = Day.today) {
        val capturedDay = day
        val origRemaining = supp.remaining
        val delta = max(1, ceil(supp.dose).toInt())
        val isZh = Locale.getDefault().language.startsWith("zh")
        viewModelScope.launch {
            dao.upsertIntakeLog(IntakeLog(date = capturedDay, supplementId = supp.id, status = IntakeStatus.taken).toEntity())
            origRemaining?.let { rem ->
                dao.upsertSupplement(supp.copy(remaining = max(0, rem - delta)).toEntity())
            }
            val nut = supp.nutrition ?: SupplementRules.presetNutritionForSupplement(supp.name)
            if (nut != null && nut.kcal > 0.0) {
                val entry = MealEntry(
                    day = capturedDay,
                    meal = supp.slot.mappedDietMeal,
                    name = supp.name,
                    grams = 100.0,
                    total = nut,
                    source = "supplement",
                    supplementId = supp.id,
                    unitLabel = "${WU.fmtNum(supp.dose)} ${supp.perServing}"
                )
                dao.upsertMealEntry(entry.toEntity())
            }
        }
        _homeUndoItem.value = UndoItem(
            message = if (isZh) "已打卡 ${supp.name}" else "Taken ${supp.name}",
            restore = {
                viewModelScope.launch {
                    dao.deleteIntakeLog(capturedDay, supp.id)
                    // 只把这次扣掉的量加回去，不覆盖撤销窗口内对补剂的其他修改
                    val cur = dao.getSupplement(supp.id)?.toModel()
                    val curRemaining = cur?.remaining
                    if (origRemaining != null && cur != null && curRemaining != null) {
                        val taken = origRemaining - max(0, origRemaining - delta)
                        dao.upsertSupplement(cur.copy(remaining = curRemaining + taken).toEntity())
                    }
                    dao.deleteMealEntriesForSupplement(capturedDay, "%\"supplementId\":\"${supp.id}\"%")
                }
            }
        )
    }

    fun setHomeLayout(orderRaw: String, hiddenRaw: String) =
        viewModelScope.launch { settingsStore.setHomeLayout(orderRaw, hiddenRaw) }

    fun setMood(entry: MoodEntry) =
        viewModelScope.launch { settingsStore.setMood(entry) }

    fun setHabitLayout(orderRaw: String, hiddenRaw: String) =
        viewModelScope.launch { settingsStore.setHabitLayout(orderRaw, hiddenRaw) }

    /** 从首页练中「今天的动作」点击某一行，打开记录页并滚到对应动作 */
    fun openLogSheetScrolledToExercise(exId: String) {
        openNewOrTodayWorkoutSheet()
        _scrollToExerciseId.value = exId
    }

    /**
     * 从开始训练第二页点「开始」（PR 6.1）：
     * - 若已有未保存草稿，直接打开已有草稿，绝不覆盖！
     * - 否则带着选中的部位与动作模板创建今日草稿并打开记录面板
     */
    fun startWorkoutFromPlan(parts: List<String>, exercises: List<Exercise>) {
        val st = uiState.value
        val persistedDraft = activeWorkoutRepo.refreshFromDisk(st.today)
        if (persistedDraft != null) {
            seedAutoRestFired(persistedDraft, st.settings.customPartMap)
            restoreFlowAnchors(persistedDraft)
            _logUndoItem.value = null
            _editingOriginal.value = null
            activeWorkoutRepo.setActiveWorkout(persistedDraft, editingExisting = false, persistDraftNow = false)
            _draftRestoredBanner.value = true
            _showLogSheet.value = true
            return
        }
        if (gymStore.hasCoarseLocationPermission() && gymStore.state.value.location == null) {
            gymStore.locateOnce()
        }
        val suggestedGym = gymStore.state.value.suggestion()
        val fresh = Workout(
            id = UUID.randomUUID().toString(),
            date = st.today,
            parts = Parts.sortParts(parts),
            exercises = exercises,
            gym = suggestedGym,
            createdAt = System.currentTimeMillis().toDouble()
        )
        _autoRestFired.value = emptySet()
        _lastDoneExerciseId.value = null
        _lastRestTrigger.value = null
        _logUndoItem.value = null
        _editingOriginal.value = null
        activeWorkoutRepo.setActiveWorkout(fresh, editingExisting = false, persistDraftNow = exercises.isNotEmpty())
        _draftRestoredBanner.value = false
        _showLogSheet.value = true
    }

    // ---- 有氧计时（PR 6.3） ----

    fun startCardioSession(
        sport: CardioSportKind,
        mode: CardioMode,
        goalMinutes: Int,
        interval: CardioIntervalConfig
    ) {
        _lastCardioSport.value = sport
        CardioTimerService.start(getApplication(), sport, mode, goalMinutes, interval)
    }

    fun toggleCardioPause() {
        CardioTimerService.togglePause(getApplication())
    }

    fun discardCardioSession() {
        CardioTimerService.stopAndClear(getApplication())
    }

    /** 结束有氧并保存到今天的训练（重复点击同一 sessionId 只记一次；今天有草稿则加进草稿，否则按现有规则存） */
    fun finishCardioAndSave(
        sport: CardioSportKind,
        elapsedSec: Int,
        sessionId: String,
        day: String = Day.today
    ): Job? {
        synchronized(committedCardioSessionIds) {
            if (sessionId.isNotBlank() && !committedCardioSessionIds.add(sessionId)) {
                return null
            }
        }
        CardioTimerService.stopAndClear(getApplication())
        val minutes = CardioMath.savedMinutes(elapsedSec)
        return recordCardioMinutes(sport, minutes, day)
    }

    fun logManualCardio(sport: CardioSportKind, minutes: Int) {
        if (minutes <= 0) return
        _lastCardioSport.value = sport
        CardioTimerService.saveLastUsedSport(getApplication(), sport)
        recordCardioMinutes(sport, minutes, Day.today)
    }

    private fun recordCardioMinutes(sport: CardioSportKind, minutes: Int, day: String): Job? {
        val cardioEx = Exercise(
            name = sport.zhName,
            sets = listOf(SetRow(min = minutes.toString()))
        )
        val isZh = Locale.getDefault().language.startsWith("zh")
        val append: (Workout) -> Workout = { w ->
            w.copy(parts = Parts.sortParts(w.parts + "有氧"), exercises = w.exercises + cardioEx)
        }
        // 只有当天的有氧才并进草稿；正在编辑旧训练时也不会动到那条旧训练
        if (day == Day.today && activeWorkoutRepo.updateTodayDraft(day, append) != null) {
            showToast(if (isZh) "已把 ${sport.zhName} $minutes 分钟加入当前训练" else "Added ${sport.enName} ($minutes min) to draft")
            return null
        }
        // 正开着这一天已保存的训练在改：加进正在编辑的内容并立即落库，免得关闭时被旧内容盖掉
        if (_editingOriginal.value?.date == day) {
            activeWorkoutRepo.updateActiveWorkout(transform = append)
            flushDraftImmediately()
            showToast(if (isZh) "已记录 ${sport.zhName} $minutes 分钟" else "Logged ${sport.enName} $minutes min")
            return null
        }

        return viewModelScope.launch {
            val daySaved = dao.getAllWorkouts().mapNotNull { it.toModel() }.firstOrNull { it.date == day }
            val updated = if (daySaved != null) {
                append(daySaved).copy(
                    editedAt = (System.currentTimeMillis() / 1000L).toDouble()
                )
            } else {
                Workout(
                    id = UUID.randomUUID().toString(),
                    date = day,
                    parts = listOf("有氧"),
                    exercises = listOf(cardioEx),
                    gym = gymStore.state.value.suggestion(),
                    createdAt = System.currentTimeMillis().toDouble(),
                    editedAt = (System.currentTimeMillis() / 1000L).toDouble()
                )
            }
            dao.upsertWorkout(updated.toEntity())
            showToast(if (isZh) "已记录 ${sport.zhName} $minutes 分钟" else "Logged ${sport.enName} $minutes min")
        }
    }

    fun dismissDietUndo() { _dietUndoItem.value = null }
    fun dismissProgressUndo() { _progressUndoItem.value = null }

    fun openNewOrTodayWorkoutSheet(initialParts: List<String>? = null) {
        val st = uiState.value
        // 1. 优先恢复今天未保存的草稿（C1，经全 App 共用的 ActiveWorkoutRepository）
        val persistedDraft = activeWorkoutRepo.refreshFromDisk(st.today)
        if (persistedDraft != null) {
            seedAutoRestFired(persistedDraft, st.settings.customPartMap)
            restoreFlowAnchors(persistedDraft)
            _logUndoItem.value = null
            _editingOriginal.value = null
            activeWorkoutRepo.setActiveWorkout(persistedDraft, editingExisting = false, persistDraftNow = false)
            _draftRestoredBanner.value = true
            _showLogSheet.value = true
            return
        }

        // 2. 若今日已有保存过的训练，打开编辑
        val existingToday = st.todaysWorkouts.firstOrNull()
        if (existingToday != null) {
            openExistingWorkoutSheet(existingToday)
            return
        }

        // 3. 新建今日训练（人在上次那家 1.5 公里内自动填上健身房）
        if (gymStore.hasCoarseLocationPermission() && gymStore.state.value.location == null) {
            gymStore.locateOnce()
        }
        val suggestedGym = gymStore.state.value.suggestion()
        val parts = initialParts ?: resolvedChosenParts(st)
        val fresh = Workout(
            id = UUID.randomUUID().toString(),
            date = st.today,
            parts = Parts.sortParts(parts),
            exercises = emptyList(),
            gym = suggestedGym,
            createdAt = System.currentTimeMillis().toDouble()
        )
        _autoRestFired.value = emptySet()
        _lastDoneExerciseId.value = null
        _lastRestTrigger.value = null
        _logUndoItem.value = null
        _editingOriginal.value = null
        activeWorkoutRepo.setActiveWorkout(fresh, editingExisting = false, persistDraftNow = false)
        _draftRestoredBanner.value = false
        _showLogSheet.value = true
    }

    /** 从健身房主页点「今天在这里打卡」打开记录面板并预填该健身房 */
    fun openLogSheetWithGym(gym: GymRef) {
        openNewOrTodayWorkoutSheet()
        updateDraft { it.copy(gym = gym) }
    }

    fun openExistingWorkoutSheet(workout: Workout) {
        seedAutoRestFired(workout, uiState.value.settings.customPartMap)
        _lastDoneExerciseId.value = null
        _lastRestTrigger.value = null
        _logUndoItem.value = null
        _editingOriginal.value = workout
        activeWorkoutRepo.setActiveWorkout(workout, editingExisting = true, persistDraftNow = false)
        _draftRestoredBanner.value = false
        _showLogSheet.value = true
    }

    private fun seedAutoRestFired(w: Workout, customPartMap: Map<String, String>) {
        _autoRestFired.value = AutoRest.initialFired(w, customPartMap)
    }

    fun updateDraft(transform: (Workout) -> Workout) {
        val next = activeWorkoutRepo.updateActiveWorkout(persistDraftNow = false, transform = transform) ?: return
        // 新训练改动防抖 600ms 自动原子写盘（C1）
        if (_editingOriginal.value == null) {
            scheduleDraftAutoSave()
        }
        scheduleSyncRestNextUp(immediate = false)
    }

    private fun scheduleDraftAutoSave() {
        draftSaveJob?.cancel()
        draftSaveJob = viewModelScope.launch {
            delay(600L)
            activeWorkoutRepo.persistCurrentDraftNow()
        }
    }

    /** 休息中或进行中增删改动作/组/重量时，合并 0.3s 同步下一组信息到休息条与通知，不动倒计时 endAtMs */
    private fun scheduleSyncRestNextUp(immediate: Boolean) {
        if (!RestTimerService.state.value.active || !RestTimerService.state.value.fromTrigger) return
        // 休息是今天的草稿触发的、此刻却在改旧训练：不能把旧训练的组推到休息条和通知
        if (_editingOriginal.value != null && _lastRestTrigger.value == null) return
        restSyncJob?.cancel()
        restSyncJob = viewModelScope.launch {
            if (!immediate) delay(300L)
            val st = uiState.value
            val draft = activeWorkoutRepo.activeDraft.value ?: return@launch
            val pendingId = EntryFlowLogic.pendingUncheckedSetId(
                trigger = _lastRestTrigger.value,
                exercises = draft.exercises,
                autoRestFired = _autoRestFired.value
            )
            val info = computeNextRestInfo(draft, st, _lastDoneExerciseId.value, pendingId)
            RestTimerService.updateNext(getApplication(), info, pendingId)
        }
    }

    private fun computeNextRestInfo(
        draft: Workout,
        st: UiState,
        justDoneExId: String?,
        excludingSetId: String?
    ): EntryFlowLogic.NextRestInfo {
        val isZh = Locale.getDefault().language.startsWith("zh")
        return EntryFlowLogic.nextRestInfo(
            exercises = draft.exercises,
            justDoneExId = justDoneExId,
            excludingSetId = excludingSetId,
            customPartMap = st.settings.customPartMap,
            historyPrevSets = { exName -> st.previousSets(exName, draft.date, draft.id) },
            isLbFor = { exName -> st.isLbFor(exName) },
            timedFormatter = { ex, si, resolved ->
                if (!TimedExercise.isTimed(ex.name, st.settings.timedMap, st.settings.customPartMap)) {
                    null
                } else {
                    val sec = EntryFlowLogic.timedTargetSeconds(ex, si, st.previousSets(ex.name, draft.date, draft.id))
                    TimedExercise.restDisplay(sec, resolved.weightDisplay, isZh)
                }
            }
        )
    }

    /** 开始某一组计时动作：同时只允许一组在计时，自动停掉组间休息，把开始时刻写入草稿并切换通知为「停，记下来」 */
    fun startTimedRun(exId: String, setId: String, exerciseName: String, targetSec: Int) {
        val nowWall = System.currentTimeMillis()
        val nowElapsed = android.os.SystemClock.elapsedRealtime()
        val run = ActiveTimedRun(
            exId = exId,
            setId = setId,
            exerciseName = exerciseName,
            startedWallMs = nowWall,
            startedElapsedMs = nowElapsed,
            targetSec = targetSec.coerceAtLeast(1)
        )
        // 开始计时会停掉休息，再切换为计时通知
        activeWorkoutRepo.setActiveTimedRun(run, persistDraftNow = _editingOriginal.value == null)
        RestTimerService.startTimedSet(
            context = getApplication(),
            exerciseName = exerciseName,
            targetSec = run.targetSec,
            startedAtMs = nowWall
        )
    }

    /** 重置当前正在计时的那一组 */
    fun resetTimedRun() {
        val cur = activeWorkoutRepo.activeTimedRun.value ?: return
        val nowWall = System.currentTimeMillis()
        val nowElapsed = android.os.SystemClock.elapsedRealtime()
        val restarted = cur.copy(startedWallMs = nowWall, startedElapsedMs = nowElapsed)
        activeWorkoutRepo.setActiveTimedRun(restarted, persistDraftNow = _editingOriginal.value == null)
        RestTimerService.startTimedSet(
            context = getApplication(),
            exerciseName = restarted.exerciseName,
            targetSec = restarted.targetSec,
            startedAtMs = nowWall
        )
    }

    /** 「停，记下来」：计算准确秒数写入 SetRow.r，打勾，清计时，开始下一轮休息 */
    fun stopTimedRunAndSave() {
        val st = uiState.value
        val draft = activeWorkoutRepo.activeDraft.value ?: return
        val isZh = Locale.getDefault().language.startsWith("zh")
        val completed = activeWorkoutRepo.stopTimedRunAndComplete(
            today = draft.date,
            customPartMap = st.settings.customPartMap,
            historyPrevSets = { exName -> st.previousSets(exName, draft.date, draft.id) },
            isLbFor = { exName -> st.isLbFor(exName) },
            timedFormatter = { ex, si, resolved ->
                if (!TimedExercise.isTimed(ex.name, st.settings.timedMap, st.settings.customPartMap)) {
                    null
                } else {
                    val sec = EntryFlowLogic.timedTargetSeconds(ex, si, st.previousSets(ex.name, draft.date, draft.id))
                    TimedExercise.restDisplay(sec, resolved.weightDisplay, isZh)
                }
            }
        ) ?: return

        _autoRestFired.value = _autoRestFired.value + completed.completedSetId
        _lastDoneExerciseId.value = completed.completedExerciseId
        _lastRestTrigger.value = EntryFlowLogic.RestTrigger(
            exId = completed.completedExerciseId,
            setId = completed.completedSetId,
            byCheck = true
        )
        RestTimerService.start(
            context = getApplication(),
            seconds = st.settings.restPresetSec,
            exerciseName = completed.completedExerciseName,
            fromTrigger = true,
            nextInfo = completed.nextInfo,
            pendingUncheckedSetId = null
        )
    }

    /** 静默收尾当前计时（收起页面、删动作、清空草稿、切换按次数记时调用，不留残留计时） */
    fun cancelActiveTimedRun() {
        if (activeWorkoutRepo.activeTimedRun.value != null) {
            activeWorkoutRepo.setActiveTimedRun(null, persistDraftNow = _editingOriginal.value == null)
            if (RestTimerService.state.value.timedRunning) {
                RestTimerService.endWorkoutSession(getApplication())
            }
        }
    }

    fun setTimedExercise(exName: String, timed: Boolean) {
        if (!timed && activeWorkoutRepo.activeTimedRun.value?.exerciseName == exName) {
            cancelActiveTimedRun()
        }
        viewModelScope.launch { settingsStore.setTimedExercise(exName, timed) }
    }

    /**
     * 每组打勾 / 取消勾选（PR 3.1 & 3.2）：
     * - 打勾时空格子自动填入提示值（与休息条/通知共用 EntryFlowLogic.resolveTargetValues）
     * - 非有氧组自动开始休息，并把高亮、休息条、通知三处统一指向同一个 nextRestInfo
     * - 下一组在另一个动作且当前不在输入状态时，0.35s 后自动滚到目标动作
     * - 取消勾选时回到这一组，并同步更新休息条与通知
     */
    fun toggleSetDone(exId: String, setId: String, isInputFocused: Boolean = false) {
        val st = uiState.value
        val curDraft = activeWorkoutRepo.activeDraft.value ?: return
        val exIndex = curDraft.exercises.indexOfFirst { it.localId == exId }
        if (exIndex < 0) return
        val ex = curDraft.exercises[exIndex]
        val setIndex = ex.sets.indexOfFirst { it.localId == setId }
        if (setIndex < 0) return
        val set = ex.sets[setIndex]
        val willCheck = !set.isDone

        val updatedDraft = activeWorkoutRepo.updateActiveWorkout(persistDraftNow = _editingOriginal.value == null) { w ->
            val xi = w.exercises.indexOfFirst { it.localId == exId }
            if (xi < 0) return@updateActiveWorkout w
            val curEx = w.exercises[xi]
            val si = curEx.sets.indexOfFirst { it.localId == setId }
            if (si < 0) return@updateActiveWorkout w
            val curSet = curEx.sets[si]
            val nextSet = if (willCheck) {
                val resolved = EntryFlowLogic.resolveTargetValues(
                    exercise = curEx,
                    setIndex = si,
                    historyPrevSets = st.previousSets(curEx.name, w.date, w.id),
                    inLb = st.isLbFor(curEx.name)
                )
                curSet.copy(
                    w = if (curSet.w.trim().isNotEmpty()) curSet.w else resolved.weightKg,
                    r = when {
                        curSet.r.trim().isNotEmpty() -> curSet.r
                        TimedExercise.isTimed(curEx.name, st.settings.timedMap, st.settings.customPartMap) ->
                            EntryFlowLogic.timedTargetSeconds(curEx, si, st.previousSets(curEx.name, w.date, w.id)).toString()
                        else -> resolved.repsString
                    },
                    done = true
                )
            } else {
                curSet.copy(done = false)
            }
            val nextSets = curEx.sets.toMutableList().also { it[si] = nextSet }
            val nextExs = w.exercises.toMutableList().also { it[xi] = curEx.copy(sets = nextSets) }
            w.copy(exercises = nextExs)
        } ?: return

        if (willCheck) {
            _autoRestFired.value = _autoRestFired.value + setId
            _lastDoneExerciseId.value = exId
            _lastRestTrigger.value = EntryFlowLogic.RestTrigger(exId = exId, setId = setId, byCheck = true)
            val isCardio = ex.isCardio(st.settings.customPartMap)
            if (!isCardio) {
                val nextInfo = computeNextRestInfo(updatedDraft, st, exId, excludingSetId = null)
                RestTimerService.start(
                    context = getApplication(),
                    seconds = st.settings.restPresetSec,
                    exerciseName = ex.name,
                    fromTrigger = true,
                    nextInfo = nextInfo,
                    pendingUncheckedSetId = null
                )
                val targetExId = nextInfo.nextExerciseId
                if (targetExId != null && targetExId != exId && !isInputFocused) {
                    scrollToExJob?.cancel()
                    scrollToExJob = viewModelScope.launch {
                        delay(350L)
                        _scrollToExerciseId.value = targetExId
                    }
                }
            }
        } else {
            // 取消勾选：若刚才就是由这组触发的休息，将 byCheck 置 true 以便不再排除它，三处统一回到这组
            if (_lastRestTrigger.value?.setId == setId) {
                _lastRestTrigger.value = EntryFlowLogic.RestTrigger(exId = exId, setId = setId, byCheck = true)
            }
            scheduleSyncRestNextUp(immediate = true)
        }
    }

    /** 左滑或菜单删除一组（带局部撤销：不覆盖撤销窗口内对其他组的修改） */
    fun deleteSetWithUndo(exId: String, setId: String) {
        val draft = activeWorkoutRepo.activeDraft.value ?: return
        val isZh = Locale.getDefault().language.startsWith("zh")
        val result = EntryFlowLogic.deleteSet(
            exercises = draft.exercises,
            autoRestFired = _autoRestFired.value,
            exId = exId,
            setId = setId,
            isChinese = isZh
        ) ?: return
        val (nextExs, nextFired, undo) = result
        _autoRestFired.value = nextFired
        activeWorkoutRepo.updateActiveWorkout(persistDraftNow = _editingOriginal.value == null) { w ->
            w.copy(exercises = nextExs)
        }
        scheduleSyncRestNextUp(immediate = false)
        _logUndoItem.value = UndoItem(
            message = undo.message,
            restore = {
                activeWorkoutRepo.updateActiveWorkout(persistDraftNow = _editingOriginal.value == null) { curW ->
                    val (restoredExs, restoredFired) = EntryFlowLogic.restoreSet(
                        token = undo.token,
                        exercises = curW.exercises,
                        autoRestFired = _autoRestFired.value
                    )
                    _autoRestFired.value = restoredFired
                    curW.copy(exercises = restoredExs)
                }
                scheduleSyncRestNextUp(immediate = false)
            }
        )
    }

    /** 删除整个动作（带局部撤销；若正在计该动作则先收尾计时） */
    fun deleteExerciseWithUndo(exId: String) {
        if (activeWorkoutRepo.activeTimedRun.value?.exId == exId) {
            cancelActiveTimedRun()
        }
        val draft = activeWorkoutRepo.activeDraft.value ?: return
        val isZh = Locale.getDefault().language.startsWith("zh")
        val result = EntryFlowLogic.deleteExercise(
            exercises = draft.exercises,
            autoRestFired = _autoRestFired.value,
            exId = exId,
            isChinese = isZh
        ) ?: return
        val (nextExs, nextFired, undo) = result
        _autoRestFired.value = nextFired
        activeWorkoutRepo.updateActiveWorkout(persistDraftNow = _editingOriginal.value == null) { w ->
            w.copy(exercises = nextExs)
        }
        scheduleSyncRestNextUp(immediate = false)
        _logUndoItem.value = UndoItem(
            message = undo.message,
            restore = {
                activeWorkoutRepo.updateActiveWorkout(persistDraftNow = _editingOriginal.value == null) { curW ->
                    val (restoredExs, restoredFired) = EntryFlowLogic.restoreExercise(
                        token = undo.token,
                        exercises = curW.exercises,
                        autoRestFired = _autoRestFired.value
                    )
                    _autoRestFired.value = restoredFired
                    curW.copy(exercises = restoredExs)
                }
                scheduleSyncRestNextUp(immediate = false)
            }
        )
    }

    /** 菜单「清空草稿」（带撤销，清空后撤掉休息通知） */
    fun clearDraftWithUndo() {
        if (_editingOriginal.value != null) return
        val snapshot = activeWorkoutRepo.activeDraft.value ?: return
        val firedSnapshot = _autoRestFired.value
        val isZh = Locale.getDefault().language.startsWith("zh")
        draftSaveJob?.cancel()
        RestTimerService.endWorkoutSession(getApplication())
        activeWorkoutRepo.clearDraft()
        _draftRestoredBanner.value = false
        _autoRestFired.value = emptySet()
        _lastDoneExerciseId.value = null
        _lastRestTrigger.value = null
        val st = uiState.value
        val emptyFresh = Workout(
            id = UUID.randomUUID().toString(),
            date = st.today,
            parts = Parts.sortParts(resolvedChosenParts(st)),
            exercises = emptyList(),
            gym = snapshot.gym,
            createdAt = System.currentTimeMillis().toDouble()
        )
        activeWorkoutRepo.setActiveWorkout(emptyFresh, editingExisting = false, persistDraftNow = false)
        _logUndoItem.value = UndoItem(
            message = if (isZh) "已清空草稿" else "Draft cleared",
            restore = {
                _autoRestFired.value = _autoRestFired.value + firedSnapshot
                activeWorkoutRepo.setActiveWorkout(
                    mergeRestoredDraft(snapshot, activeWorkoutRepo.activeDraft.value),
                    editingExisting = false,
                    persistDraftNow = true
                )
            }
        )
    }

    /** 撤销清空：旧草稿放回来，清空之后新填的动作和备注接在后面，两边都不丢 */
    private fun mergeRestoredDraft(old: Workout, new: Workout?): Workout {
        if (new == null || new.id == old.id) return old
        val oldIds = old.exercises.map { it.localId }.toSet()
        return old.copy(
            parts = Parts.sortParts(if (new.exercises.isEmpty()) old.parts else old.parts + new.parts),
            exercises = old.exercises + new.exercises.filter { it.localId !in oldIds },
            note = listOf(old.note, new.note).filter { it.isNotBlank() }.joinToString("\n"),
            mood = new.mood ?: old.mood,
            gym = new.gym ?: old.gym
        )
    }

    /** App 切后台（ON_STOP）时立即落盘：新训练写入草稿位，编辑旧训练直接存回原来那条记录且不写进新训练草稿位 */
    fun flushDraftImmediately() {
        draftSaveJob?.cancel()
        val cur = activeWorkoutRepo.activeDraft.value ?: return
        val orig = _editingOriginal.value
        if (orig == null) {
            activeWorkoutRepo.persistCurrentDraftNow()
        } else if (cur != orig) {
            val map = uiState.value.settings.customPartMap
            val cleanedExs = cur.exercises
                .map { it.copy(name = it.name.trim()) }
                .filter { it.name.isNotEmpty() }
            if (cleanedExs.isEmpty() && cur.note.trim().isEmpty()) {
                runCatching {
                    runBlocking(Dispatchers.IO) { dao.deleteWorkout(cur.id) }
                }
                activeWorkoutRepo.releaseActiveWorkout(cur.id)
                _editingOriginal.value = null
                _showLogSheet.value = false
            } else {
                val inferredParts = cleanedExs.mapNotNull { Parts.of(it.name, map) }
                val mergedParts = Parts.sortParts(cur.parts + inferredParts)
                val saved = cur.copy(
                    parts = mergedParts,
                    exercises = cleanedExs,
                    editedAt = (System.currentTimeMillis() / 1000L).toDouble()
                )
                runCatching {
                    runBlocking(Dispatchers.IO) { dao.upsertWorkout(saved.toEntity()) }
                }
                activeWorkoutRepo.setActiveWorkout(saved, editingExisting = true)
                _editingOriginal.value = saved
            }
        }
    }

    fun clearRestoredDraft() {
        clearDraftWithUndo()
    }

    /** 点「收起 / 取消」（新训练）收尾计时并保留草稿与休息通知；点「关闭」（编辑旧训练）若有改动自动保存 */
    fun dismissLogSheet() {
        cancelActiveTimedRun()
        val cur = activeWorkoutRepo.activeDraft.value
        val orig = _editingOriginal.value
        if (orig != null && cur != null) {
            // 这条旧训练触发的休息只留倒计时，通知不再指向它里面的组
            if (_lastRestTrigger.value != null) RestTimerService.detachFromWorkout(getApplication())
            if (cur != orig) {
                commitWorkoutInternal(cur, clearDraft = false, showToastMsg = false, endRestSession = false, markTodayDone = false)
            } else {
                closeWorkoutSession(cur.id)
            }
        } else if (cur != null) {
            flushDraftImmediately()
        }
        _logUndoItem.value = null
        _showLogSheet.value = false
    }

    /**
     * 点保存的严格顺序（4.2）：
     * 1. 先停计时（若有正在计时的动作，把秒数写入该组并打勾）
     * 2. 存草稿
     * 3. 若日期是今天、今天还没标记练完、且至少完成一组力量或计时动作 → 算小结并展示（此时尚未提交到数据库！）
     * 4. 改旧训练 / 只有有氧 / 一组没做 → 直接保存关闭
     */
    fun saveAndCloseLogSheet() {
        val st = uiState.value
        if (activeWorkoutRepo.activeTimedRun.value != null) {
            val cur = activeWorkoutRepo.activeDraft.value
            if (cur != null) {
                activeWorkoutRepo.stopTimedRunAndComplete(
                    today = cur.date,
                    customPartMap = st.settings.customPartMap,
                    historyPrevSets = { exName -> st.previousSets(exName, cur.date, cur.id) },
                    isLbFor = { exName -> st.isLbFor(exName) }
                )
            } else {
                cancelActiveTimedRun()
            }
            if (RestTimerService.state.value.timedRunning) {
                RestTimerService.endWorkoutSession(getApplication())
            }
        }
        val cur = activeWorkoutRepo.activeDraft.value ?: run {
            _showLogSheet.value = false
            return
        }
        if (_editingOriginal.value == null) {
            activeWorkoutRepo.persistCurrentDraftNow()
        }

        val shouldShowSummary = _editingOriginal.value == null &&
            WorkoutSummary.shouldPresent(
                workout = cur,
                doneDays = st.settings.doneDays,
                today = cur.date, // 跨零点练完也照样出小结
                customPartMap = st.settings.customPartMap
            )

        if (shouldShowSummary) {
            val isZh = Locale.getDefault().language.startsWith("zh")
            val summary = WorkoutSummary.build(
                workout = cur,
                history = st.workouts,
                endSec = System.currentTimeMillis() / 1000.0,
                customPartMap = st.settings.customPartMap,
                timedMap = st.settings.timedMap,
                isLbFor = { exName -> st.isLbFor(exName) },
                isChinese = isZh
            )
            isCommittingSummary = false
            _pendingSummary.value = PendingSummaryState(
                workout = cur,
                summary = summary,
                mood = cur.mood,
                note = cur.note,
                readOnly = false
            )
            return
        }

        commitWorkoutInternal(
            draft = cur,
            clearDraft = _editingOriginal.value == null,
            showToastMsg = true,
            // 改旧训练时，不结束今天草稿正在走的休息
            endRestSession = _editingOriginal.value == null || _lastRestTrigger.value != null,
            markTodayDone = false
        )
        _logUndoItem.value = null
        _showLogSheet.value = false
    }

    /** 小结页点「返回修改」：什么都没提交，回到记录页 */
    fun returnFromSummaryToEdit() {
        val pending = _pendingSummary.value ?: return
        _pendingSummary.value = null
        if (pending.readOnly) {
            // 首页只读小结左上角「编辑」→ 打开该训练编辑面板
            openExistingWorkoutSheet(pending.workout)
        }
    }

    fun updatePendingSummaryMood(mood: Int?) {
        val cur = _pendingSummary.value ?: return
        if (cur.readOnly) return
        _pendingSummary.value = cur.copy(mood = mood)
        activeWorkoutRepo.updateActiveWorkout(persistDraftNow = _editingOriginal.value == null) { w ->
            w.copy(mood = mood)
        }
    }

    fun updatePendingSummaryNote(note: String) {
        val cur = _pendingSummary.value ?: return
        if (cur.readOnly) return
        _pendingSummary.value = cur.copy(note = note)
        activeWorkoutRepo.updateActiveWorkout(persistDraftNow = _editingOriginal.value == null) { w ->
            w.copy(note = note)
        }
    }

    /** 小结页点「完成」（或只读模式点「关闭」）：连点两次只保存一次、健身房只打卡一次 */
    fun confirmPendingSummary() {
        val pending = _pendingSummary.value ?: return
        if (pending.readOnly) {
            _pendingSummary.value = null
            return
        }
        if (isCommittingSummary) return
        isCommittingSummary = true
        val toCommit = pending.workout.copy(mood = pending.mood, note = pending.note)
        _pendingSummary.value = null
        _logUndoItem.value = null
        _showLogSheet.value = false
        commitWorkoutInternal(
            draft = toCommit,
            clearDraft = true,
            showToastMsg = true,
            endRestSession = true,
            markTodayDone = true
        )
    }

    /** 从首页再看小结（只读，时长用 editedAt 算，隔几小时再看不变） */
    fun openReadOnlySummary(workout: Workout) {
        val st = uiState.value
        val isZh = Locale.getDefault().language.startsWith("zh")
        val summary = WorkoutSummary.build(
            workout = workout,
            history = st.workouts,
            endSec = workout.editedAt,
            customPartMap = st.settings.customPartMap,
            timedMap = st.settings.timedMap,
            isLbFor = { exName -> st.isLbFor(exName) },
            isChinese = isZh
        )
        _pendingSummary.value = PendingSummaryState(
            workout = workout,
            summary = summary,
            mood = workout.mood,
            note = workout.note,
            readOnly = true
        )
    }

    /** 这条训练处理完了：退出编辑状态，换回今天的草稿（没有则为空） */
    private fun closeWorkoutSession(workoutId: String) {
        if (_editingOriginal.value?.id == workoutId) _editingOriginal.value = null
        if (_editingOriginal.value != null) return
        activeWorkoutRepo.releaseActiveWorkout(workoutId)
        val draft = activeWorkoutRepo.activeDraft.value ?: return
        seedAutoRestFired(draft, uiState.value.settings.customPartMap)
        restoreFlowAnchors(draft)
    }

    private fun commitWorkoutInternal(
        draft: Workout,
        clearDraft: Boolean,
        showToastMsg: Boolean,
        endRestSession: Boolean,
        markTodayDone: Boolean
    ) {
        val map = uiState.value.settings.customPartMap
        val cleanedExs = draft.exercises
            .map { it.copy(name = it.name.trim()) }
            .filter { it.name.isNotEmpty() }

        viewModelScope.launch {
            try {
                if (endRestSession) {
                    RestTimerService.endWorkoutSession(getApplication())
                }
                if (clearDraft) draftSaveJob?.cancel()
                if (cleanedExs.isEmpty() && draft.note.trim().isEmpty()) {
                    dao.deleteWorkout(draft.id)
                    if (clearDraft) discardDraftFile()
                    closeWorkoutSession(draft.id)
                    return@launch
                }
                val inferredParts = cleanedExs.mapNotNull { Parts.of(it.name, map) }
                val mergedParts = Parts.sortParts(draft.parts + inferredParts)
                val saved = draft.copy(
                    parts = mergedParts,
                    exercises = cleanedExs,
                    editedAt = (System.currentTimeMillis() / 1000L).toDouble()
                )
                // 先写进数据库再删草稿：中途失败或进程被杀，草稿还在
                dao.upsertWorkout(saved.toEntity())
                if (clearDraft) discardDraftFile()
                closeWorkoutSession(saved.id)
                if (markTodayDone) {
                    settingsStore.setDoneDay(saved.date, true)
                }
                // 打卡地球：记住 lastGym；公开 + 同意社区规则 + 今日训练自动打卡并按公开档位上传今日内容
                saved.gym?.let { g ->
                    gymStore.checkin(
                        workoutId = saved.id,
                        gym = g,
                        parts = saved.parts,
                        date = saved.date
                    )
                    gymStore.shareToday(saved)
                }
                if (showToastMsg) {
                    val isZh = Locale.getDefault().language.startsWith("zh")
                    showToast(if (isZh) "训练已保存" else "Workout saved")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("XTraining", "save workout failed", e)
                val isZh = Locale.getDefault().language.startsWith("zh")
                showToast(if (isZh) "保存失败，内容还在，请再试一次" else "Save failed. Your workout is kept, please try again")
            } finally {
                isCommittingSummary = false
            }
        }
    }

    private fun discardDraftFile() {
        activeWorkoutRepo.clearDraft()
        _draftRestoredBanner.value = false
    }

    fun deleteWorkout(id: String) {
        viewModelScope.launch {
            dao.deleteWorkout(id)
            if (activeWorkoutRepo.activeDraft.value?.id == id) {
                RestTimerService.endWorkoutSession(getApplication())
                if (_editingOriginal.value == null) {
                    activeWorkoutRepo.clearDraft()
                }
                closeWorkoutSession(id)
                _showLogSheet.value = false
            }
            val isZh = Locale.getDefault().language.startsWith("zh")
            showToast(if (isZh) "已删除训练记录" else "Workout deleted")
        }
    }

    fun triggerAutoRestIfEligible(exercise: Exercise, setIndex: Int, set: SetRow) {
        val st = uiState.value
        val isCardio = exercise.isCardio(st.settings.customPartMap)
        if (!AutoRest.shouldStart(st.settings.autoRest, set, isCardio, _autoRestFired.value)) return

        _autoRestFired.value = _autoRestFired.value + set.localId
        _lastDoneExerciseId.value = exercise.localId
        _lastRestTrigger.value = EntryFlowLogic.RestTrigger(
            exId = exercise.localId,
            setId = set.localId,
            byCheck = set.isDone
        )
        val draft = activeWorkoutRepo.activeDraft.value
        val excludingId = if (set.isDone) null else set.localId
        val nextInfo = if (draft != null) {
            computeNextRestInfo(draft, st, exercise.localId, excludingSetId = excludingId)
        } else {
            EntryFlowLogic.NextRestInfo(displayExercise = exercise.name)
        }
        RestTimerService.start(
            context = getApplication(),
            seconds = st.settings.restPresetSec,
            exerciseName = exercise.name,
            fromTrigger = true,
            nextInfo = nextInfo,
            pendingUncheckedSetId = excludingId
        )
    }

    fun startRest(seconds: Int, exerciseName: String = "") {
        viewModelScope.launch { settingsStore.setRestPresetSec(seconds) }
        RestTimerService.start(
            context = getApplication(),
            seconds = seconds,
            exerciseName = exerciseName,
            fromTrigger = false,
            nextInfo = EntryFlowLogic.NextRestInfo(displayExercise = exerciseName),
            pendingUncheckedSetId = null
        )
    }

    fun selectRestPresetOnly(seconds: Int) {
        viewModelScope.launch { settingsStore.setRestPresetSec(seconds) }
    }

    fun adjustRest(deltaSec: Int) { RestTimerService.adjust(getApplication(), deltaSec) }
    fun stopRest() { RestTimerService.stop(getApplication()) }

    // ---- Weight (Always kg) ----

    fun logWeightKg(kg: Double, date: String = Day.today) {
        if (kg <= 0.0) return
        viewModelScope.launch { dao.upsertWeight(WeightRow(date = date, kg = WU.round2HalfUp(kg)).toEntity()) }
    }

    fun deleteWeight(date: String) {
        val removed = uiState.value.weights.firstOrNull { it.date == date }
        val isZh = Locale.getDefault().language.startsWith("zh")
        viewModelScope.launch { dao.deleteWeight(date) }
        if (removed != null) {
            _progressUndoItem.value = UndoItem(
                message = if (isZh) "已删除 $date 体重" else "Deleted weight ($date)",
                restore = {
                    // 撤销前已重新记了这一天：以新记的为准
                    viewModelScope.launch {
                        if (dao.getAllWeights().none { it.date == date }) dao.upsertWeight(removed.toEntity())
                    }
                }
            )
        }
    }

    // ---- Diet & Supplements ----

    fun saveFoodItem(food: FoodItem) = viewModelScope.launch { dao.upsertFood(food.toEntity()) }

    fun deleteFoodItem(id: String) {
        val removed = uiState.value.foods.firstOrNull { it.id == id }
        val isZh = Locale.getDefault().language.startsWith("zh")
        viewModelScope.launch { dao.deleteFood(id) }
        if (removed != null) {
            _dietUndoItem.value = UndoItem(
                message = if (isZh) "已删除「${removed.name}」" else "Deleted ${removed.name}",
                restore = {
                    viewModelScope.launch { dao.upsertFood(removed.toEntity()) }
                }
            )
        }
    }

    fun addMealEntry(
        name: String,
        per100: Nutrition,
        grams: Double,
        meal: DietMeal,
        foodId: String? = null,
        source: String = "手动",
        day: String = Day.today,
        unitLabel: String? = null
    ) {
        val entry = MealEntry(
            day = day,
            meal = meal,
            name = name,
            grams = grams,
            total = per100.scaled(grams),
            foodId = foodId,
            source = source,
            unitLabel = unitLabel
        )
        viewModelScope.launch { dao.upsertMealEntry(entry.toEntity()) }
    }

    fun deleteMealEntry(id: String) {
        val removed = uiState.value.mealEntries.firstOrNull { it.id == id }
        val isZh = Locale.getDefault().language.startsWith("zh")
        viewModelScope.launch { dao.deleteMealEntry(id) }
        if (removed != null) {
            _dietUndoItem.value = UndoItem(
                message = if (isZh) "已删除「${removed.name}」" else "Deleted ${removed.name}",
                restore = {
                    viewModelScope.launch { dao.upsertMealEntry(removed.toEntity()) }
                }
            )
        }
    }
    fun updateDietGoal(goal: DietGoal) = viewModelScope.launch { settingsStore.setDietGoal(goal) }

    suspend fun lookupBarcode(code: String, isChinese: Boolean): BarcodeLookupResult {
        val clean = code.filter { it.isDigit() }
        dao.findFoodByBarcode(clean)?.toModel()?.let { return BarcodeLookupResult.Found(it, null, null) }
        return EventsCdn.lookupBarcode(clean, isChinese)
    }

    fun saveSupplement(supp: Supplement) = viewModelScope.launch { dao.upsertSupplement(supp.toEntity()) }

    /** 删补剂时同事务一并删其打卡记录；撤销时同事务原子还原补剂与全部打卡记录 */
    fun deleteSupplement(id: String) {
        val removed = uiState.value.supplements.firstOrNull { it.id == id }
        val isZh = Locale.getDefault().language.startsWith("zh")
        viewModelScope.launch {
            val removedLogs = dao.deleteSupplementWithLogs(id)
            if (removed != null) {
                _dietUndoItem.value = UndoItem(
                    message = if (isZh) "已删除补剂「${removed.name}」" else "Deleted ${removed.name}",
                    restore = {
                        viewModelScope.launch {
                            dao.restoreSupplementWithLogs(removed.toEntity(), removedLogs)
                        }
                    }
                )
            }
        }
    }

    fun toggleSupplementTaken(supp: Supplement, day: String = Day.today) {
        viewModelScope.launch {
            val st = uiState.value
            val wasTaken = st.intakeLogs.any { it.date == day && it.supplementId == supp.id && it.status == IntakeStatus.taken }
            if (wasTaken) {
                dao.deleteIntakeLog(day, supp.id)
                supp.remaining?.let { rem ->
                    val delta = max(1, ceil(supp.dose).toInt())
                    dao.upsertSupplement(supp.copy(remaining = rem + delta).toEntity())
                }
                dao.deleteMealEntriesForSupplement(day, "%\"supplementId\":\"${supp.id}\"%")
            } else {
                dao.upsertIntakeLog(IntakeLog(date = day, supplementId = supp.id, status = IntakeStatus.taken).toEntity())
                supp.remaining?.let { rem ->
                    val delta = max(1, ceil(supp.dose).toInt())
                    dao.upsertSupplement(supp.copy(remaining = max(0, rem - delta)).toEntity())
                }
                val nut = supp.nutrition ?: SupplementRules.presetNutritionForSupplement(supp.name)
                if (nut != null && nut.kcal > 0.0) {
                    val entry = MealEntry(
                        day = day,
                        meal = supp.slot.mappedDietMeal,
                        name = supp.name,
                        grams = 100.0,
                        total = nut,
                        source = "supplement",
                        supplementId = supp.id,
                        unitLabel = "${WU.fmtNum(supp.dose)} ${supp.perServing}"
                    )
                    dao.upsertMealEntry(entry.toEntity())
                }
            }
        }
    }

    // ---- 打卡地球（Check-in Globe） ----

    fun refreshGlobe(force: Boolean = false) = gymStore.refreshAsync(force)
    fun onLocationPermissionResult(granted: Boolean) = gymStore.onLocationPermissionResult(granted)
    fun refreshLocationPermissionFlags() = gymStore.refreshLocationPermissionFlags()
    suspend fun fetchFreshPreciseLocation(): PreciseLocationResult = gymStore.fetchFreshPreciseLocation()
    fun locateIfGranted() = gymStore.locateOnce()
    fun setGlobePublic(on: Boolean) = gymStore.setPublic(on)
    fun setGlobeShareOption(option: Int) = gymStore.setShareOption(option)
    fun agreeCommunityGuidelines() = gymStore.agreeCommunityGuidelines()
    fun setLifterChar(char: LifterChar) = gymStore.setChar(char)
    suspend fun reverseGeocodeCity(lat: Double, lon: Double): String = gymStore.reverseGeocodeCity(lat, lon)
    suspend fun uploadGymPhoto(gymId: String, jpegBytes: ByteArray): Boolean = gymStore.uploadGymPhoto(gymId, jpegBytes)
    suspend fun fixGymLocation(gymId: String, lat: Double, lon: Double, fallbackCity: String): Boolean =
        gymStore.fixGymLocation(gymId, lat, lon, fallbackCity)
    suspend fun reportUgcTarget(target: UgcReportTarget, reason: ReportReason): Boolean =
        gymStore.reportTarget(target, reason)
    fun blockUgcUser(uid: String, nick: String) = gymStore.blockUser(uid, nick)
    fun unblockUgcUser(uid: String) = gymStore.unblockUser(uid)
    suspend fun deleteMyGlobeData(): Boolean = gymStore.deleteMyGlobeData()
    suspend fun fetchUserToday(uid: String): TodayItem? = gymStore.api.fetchToday(uid)
    fun markGlobeSeen() = gymStore.markGlobeSeen()
    fun clearGlobeBadKeyError() = gymStore.clearBadKeyError()

    // ---- Races ----

    fun toggleFollowRace(raceId: String) = viewModelScope.launch { settingsStore.toggleFollowRace(raceId) }

    // ---- Settings, PlateCfg, Targets & Clear Data with Undo (C5/C8/C9) ----

    fun updateNickname(name: String) = viewModelScope.launch { settingsStore.updateNickname(name) }
    fun setGlobalLb(lb: Boolean) = viewModelScope.launch { settingsStore.setGlobalLb(lb) }
    fun setPerExerciseUnit(on: Boolean) = viewModelScope.launch { settingsStore.setPerExerciseUnit(on) }
    fun setExerciseUnit(exName: String, lb: Boolean) = viewModelScope.launch { settingsStore.setExerciseUnit(exName, lb) }
    fun setAppearance(mode: AppearanceMode) = viewModelScope.launch { settingsStore.setAppearance(mode) }
    fun setSkin(skin: AppSkin) = viewModelScope.launch { settingsStore.setSkin(skin) }
    fun setCycle(cycle: Cycle) = viewModelScope.launch { settingsStore.setCycle(cycle) }
    fun setAutoRest(on: Boolean) = viewModelScope.launch { settingsStore.setAutoRest(on) }
    fun setRestVibrate(on: Boolean) = viewModelScope.launch { settingsStore.setRestVibrate(on) }
    fun setRestVoiceMode(mode: RestVoiceMode) = viewModelScope.launch { settingsStore.setRestVoiceMode(mode) }
    fun setCustomPart(exName: String, part: String) = viewModelScope.launch { settingsStore.setCustomPart(exName, part) }
    fun setPlateConfig(exName: String, cfg: PlateCfg?) = viewModelScope.launch { settingsStore.setPlateConfig(exName, cfg) }
    fun setExerciseTarget(exName: String, targetKg: Double?) = viewModelScope.launch { settingsStore.setExerciseTarget(exName, targetKg) }

    fun setReminder(enabled: Boolean, hour: Int, minute: Int) {
        viewModelScope.launch {
            settingsStore.setReminder(enabled, hour, minute)
            CycleReminderWorker.schedule(getApplication(), enabled, hour, minute)
        }
    }

    /** 清空勾选的数据并返回可供撤销的快照（C9 + v1.3 喝水/心情/timedMap/首页布局/计时状态与通知） */
    fun clearSelectedData(
        clearWorkouts: Boolean,
        clearWeights: Boolean,
        clearDays: Boolean,
        onDone: (ClearDataUndoSnapshot) -> Unit
    ) {
        val st = uiState.value
        val snap = ClearDataUndoSnapshot(
            workouts = st.workouts,
            weights = st.weights,
            restDays = st.settings.restDays,
            doneDays = st.settings.doneDays,
            waterByDay = st.settings.waterByDay,
            moodByDay = st.settings.moodByDay,
            timedMap = st.settings.timedMap,
            homeOrderRaw = st.settings.homeOrderRaw,
            homeHiddenRaw = st.settings.homeHiddenRaw,
            habitOrderRaw = st.settings.habitOrderRaw,
            habitHiddenRaw = st.settings.habitHiddenRaw,
            clearedWorkouts = clearWorkouts,
            clearedWeights = clearWeights,
            clearedDays = clearDays,
            draft = if (clearWorkouts) activeWorkoutRepo.refreshFromDisk(Day.today) else null,
            cardioSession = if (clearWorkouts) st.cardioSession.takeIf { it.active } else null
        )
        viewModelScope.launch {
            if (clearWorkouts) {
                dao.clearWorkouts()
                RestTimerService.endWorkoutSession(getApplication())
                CardioTimerService.stopAndClear(getApplication())
                activeWorkoutRepo.clearDraft()
                settingsStore.setTimedMap(emptyMap())
            }
            if (clearWeights) {
                dao.clearWeights()
            }
            if (clearDays) {
                settingsStore.setRestAndDoneDays(emptySet(), emptySet())
                settingsStore.setWaterByDay(emptyMap())
                settingsStore.setMoodByDay(emptyMap())
                settingsStore.setHomeLayout("", "")
                settingsStore.setHabitLayout("", "")
            }
            onDone(snap)
        }
    }

    fun restoreClearedData(snap: ClearDataUndoSnapshot) {
        viewModelScope.launch {
            // 只还原这次清掉的几类；清空之后新记的内容一律保留
            val now = settingsStore.settingsFlow.first()
            if (snap.clearedWorkouts) {
                val newIds = dao.getAllWorkouts().map { it.id }.toSet()
                dao.upsertWorkouts(snap.workouts.filter { it.id !in newIds }.map { it.toEntity() })
                settingsStore.setTimedMap(snap.timedMap + now.timedMap)
                snap.draft?.let { old ->
                    val today = Day.today
                    if (activeWorkoutRepo.updateTodayDraft(today) { mergeRestoredDraft(old, it) } == null) {
                        activeWorkoutRepo.restoreDraft(old, today)
                    }
                }
                snap.cardioSession?.let { CardioTimerService.resumeSession(getApplication(), it) }
            }
            if (snap.clearedWeights) {
                val newDays = dao.getAllWeights().map { it.date }.toSet()
                dao.upsertWeights(snap.weights.filter { it.date !in newDays }.map { it.toEntity() })
            }
            if (snap.clearedDays) {
                settingsStore.setRestAndDoneDays(snap.restDays + now.restDays, snap.doneDays + now.doneDays)
                val water = (snap.waterByDay.keys + now.waterByDay.keys)
                    .associateWith { (snap.waterByDay[it] ?: 0) + (now.waterByDay[it] ?: 0) }
                settingsStore.setWaterByDay(water)
                settingsStore.setMoodByDay(snap.moodByDay + now.moodByDay)
                if (now.homeOrderRaw.isBlank() && now.homeHiddenRaw.isBlank()) {
                    settingsStore.setHomeLayout(snap.homeOrderRaw, snap.homeHiddenRaw)
                }
                if (now.habitOrderRaw.isBlank() && now.habitHiddenRaw.isBlank()) {
                    settingsStore.setHabitLayout(snap.habitOrderRaw, snap.habitHiddenRaw)
                }
            }
            val isZh = Locale.getDefault().language.startsWith("zh")
            showToast(if (isZh) "已恢复数据" else "Data restored")
        }
    }

    fun exportBackupJson(): String {
        val st = uiState.value
        return BackupCodec.exportBackup(st.workouts, st.weights)
    }

    fun importBackupJson(raw: String, onDone: (Result<Pair<Int, Int>>) -> Unit) {
        viewModelScope.launch {
            val res = runCatching {
                val existingW = dao.getAllWorkouts().mapNotNull { it.toModel() }
                val existingWt = dao.getAllWeights().map { it.toModel() }
                val parsed = BackupCodec.importBackup(raw, existingW, existingWt)
                if (parsed.newWorkouts.isNotEmpty()) dao.upsertWorkouts(parsed.newWorkouts.map { it.toEntity() })
                if (parsed.mergedWeights.isNotEmpty()) dao.upsertWeights(parsed.mergedWeights.map { it.toEntity() })
                parsed.newWorkouts.size to parsed.importedWeights.size
            }
            onDone(res)
        }
    }
}
