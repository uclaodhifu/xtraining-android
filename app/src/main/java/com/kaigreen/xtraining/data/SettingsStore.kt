package com.kaigreen.xtraining.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.kaigreen.xtraining.model.Cycle
import com.kaigreen.xtraining.model.DietGoal
import com.kaigreen.xtraining.model.PlateCfg
import com.kaigreen.xtraining.model.WU
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "xt_settings")

enum class AppearanceMode { SYSTEM, LIGHT, DARK }

enum class RestVoiceMode(val raw: Int) {
    OFF(0),
    HEADPHONES(1),
    ALWAYS(2);

    companion object {
        fun fromRaw(raw: Int?): RestVoiceMode = entries.firstOrNull { it.raw == raw } ?: HEADPHONES
    }
}

enum class AppSkin(val id: String, val zhName: String, val enName: String) {
    INS("ins", "霓虹", "Neon"),
    X("x", "黑白", "Mono"),
    TIKTOK("tiktok", "电光", "Electric"),
    SUNSET("sunset", "落日", "Sunset"),
    MINT("mint", "薄荷", "Mint"),
    OCEAN("ocean", "深海", "Ocean");

    companion object {
        fun fromId(id: String?): AppSkin = entries.firstOrNull { it.id == id } ?: INS
    }
}

data class UserSettings(
    val nickname: String = "",
    val avatarUri: String? = null,
    val globalLb: Boolean = WU.defaultGlobalUnit() == "lb",
    val perExerciseUnit: Boolean = false,
    val exerciseUnits: Map<String, String> = emptyMap(),
    val appearance: AppearanceMode = AppearanceMode.SYSTEM,
    val skin: AppSkin = AppSkin.INS,
    val cycle: Cycle = Cycle(),
    val restPresetSec: Int = 90,
    val autoRest: Boolean = true,
    val restVibrate: Boolean = true,
    val restVoiceMode: RestVoiceMode = RestVoiceMode.HEADPHONES,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 18,
    val reminderMinute: Int = 0,
    val dietGoal: DietGoal = DietGoal(),
    val stepGoal: Int = 10000,
    val sleepGoalMin: Int = 480,
    val plannedSleepBedMin: Int = 23 * 60 + 30,  // 23:30
    val plannedSleepWakeMin: Int = 7 * 60 + 30,  // 07:30
    val restDays: Set<String> = emptySet(),
    val doneDays: Set<String> = emptySet(),
    val followedRaces: Set<String> = emptySet(),
    val customPartMap: Map<String, String> = emptyMap(),
    val prPinned: String? = null,
    val plateConfigs: Map<String, PlateCfg> = emptyMap(),
    val exerciseTargets: Map<String, Double> = emptyMap(),
    val timedMap: Map<String, Boolean> = emptyMap(),
    val homeOrderRaw: String = "",
    val homeHiddenRaw: String = "",
    val waterByDay: Map<String, Int> = emptyMap(),
    val moodByDay: Map<String, MoodEntry> = emptyMap(),
    val habitOrderRaw: String = "",
    val habitHiddenRaw: String = "",
    val xiaomiStepTipShown: Boolean = false
)

class SettingsStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private object Keys {
        val NICKNAME = stringPreferencesKey("xt.nickname")
        val AVATAR_URI = stringPreferencesKey("xt.avatarUri")
        val UNIT = stringPreferencesKey("xt.unit")
        val PER_EXERCISE_UNIT = booleanPreferencesKey("xt.unitPerExercise")
        val EXERCISE_UNITS = stringPreferencesKey("xt.exerciseUnits")
        val APPEARANCE = stringPreferencesKey("xt.appearance")
        val SKIN = stringPreferencesKey("xt.skin")
        val CYCLE = stringPreferencesKey("xt.cycle")
        val REST_SEC = intPreferencesKey("xt.restSec")
        val AUTO_REST = booleanPreferencesKey("xt.autoRest")
        val REST_VIBRATE = booleanPreferencesKey("xt.restVibrate")
        val REST_VOICE = intPreferencesKey("xt.restVoice")
        val REMINDER_ON = booleanPreferencesKey("xt.reminderOn")
        val REMINDER_HOUR = intPreferencesKey("xt.reminderHour")
        val REMINDER_MIN = intPreferencesKey("xt.reminderMin")
        val DIET_GOAL = stringPreferencesKey("xt.dietGoal")
        val STEP_GOAL = intPreferencesKey("xt.stepGoal")
        val SLEEP_GOAL_MIN = intPreferencesKey("xt.sleepGoalMin")
        val SLEEP_BED_MIN = intPreferencesKey("xt.sleepBed")
        val SLEEP_WAKE_MIN = intPreferencesKey("xt.sleepWake")
        val REST_DAYS = stringSetPreferencesKey("xt.restDays")
        val DONE_DAYS = stringSetPreferencesKey("xt.doneDays")
        val FOLLOWED_RACES = stringSetPreferencesKey("xt.follow")
        val CUSTOM_PART_MAP = stringPreferencesKey("xt.partMap")
        val PR_PINNED = stringPreferencesKey("xt.prPinned")
        val PLATE_CFG = stringPreferencesKey("xt.plateCfg")
        val TARGETS = stringPreferencesKey("xt.targets")
        val TIMED_MAP = stringPreferencesKey("xt.timedMap")
        val HOME_ORDER = stringPreferencesKey("home.layout.order")
        val HOME_HIDDEN = stringPreferencesKey("home.layout.hidden")
        val WATER_BY_DAY = stringPreferencesKey("xt.waterByDay")
        val MOOD_BY_DAY = stringPreferencesKey("xt.moodByDay")
        val HABIT_ORDER = stringPreferencesKey("xt.habitOrder")
        val HABIT_HIDDEN = stringPreferencesKey("xt.habitHidden")
        val XIAOMI_TIP_SHOWN = booleanPreferencesKey("xt.xiaomiStepTipShown")
    }

    val settingsFlow: Flow<UserSettings> = context.settingsDataStore.data.map { p ->
        val defaultLb = WU.defaultGlobalUnit() == "lb"
        val unitStr = p[Keys.UNIT]
        val globalLb = if (unitStr != null) unitStr == "lb" else defaultLb

        val exUnits = p[Keys.EXERCISE_UNITS]?.let {
            runCatching { json.decodeFromString<Map<String, String>>(it) }.getOrNull()
        } ?: emptyMap()

        val cycle = p[Keys.CYCLE]?.let {
            runCatching { json.decodeFromString<Cycle>(it) }.getOrNull()
        } ?: Cycle()

        val dietGoal = p[Keys.DIET_GOAL]?.let {
            runCatching { json.decodeFromString<DietGoal>(it) }.getOrNull()
        } ?: DietGoal()

        val partMap = p[Keys.CUSTOM_PART_MAP]?.let {
            runCatching { json.decodeFromString<Map<String, String>>(it) }.getOrNull()
        } ?: emptyMap()

        val plateCfgs = p[Keys.PLATE_CFG]?.let {
            runCatching { json.decodeFromString<Map<String, PlateCfg>>(it) }.getOrNull()
        } ?: emptyMap()

        val targets = p[Keys.TARGETS]?.let {
            runCatching { json.decodeFromString<Map<String, Double>>(it) }.getOrNull()
        } ?: emptyMap()

        val timedMap = p[Keys.TIMED_MAP]?.let {
            runCatching { json.decodeFromString<Map<String, Boolean>>(it) }.getOrNull()
        } ?: emptyMap()

        val waterByDay = p[Keys.WATER_BY_DAY]?.let {
            runCatching { json.decodeFromString<Map<String, Int>>(it) }.getOrNull()
        } ?: emptyMap()

        val moodByDay = p[Keys.MOOD_BY_DAY]?.let {
            runCatching { json.decodeFromString<Map<String, MoodEntry>>(it) }.getOrNull()
        } ?: emptyMap()

        UserSettings(
            nickname = p[Keys.NICKNAME] ?: "",
            avatarUri = p[Keys.AVATAR_URI]?.takeIf { it.isNotBlank() },
            globalLb = globalLb,
            perExerciseUnit = p[Keys.PER_EXERCISE_UNIT] ?: false,
            exerciseUnits = exUnits,
            appearance = runCatching { AppearanceMode.valueOf(p[Keys.APPEARANCE] ?: "SYSTEM") }
                .getOrDefault(AppearanceMode.SYSTEM),
            skin = AppSkin.fromId(p[Keys.SKIN]),
            cycle = cycle,
            restPresetSec = p[Keys.REST_SEC] ?: 90,
            autoRest = p[Keys.AUTO_REST] ?: true,
            restVibrate = p[Keys.REST_VIBRATE] ?: true,
            restVoiceMode = RestVoiceMode.fromRaw(p[Keys.REST_VOICE]),
            reminderEnabled = p[Keys.REMINDER_ON] ?: false,
            reminderHour = p[Keys.REMINDER_HOUR] ?: 18,
            reminderMinute = p[Keys.REMINDER_MIN] ?: 0,
            dietGoal = dietGoal,
            stepGoal = (p[Keys.STEP_GOAL] ?: 10000).coerceIn(2000, 30000),
            sleepGoalMin = (p[Keys.SLEEP_GOAL_MIN] ?: 480).coerceIn(300, 600),
            plannedSleepBedMin = (p[Keys.SLEEP_BED_MIN] ?: (23 * 60 + 30)).coerceIn(0, 1439),
            plannedSleepWakeMin = (p[Keys.SLEEP_WAKE_MIN] ?: (7 * 60 + 30)).coerceIn(0, 1439),
            restDays = p[Keys.REST_DAYS] ?: emptySet(),
            doneDays = p[Keys.DONE_DAYS] ?: emptySet(),
            followedRaces = p[Keys.FOLLOWED_RACES] ?: emptySet(),
            customPartMap = partMap,
            prPinned = p[Keys.PR_PINNED]?.takeIf { it.isNotBlank() },
            plateConfigs = plateCfgs,
            exerciseTargets = targets,
            timedMap = timedMap,
            homeOrderRaw = p[Keys.HOME_ORDER] ?: "",
            homeHiddenRaw = p[Keys.HOME_HIDDEN] ?: "",
            waterByDay = waterByDay,
            moodByDay = moodByDay,
            habitOrderRaw = p[Keys.HABIT_ORDER] ?: "",
            habitHiddenRaw = p[Keys.HABIT_HIDDEN] ?: "",
            xiaomiStepTipShown = p[Keys.XIAOMI_TIP_SHOWN] ?: false
        )
    }

    suspend fun updateNickname(name: String) {
        context.settingsDataStore.edit { it[Keys.NICKNAME] = name.trim().take(16) }
    }

    suspend fun updateAvatarUri(uri: String?) {
        context.settingsDataStore.edit {
            if (uri.isNullOrBlank()) it.remove(Keys.AVATAR_URI) else it[Keys.AVATAR_URI] = uri
        }
    }

    private val serviceMirrorPrefs = context.applicationContext.getSharedPreferences(SERVICE_MIRROR_PREFS, Context.MODE_PRIVATE)

    suspend fun setGlobalLb(lb: Boolean) {
        serviceMirrorPrefs.edit().putBoolean("globalLb", lb).apply()
        context.settingsDataStore.edit { it[Keys.UNIT] = if (lb) "lb" else "kg" }
    }

    suspend fun setPerExerciseUnit(enabled: Boolean) {
        serviceMirrorPrefs.edit().putBoolean("perExerciseUnit", enabled).apply()
        context.settingsDataStore.edit { it[Keys.PER_EXERCISE_UNIT] = enabled }
    }

    suspend fun setExerciseUnit(exerciseName: String, lb: Boolean) {
        context.settingsDataStore.edit { p ->
            val current = p[Keys.EXERCISE_UNITS]?.let {
                runCatching { json.decodeFromString<Map<String, String>>(it) }.getOrNull()
            }?.toMutableMap() ?: mutableMapOf()
            current[exerciseName] = if (lb) "lb" else "kg"
            val encoded = json.encodeToString(current)
            serviceMirrorPrefs.edit().putString("exerciseUnits", encoded).apply()
            p[Keys.EXERCISE_UNITS] = encoded
        }
    }

    suspend fun setAppearance(mode: AppearanceMode) {
        context.settingsDataStore.edit { it[Keys.APPEARANCE] = mode.name }
    }

    suspend fun setSkin(skin: AppSkin) {
        context.settingsDataStore.edit { it[Keys.SKIN] = skin.id }
    }

    suspend fun setCycle(cycle: Cycle) {
        context.settingsDataStore.edit { it[Keys.CYCLE] = json.encodeToString(cycle) }
    }

    suspend fun setRestPresetSec(sec: Int) {
        serviceMirrorPrefs.edit().putInt("restPresetSec", sec).apply()
        context.settingsDataStore.edit { it[Keys.REST_SEC] = sec }
    }

    suspend fun setAutoRest(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_REST] = enabled }
    }

    suspend fun setRestVibrate(enabled: Boolean) {
        serviceMirrorPrefs.edit().putBoolean("restVibrate", enabled).apply()
        context.settingsDataStore.edit { it[Keys.REST_VIBRATE] = enabled }
    }

    suspend fun setRestVoiceMode(mode: RestVoiceMode) {
        serviceMirrorPrefs.edit().putInt("restVoice", mode.raw).apply()
        context.settingsDataStore.edit { it[Keys.REST_VOICE] = mode.raw }
    }

    suspend fun setReminder(enabled: Boolean, hour: Int, minute: Int) {
        context.settingsDataStore.edit {
            it[Keys.REMINDER_ON] = enabled
            it[Keys.REMINDER_HOUR] = hour.coerceIn(0, 23)
            it[Keys.REMINDER_MIN] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setDietGoal(goal: DietGoal) {
        context.settingsDataStore.edit { it[Keys.DIET_GOAL] = json.encodeToString(goal) }
    }

    suspend fun setStepGoal(goal: Int) {
        val clamped = ((goal.coerceIn(2000, 30000) + 250) / 500) * 500
        context.settingsDataStore.edit { it[Keys.STEP_GOAL] = clamped }
    }

    suspend fun setSleepGoalMin(min: Int) {
        val clamped = ((min.coerceIn(300, 600) + 7) / 15) * 15
        context.settingsDataStore.edit { it[Keys.SLEEP_GOAL_MIN] = clamped }
    }

    suspend fun setPlannedSleepWindow(bedMin: Int, wakeMin: Int) {
        context.settingsDataStore.edit {
            it[Keys.SLEEP_BED_MIN] = bedMin.coerceIn(0, 1439)
            it[Keys.SLEEP_WAKE_MIN] = wakeMin.coerceIn(0, 1439)
        }
    }

    suspend fun toggleRestDay(day: String, isRest: Boolean) {
        context.settingsDataStore.edit { p ->
            val set = (p[Keys.REST_DAYS] ?: emptySet()).toMutableSet()
            if (isRest) set.add(day) else set.remove(day)
            p[Keys.REST_DAYS] = set
        }
    }

    suspend fun setDoneDay(day: String, isDone: Boolean) {
        context.settingsDataStore.edit { p ->
            val set = (p[Keys.DONE_DAYS] ?: emptySet()).toMutableSet()
            if (isDone) set.add(day) else set.remove(day)
            p[Keys.DONE_DAYS] = set
        }
    }

    suspend fun setRestAndDoneDays(restDays: Set<String>, doneDays: Set<String>) {
        context.settingsDataStore.edit { p ->
            p[Keys.REST_DAYS] = restDays
            p[Keys.DONE_DAYS] = doneDays
        }
    }

    suspend fun toggleFollowRace(raceId: String) {
        context.settingsDataStore.edit { p ->
            val set = (p[Keys.FOLLOWED_RACES] ?: emptySet()).toMutableSet()
            if (raceId in set) set.remove(raceId) else set.add(raceId)
            p[Keys.FOLLOWED_RACES] = set
        }
    }

    suspend fun setCustomPart(exerciseName: String, part: String) {
        context.settingsDataStore.edit { p ->
            val map = p[Keys.CUSTOM_PART_MAP]?.let {
                runCatching { json.decodeFromString<Map<String, String>>(it) }.getOrNull()
            }?.toMutableMap() ?: mutableMapOf()
            map[exerciseName] = part
            val encoded = json.encodeToString(map)
            serviceMirrorPrefs.edit().putString("customPartMap", encoded).apply()
            p[Keys.CUSTOM_PART_MAP] = encoded
        }
    }

    suspend fun setPlateConfig(exerciseName: String, cfg: PlateCfg?) {
        context.settingsDataStore.edit { p ->
            val map = p[Keys.PLATE_CFG]?.let {
                runCatching { json.decodeFromString<Map<String, PlateCfg>>(it) }.getOrNull()
            }?.toMutableMap() ?: mutableMapOf()
            if (cfg == null) map.remove(exerciseName) else map[exerciseName] = cfg
            p[Keys.PLATE_CFG] = json.encodeToString(map)
        }
    }

    suspend fun setExerciseTarget(exerciseName: String, targetKg: Double?) {
        context.settingsDataStore.edit { p ->
            val map = p[Keys.TARGETS]?.let {
                runCatching { json.decodeFromString<Map<String, Double>>(it) }.getOrNull()
            }?.toMutableMap() ?: mutableMapOf()
            if (targetKg == null || targetKg <= 0.0) map.remove(exerciseName) else map[exerciseName] = targetKg
            p[Keys.TARGETS] = json.encodeToString(map)
        }
    }

    suspend fun setTimedExercise(exerciseName: String, timed: Boolean) {
        context.settingsDataStore.edit { p ->
            val map = p[Keys.TIMED_MAP]?.let {
                runCatching { json.decodeFromString<Map<String, Boolean>>(it) }.getOrNull()
            }?.toMutableMap() ?: mutableMapOf()
            map[exerciseName] = timed
            val encoded = json.encodeToString(map)
            serviceMirrorPrefs.edit().putString("timedMap", encoded).apply()
            p[Keys.TIMED_MAP] = encoded
        }
    }

    suspend fun setTimedMap(map: Map<String, Boolean>) {
        val encoded = json.encodeToString(map)
        serviceMirrorPrefs.edit().putString("timedMap", encoded).apply()
        context.settingsDataStore.edit { it[Keys.TIMED_MAP] = encoded }
    }

    suspend fun setHomeLayout(orderRaw: String, hiddenRaw: String) {
        context.settingsDataStore.edit {
            it[Keys.HOME_ORDER] = orderRaw
            it[Keys.HOME_HIDDEN] = hiddenRaw
        }
    }

    /** 喝水只存本机，不写 Health Connect；按具体 day 加减，跨零点撤销精准扣原来那天 */
    suspend fun addWater(day: String, deltaMl: Int) {
        context.settingsDataStore.edit { p ->
            val map = p[Keys.WATER_BY_DAY]?.let {
                runCatching { json.decodeFromString<Map<String, Int>>(it) }.getOrNull()
            }?.toMutableMap() ?: mutableMapOf()
            val next = ((map[day] ?: 0) + deltaMl).coerceAtLeast(0)
            if (next == 0) map.remove(day) else map[day] = next
            p[Keys.WATER_BY_DAY] = json.encodeToString(map)
        }
    }

    suspend fun setWaterByDay(map: Map<String, Int>) {
        context.settingsDataStore.edit { it[Keys.WATER_BY_DAY] = json.encodeToString(map) }
    }

    /** 今日心情只存本机 */
    suspend fun setMood(entry: MoodEntry) {
        context.settingsDataStore.edit { p ->
            val map = p[Keys.MOOD_BY_DAY]?.let {
                runCatching { json.decodeFromString<Map<String, MoodEntry>>(it) }.getOrNull()
            }?.toMutableMap() ?: mutableMapOf()
            map[entry.day] = entry
            p[Keys.MOOD_BY_DAY] = json.encodeToString(map)
        }
    }

    suspend fun setMoodByDay(map: Map<String, MoodEntry>) {
        context.settingsDataStore.edit { it[Keys.MOOD_BY_DAY] = json.encodeToString(map) }
    }

    suspend fun setHabitLayout(orderRaw: String, hiddenRaw: String) {
        context.settingsDataStore.edit {
            it[Keys.HABIT_ORDER] = orderRaw
            it[Keys.HABIT_HIDDEN] = hiddenRaw
        }
    }

    suspend fun markXiaomiStepTipShown() {
        context.settingsDataStore.edit { it[Keys.XIAOMI_TIP_SHOWN] = true }
    }

    companion object {
        const val SERVICE_MIRROR_PREFS = "xt_rest_service_mirror"

        fun readRestVibrate(context: Context): Boolean =
            context.applicationContext.getSharedPreferences(SERVICE_MIRROR_PREFS, Context.MODE_PRIVATE)
                .getBoolean("restVibrate", true)

        fun readRestVoiceMode(context: Context): RestVoiceMode =
            RestVoiceMode.fromRaw(
                context.applicationContext.getSharedPreferences(SERVICE_MIRROR_PREFS, Context.MODE_PRIVATE)
                    .getInt("restVoice", RestVoiceMode.HEADPHONES.raw)
            )

        fun readRestPresetSec(context: Context): Int =
            context.applicationContext.getSharedPreferences(SERVICE_MIRROR_PREFS, Context.MODE_PRIVATE)
                .getInt("restPresetSec", 90)
                .coerceAtLeast(15)

        fun readGlobalLb(context: Context): Boolean {
            val sp = context.applicationContext.getSharedPreferences(SERVICE_MIRROR_PREFS, Context.MODE_PRIVATE)
            return if (sp.contains("globalLb")) sp.getBoolean("globalLb", false) else WU.defaultGlobalUnit() == "lb"
        }

        fun readPerExerciseUnit(context: Context): Boolean =
            context.applicationContext.getSharedPreferences(SERVICE_MIRROR_PREFS, Context.MODE_PRIVATE)
                .getBoolean("perExerciseUnit", false)

        fun readExerciseUnits(context: Context): Map<String, String> {
            val raw = context.applicationContext.getSharedPreferences(SERVICE_MIRROR_PREFS, Context.MODE_PRIVATE)
                .getString("exerciseUnits", null) ?: return emptyMap()
            return runCatching { Json { ignoreUnknownKeys = true }.decodeFromString<Map<String, String>>(raw) }
                .getOrDefault(emptyMap())
        }

        fun readCustomPartMap(context: Context): Map<String, String> {
            val raw = context.applicationContext.getSharedPreferences(SERVICE_MIRROR_PREFS, Context.MODE_PRIVATE)
                .getString("customPartMap", null) ?: return emptyMap()
            return runCatching { Json { ignoreUnknownKeys = true }.decodeFromString<Map<String, String>>(raw) }
                .getOrDefault(emptyMap())
        }

        fun readTimedMap(context: Context): Map<String, Boolean> {
            val raw = context.applicationContext.getSharedPreferences(SERVICE_MIRROR_PREFS, Context.MODE_PRIVATE)
                .getString("timedMap", null) ?: return emptyMap()
            return runCatching { Json { ignoreUnknownKeys = true }.decodeFromString<Map<String, Boolean>>(raw) }
                .getOrDefault(emptyMap())
        }
    }
}
