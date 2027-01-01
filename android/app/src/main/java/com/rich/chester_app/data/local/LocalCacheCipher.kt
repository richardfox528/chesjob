package com.rich.chester_app.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.core.database.sqlite.transaction
import com.rich.chester_app.backend.EncryptedTableSpec
import com.rich.chester_app.backend.EncryptionMigration
import com.rich.chester_app.backend.FieldCipher
import com.rich.chester_app.backend.LocalBackendRuntime

/**
 * Encrypts the local UI cache payloads with the embedded backend keyring so
 * rotation of the internal database key also covers the cache database.
 */
internal class LocalCacheCipher(
    context: Context,
    cipherProvider: (() -> FieldCipher)? = null,
) {
    private val appContext = context.applicationContext
    private val cipher: FieldCipher by lazy {
        cipherProvider?.invoke() ?: LocalBackendRuntime.get(appContext).engine.cipher
    }

    @Volatile
    private var migrationChecked = false

    fun ensureEncrypted(database: SQLiteDatabase) {
        if (migrationChecked) return
        database.transaction {
            EncryptionMigration.run(
                database,
                "encrypt_cache_v1",
                CACHE_TABLES,
                cipher,
            )
        }
        migrationChecked = true
    }

    fun seal(payload: String): String =
        if (payload.isEmpty()) payload else cipher.encrypt(payload)

    fun open(payload: String): String =
        if (payload.isEmpty()) payload else cipher.decrypt(payload)

    private companion object {
        val CACHE_TABLES = listOf(
            EncryptedTableSpec("entities", "entity_id", listOf("payload"), useRowid = true),
            EncryptedTableSpec("pending_ops", "id", listOf("payload"), useRowid = true),
        )
    }
}
