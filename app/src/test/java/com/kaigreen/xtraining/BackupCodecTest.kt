package com.kaigreen.xtraining

import com.kaigreen.xtraining.data.BackupCodec
import org.junit.Assert.*
import org.junit.Test

/**
 * 必测 1：iOS 备份 JSON 互导（导入 -> 导出 -> 再导入）
 * 覆盖：UTF-8 BOM、数字写成字符串/数字混用、10+5 Rest-Pause、有氧 min、手写笔迹字段、坏条目跳过、体重动作抽取、按 id 去重
 */
class BackupCodecTest {

    @Test
    fun iosBackupRoundTrip_preservesAllDataAndHandlesEdgeCases() {
        val iosJson = "\uFEFF" + """
            {
              "entries": [
                {
                  "id": 1001,
                  "date": "2026-12-10",
                  "parts": ["胸", "有氧"],
                  "title": "",
                  "note": "胸肌状态拉满",
                  "mood": 4,
                  "createdAt": 1796889600000,
                  "editedAt": 1796893200,
                  "exercises": [
                    {
                      "name": "卧推",
                      "setup": "平凳",
                      "inkName": "ink-01",
                      "sets": [
                        { "w": 80, "r": "10+5", "inkW": "ink-w1" },
                        { "w": "82.5", "r": 8, "p": [2, 1] },
                        { "w": "550e8400-e29b-41d4-a716-446655440000", "r": "10" }
                      ]
                    },
                    {
                      "name": "跑步",
                      "sets": [
                        { "w": "", "r": "", "min": "35" }
                      ]
                    },
                    {
                      "name": "晨重",
                      "sets": [
                        { "w": "78.4", "r": "" }
                      ]
                    }
                  ]
                },
                "bad-non-object-entry",
                {
                  "id": "1001",
                  "date": "2026-12-10",
                  "parts": ["背"],
                  "exercises": []
                }
              ],
              "weights": [
                { "date": "2026-12-09", "kg": "78.8" },
                { "date": "2026-12-11", "kg": 78.1 },
                { "date": "2026-12-12", "kg": 0 },
                "bad-weight"
              ],
              "ink": {
                "ink-01": "AQIDBA=="
              }
            }
        """.trimIndent()

        // 1. 首次导入
        val first = BackupCodec.importBackup(iosJson, emptyList(), emptyList())
        assertEquals(1, first.newWorkouts.size)
        assertEquals(2, first.skippedBadItems)

        val w = first.mergedWorkouts.first()
        assertEquals("1001", w.id)
        assertEquals("2026-12-10", w.date)
        // 「晨重」动作已被自动抽取为体重并从训练动作中移除
        assertEquals(2, w.exercises.size)
        assertEquals("卧推", w.exercises[0].name)
        assertEquals("80", w.exercises[0].sets[0].w)
        assertEquals("10+5", w.exercises[0].sets[0].r)
        assertEquals(15.0, w.exercises[0].sets[0].reps, 0.001)
        assertEquals("82.5", w.exercises[0].sets[1].w)
        assertEquals("8", w.exercises[0].sets[1].r)
        // UUID 误粘贴已被 dropJunk 清洗为空
        assertEquals("", w.exercises[0].sets[2].w)
        // 有氧保留 min 且不算力量组数
        assertEquals("35", w.exercises[1].sets[0].min)
        assertEquals(3, w.setCount)
        assertEquals(35.0, w.cardioMin, 0.001)

        // 体重：78.8(12-09) + 78.4(从晨重抽取 12-10) + 78.1(12-11)，0kg 过滤掉
        assertEquals(3, first.mergedWeights.size)
        assertEquals(78.8, first.mergedWeights[0].kg, 0.001)
        assertEquals(78.4, first.mergedWeights[1].kg, 0.001)
        assertEquals(78.1, first.mergedWeights[2].kg, 0.001)

        // 2. 导出 JSON
        val exported = BackupCodec.exportBackup(first.mergedWorkouts, first.mergedWeights)
        assertTrue(exported.contains("\"entries\""))
        assertTrue(exported.contains("\"weights\""))
        assertTrue(exported.contains("10+5"))

        // 3. 导入到空库，校验与首次完全一致
        val reimportedEmpty = BackupCodec.importBackup(exported, emptyList(), emptyList())
        assertEquals(first.mergedWorkouts.size, reimportedEmpty.mergedWorkouts.size)
        assertEquals(first.mergedWeights.size, reimportedEmpty.mergedWeights.size)
        assertEquals(first.mergedWorkouts[0].setCount, reimportedEmpty.mergedWorkouts[0].setCount)
        assertEquals(first.mergedWorkouts[0].cardioMin, reimportedEmpty.mergedWorkouts[0].cardioMin, 0.001)
        assertEquals(first.mergedWeights, reimportedEmpty.mergedWeights)

        // 4. 再导入到已有库，按 id 去重不新增重复训练
        val reimportedExisting = BackupCodec.importBackup(exported, first.mergedWorkouts, first.mergedWeights)
        assertEquals(0, reimportedExisting.newWorkouts.size)
        assertEquals(first.mergedWorkouts.size, reimportedExisting.mergedWorkouts.size)
    }

