package com.kaigreen.xtraining

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kaigreen.xtraining.data.AppDatabase
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 正式 Room 数据库迁移测试（v1 -> v2）：
 * 验证 1.0 老数据（workouts / weights）无损保留，且 1.1 新增的 3 张健康表可正常读写
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class DatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    @Test
    fun migrate1To2PreservesExistingDataAndCreatesHealthTables() {
        val dbName = "migration-v1-v2-test.db"

        // 1. 按 1.0 schema 创建数据库并写入老用户训练记录与体重
        helper.createDatabase(dbName, 1).apply {
            execSQL(
                """
                INSERT INTO workouts (id, date, createdAt, json)
                VALUES ('wk-v1-001', '2026-12-10', 1765324800000.0, '{"id":"wk-v1-001","date":"2026-12-10","parts":["胸"],"exercises":[]}')
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO weights (date, kg)
                VALUES ('2026-12-10', 78.6)
                """.trimIndent()
            )
            close()
        }

        // 2. 运行正式 MIGRATION_1_2 并由 Room MigrationTestHelper 校验 schema 一致性
        val db = helper.runMigrationsAndValidate(dbName, 2, true, AppDatabase.MIGRATION_1_2)

        // 3. 验证 1.0 训练与体重记录完好无损
        db.query("SELECT id, date FROM workouts WHERE id = 'wk-v1-001'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("wk-v1-001", cursor.getString(0))
            assertEquals("2026-12-10", cursor.getString(1))
        }
        db.query("SELECT date, kg FROM weights WHERE date = '2026-12-10'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("2026-12-10", cursor.getString(0))
            assertEquals(78.6, cursor.getDouble(1), 0.001)
        }

        // 4. 验证新增 3 张国行健康数据表可正常写入与读取
        db.execSQL("INSERT INTO step_samples (epochMs, counter) VALUES (1765760000000, 3210.0)")
        db.execSQL("INSERT INTO manual_sleep (day, startEpochMs, endEpochMs) VALUES ('2026-12-15', 1765726200000, 1765753200000)")
        db.execSQL("INSERT INTO manual_rhr (day, bpm) VALUES ('2026-12-15', 56)")

        db.query("SELECT counter FROM step_samples").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(3210.0f, c.getFloat(0), 0.01f)
        }
        db.query("SELECT startEpochMs, endEpochMs FROM manual_sleep WHERE day = '2026-12-15'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1765726200000L, c.getLong(0))
            assertEquals(1765753200000L, c.getLong(1))
        }
        db.query("SELECT bpm FROM manual_rhr WHERE day = '2026-12-15'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(56, c.getInt(0))
        }
        db.close()
    }
}
