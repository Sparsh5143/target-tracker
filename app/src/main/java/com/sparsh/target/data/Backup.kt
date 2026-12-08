package com.sparsh.target.data

import com.sparsh.target.domain.BackupData
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.time.LocalDate
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object BackupCodec {
    private const val VERSION = 1

    fun toJson(d: BackupData): String {
        val root = JSONObject()
        root.put("version", VERSION)
        root.put(
            "settings",
            JSONObject()
                .put("startEpoch", d.settings.startEpoch)
                .put("endEpoch", d.settings.endEpoch)
                .put("targetPaise", d.settings.targetPaise)
                .put("cutoffMinutes", d.settings.cutoffMinutes),
        )
        root.put(
            "heads",
            JSONArray().also { a ->
                d.heads.forEach {
                    a.put(
                        JSONObject().put("id", it.id).put("name", it.name)
                            .put("sortOrder", it.sortOrder).put("archived", it.archived),
                    )
                }
            },
        )
        root.put(
            "entries",
            JSONArray().also { a ->
                d.entries.forEach {
                    a.put(
                        JSONObject().put("id", it.id).put("dayEpoch", it.dayEpoch)
                            .put("type", it.type.name).put("amountPaise", it.amountPaise)
                            .put("headId", it.headId).put("note", it.note)
                            .put("merchant", it.merchant).put("source", it.source.name)
                            .put("createdAt", it.createdAt),
                    )
                }
            },
        )
        root.put(
            "days",
            JSONArray().also { a ->
                d.days.forEach {
                    a.put(
                        JSONObject().put("dayEpoch", it.dayEpoch)
                            .put("zeroActivity", it.zeroActivity).put("closedAt", it.closedAt),
                    )
                }
            },
        )
        root.put(
            "pending",
            JSONArray().also { a ->
                d.pending.forEach {
                    a.put(
                        JSONObject().put("id", it.id).put("amountPaise", it.amountPaise)
                            .put("direction", it.direction.name).put("merchant", it.merchant)
                            .put("sourcePackage", it.sourcePackage).put("rawText", it.rawText)
                            .put("capturedAt", it.capturedAt).put("dayEpoch", it.dayEpoch),
                    )
                }
            },
        )
        return root.toString(2)
    }

    fun fromJson(text: String): BackupData {
        val root = JSONObject(text)
        require(root.optInt("version", -1) == VERSION) { "Unsupported backup version" }
        val s = root.getJSONObject("settings")
        val settings = SettingsEntity(
            id = 1,
            startEpoch = s.getLong("startEpoch"),
            endEpoch = s.getLong("endEpoch"),
            targetPaise = s.getLong("targetPaise"),
            cutoffMinutes = s.getInt("cutoffMinutes"),
        )
        fun <T> JSONArray.mapObjects(f: (JSONObject) -> T): List<T> =
            (0 until length()).map { f(getJSONObject(it)) }

        return BackupData(
            settings = settings,
            heads = root.getJSONArray("heads").mapObjects {
                HeadEntity(it.getLong("id"), it.getString("name"), it.getInt("sortOrder"), it.getBoolean("archived"))
            },
            entries = root.getJSONArray("entries").mapObjects {
                EntryEntity(
                    id = it.getLong("id"),
                    dayEpoch = it.getLong("dayEpoch"),
                    type = EntryType.valueOf(it.getString("type")),
                    amountPaise = it.getLong("amountPaise"),
                    headId = it.getLong("headId"),
                    note = it.optString("note", ""),
                    merchant = it.optString("merchant", ""),
                    source = EntrySource.valueOf(it.getString("source")),
                    createdAt = it.getLong("createdAt"),
                )
            },
            days = root.getJSONArray("days").mapObjects {
                DayStatusEntity(it.getLong("dayEpoch"), it.getBoolean("zeroActivity"), it.getLong("closedAt"))
            },
            pending = root.getJSONArray("pending").mapObjects {
                PendingCaptureEntity(
                    id = it.getLong("id"),
                    amountPaise = it.getLong("amountPaise"),
                    direction = EntryType.valueOf(it.getString("direction")),
                    merchant = it.optString("merchant", ""),
                    sourcePackage = it.optString("sourcePackage", ""),
                    rawText = it.optString("rawText", ""),
                    capturedAt = it.getLong("capturedAt"),
                    dayEpoch = it.getLong("dayEpoch"),
                )
            },
        )
    }

    private fun csvCell(s: String): String =
        if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    fun toCsv(d: BackupData): String {
        val heads = d.heads.associate { it.id to it.name }
        val sb = StringBuilder("date,type,head,amount_inr,merchant,note,source\n")
        d.entries.sortedWith(compareBy({ it.dayEpoch }, { it.createdAt })).forEach { e ->
            sb.append(LocalDate.ofEpochDay(e.dayEpoch)).append(',')
                .append(e.type.name).append(',')
                .append(csvCell(heads[e.headId] ?: "Unknown")).append(',')
                .append(e.amountPaise / 100).append('.').append((e.amountPaise % 100).toString().padStart(2, '0')).append(',')
                .append(csvCell(e.merchant)).append(',')
                .append(csvCell(e.note)).append(',')
                .append(e.source.name).append('\n')
        }
        return sb.toString()
    }
}

/** Optional passphrase protection: PBKDF2-HMAC-SHA256 -> AES-256-GCM. Format: MAGIC | salt16 | iv12 | ciphertext. */
object BackupCrypto {
    private val MAGIC = "TTENC1".toByteArray(Charsets.US_ASCII)
    private const val ITERATIONS = 150_000

    fun isEncrypted(b: ByteArray): Boolean =
        b.size > MAGIC.size && MAGIC.indices.all { b[it] == MAGIC[it] }

    private fun key(pass: String, salt: ByteArray): SecretKeySpec {
        val f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val k = f.generateSecret(PBEKeySpec(pass.toCharArray(), salt, ITERATIONS, 256)).encoded
        return SecretKeySpec(k, "AES")
    }

    fun encrypt(plain: ByteArray, pass: String): ByteArray {
        val rnd = SecureRandom()
        val salt = ByteArray(16).also { rnd.nextBytes(it) }
        val iv = ByteArray(12).also { rnd.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key(pass, salt), GCMParameterSpec(128, iv))
        return MAGIC + salt + iv + c.doFinal(plain)
    }

    /** Throws on a wrong passphrase or corrupted file (GCM tag mismatch). */
    fun decrypt(data: ByteArray, pass: String): ByteArray {
        val off = MAGIC.size
        val salt = data.copyOfRange(off, off + 16)
        val iv = data.copyOfRange(off + 16, off + 28)
        val ct = data.copyOfRange(off + 28, data.size)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(pass, salt), GCMParameterSpec(128, iv))
        return c.doFinal(ct)
    }
}