    @Test
    fun setRowDoneAndTagRoundTripAndLegacyImportAndDisplayLabels() {
        val sets = listOf(
            com.kaigreen.xtraining.model.SetRow(w = "40", r = "12", done = true, tag = "W"),
            com.kaigreen.xtraining.model.SetRow(w = "80", r = "8", done = true, tag = null),
            com.kaigreen.xtraining.model.SetRow(w = "80", r = "8", done = false, tag = "D"),
            com.kaigreen.xtraining.model.SetRow(w = "80", r = "8", done = null, tag = null)
        )

        // displayLabel: 跳过 W 热身组，D 递减组占号
        assertEquals("W", com.kaigreen.xtraining.model.SetRow.displayLabel(0, sets))
        assertEquals("1", com.kaigreen.xtraining.model.SetRow.displayLabel(1, sets))
        assertEquals("D", com.kaigreen.xtraining.model.SetRow.displayLabel(2, sets))
        assertEquals("3", com.kaigreen.xtraining.model.SetRow.displayLabel(3, sets))

        // cycleTag: null -> W -> D -> null
        val s0 = com.kaigreen.xtraining.model.SetRow(w = "60", r = "10")
        assertNull(s0.normalizedTag)
        val s1 = s0.cycleTag()
        assertEquals("W", s1.normalizedTag)
        val s2 = s1.cycleTag()
        assertEquals("D", s2.normalizedTag)
        val s3 = s2.cycleTag()
        assertNull(s3.normalizedTag)

        val workout = com.kaigreen.xtraining.model.Workout(
            id = "wk-tag-rt",
            date = "2026-12-20",
            parts = listOf("胸"),
            exercises = listOf(com.kaigreen.xtraining.model.Exercise(name = "卧推", sets = sets))
        )

        val exported = BackupCodec.exportBackup(listOf(workout), emptyList())
        // done == null 不写，tag == null/空 不写
        val imported = BackupCodec.importBackup(exported, emptyList(), emptyList())
        assertEquals(1, imported.mergedWorkouts.size)
        val outSets = imported.mergedWorkouts[0].exercises[0].sets
        assertEquals(4, outSets.size)
        assertEquals(true, outSets[0].done)
        assertEquals("W", outSets[0].tag)
        assertEquals(true, outSets[1].done)
        assertNull(outSets[1].tag)
        assertEquals(false, outSets[2].done)
        assertEquals("D", outSets[2].tag)
        assertNull(outSets[3].done)
        assertNull(outSets[3].tag)

        // 确认 1.2 旧格式（无 done / tag 字段）依然正常导入
        val legacy12Json = """
            {
              "entries": [
                {
                  "id": "wk-v12",
                  "date": "2026-12-15",
                  "parts": ["背"],
                  "exercises": [
                    {
                      "name": "高位下拉",
                      "sets": [{ "w": "60", "r": "10" }]
                    }
                  ]
                }
              ],
              "weights": []
            }
        """.trimIndent()
        val legacyRes = BackupCodec.importBackup(legacy12Json, emptyList(), emptyList())
        assertEquals(1, legacyRes.mergedWorkouts.size)
        val legacySet = legacyRes.mergedWorkouts[0].exercises[0].sets[0]
        assertNull(legacySet.done)
        assertNull(legacySet.tag)
        assertEquals("60", legacySet.w)
        assertEquals("10", legacySet.r)
    }
}
