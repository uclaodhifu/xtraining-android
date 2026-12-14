package com.kaigreen.xtraining

import com.kaigreen.xtraining.model.WU
import com.kaigreen.xtraining.model.WeightRow
import org.junit.Assert.*
import org.junit.Test

/**
 * 必测 4：体重始终固定 kg，切磅只影响训练重量显示，单动作单位与 HALF_UP 舍入
 */
class WeightUnitTest {

    @Test
    fun bodyWeightAlwaysKg_whileLiftingWeightConvertsToLb() {
        val bodyWeight = WeightRow(date = "2026-12-14", kg = 82.5)
        // 即使训练切换为 lb，体重格式化始终固定 kg
        assertEquals("82.5 kg", WU.formatBodyWeightKg(bodyWeight.kg))

        // 训练重量内部存 kg，按 lb 显示保留 0.5 精度（HALF_UP 对齐 iOS）
        assertEquals(132.5, WU.display(60.0, inLb = true), 0.001)
        assertEquals(220.5, WU.display(100.0, inLb = true), 0.001)
        assertEquals(182.0, WU.display(82.5, inLb = true), 0.001)

        // 输入 135 lb 存为 61.23 kg，再以 lb 显示精确回 135
        val stored = WU.storedKgStringFromInput("135", fromLb = true)
        assertEquals("61.23", stored)
        assertEquals("135", WU.displayStringFromStoredKg(stored, inLb = true))
        assertEquals("61.23", WU.displayStringFromStoredKg(stored, inLb = false))
    }

    @Test
    fun perExerciseUnit_overridesOnlyWhenEnabled() {
        val custom = mapOf("侧平举" to "lb")
        // 关闭单动作开关：全部跟全局 kg
        assertFalse(WU.isLbForExercise("侧平举", globalLb = false, perExerciseEnabled = false, exerciseUnits = custom))
        // 开启单动作开关：侧平举用 lb，卧推仍跟全局 kg
        assertTrue(WU.isLbForExercise("侧平举", globalLb = false, perExerciseEnabled = true, exerciseUnits = custom))
        assertFalse(WU.isLbForExercise("卧推", globalLb = false, perExerciseEnabled = true, exerciseUnits = custom))
    }
}
