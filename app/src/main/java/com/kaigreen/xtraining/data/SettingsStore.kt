package com.kaigreen.xtraining.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.kaigreen.xtraining.model.Cycle
import com.kaigreen.xtraining.model.DietGoal
import com.kaigreen.xtraining.model.WU
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "xt_settings")

enum class AppearanceMode { SYSTEM, LIGHT, DARK }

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
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 18,
    val reminderMinute: Int = 0,
    val dietGoal: DietGoal = DietGoal(),
    val stepGoal: Int = 10000,
    val sleepGoalMin: Int = 480,
    val restDays: Set<String> = emptySet(),
    val doneDays: Set<String> = emptySet(),
    val followedRaces: Set<String> = emptySet(),
    val customPartMap: Map<String, String> = emptyMap(),
    val prPinned: String? = null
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
        val REMINDER_ON = booleanPreferencesKey("xt.reminderOn")
        val REMINDER_HOUR = intPreferencesKey("xt.reminderHour")
        val REMINDER_MIN = intPreferencesKey("xt.reminderMin")
        val DIET_GOAL = stringPreferencesKey("xt.dietGoal")
        val STEP_GOAL = intPreferencesKey("xt.stepGoal")
        val SLEEP_GOAL_MIN = intPreferencesKey("xt.sleepGoalMin")
        val REST_DAYS = stringSetPreferencesKey("xt.restDays")
        val DONE_DAYS = stringSetPreferencesKey("xt.doneDays")
        val FOLLOWED_RACES = stringSetPreferencesKey("xt.follow")
        val CUSTOM_PART_MAP = stringPreferencesKey("xt.partMap")
        val PR_PINNED = stringPreferencesKey("xt.prPinned")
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
            reminderEnabled = p[Keys.REMINDER_ON] ?: false,
            reminderHour = p[Keys.REMINDER_HOUR] ?: 18,
            reminderMinute = p[Keys.REMINDER_MIN] ?: 0,
            dietGoal = dietGoal,
            stepGoal = (p[Keys.STEP_GOAL] ?: 10000).coerceIn(2000, 30000),
            sleepGoalMin = (p[Keys.SLEEP_GOAL_MIN] ?: 480).coerceIn(300, 600),
            restDays = p[Keys.REST_DAYS] ?: emptySet(),
            doneDays = p[Keys.DONE_DAYS] ?: emptySet(),
            followedRaces = p[Keys.FOLLOWED_RACES] ?: emptySet(),
            customPartMap = partMap,
            prPinned = p[Keys.PR_PINNED]?.takeIf { it.isNotBlank() }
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

    suspend fun setGlobalLb(lb: Boolean) {
        context.settingsDataStore.edit { it[Keys.UNIT] = if (lb) "lb" else "kg" }
    }

    suspend fun setPerExerciseUnit(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.PER_EXERCISE_UNIT] = enabled }
    }

    suspend fun setExerciseUnit(exerciseName: String, lb: Boolean) {
        context.settingsDataStore.edit { p ->
            val current = p[Keys.EXERCISE_UNITS]?.let {
                runCatching { json.decodeFromString<Map<String, String>>(it) }.getOrNull()
            }?.toMutableMap() ?: mutableMapOf()
            current[exerciseName] = if (lb) "lb" else "kg"
            p[Keys.EXERCISE_UNITS] = json.encodeToString(current)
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
        context.settingsDataStore.edit { it[Keys.REST_SEC] = sec }
    }

    suspend fun setAutoRest(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_REST] = enabled }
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
            p[Keys.CUSTOM_PART_MAP] = json.encodeToString(map)
        }
    }
}
