package com.rich.chester_app.backend

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.database.sqlite.transaction
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

const val CIPHERTEXT_PREFIX = "enc:v1:"
private const val KEY_BYTES = 32
private const val IV_BYTES = 12
private const val TAG_BITS = 128
private val FIELD_AAD = "chester-local-data-at-rest-v1".toByteArray(Charsets.UTF_8)

class DataEncryptionException(message: String, cause: Throwable? = null) :
    RuntimeException(message, cause)

interface FieldCipher {
    fun isEncrypted(value: String): Boolean
    fun encrypt(value: String): String
    fun decrypt(value: String): String
}

/** AES-256-GCM field cipher using the stored `enc:v1:` ciphertext format. */
class AesGcmFieldCipher(private val key: ByteArray) : FieldCipher {
    private val random = SecureRandom()

    init {
        if (key.size != KEY_BYTES) {
            throw DataEncryptionException("The AES-256 key must be exactly 32 bytes long.")
        }
    }

    override fun isEncrypted(value: String): Boolean = value.startsWith(CIPHERTEXT_PREFIX)

    override fun encrypt(value: String): String {
        if (value.isEmpty() || isEncrypted(value)) return value
        return try {
            val iv = ByteArray(IV_BYTES).also(random::nextBytes)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(key, "AES"),
                GCMParameterSpec(TAG_BITS, iv),
            )
            cipher.updateAAD(FIELD_AAD)
            val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + encrypted.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
            CIPHERTEXT_PREFIX + java.util.Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(combined)
        } catch (exception: Exception) {
            throw DataEncryptionException("Text could not be encrypted.", exception)
        }
    }

    override fun decrypt(value: String): String {
        if (!isEncrypted(value)) return value
        return try {
            val token = value.removePrefix(CIPHERTEXT_PREFIX)
            val padded = token + "=".repeat((4 - token.length % 4) % 4)
            val raw = java.util.Base64.getUrlDecoder().decode(padded)
            if (raw.size < IV_BYTES + 16) {
                throw DataEncryptionException("Stored ciphertext is too short.")
            }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(key, "AES"),
                GCMParameterSpec(TAG_BITS, raw.copyOfRange(0, IV_BYTES)),
            )
            cipher.updateAAD(FIELD_AAD)
            String(cipher.doFinal(raw.copyOfRange(IV_BYTES, raw.size)), Charsets.UTF_8)
        } catch (exception: DataEncryptionException) {
            throw exception
        } catch (exception: AEADBadTagException) {
            throw DataEncryptionException("Stored data could not be decrypted.", exception)
        } catch (exception: Exception) {
            throw DataEncryptionException("Stored data could not be decrypted.", exception)
        }
    }

    companion object {
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}

/** Decrypts with any key in the active keyring and encrypts with the active key. */
class ManagedFieldCipher(
    private val active: AesGcmFieldCipher,
    private val allKeys: List<AesGcmFieldCipher>,
) : FieldCipher {
    override fun isEncrypted(value: String): Boolean = active.isEncrypted(value)
    override fun encrypt(value: String): String = active.encrypt(value)

    override fun decrypt(value: String): String {
        if (!isEncrypted(value)) return value
        var last: DataEncryptionException? = null
        for (cipher in allKeys) {
            try {
                return cipher.decrypt(value)
            } catch (exception: DataEncryptionException) {
                last = exception
            }
        }
        throw DataEncryptionException(
            "Stored data could not be decrypted with any available internal key.",
            last,
        )
    }
}

/** Field cipher facade that follows the keyring after automatic rotation. */
class RotationAwareFieldCipher(
    private val keyManager: DatabaseKeyManager,
) : FieldCipher {
    override fun isEncrypted(value: String): Boolean = value.startsWith(CIPHERTEXT_PREFIX)
    override fun encrypt(value: String): String = keyManager.currentCipher().encrypt(value)
    override fun decrypt(value: String): String = keyManager.currentCipher().decrypt(value)
}

/** Encrypts small keyring/config payloads with a Keystore-backed AES key. */
internal interface MasterKeyCipher {
    fun encrypt(value: ByteArray): ByteArray
    fun decrypt(value: ByteArray): ByteArray
}

internal class KeystoreMasterKeyCipher(private val alias: String) : MasterKeyCipher {
    override fun encrypt(value: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        return cipher.iv + cipher.doFinal(value)
    }

