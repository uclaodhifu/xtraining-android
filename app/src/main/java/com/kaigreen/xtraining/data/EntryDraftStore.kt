package com.kaigreen.xtraining.data

import android.content.Context
import com.kaigreen.xtraining.model.Day
import com.kaigreen.xtraining.model.Exercise
import com.kaigreen.xtraining.model.GymRef
import com.kaigreen.xtraining.model.SetRow
import com.kaigreen.xtraining.model.Workout
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * 草稿专用持久化 DTO：单独保存每组/每个动作的 localId，确保进程重启后通知按钮仍能精确定位到同一组。
 * 注意：localId 仅存在于本机 entryDraft.json，绝不写入 iOS 互导备份（BackupCodec）。
 */
@Serializable
internal data class DraftSetRowDto(
    val localId: String = "",
    val w: String = "",
    val r: String = "",
    val min: String = "",
    val p: List<Int>? = null,
    val inkW: String? = null,
    val inkR: String? = null,
    val done: Boolean? = null,
    val tag: String? = null
) {
    fun toModel(): SetRow = SetRow(
        w = w,
        r = r,
        min = min,
        p = p,
        inkW = inkW,
        inkR = inkR,
        done = done,
        tag = tag,
        localId = localId.ifBlank { UUID.randomUUID().toString() }
    )
}

@Serializable
internal data class DraftExerciseDto(
    val localId: String = "",
    val name: String = "",
    val sets: List<DraftSetRowDto> = emptyList(),
    val inkName: String? = null,
    val setup: String? = null
) {
    fun toModel(): Exercise = Exercise(
        name = name,
        sets = sets.map { it.toModel() },
        inkName = inkName,
        setup = setup,
        localId = localId.ifBlank { UUID.randomUUID().toString() }
    )
}

@Serializable
internal data class DraftWorkoutDto(
    val id: String = "",
    val date: String = Day.today,
    val parts: List<String> = emptyList(),
    val title: String = "",
    val exercises: List<DraftExerciseDto> = emptyList(),
    val note: String = "",
    val mood: Int? = null,
    val createdAt: Double = 0.0,
    val editedAt: Double = 0.0,
    val gym: GymRef? = null,
    val activeTimedRun: ActiveTimedRun? = null
) {
    fun toModel(): Workout = Workout(
        id = id.ifBlank { UUID.randomUUID().toString() },
        date = date,
        parts = parts,
        title = title,
        exercises = exercises.map { it.toModel() },
        note = note,
        mood = mood,
        createdAt = createdAt,
        editedAt = editedAt,
        gym = gym
    )

    companion object {
        fun from(w: Workout, activeTimedRun: ActiveTimedRun? = null): DraftWorkoutDto = DraftWorkoutDto(
            id = w.id,
            date = w.date,
            parts = w.parts,
            title = w.title,
            exercises = w.exercises.map { ex ->
                DraftExerciseDto(
                    localId = ex.localId,
                    name = ex.name,
                    sets = ex.sets.map { s ->
                        DraftSetRowDto(
                            localId = s.localId,
                            w = s.w,
                            r = s.r,
                            min = s.min,
                            p = s.p,
                            inkW = s.inkW,
                            inkR = s.inkR,
                            done = s.done,
                            tag = s.tag
                        )
                    },
                    inkName = ex.inkName,
                    setup = ex.setup
                )
            },
            note = w.note,
            mood = w.mood,
            createdAt = w.createdAt,
            editedAt = w.editedAt,
            gym = w.gym,
            activeTimedRun = activeTimedRun
        )
    }
}

/**
 * 训练自动保存草稿（对齐 iOS DragDraft.swift 的 EntryDraft）：
 * - 原子写入 filesDir/entryDraft.json（先写 .tmp 再 rename）
 * - 单独保存每组/动作的固定 localId（兼容不含 localId 的旧草稿），绝不写入互导备份 JSON
 * - 同步维护轻量布尔 hasDraft + hasDraftDay，首页只读轻量标志，不解码整份 JSON
 * - 动作和备注均为空时自动删掉草稿；跨天草稿自动清理，但刚过零点还在练的（昨天的草稿、最后写入不超过 6 小时）继续保留
 */
