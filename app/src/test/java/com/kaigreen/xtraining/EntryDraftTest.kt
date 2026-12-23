package com.kaigreen.xtraining

import com.kaigreen.xtraining.data.EntryDraftStore
import com.kaigreen.xtraining.model.Exercise
import com.kaigreen.xtraining.model.SetRow
import com.kaigreen.xtraining.model.Workout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EntryDraftTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class MemoryPrefs : EntryDraftStore.PrefsAdapter {
        private var hasDraftFlag = false
        private var draftDay: String? = null

        override fun getBoolean(key: String, def: Boolean): Boolean = hasDraftFlag
        override fun getString(key: String, def: String?): String? = draftDay
        override fun putDraftMeta(hasDraft: Boolean, day: String?) {
            hasDraftFlag = hasDraft
            draftDay = day
        }
    }

    @Test
    fun saveAndLoadSameDayDraftPreservesExercisesAndSets() {
        val dir = tempFolder.newFolder("draft1")
        val prefs = MemoryPrefs()
        val store = EntryDraftStore(dir, prefs)

        assertFalse(store.hasDraft("2026-12-15"))

        val workout = Workout(
            id = "draft-1",
            date = "2026-12-15",
            parts = listOf("胸"),
            exercises = listOf(
                Exercise(
                    name = "卧推",
                    setup = "座椅 4 档",
                    sets = listOf(
                        SetRow(w = "80", r = "10"),
                        SetRow(w = "85", r = "8"),
                        SetRow(w = "85", r = "7")
                    )
                )
            ),
            note = "胸肌发力很稳"
        )
        store.save(workout)

        assertTrue(store.hasDraft("2026-12-15"))
        val restored = store.load("2026-12-15")
        assertNotNull(restored)
        assertEquals("draft-1", restored!!.id)
        assertEquals(1, restored.exercises.size)
        assertEquals(3, restored.exercises.first().sets.size)
        assertEquals("座椅 4 档", restored.exercises.first().setup)
        assertEquals("胸肌发力很稳", restored.note)
    }

    @Test
    fun staleDraftFromPreviousDayIsAutoCleared() {
        val dir = tempFolder.newFolder("draft2")
        val prefs = MemoryPrefs()
        var now = System.currentTimeMillis()
        val store = EntryDraftStore(dir, prefs) { now }

        val yesterdayWorkout = Workout(
            id = "draft-old",
            date = "2026-12-14",
            parts = listOf("背"),
            exercises = listOf(Exercise(name = "高位下拉", sets = listOf(SetRow(w = "60", r = "10"))))
        )
        store.save(yesterdayWorkout)

        assertTrue(store.hasDraft("2026-12-14"))
        // 刚过零点还在练：继续保留
        assertTrue(store.hasDraft("2026-12-15"))
        assertEquals("draft-old", store.load("2026-12-15")?.id)
        // 过了 6 小时再打开，或隔了不止一天：自动清理
        now += EntryDraftStore.CROSS_MIDNIGHT_KEEP_MS + 60_000L
        assertFalse(store.hasDraft("2026-12-15"))
        assertNull(store.load("2026-12-15"))
    }

    @Test
    fun emptyWorkoutDeletesDraftAutomatically() {
        val dir = tempFolder.newFolder("draft3")
        val prefs = MemoryPrefs()
        val store = EntryDraftStore(dir, prefs)

        store.save(
            Workout(
                id = "draft-3",
                date = "2026-12-15",
                parts = listOf("腿"),
                exercises = listOf(Exercise(name = "深蹲", sets = listOf(SetRow(w = "100", r = "8"))))
            )
        )
        assertTrue(store.hasDraft("2026-12-15"))

        // 动作和备注都清空后，自动删除草稿
        store.save(
            Workout(
                id = "draft-3",
                date = "2026-12-15",
                parts = listOf("腿"),
                exercises = emptyList(),
                note = "   "
            )
        )
        assertFalse(store.hasDraft("2026-12-15"))
        assertNull(store.load("2026-12-15"))
    }
}
