package com.kaigreen.xtraining.data

import android.content.Context
import com.kaigreen.xtraining.model.Day
import com.kaigreen.xtraining.model.Workout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 训练自动保存草稿（对齐 iOS DragDraft.swift 的 EntryDraft）：
 * - 原子写入 filesDir/entryDraft.json（先写 .tmp 再 rename）
 * - 同步维护轻量布尔 hasDraft + hasDraftDay，首页只读轻量标志，不解码整份 JSON
 * - 动作和备注均为空时自动删掉草稿；跨天草稿自动清理
 * - 草稿不进入备份 JSON
 */
class EntryDraftStore(
    private val draftDir: File,
    private val prefs: PrefsAdapter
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

    /** 轻量检查今天是否有未保存草稿（不解析 JSON 文件） */
    fun hasDraft(today: String = Day.today): Boolean {
        if (!prefs.getBoolean(KEY_HAS_DRAFT, false)) return false
        val day = prefs.getString(KEY_HAS_DRAFT_DAY, null)
        if (day != null && day != today) {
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
    fun save(workout: Workout) {
        val hasExercises = workout.exercises.any { it.name.trim().isNotEmpty() || it.sets.any { s -> s.hasContent } }
        val hasNote = workout.note.trim().isNotEmpty()
        if (!hasExercises && !hasNote) {
            clear()
            return
        }
        if (!draftDir.exists()) draftDir.mkdirs()
        val encoded = json.encodeToString(workout)
        tempFile.writeText(encoded, Charsets.UTF_8)
        if (draftFile.exists()) draftFile.delete()
        if (!tempFile.renameTo(draftFile)) {
            draftFile.writeText(encoded, Charsets.UTF_8)
            tempFile.delete()
        }
        prefs.putDraftMeta(true, workout.date)
    }

    /** 读取今天的草稿；不是今天的自动清掉并返回 null */
    fun load(today: String = Day.today): Workout? {
        if (!draftFile.exists()) {
            if (prefs.getBoolean(KEY_HAS_DRAFT, false)) clear()
            return null
        }
        val parsed = runCatching {
            json.decodeFromString<Workout>(draftFile.readText(Charsets.UTF_8))
        }.getOrNull()
        if (parsed == null || parsed.date != today) {
            clear()
            return null
        }
        val hasExercises = parsed.exercises.any { it.name.trim().isNotEmpty() || it.sets.any { s -> s.hasContent } }
        val hasNote = parsed.note.trim().isNotEmpty()
        if (!hasExercises && !hasNote) {
            clear()
            return null
        }
        prefs.putDraftMeta(true, parsed.date)
        return parsed
    }

    fun clear() {
        runCatching { draftFile.delete() }
        runCatching { tempFile.delete() }
        prefs.putDraftMeta(false, null)
    }

    companion object {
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