class EntryDraftStore(
    private val draftDir: File,
    private val prefs: PrefsAdapter,
    private val nowMs: () -> Long = System::currentTimeMillis
) {
    interface PrefsAdapter {
        fun getBoolean(key: String, def: Boolean): Boolean
        fun getString(key: String, def: String?): String?
        fun putDraftMeta(hasDraft: Boolean, day: String?)
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val draftFile: File get() = File(draftDir, "entryDraft.json")
    private val tempFile: File get() = File(draftDir, "entryDraft.json.tmp")

    /** 今天的草稿，或跨零点仍在进行的昨天的草稿 */
    private fun isLive(day: String, today: String): Boolean =
        day == today ||
            (day == Day.add(today, -1) && nowMs() - draftFile.lastModified() < CROSS_MIDNIGHT_KEEP_MS)

    /** 轻量检查今天是否有未保存草稿（不解析 JSON 文件） */
    fun hasDraft(today: String = Day.today): Boolean {
        if (!prefs.getBoolean(KEY_HAS_DRAFT, false)) return false
        val day = prefs.getString(KEY_HAS_DRAFT_DAY, null)
        if (day != null && !isLive(day, today)) {
            clear()
            return false
        }
        if (!draftFile.exists()) {
            clear()
            return false
        }
        return true
    }

    /** 原子落盘；若动作列表和备注都空则直接清除草稿 */
    fun save(workout: Workout, activeTimedRun: ActiveTimedRun? = null) {
        if (!hasContent(workout)) {
            clear()
            return
        }
        if (!draftDir.exists()) draftDir.mkdirs()
        val encoded = json.encodeToString(DraftWorkoutDto.from(workout, activeTimedRun))
        tempFile.writeText(encoded, Charsets.UTF_8)
        if (draftFile.exists()) draftFile.delete()
        if (!tempFile.renameTo(draftFile)) {
            draftFile.writeText(encoded, Charsets.UTF_8)
            tempFile.delete()
        }
        prefs.putDraftMeta(true, workout.date)
    }

    /** 读取今天的草稿与正在计时的单组状态（进程重启后计时不漂移） */
    fun loadWithTimedRun(today: String = Day.today): Pair<Workout, ActiveTimedRun?>? {
        if (!draftFile.exists()) {
            if (prefs.getBoolean(KEY_HAS_DRAFT, false)) clear()
            return null
        }
        val dto = runCatching {
            json.decodeFromString<DraftWorkoutDto>(draftFile.readText(Charsets.UTF_8))
        }.getOrNull()
        val parsed = dto?.toModel()
        if (parsed == null || !isLive(parsed.date, today)) {
            clear()
            return null
        }
        if (!hasContent(parsed)) {
            clear()
            return null
        }
        prefs.putDraftMeta(true, parsed.date)
        return parsed to dto.activeTimedRun
    }

    /** 读取今天的草稿（还原每组固定 localId）；不是今天的自动清掉并返回 null */
    fun load(today: String = Day.today): Workout? = loadWithTimedRun(today)?.first

    fun clear() {
        runCatching { draftFile.delete() }
        runCatching { tempFile.delete() }
        prefs.putDraftMeta(false, null)
    }

    companion object {
        /** 跨零点继续训练时，昨天的草稿从最后一次写入起保留多久 */
        const val CROSS_MIDNIGHT_KEEP_MS = 6 * 60 * 60 * 1000L

        fun hasContent(w: Workout): Boolean =
            w.note.trim().isNotEmpty() ||
                w.exercises.any { it.name.trim().isNotEmpty() || it.sets.any { s -> s.hasContent } }

        private const val PREF_NAME = "xt_entry_draft_meta"
        private const val KEY_HAS_DRAFT = "xt.hasDraft"
        private const val KEY_HAS_DRAFT_DAY = "xt.hasDraftDay"

        fun create(context: Context): EntryDraftStore {
            val sp = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            return EntryDraftStore(
                draftDir = context.applicationContext.filesDir,
                prefs = object : PrefsAdapter {
                    override fun getBoolean(key: String, def: Boolean) = sp.getBoolean(key, def)
                    override fun getString(key: String, def: String?) = sp.getString(key, def)
                    override fun putDraftMeta(hasDraft: Boolean, day: String?) {
                        sp.edit()
                            .putBoolean(KEY_HAS_DRAFT, hasDraft)
                            .apply {
                                if (day == null) remove(KEY_HAS_DRAFT_DAY) else putString(KEY_HAS_DRAFT_DAY, day)
                            }
                            .apply()
                    }
                }
            )
        }
    }
}
