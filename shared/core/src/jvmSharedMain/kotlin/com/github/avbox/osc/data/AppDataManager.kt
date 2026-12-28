package com.github.avbox.osc.data

import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

object AppDataManager {
    private const val DB_FILE_VERSION = 4
    private const val DB_NAME = "tvbox"
    private var dbDir: File? = null
    private var dbInstance: AppDataBase? = null

    @JvmStatic
    fun init(directory: File) {
        synchronized(AppDataManager::class.java) {
            dbInstance?.close()
            dbInstance = null
            dbDir = directory
        }
    }

    @JvmStatic
    fun close() {
        synchronized(AppDataManager::class.java) {
            dbInstance?.close()
            dbInstance = null
        }
    }

    @JvmStatic
    fun dbFile(): File {
        val directory = requireNotNull(dbDir) { "app data manager is no init" }
        return File(directory, DB_NAME + ".v" + DB_FILE_VERSION + ".db")
    }

    @JvmStatic
    fun get(): AppDataBase {
        synchronized(AppDataManager::class.java) {
            if (dbDir == null) {
                throw RuntimeException("AppDataManager is no init")
            }
            if (dbInstance == null) {
                dbInstance = Room.databaseBuilder<AppDataBase>(dbFile().absolutePath)
                    .setDriver(BundledSQLiteDriver())
                    .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
                    .addMigrations(MIGRATION_1_2)
                    .build()
            }
            return requireNotNull(dbInstance) { "database instance not created" }
        }
    }

    @JvmStatic
    @Throws(IOException::class)
    fun backup(path: File): Boolean {
        synchronized(AppDataManager::class.java) {
            dbInstance?.close()
            dbInstance = null
            val db = dbFile()
            return if (db.exists()) {
                copyFile(db, path)
                true
            } else {
                false
            }
        }
    }

    @JvmStatic
    @Throws(IOException::class)
    fun restore(path: File): Boolean {
        synchronized(AppDataManager::class.java) {
            dbInstance?.close()
            dbInstance = null
            val db = dbFile()
            if (db.exists()) {
                db.delete()
            }
            val parent = requireNotNull(db.parentFile) { "database parent directory missing" }
            if (!parent.exists()) {
                parent.mkdirs()
            }
            copyFile(path, db)
            return true
        }
    }

    private fun copyFile(source: File, dest: File) {
        var ins: InputStream? = null
        var os: OutputStream? = null
        try {
            ins = FileInputStream(source)
            os = FileOutputStream(dest)
            val buffer = ByteArray(1024)
            var length: Int
            while (ins.read(buffer).also { length = it } > 0) {
                os.write(buffer, 0, length)
            }
        } finally {
            ins?.close()
            os?.close()
        }
    }
}
