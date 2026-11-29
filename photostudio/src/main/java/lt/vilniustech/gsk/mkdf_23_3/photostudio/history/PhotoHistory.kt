package lt.vilniustech.gsk.mkdf_23_3.photostudio.history

import android.content.Context
import androidx.annotation.StringRes
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import lt.vilniustech.gsk.mkdf_23_3.photostudio.R

enum class PhotoCategory(@param:StringRes val label: Int) {
    SELFIE(R.string.studio_category_selfie),
    MIRROR(R.string.studio_category_mirror),
    FUN(R.string.studio_category_fun),
    OTHER(R.string.studio_category_other),
}

/** A saved photo: only the gallery (MediaStore) URI is kept, the image itself lives in Pictures/. */
@Entity(tableName = "photos")
data class SavedPhoto(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uri: String,
    val savedAt: Long,
    val favorite: Boolean = false,
    val category: PhotoCategory = PhotoCategory.SELFIE,
)

@Dao
interface SavedPhotoDao {
    @Query("SELECT * FROM photos ORDER BY savedAt DESC")
    fun observeAll(): Flow<List<SavedPhoto>>

    @Insert
    suspend fun insert(photo: SavedPhoto): Long

    @Update
    suspend fun update(photo: SavedPhoto)

    @Delete
    suspend fun delete(photo: SavedPhoto)
}

@Database(entities = [SavedPhoto::class], version = 1, exportSchema = false)
abstract class PhotoHistoryDatabase : RoomDatabase() {
    abstract fun photos(): SavedPhotoDao

    companion object {
        @Volatile private var instance: PhotoHistoryDatabase? = null

        fun get(context: Context): PhotoHistoryDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, PhotoHistoryDatabase::class.java, "photo_history.db")
                .build().also { instance = it }
        }
    }
}
