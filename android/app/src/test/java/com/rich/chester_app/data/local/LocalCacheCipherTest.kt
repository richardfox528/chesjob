package com.rich.chester_app.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.rich.chester_app.backend.AesGcmFieldCipher
import com.rich.chester_app.backend.CIPHERTEXT_PREFIX
import com.rich.chester_app.backend.EncryptedDatabaseSpec
import com.rich.chester_app.backend.EncryptedTableSpec
import com.rich.chester_app.backend.EncryptionRotator
import com.rich.chester_app.backend.ManagedFieldCipher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocalCacheCipherTest {
    private val oldKey = hex(
        "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff",
    )
    private val newKey = hex(
        "ff112233445566778899aabbccddeeff00112233445566778899aabbccddeeff",
    )

    @Test
    fun encryptsExistingCachePayloadsAndCanRotateThem() {
        val directory = Files.createTempDirectory("local-cache-cipher-test").toFile()
        val databaseFile = File(directory, "job_assistant_local.db")
        try {
            val database = SQLiteDatabase.openOrCreateDatabase(databaseFile, null)
            createSchema(database)
            database.execSQL(
                "INSERT INTO entities (entity_type, entity_id, group_id, payload, " +
                    "position, updated_at) VALUES ('vacancy', 'one', '', 'plain body', 0, 1)",
            )
            database.execSQL(
                "INSERT INTO pending_ops (operation, entity_id, payload, created_at, attempts) " +
                    "VALUES ('update', 'one', 'pending body', 1, 0)",
            )

            val context = ApplicationProvider.getApplicationContext<Context>()
            val oldCipher = AesGcmFieldCipher(oldKey)
            val cacheCipher = LocalCacheCipher(context) { oldCipher }
            cacheCipher.ensureEncrypted(database)

            assertEquals("plain body", cacheCipher.open(rawPayload(database, "entities")))
            assertEquals(
                "pending body",
                cacheCipher.open(rawPayload(database, "pending_ops")),
            )
            assertTrue(rawPayload(database, "entities").startsWith(CIPHERTEXT_PREFIX))
            assertTrue(rawPayload(database, "pending_ops").startsWith(CIPHERTEXT_PREFIX))
            assertTrue(cacheCipher.seal("new payload").startsWith(CIPHERTEXT_PREFIX))
            assertEquals("", cacheCipher.seal(""))
            assertEquals("", cacheCipher.open(""))
            database.close()

            val newCipher = AesGcmFieldCipher(newKey)
            val rotationCipher = ManagedFieldCipher(newCipher, listOf(newCipher, oldCipher))
            val spec = EncryptedDatabaseSpec(
                databaseFile,
                listOf(
                    EncryptedTableSpec("entities", "entity_id", listOf("payload"), useRowid = true),
                    EncryptedTableSpec("pending_ops", "id", listOf("payload"), useRowid = true),
                ),
            )
            EncryptionRotator.reencryptDatabase(spec, rotationCipher)

            val rotated = SQLiteDatabase.openDatabase(
                databaseFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY,
            )
            rotated.use { rotated ->
                val entityCiphertext = rawPayload(rotated, "entities")
                val pendingCiphertext = rawPayload(rotated, "pending_ops")
                assertEquals("plain body", newCipher.decrypt(entityCiphertext))
                assertEquals("pending body", newCipher.decrypt(pendingCiphertext))
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun createSchema(database: SQLiteDatabase) {
        database.execSQL(
            """
            CREATE TABLE entities (
                entity_type TEXT NOT NULL,
                entity_id TEXT NOT NULL,
                group_id TEXT NOT NULL DEFAULT '',
                payload TEXT NOT NULL,
                position INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL,
                PRIMARY KEY (entity_type, entity_id)
            )
            """.trimIndent(),
        )
        database.execSQL(
            """
            CREATE TABLE pending_ops (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                operation TEXT NOT NULL,
                entity_id TEXT NOT NULL,
                payload TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                attempts INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
    }

    private fun rawPayload(database: SQLiteDatabase, table: String): String =
        database.rawQuery(
            "SELECT payload FROM $table WHERE entity_id = 'one' LIMIT 1",
            null,
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            cursor.getString(0)
        }

    private fun hex(value: String): ByteArray =
        value.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
