package com.kaigreen.xtraining

import com.kaigreen.xtraining.data.AutoRest
import com.kaigreen.xtraining.model.Exercise
import com.kaigreen.xtraining.model.SetRow
import org.junit.Assert.*
import org.junit.Test

/**
 * PR 2：AutoRest 统一完成组数口径与 nextUp 全部边界测试
 */
class AutoRestTest {

    @Test
    fun nextUpCoversSameExerciseJumpStaySecondWrapSkipCardioAllDoneAndDeletedAnchor() {
        val ex1s1 = SetRow(w = "80", r = "8", done = true)
        val ex1s2 = SetRow(w = "80", r = "8", done = false)
        val ex1 = Exercise(name = "卧推", sets = listOf(ex1s1, ex1s2))

        val cardio = Exercise(name = "跑步", sets = listOf(SetRow(min = "20")))

        val ex2s1 = SetRow(w = "60", r = "10", done = true)
        val ex2s2 = SetRow(w = "60", r = "10", done = false)
        val ex2 = Exercise(name = "上斜卧推", sets = listOf(ex2s1, ex2s2))

        val list = listOf(ex1, cardio, ex2)

        // 1. 同动作下一组
        val n1 = AutoRest.nextUp(list, anchorExerciseId = ex1.localId)
        assertEquals(ex1.localId, n1?.exerciseId)
        assertEquals(ex1s2.localId, n1?.setId)
        assertEquals(0, n1?.exerciseIndex)
        assertEquals(1, n1?.setIndex)

        // 2. 先练第二个动作时，留在第二个动作
        val n2 = AutoRest.nextUp(list, anchorExerciseId = ex2.localId)
        assertEquals(ex2.localId, n2?.exerciseId)
        assertEquals(ex2s2.localId, n2?.setId)

        // 3. 动作 1 练完，跳到动作 2（自动跳过有氧）
        val ex1Done = ex1.copy(sets = listOf(ex1s1, ex1s2.copy(done = true)))
        val n3 = AutoRest.nextUp(listOf(ex1Done, cardio, ex2), anchorExerciseId = ex1Done.localId)
        assertEquals(ex2.localId, n3?.exerciseId)
        assertEquals(ex2s2.localId, n3?.setId)

        // 4. 动作 2 练完，回到前面漏掉的动作 1
        val ex2Done = ex2.copy(sets = listOf(ex2s1, ex2s2.copy(done = true)))
        val n4 = AutoRest.nextUp(listOf(ex1, cardio, ex2Done), anchorExerciseId = ex2Done.localId)
        assertEquals(ex1.localId, n4?.exerciseId)
        assertEquals(ex1s2.localId, n4?.setId)

        // 5. excludingSetId：刚填完次数未打勾的组被排除，指向再下一组
        val n5 = AutoRest.nextUp(list, anchorExerciseId = ex1.localId, excludingSetId = ex1s2.localId)
        assertEquals(ex2.localId, n5?.exerciseId)
        assertEquals(ex2s2.localId, n5?.setId)

        // 6. 全练完（含未打勾的有氧）返回 null
        val nAllDone = AutoRest.nextUp(listOf(ex1Done, cardio, ex2Done), anchorExerciseId = ex2Done.localId)
        assertNull(nAllDone)

        // 7. anchor 已被删掉不崩溃，回退到首个未完成组
        val nDeletedAnchor = AutoRest.nextUp(list, anchorExerciseId = "non-existent-id")
        assertEquals(ex1.localId, nDeletedAnchor?.exerciseId)
        assertEquals(ex1s2.localId, nDeletedAnchor?.setId)
    }

    @Test
    fun effectiveProgressAndVolumeRespectCheckedModeVsUncheckedFallback() {
        // 预填了 6 组次数，但只打勾了 4 组 -> 完成数是 4，总重量只算这 4 组
        val bench = Exercise(
            name = "卧推",
            sets = listOf(
                SetRow(w = "100", r = "8", done = true),
                SetRow(w = "100", r = "8", done = true),
                SetRow(w = "100", r = "8", done = true),
                SetRow(w = "100", r = "8", done = true),
                SetRow(w = "100", r = "8", done = false),
                SetRow(w = "100", r = "8", done = null)
            )
        )
        val cardio = Exercise(name = "跑步", sets = listOf(SetRow(min = "30")))
        val exercises = listOf(bench, cardio)

        assertTrue(AutoRest.usesCheckedMode(exercises))
        assertEquals(4 to 6, AutoRest.effectiveProgress(exercises))
        assertEquals(3200.0, AutoRest.effectiveVolumeKg(exercises), 0.001)

        // 一组都没打勾时，回退按「填了次数」算
        val unchecked = listOf(
            Exercise(
                name = "深蹲",
                sets = listOf(
                    SetRow(w = "100", r = "5"),
                    SetRow(w = "100", r = "5"),
                    SetRow(w = "100", r = "")
                )
            )
        )
        assertFalse(AutoRest.usesCheckedMode(unchecked))
        assertEquals(2 to 3, AutoRest.effectiveProgress(unchecked))
        assertEquals(1000.0, AutoRest.effectiveVolumeKg(unchecked), 0.001)

        // 计时动作不进总重量，但计入完成组数
        val plank = Exercise(name = "平板支撑", sets = listOf(SetRow(w = "20", r = "60", done = true)))
        assertEquals(1 to 1, AutoRest.effectiveProgress(listOf(plank)))
        assertEquals(0.0, AutoRest.effectiveVolumeKg(listOf(plank), isTimed = { it == "平板支撑" }), 0.001)
    }
}