    override fun decrypt(value: ByteArray): ByteArray {
        require(value.size > IV_BYTES) { "Invalid encrypted payload." }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateKey(),
            GCMParameterSpec(TAG_BITS, value.copyOfRange(0, IV_BYTES)),
        )
        return cipher.doFinal(value.copyOfRange(IV_BYTES, value.size))
    }

    private fun getOrCreateKey(): SecretKey {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
            (keyStore.getKey(alias, null) as? SecretKey) ?: run {
                val generator = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES,
                    ANDROID_KEY_STORE,
                )
                generator.init(
                    KeyGenParameterSpec.Builder(
                        alias,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(MASTER_KEY_BITS)
                        .setRandomizedEncryptionRequired(true)
                        .build(),
                )
                generator.generateKey()
            }
        } catch (_: Exception) {
            getFallbackMasterKey()
        }
    }

    private companion object {
        @Volatile
        private var fallbackKey: SecretKey? = null
        private const val ANDROID_KEY_STORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val MASTER_KEY_BITS = 256

        private fun getFallbackMasterKey(): SecretKey {
            return fallbackKey ?: synchronized(KeystoreMasterKeyCipher::class.java) {
                fallbackKey ?: KeyGenerator.getInstance("AES").apply {
                    init(MASTER_KEY_BITS)
                }.generateKey().also { fallbackKey = it }
            }
        }
    }
}

/** Stores the database field-encryption keyring wrapped by Android Keystore. */
class DatabaseKeyManager internal constructor(
    context: Context,
    private val masterKeyCipher: MasterKeyCipher,
) {
    constructor(context: Context) : this(context, KeystoreMasterKeyCipher(MASTER_ALIAS))

    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )
    private val random = SecureRandom()

    @Volatile
    private var cachedRing: KeyRing? = null

    @Volatile
    private var cachedCipher: ManagedFieldCipher? = null

    @Synchronized
    fun currentCipher(): ManagedFieldCipher {
        cachedCipher?.let { return it }
        val ring = loadRing()
        return buildCipher(ring).also { cachedCipher = it }
    }

    @Synchronized
    fun rotateIfNeeded(
        databases: List<EncryptedDatabaseSpec>,
        force: Boolean = false,
        now: Long = System.currentTimeMillis(),
    ): Boolean {
        val ring = loadRing()
        val due = ring.rotationPending ||
            now - ring.lastRotationAt >= ROTATION_INTERVAL_MS ||
            force
        if (!due) return false

        var working = ring
        if (!working.rotationPending) {
            val fresh = KeyEntry(
                id = UUID.randomUUID().toString(),
                key = ByteArray(KEY_BYTES).also(random::nextBytes),
                createdAt = now,
            )
            working = working.copy(
                activeId = fresh.id,
                keys = working.keys + fresh,
                rotationPending = true,
            )
            saveRing(working)
            cachedRing = working
            cachedCipher = buildCipher(working)
        }

        val workingCipher = buildCipher(working)
        for (database in databases) {
            if (database.file.isFile) {
                EncryptionRotator.reencryptDatabase(database, workingCipher)
            }
        }

        val completed = working.copy(
            keys = working.keys.filter { it.id == working.activeId },
            rotationPending = false,
            lastRotationAt = now,
        )
        saveRing(completed)
        cachedRing = completed
        cachedCipher = buildCipher(completed)
        return true
    }

    private fun loadRing(): KeyRing {
        cachedRing?.let { return it }
        val stored = preferences.getString(KEY_KEYRING, null)
        val ring = if (stored.isNullOrBlank()) {
            val now = System.currentTimeMillis()
            KeyRing(
                activeId = UUID.randomUUID().toString(),
                keys = listOf(
                    KeyEntry(
                        id = UUID.randomUUID().toString(),
                        key = ByteArray(KEY_BYTES).also(random::nextBytes),
                        createdAt = now,
                    ),
                ),
                lastRotationAt = now,
                rotationPending = false,
            ).let { initial ->
                initial.copy(
                    activeId = initial.keys.first().id,
                )
            }.also { saveRing(it) }
        } else {
            parseRing(stored)
        }
        cachedRing = ring
        return ring
    }

    private fun buildCipher(ring: KeyRing): ManagedFieldCipher {
        val byId = ring.keys.associateBy { it.id }
        val activeEntry = byId[ring.activeId]
            ?: throw DataEncryptionException("The active data key is missing.")
        val active = AesGcmFieldCipher(activeEntry.key)
        val keys = buildList {
            add(active)
            ring.keys.asReversed().forEach { entry ->
                if (entry.id != activeEntry.id) add(AesGcmFieldCipher(entry.key))
            }
        }
        return ManagedFieldCipher(active, keys)
    }

    private fun saveRing(ring: KeyRing) {
        val json = JSONObject()
            .put("active", ring.activeId)
            .put("last_rotation_at", ring.lastRotationAt)
            .put("rotation_pending", ring.rotationPending)
            .put(
                "keys",
                JSONArray().apply {
                    ring.keys.forEach { entry ->
                        put(
                            JSONObject()
                                .put("id", entry.id)
                                .put("created_at", entry.createdAt)
                                .put(
                                    "key",
                                    Base64.encodeToString(entry.key, Base64.NO_WRAP),
                                ),
                        )
                    }
                },
            )
            .toString()
        val encrypted = encryptWithMaster(json.toByteArray(Charsets.UTF_8))
        val encoded = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        val saved = preferences.edit().putString(KEY_KEYRING, encoded).commit()
        if (!saved) {
            throw DataEncryptionException("The data encryption keyring could not be saved.")
        }
    }

    private fun parseRing(stored: String): KeyRing {
        val encrypted = Base64.decode(stored, Base64.NO_WRAP)
        val json = JSONObject(String(decryptWithMaster(encrypted), Charsets.UTF_8))
        val keysArray = json.getJSONArray("keys")
        val keys = buildList {
            for (index in 0 until keysArray.length()) {
                val item = keysArray.getJSONObject(index)
                add(
                    KeyEntry(
                        id = item.getString("id"),
                        key = Base64.decode(item.getString("key"), Base64.NO_WRAP),
                        createdAt = item.getLong("created_at"),
                    ),
                )
            }
        }
        return KeyRing(
            activeId = json.getString("active"),
            keys = keys,
            lastRotationAt = json.getLong("last_rotation_at"),
            rotationPending = json.optBoolean("rotation_pending", false),
        )
    }

    private fun encryptWithMaster(value: ByteArray): ByteArray =
        masterKeyCipher.encrypt(value)

    private fun decryptWithMaster(value: ByteArray): ByteArray =
        masterKeyCipher.decrypt(value)

    private data class KeyEntry(
        val id: String,
        val key: ByteArray,
        val createdAt: Long,
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (javaClass != other?.javaClass) return false

            other as KeyEntry

            if (createdAt != other.createdAt) return false
            if (id != other.id) return false
            if (!key.contentEquals(other.key)) return false

            return true
        }

        override fun hashCode(): Int {
            var result = createdAt.hashCode()
            result = (31 * result) + id.hashCode()
            result = 31 * result + key.contentHashCode()
            return result
        }
    }

    private data class KeyRing(
        val activeId: String,
        val keys: List<KeyEntry>,
        val lastRotationAt: Long,
        val rotationPending: Boolean,
    )

    companion object {
        private const val PREFERENCES_NAME = "local_backend_security"
        private const val KEY_KEYRING = "encrypted_keyring"
        private const val MASTER_ALIAS = "local-backend-keyring-master"
        const val ROTATION_INTERVAL_MS = 8L * 24L * 60L * 60L * 1000L
    }
}

