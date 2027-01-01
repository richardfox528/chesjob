package com.rich.chester_app.data.local

import androidx.core.database.sqlite.transaction

suspend fun LocalDataStore.hasLocalChanges(): Boolean = read {
    getMetaInternal(LocalDataStore.META_LOCAL_CHANGES) == "1"
}

suspend fun LocalDataStore.markLocalChanges() = read {
    writeMetaInternal(helper.writableDatabase, LocalDataStore.META_LOCAL_CHANGES, "1")
}

suspend fun LocalDataStore.clearLocalChanges() = read {
    deleteMetaInternal(helper.writableDatabase, LocalDataStore.META_LOCAL_CHANGES)
}

suspend fun LocalDataStore.clearLocalChangesIfNoPending() = read {
    val db = helper.writableDatabase
    db.transaction {
        if (countPendingInternal(db) == 0) {
            deleteMetaInternal(db, LocalDataStore.META_LOCAL_CHANGES)
        }
    }
}

suspend fun LocalDataStore.clearCache() = read {
    val db = helper.writableDatabase
    db.transaction {
        delete("entities", "entity_type != ?", arrayOf(LocalDataStore.TYPE_CV))
    }
    compact(db)
}

suspend fun LocalDataStore.clearAllData() = read {
    val db = helper.writableDatabase
    db.transaction {
        delete("entities", null, null)
        delete("pending_ops", null, null)
        delete("sync_meta", null, null)
    }
    compact(db)
}

private fun compact(db: android.database.sqlite.SQLiteDatabase) {
    try {
        db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
        db.execSQL("VACUUM")
    } catch (_: Exception) {
        // Compaction is best-effort after the logical delete succeeds.
    }
}
