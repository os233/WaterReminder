package com.example.waterreminder.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

// 已支持饮品的系数最多两位小数。用百分之一毫升的整数累计，最后一次性取整。
// 例如 20 杯 333 ml 茶的浮点 SUM 会得到 6326.999…，少计 1 ml。
private const val DAILY_TOTAL_SQL = "SUM(amount * CAST(ROUND(hydration * 100) AS INTEGER)) / 100"

@Dao
interface WaterRecordDao {
    // 返回自增行 id：首页「撤销本次记录」需要按 id 精确删除刚插入的那条
    @Insert
    suspend fun insert(record: WaterRecord): Long

    @Delete
    suspend fun delete(record: WaterRecord)

    @Query("DELETE FROM water_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    // 某日折算总量（「今天」= 调用方传 today.toString()）：汇总后取整。
    // 折算口径与 data/WaterStats.effectiveAmount 一致，SQL 侧无法复用 Kotlin 函数，靠测试锚定。
    // ⚠️ date 必须由调用方显式传入，不能给 `LocalDate.now()` 默认值：默认值只在调用那一刻
    // 求值一次，一旦界面持有它就不再随跨天刷新，正是「日期停在旧值」那类 bug 的温床。
    // 界面侧的「今天」统一来自 ui/RememberToday.kt 的 rememberToday()。
    @Query("SELECT $DAILY_TOTAL_SQL FROM water_records WHERE date(timestamp) = date(:date)")
    fun getDailyTotal(date: String): Flow<Int?>

    @Query("SELECT COALESCE($DAILY_TOTAL_SQL, 0) FROM water_records WHERE date(timestamp) = date(:date)")
    suspend fun dailyTotalOnce(date: String): Int

    @Query("SELECT * FROM water_records WHERE date(timestamp) = date(:date) ORDER BY timestamp DESC")
    fun getRecordsByDate(date: String): Flow<List<WaterRecord>>

    @Query("SELECT EXISTS(SELECT 1 FROM water_records)")
    suspend fun hasRecords(): Boolean

    @Query("SELECT COUNT(DISTINCT date(timestamp)) FROM water_records WHERE date(timestamp) <= date(:today)")
    suspend fun countLoggedDays(today: String): Int

    @Query("SELECT DISTINCT date(timestamp) as recordDate FROM water_records ORDER BY recordDate DESC")
    fun getAllRecordDates(): Flow<List<String>>

    @Query("DELETE FROM water_records WHERE date(timestamp) = date(:date)")
    suspend fun deleteRecordsByDate(date: String)

    @Query("SELECT date(timestamp) as recordDate, $DAILY_TOTAL_SQL as total FROM water_records GROUP BY date(timestamp) ORDER BY recordDate DESC")
    fun getAllDailyTotals(): Flow<List<DailyTotal>>

    // 全量导出（CSV）用：按时间升序，表格软件里按时间顺序阅读
    @Query("SELECT * FROM water_records ORDER BY timestamp ASC")
    suspend fun getAllRecordsForExport(): List<WaterRecord>
}

data class DailyTotal(
    val recordDate: String,
    val total: Int
)
