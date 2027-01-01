package com.rich.chester_app.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.rich.chester_app.backend.BackendEnvironment
import com.rich.chester_app.backend.BackendDatabase
import com.rich.chester_app.backend.CIPHERTEXT_PREFIX
import com.rich.chester_app.backend.DatabaseKeyManager
import com.rich.chester_app.backend.EncryptedDatabaseSpec
import com.rich.chester_app.backend.EncryptedTableSpec
import com.rich.chester_app.backend.MasterKeyCipher
import com.rich.chester_app.backend.SecureBackendConfigStore
import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.data.DeviceCvRepository
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocalPersistenceTest {
    @Test
    fun keyringRotationAndConfigSurviveManagerRecreation() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val securityPrefs = context.getSharedPreferences("local_backend_security", Context.MODE_PRIVATE)
        val configPrefs = context.getSharedPreferences("local_backend_config", Context.MODE_PRIVATE)
        securityPrefs.edit().clear().commit()
        configPrefs.edit().clear().commit()
        val directory = Files.createTempDirectory("keyring-persistence-test").toFile()
        try {
            val databaseFile = File(directory, "rotated.sqlite3")
            val initial = BackendDatabase.open(databaseFile)
            initial.execSQL("CREATE TABLE items (id TEXT PRIMARY KEY, payload TEXT)")
            initial.close()

            val masterCipher = TestMasterKeyCipher()
            val keyManager = DatabaseKeyManager(context, masterCipher)
            val initialCipher = keyManager.currentCipher()
            val initialCiphertext = initialCipher.encrypt("before rotation")
            val seed = BackendDatabase.open(databaseFile)
            seed.execSQL(
                "INSERT INTO items (id, payload) VALUES ('one', ?)",
                arrayOf<Any?>(initialCiphertext),
            )
            seed.close()

            val spec = EncryptedDatabaseSpec(
                databaseFile,
                listOf(EncryptedTableSpec("items", "id", listOf("payload"))),
            )
            assertTrue(keyManager.rotateIfNeeded(listOf(spec), force = true))

            val rawRotated = BackendDatabase.open(databaseFile)
            val rawPayload = rawRotated.rawQuery(
                "SELECT payload FROM items WHERE id = 'one'",
                null,
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                cursor.getString(0)
            }
            rawRotated.close()
            assertTrue(rawPayload.startsWith(CIPHERTEXT_PREFIX))

            val reopenedManager = DatabaseKeyManager(context, masterCipher)
            assertEquals("before rotation", reopenedManager.currentCipher().decrypt(rawPayload))
            assertEquals(
                "Secret value",
                reopenedManager.currentCipher().decrypt(
                    reopenedManager.currentCipher().encrypt("Secret value"),
                ),
            )

            val environment = BackendEnvironment(
                groqApiKey = "test-groq-key",
                gmailUser = "user@example.test",
            ).normalized()
            SecureBackendConfigStore(context, masterCipher).save(environment)
            val loaded = SecureBackendConfigStore(context, masterCipher).load()
            assertEquals("test-groq-key", loaded.groqApiKey)
            assertEquals("user@example.test", loaded.gmailUser)
        } finally {
            securityPrefs.edit().clear().commit()
            configPrefs.edit().clear().commit()
            directory.deleteRecursively()
        }
    }

    @Test
    fun localDatabaseUpgradeKeepsExistingEntitiesAndMeta() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseFile = context.getDatabasePath("job_assistant_local.db")
        databaseFile.parentFile?.mkdirs()
        listOf("", "-wal", "-shm", "-journal").forEach { suffix ->
            File(databaseFile.path + suffix).delete()
        }
        try {
            val legacy = SQLiteDatabase.openOrCreateDatabase(databaseFile, null)
            legacy.execSQL(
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
            legacy.execSQL(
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
            legacy.execSQL(
                """
                CREATE TABLE sync_meta (
                    "key" TEXT PRIMARY KEY,
                    value TEXT NOT NULL
                )
                """.trimIndent(),
            )
            legacy.execSQL(
                "INSERT INTO entities (entity_type, entity_id, payload, position, updated_at) " +
                    "VALUES ('vacancy', 'kept', 'payload', 0, 1)",
            )
            legacy.execSQL(
                "INSERT INTO sync_meta (\"key\", value) VALUES ('local_changes', '1')",
            )
            legacy.execSQL("PRAGMA user_version = 1")
            legacy.close()

            val helper = LocalDatabaseHelper(context)
            val upgraded = helper.writableDatabase
            val metaValue = upgraded.query(
                "sync_meta",
                arrayOf("value"),
                "meta_key = ?",
                arrayOf("local_changes"),
                null,
                null,
                null,
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                cursor.getString(0)
            }
            assertEquals("1", metaValue)
            val entityCount = upgraded.rawQuery(
                "SELECT COUNT(*) FROM entities WHERE entity_id = 'kept'",
                null,
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                cursor.getInt(0)
            }
            assertEquals(1, entityCount)
            helper.close()
        } finally {
            listOf("", "-wal", "-shm", "-journal").forEach { suffix ->
                File(databaseFile.path + suffix).delete()
            }
        }
    }

    @Test
    fun deviceCvRepositoryMigratesLegacyFilesAndKeepsIndexAcrossRestart() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val root = File(context.filesDir, "cvs")
        root.deleteRecursively()
        root.mkdirs()
        try {
            val legacyFile = File(root, "cv-legacy.pdf")
            legacyFile.writeBytes(byteArrayOf(1, 2, 3, 4))
            val record = CvMetadata(
                cvId = "cv-legacy",
                role = "backend",
                language = "en",
                filename = "CV_backend_en.pdf",
                originalFilename = "CV_backend_en.pdf",
                devicePath = legacyFile.absolutePath,
                sha256 = "b".repeat(64),
                tags = listOf("kotlin"),
                summary = "Legacy CV",
            )
            File(root, "cv_index.json").writeText(
                JSONArray().put(record.toJson()).toString(),
                Charsets.UTF_8,
            )

            val listed = DeviceCvRepository(context).list()
            assertEquals(1, listed.size)
            val migrated = listed.single()
            val expected = File(File(root, "backend"), "cv-legacy.pdf")
            assertTrue(expected.isFile)
            assertFalse(legacyFile.exists())
            assertTrue(migrated.availableOnDevice)
            assertEquals(expected.absolutePath, migrated.devicePath)
            assertTrue(expected.readBytes().contentEquals(byteArrayOf(1, 2, 3, 4)))

            val reopened = DeviceCvRepository(context).list().single()
            assertEquals(expected.absolutePath, reopened.devicePath)
            assertTrue(reopened.availableOnDevice)
            assertEquals("CV_backend_en.pdf", reopened.filename)
        } finally {
            root.deleteRecursively()
        }
    }

    private class TestMasterKeyCipher : MasterKeyCipher {
        private val key = SecretKeySpec(
            ByteArray(32) { index -> (index + 1).toByte() },
            "AES",
        )

        override fun encrypt(value: ByteArray): ByteArray {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            return cipher.iv + cipher.doFinal(value)
        }

        override fun decrypt(value: ByteArray): ByteArray {
            require(value.size > IV_BYTES) { "Invalid encrypted payload." }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                key,
                GCMParameterSpec(TAG_BITS, value.copyOfRange(0, IV_BYTES)),
            )
            return cipher.doFinal(value.copyOfRange(IV_BYTES, value.size))
        }

        private companion object {
            private const val TRANSFORMATION = "AES/GCM/NoPadding"
            private const val IV_BYTES = 12
            private const val TAG_BITS = 128
        }
    }
}
