package com.kaigreen.xtraining.data.globe

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 设备密钥存储抽象（便于纯 JVM 单元测试与 AndroidKeyStore 真机加密隔离）
 */
interface DeviceKeyStorage {
    fun get(account: String): String?
    fun set(account: String, value: String): Boolean
    fun delete(account: String)
}

/**
 * 基于 Android Keystore (AES-256-GCM) 的零依赖加密持久化实现（无需额外引入 Tink，保持 APK 精简）
 */
class AndroidKeystoreDeviceKeyStorage(context: Context) : DeviceKeyStorage {
    private val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    override fun get(account: String): String? {
        val raw = prefs.getString(account, null) ?: return null
        return runCatching {
            if (raw.startsWith(PREFIX_ENC)) {
                val payload = raw.removePrefix(PREFIX_ENC)
                val parts = payload.split(":")
                if (parts.size != 2) return@runCatching null
                val iv = Base64.decode(parts[0], Base64.NO_WRAP)
                val ct = Base64.decode(parts[1], Base64.NO_WRAP)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
                String(cipher.doFinal(ct), Charsets.UTF_8)
            } else {
                // 极少数无硬件 Keystore 模拟器/测试环境降级明文
                raw
            }
        }.getOrNull()
    }

    override fun set(account: String, value: String): Boolean {
        val stored = runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            val ctB64 = Base64.encodeToString(cipher.doFinal(value.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
            "$PREFIX_ENC$ivB64:$ctB64"
        }.getOrElse { value }
        return prefs.edit().putString(account, stored).commit()
    }

    override fun delete(account: String) {
        prefs.edit().remove(account).commit()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    companion object {
        private const val PREF_NAME = "xt_device_key_secure"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "xt_device_key_aes_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREFIX_ENC = "enc_gcm_v1:"
    }
}

/**
 * 设备密钥管理器（对齐 iOS DeviceKeyStore）：
 * - 32 字节随机数转 64 位小写 hex
 * - 首次使用自动生成并经 Android Keystore 加密落盘，之后不变
 * - 调用 delete-me 删除地球数据后调用 regenerate() 重新生成
 */
class DeviceKeyStore(
    private val storage: DeviceKeyStorage,
    private val account: String = DEFAULT_ACCOUNT
) {
    private val lock = Any()
    private var memoryFallback: String? = null

    fun current(): String = synchronized(lock) {
        val stored = storage.get(account)
        if (stored != null && isValidKey(stored)) {
            memoryFallback = null
            return stored
        }
        val cached = memoryFallback
        if (cached != null && isValidKey(cached)) {
            return cached
        }
        val fresh = generateHexKey()
        if (!storage.set(account, fresh)) {
            memoryFallback = fresh
        }
        fresh
    }

    fun delete() = synchronized(lock) {
        memoryFallback = null
        storage.delete(account)
    }

    fun regenerate(): String = synchronized(lock) {
        delete()
        current()
    }

    companion object {
        const val DEFAULT_ACCOUNT = "xt.deviceKey"
        private val secureRandom = SecureRandom()

        fun generateHexKey(): String {
            val bytes = ByteArray(32)
            secureRandom.nextBytes(bytes)
            val sb = StringBuilder(64)
            for (b in bytes) {
                val v = b.toInt() and 0xFF
                sb.append(HEX_CHARS[v ushr 4])
                sb.append(HEX_CHARS[v and 0x0F])
            }
            return sb.toString()
        }

        fun isValidKey(key: String): Boolean =
            key.length in 32..128 && key.all { it in '0'..'9' || it in 'a'..'z' || it in 'A'..'Z' }

        private val HEX_CHARS = "0123456789abcdef".toCharArray()
    }
}
