package com.kaigreen.xtraining.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kaigreen.xtraining.data.*
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.service.CycleReminderWorker
import com.kaigreen.xtraining.service.RestTimerService
import com.kaigreen.xtraining.service.RestTimerState
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.max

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
    val restTimer: RestTimerState = RestTimerState(),
    val pickedParts: List<String>? = null,
    val activeDraft: Workout? = null,
    val autoRestBanner: String? = null,
    val toastMessage: String? = null
) {
    val today: String get() = Day.today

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

    fun lastSetOf(exerciseName: String): SetRow? {
        return workouts
            .flatMap { it.exercises }
            .firstOrNull { it.name == exerciseName && it.sets.isNotEmpty() }
            ?.sets?.lastOrNull()
    }

    fun isLbFor(exerciseName: String): Boolean =
        WU.isLbForExercise(exerciseName, settings.globalLb, settings.perExerciseUnit, settings.exerciseUnits)

    fun topPR(): Triple<String, Double, String>? {
        // 遍历全历史非有氧有效组，返回 (动作名, 最佳重量kg, 日期)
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
}

class XTrainingViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.get(application)
    private val dao = db.dao()
    private val settingsStore = SettingsStore(application)
    val healthRepo = HealthConnectRepo(application)

    private val _builtinFoods = MutableStateFlow(BuiltinSeedData.builtinFoods)
    private val _events = MutableStateFlow(BuiltinSeedData.fallbackEvents)
    private val _liveStatus = MutableStateFlow<Map<String, LiveInfo>>(emptyMap())
    private val _science = MutableStateFlow(BuiltinSeedData.fallbackScience)
    private val _health = MutableStateFlow(HealthSnapshot())
    private val _pickedParts = MutableStateFlow<List<String>?>(null)
    private val _activeDraft = MutableStateFlow<Workout?>(null)
    private val _autoRestBanner = MutableStateFlow<String?>(null)
    private val _toastMessage = MutableStateFlow<String?>(null)

    private val autoRestFired = mutableSetOf<String>()

    private val dbCombined = combine(
        dao.observeWorkouts().mapWorkouts(),
        dao.observeWeights().mapWeights(),
        dao.observeFoods().mapFoods(),
        dao.observeMealEntries().mapMealEntries(),
        dao.observeSupplements().mapSupplements()
    ) { workouts, weights, foods, meals, supps ->
        DbBundle(workouts, weights, foods, meals, supps)
    }

    private val remoteCombined = combine(
        _builtinFoods,
        _events,
        _liveStatus,
        _science,
        _health
    ) { bFoods, events, live, science, health ->
        RemoteBundle(bFoods, events, live, science, health)
    }

    private val uiOverlay = combine(
        _pickedParts,
        _activeDraft,
        _autoRestBanner,
        _toastMessage,
        RestTimerService.state
    ) { picked, draft, banner, toast, rest ->
        OverlayBundle(picked, draft, banner, toast, rest)
    }

    val uiState: StateFlow<UiState> = combine(
        dbCombined,
        dao.observeIntakeLogs().mapIntakeLogs(),
        settingsStore.settingsFlow,
        remoteCombined,
        uiOverlay
    ) { dbB, logs, settings, remB, ov ->
        UiState(
            workouts = dbB.workouts,
            weights = dbB.weights,
            foods = dbB.foods,
            builtinFoods = remB.builtinFoods,
            mealEntries = dbB.meals,
            supplements = dbB.supplements,
            intakeLogs = logs,
            settings = settings,
            health = remB.health,
            events = remB.events,
            liveStatus = remB.live,
            science = remB.science,
            restTimer = ov.rest,
            pickedParts = ov.picked,
            activeDraft = ov.draft,
            autoRestBanner = ov.banner,
            toastMessage = ov.toast
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState())

    init {
        refreshHealth()
        refreshRemoteFeeds()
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
        val health: HealthSnapshot
    )

    private data class OverlayBundle(
        val picked: List<String>?,
        val draft: Workout?,
        val banner: String?,
        val toast: String?,
        val rest: RestTimerState
    )

    fun refreshHealth() {
        viewModelScope.launch {
            _health.value = healthRepo.loadSnapshot()
        }
    }

    fun refreshRemoteFeeds() {
        viewModelScope.launch {
            launch {
                EventsCdn.fetchEvents()?.events?.takeIf { it.isNotEmpty() }?.let { _events.value = it }
            }
            launch {
                _liveStatus.value = EventsCdn.fetchLiveStatus()
            }
            launch {
                EventsCdn.fetchScience()?.let { _science.value = it }
            }
            launch {
                EventsCdn.fetchBuiltinFoods()?.takeIf { it.isNotEmpty() }?.let { _builtinFoods.value = it }
            }
        }
    }

    fun refreshLiveStatus() {
        viewModelScope.launch {
            _liveStatus.value = EventsCdn.fetchLiveStatus()
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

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
        viewModelScope.launch {
            settingsStore.setDoneDay(Day.today, done)
        }
    }

    fun resolvedChosenParts(st: UiState): List<String> {
        st.pickedParts?.let { return it }
        if (st.settings.cycle.on && st.settings.cycle.start.isNotBlank()) {
            return st.settings.cycle.stepFor(st.today)
        }
        val todayParts = st.todaysWorkouts.flatMap { it.parts }
        return if (todayParts.isNotEmpty()) Parts.sortParts(todayParts) else emptyList()
    }

    // ---- Workout Logging & AutoRest ----

    fun prepareDraftForToday(initialParts: List<String>? = null) {
        val st = uiState.value
        val existingToday = st.todaysWorkouts.firstOrNull()
        val draft = if (existingToday != null) {
            existingToday
        } else {
            val parts = initialParts ?: resolvedChosenParts(st)
            Workout(
                id = UUID.randomUUID().toString(),
                date = st.today,
                parts = Parts.sortParts(parts),
                exercises = emptyList(),
                createdAt = System.currentTimeMillis().toDouble()
            )
        }
        autoRestFired.clear()
        draft.exercises.forEach { ex ->
            if (!ex.isCardio(st.settings.customPartMap)) {
                ex.sets.forEach { s ->
                    if (s.r.trim().isNotEmpty()) autoRestFired.add(s.localId)
                }
            }
        }
        _activeDraft.value = draft
    }

    fun editWorkout(workout: Workout) {
        autoRestFired.clear()
        val map = uiState.value.settings.customPartMap
        workout.exercises.forEach { ex ->
            if (!ex.isCardio(map)) {
                ex.sets.forEach { s ->
                    if (s.r.trim().isNotEmpty()) autoRestFired.add(s.localId)
                }
            }
        }
        _activeDraft.value = workout
    }

    fun updateDraft(transform: (Workout) -> Workout) {
        val cur = _activeDraft.value ?: run {
            prepareDraftForToday()
            _activeDraft.value!!
        }
        _activeDraft.value = transform(cur)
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
            kotlinx.coroutines.delay(1800)
            _autoRestBanner.value = null
        }
    }

    fun saveDraft() {
        val draft = _activeDraft.value ?: return
        val map = uiState.value.settings.customPartMap
        val cleanedExs = draft.exercises
            .map { it.copy(name = it.name.trim()) }
            .filter { it.name.isNotEmpty() }

        viewModelScope.launch {
            if (cleanedExs.isEmpty() && draft.note.trim().isEmpty()) {
                dao.deleteWorkout(draft.id)
                _activeDraft.value = null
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
            val isZh = Locale.getDefault().language.startsWith("zh")
            showToast(if (isZh) "训练已保存" else "Workout saved")
        }
    }

    fun deleteWorkout(id: String) {
        viewModelScope.launch {
            dao.deleteWorkout(id)
            if (_activeDraft.value?.id == id) _activeDraft.value = null
        }
    }

    fun startRest(seconds: Int, exerciseName: String = "") {
        viewModelScope.launch { settingsStore.setRestPresetSec(seconds) }
        RestTimerService.start(getApplication(), seconds, exerciseName)
    }

    fun selectRestPresetOnly(seconds: Int) {
        viewModelScope.launch { settingsStore.setRestPresetSec(seconds) }
    }

    fun adjustRest(deltaSec: Int) {
        RestTimerService.adjust(getApplication(), deltaSec)
    }

    fun stopRest() {
        RestTimerService.stop(getApplication())
    }

    // ---- Weight (Always kg) ----

    fun logWeightKg(kg: Double, date: String = Day.today) {
        if (kg <= 0.0) return
        val rounded = WU.round2HalfUp(kg)
        viewModelScope.launch {
            dao.upsertWeight(WeightRow(date = date, kg = rounded).toEntity())
        }
    }

    fun deleteWeight(date: String) {
        viewModelScope.launch { dao.deleteWeight(date) }
    }

    // ---- Diet & Supplements ----

    fun saveFoodItem(food: FoodItem) {
        viewModelScope.launch { dao.upsertFood(food.toEntity()) }
    }

    fun deleteFoodItem(id: String) {
        viewModelScope.launch { dao.deleteFood(id) }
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
        val total = per100.scaled(grams)
        val entry = MealEntry(
            day = day,
            meal = meal,
            name = name,
            grams = grams,
            total = total,
            foodId = foodId,
            source = source,
            unitLabel = unitLabel
        )
        viewModelScope.launch { dao.upsertMealEntry(entry.toEntity()) }
    }

    fun deleteMealEntry(id: String) {
        viewModelScope.launch { dao.deleteMealEntry(id) }
    }

    fun updateDietGoal(goal: DietGoal) {
        viewModelScope.launch { settingsStore.setDietGoal(goal) }
    }

    suspend fun lookupBarcode(code: String, isChinese: Boolean): BarcodeLookupResult {
        val clean = code.filter { it.isDigit() }
        val local = dao.findFoodByBarcode(clean)?.toModel()
        if (local != null) {
            return BarcodeLookupResult.Found(local, null, null)
        }
        return EventsCdn.lookupBarcode(clean, isChinese)
    }

    fun saveSupplement(supp: Supplement) {
        viewModelScope.launch { dao.upsertSupplement(supp.toEntity()) }
    }

    fun deleteSupplement(id: String) {
        viewModelScope.launch { dao.deleteSupplement(id) }
    }

    fun toggleSupplementTaken(supp: Supplement, day: String = Day.today) {
        viewModelScope.launch {
            val st = uiState.value
            val existing = st.intakeLogs.firstOrNull { it.date == day && it.supplementId == supp.id }
            val wasTaken = existing?.status == IntakeStatus.taken
            if (wasTaken) {
                dao.deleteIntakeLog(day, supp.id)
                // 回补库存 & 移除联动饮食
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

    // ---- Races ----

    fun toggleFollowRace(raceId: String) {
        viewModelScope.launch { settingsStore.toggleFollowRace(raceId) }
    }

    // ---- Settings & Backup ----

    fun updateNickname(name: String) = viewModelScope.launch { settingsStore.updateNickname(name) }
    fun setGlobalLb(lb: Boolean) = viewModelScope.launch { settingsStore.setGlobalLb(lb) }
    fun setPerExerciseUnit(on: Boolean) = viewModelScope.launch { settingsStore.setPerExerciseUnit(on) }
    fun setExerciseUnit(exName: String, lb: Boolean) = viewModelScope.launch { settingsStore.setExerciseUnit(exName, lb) }
    fun setAppearance(mode: AppearanceMode) = viewModelScope.launch { settingsStore.setAppearance(mode) }
    fun setSkin(skin: AppSkin) = viewModelScope.launch { settingsStore.setSkin(skin) }
    fun setCycle(cycle: Cycle) = viewModelScope.launch { settingsStore.setCycle(cycle) }
    fun setAutoRest(on: Boolean) = viewModelScope.launch { settingsStore.setAutoRest(on) }
    fun setStepGoal(goal: Int) = viewModelScope.launch { settingsStore.setStepGoal(goal) }
    fun setSleepGoalMin(min: Int) = viewModelScope.launch { settingsStore.setSleepGoalMin(min) }

    fun setReminder(enabled: Boolean, hour: Int, minute: Int) {
        viewModelScope.launch {
            settingsStore.setReminder(enabled, hour, minute)
            CycleReminderWorker.schedule(getApplication(), enabled, hour, minute)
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
                if (parsed.newWorkouts.isNotEmpty()) {
                    dao.upsertWorkouts(parsed.newWorkouts.map { it.toEntity() })
                }
                if (parsed.mergedWeights.isNotEmpty()) {
                    dao.upsertWeights(parsed.mergedWeights.map { it.toEntity() })
                }
                parsed.newWorkouts.size to parsed.importedWeights.size
            }
            onDone(res)
        }
    }
}
