package com.rich.chester_app.backend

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
class EncryptionRotationTest {
    @Test
    fun migratesPlaintextAndRotatesEveryRowWithoutDataLoss() {
        val directory = Files.createTempDirectory("backend-crypto-test").toFile()
        val databaseFile = File(directory, "test.sqlite3")
        try {
            val initial = BackendDatabase.open(databaseFile)
            initial.execSQL(
                "CREATE TABLE items (id TEXT PRIMARY KEY, payload TEXT)",
            )
            initial.execSQL(
                """
                CREATE TABLE entities (
                    entity_type TEXT NOT NULL,
                    entity_id TEXT NOT NULL,
                    payload TEXT NOT NULL,
                    PRIMARY KEY (entity_type, entity_id)
                )
                """.trimIndent(),
            )
            initial.execSQL("INSERT INTO items (id, payload) VALUES ('one', 'first secret')")
            initial.execSQL(
                "INSERT INTO entities (entity_type, entity_id, payload) " +
                    "VALUES ('a', 'same', 'secret-a')",
            )
            initial.execSQL(
                "INSERT INTO entities (entity_type, entity_id, payload) " +
                    "VALUES ('b', 'same', 'secret-b')",
            )
            initial.close()

            val oldKey = hex(
                "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff",
            )
            val newKey = hex(
                "ff112233445566778899aabbccddeeff00112233445566778899aabbccddeeff",
            )
            val oldCipher = AesGcmFieldCipher(oldKey)
            val newCipher = AesGcmFieldCipher(newKey)
            val tables = listOf(
                EncryptedTableSpec("items", "id", listOf("payload")),
                EncryptedTableSpec(
                    "entities",
                    "entity_id",
                    listOf("payload"),
                    useRowid = true,
                ),
            )
            val spec = EncryptedDatabaseSpec(databaseFile, tables)

            val migrationConnection = BackendDatabase.open(databaseFile)
            BackendDatabase.transaction(migrationConnection) {
                EncryptionMigration.run(
                    migrationConnection,
                    "encrypt_v1",
                    tables,
                    oldCipher,
                )
            }
            migrationConnection.close()

            val managed = ManagedFieldCipher(newCipher, listOf(newCipher, oldCipher))
            assertTrue(EncryptionRotator.reencryptDatabase(spec, managed) == Unit)
            assertTrue(managed.encrypt("probe").startsWith(CIPHERTEXT_PREFIX))

            val verify = BackendDatabase.open(databaseFile)
            verify.rawQuery("SELECT payload FROM items WHERE id = 'one'", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                val stored = cursor.getString(0)
                assertTrue(stored.startsWith(CIPHERTEXT_PREFIX))
                assertEquals("first secret", newCipher.decrypt(stored))
            }
            verify.rawQuery(
                "SELECT entity_type, payload FROM entities ORDER BY entity_type",
                null,
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("a", cursor.getString(0))
                assertEquals("secret-a", newCipher.decrypt(cursor.getString(1)))
                assertTrue(cursor.moveToNext())
                assertEquals("b", cursor.getString(0))
                assertEquals("secret-b", newCipher.decrypt(cursor.getString(1)))
            }
            verify.close()
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun hex(value: String): ByteArray =
        value.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
