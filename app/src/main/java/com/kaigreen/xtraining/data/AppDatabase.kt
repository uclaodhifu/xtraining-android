package com.kaigreen.xtraining.data

import android.content.Context
import androidx.room.*
import com.kaigreen.xtraining.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Entity(tableName = "workouts")
data class WorkoutEntity(
    @PrimaryKey val id: String,
    val date: String,
    val createdAt: Double,
    val json: String
)

@Entity(tableName = "weights")
data class WeightEntity(
    @PrimaryKey val date: String,
    val kg: Double
)

@Entity(tableName = "foods")
data class FoodEntity(
    @PrimaryKey val id: String,
    val name: String,
    val barcode: String?,
    val json: String
)

@Entity(tableName = "meal_entries")
data class MealEntryEntity(
    @PrimaryKey val id: String,
    val day: String,
    val createdAt: Long,
    val json: String
)

@Entity(tableName = "supplements")
data class SupplementEntity(
    @PrimaryKey val id: String,
    val json: String
)

@Entity(tableName = "intake_logs", primaryKeys = ["date", "supplementId"])
data class IntakeLogEntity(
    val date: String,
    val supplementId: String,
    val status: String
)

@Dao
interface XTrainingDao {
    @Query("SELECT * FROM workouts ORDER BY date DESC, createdAt DESC")
    fun observeWorkouts(): Flow<List<WorkoutEntity>>

    @Query("SELECT * FROM workouts ORDER BY date DESC, createdAt DESC")
    suspend fun getAllWorkouts(): List<WorkoutEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkout(entity: WorkoutEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkouts(entities: List<WorkoutEntity>)

    @Query("DELETE FROM workouts WHERE id = :id")
    suspend fun deleteWorkout(id: String)

    @Query("DELETE FROM workouts")
    suspend fun clearWorkouts()

    // Weights
    @Query("SELECT * FROM weights ORDER BY date ASC")
    fun observeWeights(): Flow<List<WeightEntity>>

    @Query("SELECT * FROM weights ORDER BY date ASC")
    suspend fun getAllWeights(): List<WeightEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWeight(entity: WeightEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWeights(entities: List<WeightEntity>)

    @Query("DELETE FROM weights WHERE date = :date")
    suspend fun deleteWeight(date: String)

    // Foods
    @Query("SELECT * FROM foods ORDER BY name ASC")
    fun observeFoods(): Flow<List<FoodEntity>>

    @Query("SELECT * FROM foods WHERE barcode = :barcode LIMIT 1")
    suspend fun findFoodByBarcode(barcode: String): FoodEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFood(entity: FoodEntity)

    @Query("DELETE FROM foods WHERE id = :id")
    suspend fun deleteFood(id: String)

    // Meal Entries
    @Query("SELECT * FROM meal_entries ORDER BY day DESC, createdAt DESC")
    fun observeMealEntries(): Flow<List<MealEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMealEntry(entity: MealEntryEntity)

    @Query("DELETE FROM meal_entries WHERE id = :id")
    suspend fun deleteMealEntry(id: String)

    @Query("DELETE FROM meal_entries WHERE day = :day AND json LIKE :pattern")
    suspend fun deleteMealEntriesForSupplement(day: String, pattern: String)

    // Supplements
    @Query("SELECT * FROM supplements")
    fun observeSupplements(): Flow<List<SupplementEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSupplement(entity: SupplementEntity)

    @Query("DELETE FROM supplements WHERE id = :id")
    suspend fun deleteSupplement(id: String)

    // Intake Logs
    @Query("SELECT * FROM intake_logs ORDER BY date DESC")
    fun observeIntakeLogs(): Flow<List<IntakeLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIntakeLog(entity: IntakeLogEntity)

    @Query("DELETE FROM intake_logs WHERE date = :date AND supplementId = :suppId")
    suspend fun deleteIntakeLog(date: String, suppId: String)
}

@Database(
    entities = [
        WorkoutEntity::class,
        WeightEntity::class,
        FoodEntity::class,
        MealEntryEntity::class,
        SupplementEntity::class,
        IntakeLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): XTrainingDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        val codec = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            explicitNulls = false
        }

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "xtraining.db"
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }
    }
}

fun Workout.toEntity(): WorkoutEntity = WorkoutEntity(
    id = id,
    date = date,
    createdAt = createdAt,
    json = AppDatabase.codec.encodeToString(this)
)

fun WorkoutEntity.toModel(): Workout? =
    runCatching { AppDatabase.codec.decodeFromString<Workout>(json) }.getOrNull()

fun WeightRow.toEntity(): WeightEntity = WeightEntity(date = date, kg = kg)
fun WeightEntity.toModel(): WeightRow = WeightRow(date = date, kg = kg)

fun FoodItem.toEntity(): FoodEntity = FoodEntity(
    id = id,
    name = name,
    barcode = barcode,
    json = AppDatabase.codec.encodeToString(this)
)

fun FoodEntity.toModel(): FoodItem? =
    runCatching { AppDatabase.codec.decodeFromString<FoodItem>(json) }.getOrNull()

fun MealEntry.toEntity(): MealEntryEntity = MealEntryEntity(
    id = id,
    day = day,
    createdAt = createdAt,
    json = AppDatabase.codec.encodeToString(this)
)

fun MealEntryEntity.toModel(): MealEntry? =
    runCatching { AppDatabase.codec.decodeFromString<MealEntry>(json) }.getOrNull()

fun Supplement.toEntity(): SupplementEntity = SupplementEntity(
    id = id,
    json = AppDatabase.codec.encodeToString(this)
)

fun SupplementEntity.toModel(): Supplement? =
    runCatching { AppDatabase.codec.decodeFromString<Supplement>(json) }.getOrNull()

fun IntakeLog.toEntity(): IntakeLogEntity = IntakeLogEntity(
    date = date,
    supplementId = supplementId,
    status = status.name
)

fun IntakeLogEntity.toModel(): IntakeLog = IntakeLog(
    date = date,
    supplementId = supplementId,
    status = runCatching { IntakeStatus.valueOf(status) }.getOrDefault(IntakeStatus.taken)
)

fun Flow<List<WorkoutEntity>>.mapWorkouts(): Flow<List<Workout>> =
    map { list -> list.mapNotNull { it.toModel() } }

fun Flow<List<WeightEntity>>.mapWeights(): Flow<List<WeightRow>> =
    map { list -> list.map { it.toModel() } }

fun Flow<List<FoodEntity>>.mapFoods(): Flow<List<FoodItem>> =
    map { list -> list.mapNotNull { it.toModel() } }

fun Flow<List<MealEntryEntity>>.mapMealEntries(): Flow<List<MealEntry>> =
    map { list -> list.mapNotNull { it.toModel() } }

fun Flow<List<SupplementEntity>>.mapSupplements(): Flow<List<Supplement>> =
    map { list -> list.mapNotNull { it.toModel() } }

fun Flow<List<IntakeLogEntity>>.mapIntakeLogs(): Flow<List<IntakeLog>> =
    map { list -> list.map { it.toModel() } }
