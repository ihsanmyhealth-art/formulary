package com.example.formulary.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "drugs")
data class DrugEntity(
    @PrimaryKey val drug_id: String,
    val source: String,
    val source_year: String,
    val drug_name_clean: String,
    val drug_key: String,
    val prescriber_category: String,
    val mdc_code: String,
    val indications: String,
    val dosage: String,
    val restrictions_or_warnings: String,
    val remarks: String,
    val brand_names_json: String,
    val brand_names_text: String
)

@Fts4(contentEntity = DrugEntity::class)
@Entity(tableName = "drugs_fts")
data class DrugFtsEntity(
    val drug_name_clean: String,
    val drug_key: String,
    val brand_names_text: String,
    val indications: String
)

@Dao
interface DrugDao {
    @Query("""
        SELECT d.* FROM drugs d
        JOIN drugs_fts ON d.rowid = drugs_fts.rowid
        WHERE drugs_fts MATCH :query
        ORDER BY d.drug_name_clean ASC
        LIMIT 150
    """)
    fun searchFts(query: String): Flow<List<DrugEntity>>

    @Query("""
        SELECT * FROM drugs
        WHERE drug_name_clean LIKE '%' || :q || '%'
           OR brand_names_text LIKE '%' || :q || '%'
           OR indications LIKE '%' || :q || '%'
        ORDER BY drug_name_clean ASC
        LIMIT 150
    """)
    fun searchLike(q: String): Flow<List<DrugEntity>>

    @Query("SELECT * FROM drugs ORDER BY drug_name_clean ASC LIMIT 100")
    fun browseInitial(): Flow<List<DrugEntity>>
}

@Database(
    entities = [DrugEntity::class, DrugFtsEntity::class],
    version = 1,
    exportSchema = false
)
abstract class FormularyDatabase : RoomDatabase() {
    abstract fun drugDao(): DrugDao

    companion object {
        @Volatile private var INSTANCE: FormularyDatabase? = null

        fun get(context: Context): FormularyDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FormularyDatabase::class.java,
                    "formulary.db"
                )
                    .createFromAsset("formulary.db")
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