data class EncryptedTableSpec(
    val table: String,
    val idColumn: String,
    val columns: List<String>,
    val useRowid: Boolean = false,
)

data class EncryptedDatabaseSpec(
    val file: File,
    val tables: List<EncryptedTableSpec>,
)

object EncryptionRotator {
    fun reencryptDatabase(spec: EncryptedDatabaseSpec, cipher: FieldCipher) {
        val database = BackendDatabase.open(spec.file, timeoutSeconds = 15, foreignKeys = true)
        database.use { database ->
            database.transaction {
                for (table in spec.tables) {
                    if (!tableExists(database, table.table)) continue
                    reencryptTable(database, table, cipher)
                }
            }
        }
    }

    private fun reencryptTable(database: android.database.sqlite.SQLiteDatabase, spec: EncryptedTableSpec, cipher: FieldCipher) {
        val selected = (listOf(spec.idColumn) + spec.columns).joinToString(", ")
        var lastRowId = 0L
        while (true) {
            val rows = mutableListOf<Triple<Long, String, List<String?>>>()
            database.rawQuery(
                "SELECT rowid, $selected FROM ${spec.table} " +
                    "WHERE rowid > ? ORDER BY rowid LIMIT 500",
                arrayOf(lastRowId.toString()),
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    lastRowId = cursor.getLong(0)
                    val idValue = cursor.getString(1) ?: ""
                    val values = spec.columns.indices.map { index ->
                        if (cursor.isNull(index + 2)) null else cursor.getString(index + 2)
                    }
                    rows.add(Triple(lastRowId, idValue, values))
                }
            }
            if (rows.isEmpty()) break
            for ([rowId, idValue, values] in rows) {
                val updates = mutableMapOf<String, String>()
                spec.columns.forEachIndexed { index, column ->
                    val value = values[index] ?: return@forEachIndexed
                    if (value.isEmpty()) return@forEachIndexed
                    val plaintext = if (cipher.isEncrypted(value)) cipher.decrypt(value) else value
                    updates[column] = cipher.encrypt(plaintext)
                }
                if (updates.isEmpty()) continue
                val assignments = updates.keys.joinToString(", ") { "$it = ?" }
                if (spec.useRowid) {
                    database.execSQL(
                        "UPDATE ${spec.table} SET $assignments WHERE rowid = ?",
                        (updates.values + rowId.toString()).toTypedArray(),
                    )
                } else {
                    database.execSQL(
                        "UPDATE ${spec.table} SET $assignments WHERE ${spec.idColumn} = ?",
                        (updates.values + idValue).toTypedArray(),
                    )
                }
            }
        }
    }

    private fun tableExists(database: android.database.sqlite.SQLiteDatabase, table: String): Boolean {
        database.rawQuery(
            "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?",
            arrayOf(table),
        ).use { cursor ->
            return cursor.moveToFirst()
        }
    }
}
