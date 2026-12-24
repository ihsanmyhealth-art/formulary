package com.example.formulary.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.io.FileOutputStream

data class DrugEntity(
    val drug_id: String,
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

class FormularyHelper(private val context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, 1) {

    init {
        ensureCopiedFromAssets()
    }

    private fun ensureCopiedFromAssets() {
        val dbFile: File = context.getDatabasePath(DB_NAME)
        if (dbFile.exists() && dbFile.length() > 0) return
        dbFile.parentFile?.mkdirs()
        context.assets.open(DB_NAME).use { input ->
            FileOutputStream(dbFile).use { output ->
                input.copyTo(output)
            }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {}
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun browseInitial(): Flow<List<DrugEntity>> = flow {
        val db = readableDatabase
        db.rawQuery(
            "SELECT * FROM drugs ORDER BY drug_name_clean ASC LIMIT 100",
            null
        ).use { c -> emit(c.toDrugs()) }
    }.flowOn(Dispatchers.IO)

    fun searchFts(ftsQuery: String): Flow<List<DrugEntity>> = flow {
        val db = readableDatabase
        val rows = try {
            db.rawQuery(
                """
                SELECT d.* FROM drugs d
                JOIN drugs_fts ON d.rowid = drugs_fts.rowid
                WHERE drugs_fts MATCH ?
                ORDER BY d.drug_name_clean ASC
                LIMIT 150
                """.trimIndent(),
                arrayOf(ftsQuery)
            ).use { it.toDrugs() }
        } catch (_: Exception) {
            emptyList()
        }
        emit(rows)
    }.flowOn(Dispatchers.IO)

    fun searchLike(q: String): Flow<List<DrugEntity>> = flow {
        val db = readableDatabase
        val like = "%$q%"
        db.rawQuery(
            """
            SELECT * FROM drugs
            WHERE drug_name_clean LIKE ?
               OR brand_names_text LIKE ?
               OR indications LIKE ?
            ORDER BY drug_name_clean ASC
            LIMIT 150
            """.trimIndent(),
            arrayOf(like, like, like)
        ).use { c -> emit(c.toDrugs()) }
    }.flowOn(Dispatchers.IO)

    private fun Cursor.toDrugs(): List<DrugEntity> {
        val out = ArrayList<DrugEntity>(count)
        while (moveToNext()) {
            out.add(
                DrugEntity(
                    drug_id = getString(getColumnIndexOrThrow("drug_id")),
                    source = getString(getColumnIndexOrThrow("source")),
                    source_year = getString(getColumnIndexOrThrow("source_year")),
                    drug_name_clean = getString(getColumnIndexOrThrow("drug_name_clean")),
                    drug_key = getString(getColumnIndexOrThrow("drug_key")),
                    prescriber_category = getString(getColumnIndexOrThrow("prescriber_category")),
                    mdc_code = getString(getColumnIndexOrThrow("mdc_code")),
                    indications = getString(getColumnIndexOrThrow("indications")),
                    dosage = getString(getColumnIndexOrThrow("dosage")),
                    restrictions_or_warnings = getString(getColumnIndexOrThrow("restrictions_or_warnings")),
                    remarks = getString(getColumnIndexOrThrow("remarks")),
                    brand_names_json = getString(getColumnIndexOrThrow("brand_names_json")),
                    brand_names_text = getString(getColumnIndexOrThrow("brand_names_text"))
                )
            )
        }
        return out
    }

    companion object {
        private const val DB_NAME = "formulary.db"
        @Volatile private var INSTANCE: FormularyHelper? = null

        fun get(context: Context): FormularyHelper =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: FormularyHelper(context.applicationContext).also { INSTANCE = it }
            }
    }
}
