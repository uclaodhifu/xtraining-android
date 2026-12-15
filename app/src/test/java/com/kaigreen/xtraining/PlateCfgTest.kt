package com.kaigreen.xtraining

import com.kaigreen.xtraining.data.BackupCodec
import com.kaigreen.xtraining.model.*
import org.junit.Assert.*
import org.junit.Test

class PlateCfgTest {

    @Test
    fun totalWeightCalculationInKg() {
        // 2 根挂杆，每片 20 kg，器械自重 15 kg，上杆 2 片 + 下杆 1 片 = 15 + 3*20 = 75 kg
        val cfg = PlateCfg(pegs = 2, kg = 20.0, base = 15.0)
        assertEquals(75.0, cfg.total(listOf(2, 1)), 0.001)
        assertEquals("2/1", PlateCfg.formatPlates(listOf(2, 1), cfg.pegs))
        assertEquals(listOf("上", "下"), cfg.pegLabels(isChinese = true))
        assertEquals(listOf("片"), PlateCfg(pegs = 1).pegLabels(isChinese = true))
        assertEquals(listOf("上", "中", "下"), PlateCfg(pegs = 3).pegLabels(isChinese = true))
    }

    @Test
    fun totalWeightCalculationInLb() {
        // 美式 45 lb 片（约 20.41 kg），器械自重 20 lb（约 9.07 kg），挂 2/1 共 3 片 => 155 lb (~70.31 kg)
        val plate45LbInKg = WU.toKg(45.0, fromLb = true)
        val base20LbInKg = WU.toKg(20.0, fromLb = true)
        val cfgLb = PlateCfg(pegs = 2, kg = plate45LbInKg, base = base20LbInKg)
        val totalKg = cfgLb.total(listOf(2, 1))
        val displayedLb = WU.display(totalKg, inLb = true)
        assertEquals(155.0, displayedLb, 0.5)
        assertTrue(WU.plateWeights(inLb = true).contains(45.0))
        assertTrue(WU.plateWeights(inLb = false).contains(20.0))
    }

    @Test
    fun plateSetAndSetupSurviveBackupRoundTripWithIosFormat() {
        val cfg = PlateCfg(pegs = 2, kg = 20.0, base = 10.0)
        val totalKg = cfg.total(listOf(2, 1)) // 70.0
        val w = Workout(
            id = "plate-wk-1",
            date = "2026-12-15",
            parts = listOf("背"),
            exercises = listOf(
                Exercise(
                    name = "高位下拉",
                    setup = "膝垫 3 档、座椅 2 档",
                    sets = listOf(
                        SetRow(w = WU.fmtNum(totalKg), r = "8", p = listOf(2, 1))
                    )
                )
            )
        )
        val exported = BackupCodec.exportBackup(listOf(w), emptyList())
        val imported = BackupCodec.importBackup(exported, emptyList(), emptyList())
        assertEquals(1, imported.mergedWorkouts.size)
        val ex = imported.mergedWorkouts.first().exercises.first()
        assertEquals("膝垫 3 档、座椅 2 档", ex.setup)
        assertEquals(listOf(2, 1), ex.sets.first().p)
        assertEquals(70.0, ex.sets.first().weight, 0.001)
    }
}
