package fr.atelier.postit

import org.json.JSONObject
import java.util.Base64
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** AES-256-GCM : base64(iv 12 octets + message + sceau 16 octets). Voir pc/src/crypto.js. */
object SyncCrypto {
    fun seal(key: ByteArray, obj: JSONObject, aad: String): String {
        val iv = ByteArray(12).also(SecureRandom()::nextBytes)
        val body = cipher(Cipher.ENCRYPT_MODE, key, iv, aad).doFinal(obj.toString().toByteArray())
        return Base64.getEncoder().encodeToString(iv + body)
    }

    fun open(key: ByteArray, b64: String, aad: String): JSONObject {
        val buf = Base64.getDecoder().decode(b64)
        require(buf.size >= 28) { "message trop court" }
        val iv = buf.copyOf(12)
        return JSONObject(String(cipher(Cipher.DECRYPT_MODE, key, iv, aad).doFinal(buf, 12, buf.size - 12)))
    }

    private fun cipher(mode: Int, key: ByteArray, iv: ByteArray, aad: String) =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            updateAAD(aad.toByteArray())
        }
}
