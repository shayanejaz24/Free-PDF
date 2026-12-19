package com.example.freepdf.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.freepdf.engine.CertificateAliasInfo
import com.example.freepdf.model.SavedCertVaultEntry
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface VaultSecretCipher {
    fun encrypt(plainText: String): Pair<String, String>
    fun decrypt(ivBase64: String, cipherTextBase64: String): String
}

class AndroidKeystoreVaultCipher(
    private val keyAlias: String = "freepdf_cert_vault_aes_key"
) : VaultSecretCipher {

    override fun encrypt(plainText: String): Pair<String, String> {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val ct = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(cipher.iv, Base64.NO_WRAP) to
            Base64.encodeToString(ct, Base64.NO_WRAP)
    }

    override fun decrypt(ivBase64: String, cipherTextBase64: String): String {
        val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
        val ct = Base64.decode(cipherTextBase64, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ct), Charsets.UTF_8)
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }
}

/**
 * Hardware/Keystore-backed AES-GCM vault storing imported or generated PKCS#12 signing
 * certificates and their encrypted keystore passphrases inside private app storage.
 */
class CertificateVaultManager(
    private val context: Context,
    private val vaultCipher: VaultSecretCipher = AndroidKeystoreVaultCipher()
) {
    private val vaultDir: File
        get() = File(context.filesDir, "cert_vault").apply { mkdirs() }

    private val indexFile: File
        get() = File(vaultDir, "vault_index.json")

    fun listEntries(): List<SavedCertVaultEntry> {
        val arr = readIndexArray()
        val list = mutableListOf<SavedCertVaultEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val p12Path = o.optString("p12Path")
            if (p12Path.isBlank() || !File(p12Path).exists()) continue
            list.add(
                SavedCertVaultEntry(
                    id = o.optString("id"),
                    alias = o.optString("alias"),
                    displayLabel = o.optString("displayLabel"),
                    subjectDn = o.optString("subjectDn"),
                    issuerDn = o.optString("issuerDn"),
                    validUntilEpochMs = o.optLong("validUntilEpochMs", 0L),
                    p12Path = p12Path
                )
            )
        }
        return list
    }

    fun saveCertificate(
        sourceP12File: File,
        info: CertificateAliasInfo,
        keystorePassword: String
    ): SavedCertVaultEntry {
        val id = UUID.randomUUID().toString()
        val destFile = File(vaultDir, "cert_${id.take(8)}.p12")
        sourceP12File.copyTo(destFile, overwrite = true)

        val (ivB64, ctB64) = vaultCipher.encrypt(keystorePassword)
        val cnLabel = info.subjectDn.substringAfter("CN=").substringBefore(",").ifBlank { info.alias }
        val entry = SavedCertVaultEntry(
            id = id,
            alias = info.alias,
            displayLabel = cnLabel,
            subjectDn = info.subjectDn,
            issuerDn = info.issuerDn,
            validUntilEpochMs = info.validUntilEpochMs,
            p12Path = destFile.absolutePath
        )

        val arr = readIndexArray()
        arr.put(JSONObject().apply {
            put("id", entry.id)
            put("alias", entry.alias)
            put("displayLabel", entry.displayLabel)
            put("subjectDn", entry.subjectDn)
            put("issuerDn", entry.issuerDn)
            put("validUntilEpochMs", entry.validUntilEpochMs)
            put("p12Path", entry.p12Path)
            put("iv", ivB64)
            put("ct", ctB64)
        })
        indexFile.writeText(arr.toString())
        return entry
    }

    fun decryptPassword(entryId: String): String? {
        val arr = readIndexArray()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("id") == entryId) {
                val iv = o.optString("iv")
                val ct = o.optString("ct")
                if (iv.isBlank() || ct.isBlank()) return null
                return runCatching { vaultCipher.decrypt(iv, ct) }.getOrNull()
            }
        }
        return null
    }

    fun deleteEntry(entryId: String): List<SavedCertVaultEntry> {
        val arr = readIndexArray()
        val nextArr = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("id") == entryId) {
                runCatching { File(o.optString("p12Path")).delete() }
            } else {
                nextArr.put(o)
            }
        }
        indexFile.writeText(nextArr.toString())
        return listEntries()
    }

    private fun readIndexArray(): JSONArray {
        if (!indexFile.exists()) return JSONArray()
        val raw = runCatching { indexFile.readText() }.getOrDefault("")
        if (raw.isBlank()) return JSONArray()
        return runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
    }
}
