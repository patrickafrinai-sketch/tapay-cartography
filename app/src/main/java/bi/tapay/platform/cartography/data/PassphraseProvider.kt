package bi.tapay.platform.cartography.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

/**
 * - Génère une phrase secrète aléatoire (32 octets) pour SQLCipher,
 * - protégée par une clé AES-GCM dans Android Keystore (jamais stockée en clair),
 * - et fournit une clé asymétrique EC P-256 liée à l'appareil pour signer les requêtes/lots.
 */
class PassphraseProvider(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("tapay_secure", Context.MODE_PRIVATE)
    private val alias = "tapay_db_master_key"
    private val signingAlias = "tapay_device_signing_key"

    fun getPassphrase(): ByteArray {
        val stored = prefs.getString("db_pass", null)
        return if (stored == null) {
            val raw = ByteArray(32).also { SecureRandom().nextBytes(it) }
            prefs.edit().putString("db_pass", encrypt(raw)).apply()
            raw
        } else decrypt(stored)
    }

    /** Retourne ou crée la paire de clés EC P-256 liée à ce téléphone dans Android Keystore. */
    fun getOrCreateDeviceSigningKeyPair(): KeyPair {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val entry = ks.getEntry(signingAlias, null) as? KeyStore.PrivateKeyEntry
        if (entry != null) {
            return KeyPair(entry.certificate.publicKey, entry.privateKey)
        }

        fun buildSpec(useStrongBox: Boolean): KeyGenParameterSpec =
            KeyGenParameterSpec.Builder(
                signingAlias,
                KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
            )
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .apply {
                    if (useStrongBox) {
                        setIsStrongBoxBacked(true)
                    }
                }
                .build()

        val kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
        return try {
            kpg.initialize(buildSpec(useStrongBox = true))
            kpg.generateKeyPair()
        } catch (_: Throwable) {
            kpg.initialize(buildSpec(useStrongBox = false))
            kpg.generateKeyPair()
        }
    }

    /** Retourne la clé publique encodée en Base64 à envoyer au serveur pour liaison à l'appareil. */
    fun getDevicePublicKeyBase64(): String =
        Base64.encodeToString(getOrCreateDeviceSigningKeyPair().public.encoded, Base64.NO_WRAP)

    /** Signe un message (ex. payload + nonce + timestamp) avec la clé privée matérielle. */
    fun signPayload(payload: ByteArray): String {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val privateKey = ks.getKey(signingAlias, null) as PrivateKey
        val sig = Signature.getInstance("SHA256withECDSA").apply {
            initSign(privateKey)
            update(payload)
        }
        return Base64.encodeToString(sig.sign(), Base64.NO_WRAP)
    }

    /** Révoque/régénère la clé matérielle lors d'une récupération sur un autre téléphone. */
    fun rotateDeviceSigningKey(): String {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (ks.containsAlias(signingAlias)) {
            ks.deleteEntry(signingAlias)
        }
        return getDevicePublicKeyBase64()
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(data: ByteArray): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(c.iv + c.doFinal(data), Base64.NO_WRAP)
    }

    private fun decrypt(b64: String): ByteArray {
        val all = Base64.decode(b64, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
            .apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, all.copyOfRange(0, 12))) }
        return c.doFinal(all.copyOfRange(12, all.size))
    }
}

/**
 * Lie l'authentification par PIN (hash salé PBKDF2), la preuve de phrase de récupération
 * et la clé matérielle d'appareil au déverrouillage de la passphrase SQLCipher.
 */
class AuthSessionStore(
    context: Context,
    private val passphraseProvider: PassphraseProvider
) {
    private val prefs = context.applicationContext.getSharedPreferences("tapay_secure", Context.MODE_PRIVATE)
    private var activePassphrase: ByteArray? = null

    private val wordPool = listOf(
        "kivu", "tanganyika", "nyanza", "gitega", "bujumbura", "ngagara",
        "randa", "kigali", "kamenge", "mutanga", "rohero", "kinindo",
        "muha", "ntahangwa", "rumonge", "bururi", "kayanza", "ngozi",
        "karusi", "muramvya", "mwaro", "makamba", "rutana", "cankuzo"
    )

    fun hasRegisteredPin(): Boolean {
        return prefs.getString("auth_pin_hash", null) != null &&
                prefs.getString("auth_pin_salt", null) != null
    }

    /** Génère une phrase de récupération de 12 mots à afficher une seule fois (jamais stockée en clair). */
    fun generateRecoveryPhrase(): String {
        val rng = SecureRandom()
        return List(12) { wordPool[rng.nextInt(wordPool.size)] }.joinToString(" ")
    }

    /** Enregistre le PIN haché et l'empreinte dérivée de la phrase de récupération. */
    fun enrollCredentials(pin: String, recoveryPhrase: String) {
        val pinSalt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val pinHash = deriveKey(pin.toCharArray(), pinSalt)

        val recSalt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val recHash = deriveKey(normalizePhrase(recoveryPhrase).toCharArray(), recSalt)

        // Initialise la clé matérielle liée à ce téléphone
        passphraseProvider.getOrCreateDeviceSigningKeyPair()

        prefs.edit()
            .putString("auth_pin_salt", Base64.encodeToString(pinSalt, Base64.NO_WRAP))
            .putString("auth_pin_hash", Base64.encodeToString(pinHash, Base64.NO_WRAP))
            .putString("auth_rec_salt", Base64.encodeToString(recSalt, Base64.NO_WRAP))
            .putString("auth_rec_hash", Base64.encodeToString(recHash, Base64.NO_WRAP))
            .apply()
    }

    fun registerPin(pin: String) {
        val pinSalt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val pinHash = deriveKey(pin.toCharArray(), pinSalt)
        prefs.edit()
            .putString("auth_pin_salt", Base64.encodeToString(pinSalt, Base64.NO_WRAP))
            .putString("auth_pin_hash", Base64.encodeToString(pinHash, Base64.NO_WRAP))
            .apply()
    }

    /** Valide la phrase de récupération et régénère la clé matérielle de l'appareil courant. */
    fun recoverWithPhrase(candidatePhrase: String, newPin: String): Boolean {
        val saltB64 = prefs.getString("auth_rec_salt", null) ?: return false
        val hashB64 = prefs.getString("auth_rec_hash", null) ?: return false

        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val expected = Base64.decode(hashB64, Base64.NO_WRAP)
        val actual = deriveKey(normalizePhrase(candidatePhrase).toCharArray(), salt)

        if (!constantTimeEquals(expected, actual)) return false
        passphraseProvider.rotateDeviceSigningKey()
        registerPin(newPin)
        return true
    }

    fun unlockWithPin(pin: String): Boolean {
        val saltB64 = prefs.getString("auth_pin_salt", null) ?: return false
        val hashB64 = prefs.getString("auth_pin_hash", null) ?: return false

        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val expected = Base64.decode(hashB64, Base64.NO_WRAP)
        val actual = deriveKey(pin.toCharArray(), salt)

        if (!constantTimeEquals(expected, actual)) return false
        activePassphrase = passphraseProvider.getPassphrase()
        return true
    }

    fun getUnlockedPassphrase(): ByteArray? = activePassphrase

    fun lock() {
        activePassphrase?.fill(0)
        activePassphrase = null
    }

    private fun normalizePhrase(phrase: String): String =
        phrase.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun deriveKey(secret: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(secret, salt, 12_000, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
        if (a.size != b.size) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].toInt() xor b[i].toInt())
        return diff == 0
    }
}