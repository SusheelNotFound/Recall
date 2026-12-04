package com.recall.app.data

import android.content.Context
import androidx.room.*

@Entity(tableName = "notifs", indices = [Index(value = ["dedupe"], unique = true)])
data class Notif(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val app: String,
    val title: String,
    val text: String,
    val time: Long,
    val dedupe: String
)

@Entity(tableName = "shots")
data class Shot(
    @PrimaryKey val mediaId: Long,     // MediaStore id
    val uri: String,
    val name: String,
    val takenAt: Long,
    val text: String
)

@Dao
interface NotifDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(n: Notif)

    @Query("SELECT * FROM notifs WHERE time >= :since ORDER BY time DESC LIMIT :limit")
    suspend fun since(since: Long, limit: Int = 200): List<Notif>

    @Query("SELECT * FROM notifs WHERE title LIKE '%' || :w || '%' OR text LIKE '%' || :w || '%' OR app LIKE '%' || :w || '%' ORDER BY time DESC LIMIT 40")
    suspend fun search(w: String): List<Notif>

    @Query("SELECT COUNT(*) FROM notifs")
    suspend fun count(): Int
}

@Dao
interface ShotDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(s: Shot)

    @Query("SELECT mediaId FROM shots")
    suspend fun allIds(): List<Long>

    @Query("SELECT * FROM shots WHERE text LIKE '%' || :w || '%' OR name LIKE '%' || :w || '%' ORDER BY takenAt DESC LIMIT 30")
    suspend fun search(w: String): List<Shot>

    @Query("SELECT * FROM shots WHERE mediaId = :id")
    suspend fun get(id: Long): Shot?

    @Query("SELECT COUNT(*) FROM shots")
    suspend fun count(): Int
}

@Database(entities = [Notif::class, Shot::class], version = 1, exportSchema = false)
abstract class RecallDb : RoomDatabase() {
    abstract fun notifs(): NotifDao
    abstract fun shots(): ShotDao

    companion object {
        @Volatile private var inst: RecallDb? = null
        fun get(ctx: Context): RecallDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(ctx.applicationContext, RecallDb::class.java, "recall.db")
                .build().also { inst = it }
        }
    }
}
