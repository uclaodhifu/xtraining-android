package com.kaigreen.xtraining.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kaigreen.xtraining.data.*
import com.kaigreen.xtraining.data.globe.*
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.service.CycleReminderWorker
import com.kaigreen.xtraining.service.RestTimerService
import com.kaigreen.xtraining.service.RestTimerState
import com.kaigreen.xtraining.service.StepSampleWorker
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

/** 清空数据后在弹窗关闭前可供一键撤销的快照（C9） */
data class ClearDataUndoSnapshot(
    val workouts: List<Workout>,
    val weights: List<WeightRow>,
    val restDays: Set<String>,
    val doneDays: Set<String>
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
    val pickedParts: List<String>? = null,
    val hasDraft: Boolean = false,
    val activeDraft: Workout? = null,
    val editingExistingOriginal: Workout? = null,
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
            .sumOf { it.setCount(settings.customPartMap) }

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
        val w = workouts.firstOrNull { wk ->
            wk.id != skipWorkoutId &&
                wk.date < beforeDay &&
                wk.exercises.any { it.name == exerciseName && it.sets.isNotEmpty() }
        } ?: return null
        return w.exercises.firstOrNull { it.name == exerciseName && it.sets.isNotEmpty() }?.sets
    }

    fun allTimeBestBefore(exerciseName: String, beforeDay: String = today, skipWorkoutId: String? = null): Double? {
        return workouts
            .filter { it.id != skipWorkoutId && it.date < beforeDay }
            .flatMap { it.exercises }
            .filter { it.name == exerciseName }
            .map { it.best }
            .filter { it > 0.0 }
            .maxOrNull()
    }

    fun isLbFor(exerciseName: String): Boolean =
        WU.isLbForExercise(exerciseName, settings.globalLb, settings.perExerciseUnit, settings.exerciseUnits)

    fun topPR(): Triple<String, Double, String>? {
        val bestByEx = mutableMapOf<String, Pair<Double, String>>()
        for (w in workouts.sortedBy { it.date }) {
            for (ex in w.exercises) {
                if (ex.isCardio(settings.customPartMap) || ex.name.isBlank()) continue
                val b = ex.best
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
    private val draftStore = EntryDraftStore.create(application)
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
    private val _hasDraft = MutableStateFlow(draftStore.hasDraft())
    private val _activeDraft = MutableStateFlow<Workout?>(null)
    private val _editingOriginal = MutableStateFlow<Workout?>(null)
    private val _draftRestoredBanner = MutableStateFlow(false)
    private val _showLogSheet = MutableStateFlow(false)
    private val _autoRestBanner = MutableStateFlow<String?>(null)
    private val _toastMessage = MutableStateFlow<String?>(null)

    private val autoRestFired = mutableSetOf<String>()
    private var draftSaveJob: Job? = null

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

    private val logSheetOverlay = combine(
        _pickedParts,
        _hasDraft,
        _activeDraft,
        _editingOriginal,
        combine(_draftRestoredBanner, _showLogSheet, _autoRestBanner, _toastMessage, RestTimerService.state) { restB, show, autoR, toast, timer ->
            SubOverlay(restB, show, autoR, toast, timer)
        }
    ) { picked, hasD, draft, orig, sub ->
        OverlayBundle(picked, hasD, draft, orig, sub.restored, sub.showSheet, sub.autoBanner, sub.toast, sub.timer)
    }

    val uiState: StateFlow<UiState> = combine(
        dbCombined,
        dao.observeIntakeLogs().mapIntakeLogs(),
        settingsStore.settingsFlow,
        combine(healthCombined, remoteCombined, gymStore.state) { h, r, g -> Triple(h, r, g) },
        logSheetOverlay
    ) { dbB, logs, settings, hrg, ov ->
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
            pickedParts = ov.picked,
            hasDraft = ov.hasDraft,
            activeDraft = ov.draft,
            editingExistingOriginal = ov.editingOriginal,
            draftRestoredBanner = ov.draftRestoredBanner,
            showLogSheet = ov.showLogSheet,
            autoRestBanner = ov.banner,
            toastMessage = ov.toast,
            gymState = hrg.third
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState())

    init {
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

    private data class OverlayBundle(
        val picked: List<String>?,
        val hasDraft: Boolean,
        val draft: Workout?,
        val editingOriginal: Workout?,
        val draftRestoredBanner: Boolean,
        val showLogSheet: Boolean,
        val banner: String?,
        val toast: String?,
        val rest: RestTimerState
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
            launch { EventsCdn.fetchEvents()?.events?.takeIf { it.isNotEmpty() }?.let { _events.value = it } }
            launch { _liveStatus.value = EventsCdn.fetchLiveStatus() }
            launch { EventsCdn.fetchScience()?.let { _science.value = it } }
            launch { EventsCdn.fetchBuiltinFoods()?.takeIf { it.isNotEmpty() }?.let { _builtinFoods.value = it } }
            launch { refreshDouyinRank(force = false) }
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
        if (st.settings.cycle.on && st.settings.cycle.start.isNotBlank()) {
            return st.settings.cycle.stepFor(st.today)
        }
        val todayParts = st.todaysWorkouts.flatMap { it.parts }
        return if (todayParts.isNotEmpty()) Parts.sortParts(todayParts) else emptyList()
    }

    // ---- Bottom Sheet Workout Logging + Auto Draft (C1) + Edit Existing (C2) ----

    fun openNewOrTodayWorkoutSheet(initialParts: List<String>? = null) {
        val st = uiState.value
        // 1. 优先恢复今天未保存的草稿（C1）
        val persistedDraft = draftStore.load(st.today)
        if (persistedDraft != null) {
            seedAutoRestFired(persistedDraft, st.settings.customPartMap)
            _editingOriginal.value = null
            _activeDraft.value = persistedDraft
            _draftRestoredBanner.value = true
            _hasDraft.value = true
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
        autoRestFired.clear()
        _editingOriginal.value = null
        _activeDraft.value = fresh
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
        _editingOriginal.value = workout
        _activeDraft.value = workout
        _draftRestoredBanner.value = false
        _showLogSheet.value = true
    }

    private fun seedAutoRestFired(w: Workout, customPartMap: Map<String, String>) {
        autoRestFired.clear()
        w.exercises.forEach { ex ->
            if (!ex.isCardio(customPartMap)) {
                ex.sets.forEach { s ->
                    if (s.r.trim().isNotEmpty()) autoRestFired.add(s.localId)
                }
            }
        }
    }

    fun updateDraft(transform: (Workout) -> Workout) {
        val cur = _activeDraft.value ?: return
        val next = transform(cur)
        _activeDraft.value = next
        // 新训练改动防抖 600ms 自动原子写盘（C1）
        if (_editingOriginal.value == null) {
            scheduleDraftAutoSave(next)
        }
    }

    private fun scheduleDraftAutoSave(w: Workout) {
        draftSaveJob?.cancel()
        draftSaveJob = viewModelScope.launch {
            delay(600L)
            draftStore.save(w)
            _hasDraft.value = draftStore.hasDraft()
        }
    }

    /** App 切后台（ON_STOP）时立即落盘：新训练写入草稿位，编辑旧训练直接存回原来那条记录且不写进新训练草稿位 */
    fun flushDraftImmediately() {
        draftSaveJob?.cancel()
        val cur = _activeDraft.value ?: return
        val orig = _editingOriginal.value
        if (orig == null) {
            draftStore.save(cur)
            _hasDraft.value = draftStore.hasDraft()
        } else if (cur != orig) {
            val map = uiState.value.settings.customPartMap
            val cleanedExs = cur.exercises
                .map { it.copy(name = it.name.trim()) }
                .filter { it.name.isNotEmpty() }
            if (cleanedExs.isEmpty() && cur.note.trim().isEmpty()) {
                runCatching {
                    runBlocking(Dispatchers.IO) { dao.deleteWorkout(cur.id) }
                }
                _activeDraft.value = null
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
                _activeDraft.value = saved
                _editingOriginal.value = saved
            }
        }
    }

    fun clearRestoredDraft() {
        draftSaveJob?.cancel()
        draftStore.clear()
        _hasDraft.value = false
        _draftRestoredBanner.value = false
        val st = uiState.value
        _activeDraft.value = Workout(
            id = UUID.randomUUID().toString(),
            date = st.today,
            parts = Parts.sortParts(resolvedChosenParts(st)),
            exercises = emptyList(),
            createdAt = System.currentTimeMillis().toDouble()
        )
    }

    /** 点「取消」（新训练）保留草稿直接关面板；点「关闭」（编辑旧训练）若有改动自动保存 */
    fun dismissLogSheet() {
        val cur = _activeDraft.value
        val orig = _editingOriginal.value
        if (orig != null && cur != null) {
            if (cur != orig) {
                commitWorkoutInternal(cur, clearDraft = false, showToastMsg = false)
            }
        } else if (cur != null) {
            flushDraftImmediately()
        }
        _showLogSheet.value = false
    }

    fun saveAndCloseLogSheet() {
        val cur = _activeDraft.value ?: run {
            _showLogSheet.value = false
            return
        }
        commitWorkoutInternal(cur, clearDraft = _editingOriginal.value == null, showToastMsg = true)
        _showLogSheet.value = false
    }

    private fun commitWorkoutInternal(draft: Workout, clearDraft: Boolean, showToastMsg: Boolean) {
        val map = uiState.value.settings.customPartMap
        val cleanedExs = draft.exercises
            .map { it.copy(name = it.name.trim()) }
            .filter { it.name.isNotEmpty() }

        viewModelScope.launch {
            if (clearDraft) {
                draftSaveJob?.cancel()
                draftStore.clear()
                _hasDraft.value = false
                _draftRestoredBanner.value = false
            }
            if (cleanedExs.isEmpty() && draft.note.trim().isEmpty()) {
                dao.deleteWorkout(draft.id)
                _activeDraft.value = null
                _editingOriginal.value = null
                return@launch
            }
            val inferredParts = cleanedExs.mapNotNull { Parts.of(it.name, map) }
            val mergedParts = Parts.sortParts(draft.parts + inferredParts)
            val saved = draft.copy(
                parts = mergedParts,
                exercises = cleanedExs,
                editedAt = (System.currentTimeMillis() / 1000L).toDouble()
            )
            dao.upsertWorkout(saved.toEntity())
            _activeDraft.value = saved
            _editingOriginal.value = null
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
        }
    }

    fun deleteWorkout(id: String) {
        viewModelScope.launch {
            dao.deleteWorkout(id)
            if (_activeDraft.value?.id == id) {
                if (_editingOriginal.value == null) {
                    draftStore.clear()
                    _hasDraft.value = false
                }
                _activeDraft.value = null
                _editingOriginal.value = null
                _showLogSheet.value = false
            }
            val isZh = Locale.getDefault().language.startsWith("zh")
            showToast(if (isZh) "已删除训练记录" else "Workout deleted")
        }
    }

    fun triggerAutoRestIfEligible(exercise: Exercise, setIndex: Int, set: SetRow) {
        val st = uiState.value
        val isCardio = exercise.isCardio(st.settings.customPartMap)
        if (!st.settings.autoRest || isCardio) return
        if (set.r.trim().isEmpty()) return
        if (set.localId in autoRestFired) return

        autoRestFired.add(set.localId)
        startRest(st.settings.restPresetSec, exercise.name)
        val isZh = Locale.getDefault().language.startsWith("zh")
        _autoRestBanner.value = if (isZh) {
            "第 ${setIndex + 1} 组完成 · 已自动开始休息"
        } else {
            "Set ${setIndex + 1} done · Rest started"
        }
        viewModelScope.launch {
            delay(1800L)
            _autoRestBanner.value = null
        }
    }

    fun startRest(seconds: Int, exerciseName: String = "") {
        viewModelScope.launch { settingsStore.setRestPresetSec(seconds) }
        RestTimerService.start(getApplication(), seconds, exerciseName)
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
        viewModelScope.launch { dao.deleteWeight(date) }
    }

    // ---- Diet & Supplements ----

    fun saveFoodItem(food: FoodItem) = viewModelScope.launch { dao.upsertFood(food.toEntity()) }
    fun deleteFoodItem(id: String) = viewModelScope.launch { dao.deleteFood(id) }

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

    fun deleteMealEntry(id: String) = viewModelScope.launch { dao.deleteMealEntry(id) }
    fun updateDietGoal(goal: DietGoal) = viewModelScope.launch { settingsStore.setDietGoal(goal) }

    suspend fun lookupBarcode(code: String, isChinese: Boolean): BarcodeLookupResult {
        val clean = code.filter { it.isDigit() }
        dao.findFoodByBarcode(clean)?.toModel()?.let { return BarcodeLookupResult.Found(it, null, null) }
        return EventsCdn.lookupBarcode(clean, isChinese)
    }

    fun saveSupplement(supp: Supplement) = viewModelScope.launch { dao.upsertSupplement(supp.toEntity()) }
    fun deleteSupplement(id: String) = viewModelScope.launch { dao.deleteSupplement(id) }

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
    fun setPlateConfig(exName: String, cfg: PlateCfg?) = viewModelScope.launch { settingsStore.setPlateConfig(exName, cfg) }
    fun setExerciseTarget(exName: String, targetKg: Double?) = viewModelScope.launch { settingsStore.setExerciseTarget(exName, targetKg) }

    fun setReminder(enabled: Boolean, hour: Int, minute: Int) {
        viewModelScope.launch {
            settingsStore.setReminder(enabled, hour, minute)
            CycleReminderWorker.schedule(getApplication(), enabled, hour, minute)
        }
    }

    /** 清空勾选的数据并返回可供撤销的快照（C9） */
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
            doneDays = st.settings.doneDays
        )
        viewModelScope.launch {
            if (clearWorkouts) {
                dao.clearWorkouts()
                draftStore.clear()
                _hasDraft.value = false
                _activeDraft.value = null
            }
            if (clearWeights) {
                dao.clearWeights()
            }
            if (clearDays) {
                settingsStore.setRestAndDoneDays(emptySet(), emptySet())
            }
            onDone(snap)
        }
    }

    fun restoreClearedData(snap: ClearDataUndoSnapshot) {
        viewModelScope.launch {
            if (snap.workouts.isNotEmpty()) dao.upsertWorkouts(snap.workouts.map { it.toEntity() })
            if (snap.weights.isNotEmpty()) dao.upsertWeights(snap.weights.map { it.toEntity() })
            settingsStore.setRestAndDoneDays(snap.restDays, snap.doneDays)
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
