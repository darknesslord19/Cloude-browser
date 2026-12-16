package app.darknes.studio

import java.io.DataInputStream
import java.io.File
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec

/** Android'in okuyamadığı JKS anahtar deposundan imza anahtarını çıkarır (olmazsa PKCS12 dener). */
object Jks {
    fun load(file: File, alias: String, storePassword: String, keyPassword: String): Pair<PrivateKey, List<X509Certificate>> {
        DataInputStream(file.inputStream().buffered()).use { s ->
            if (s.readInt() != 0xFEEDFEED.toInt()) return pkcs12(file, alias, storePassword, keyPassword)
            s.readInt()
            val factory = CertificateFactory.getInstance("X.509")
            fun bytes() = ByteArray(s.readInt()).also(s::readFully)
            fun cert(): X509Certificate {
                s.readUTF()
                return factory.generateCertificate(bytes().inputStream()) as X509Certificate
            }
            repeat(s.readInt()) {
                val tag = s.readInt()
                val name = s.readUTF()
                s.readLong()
                if (tag == 1) {
                    val data = bytes()
                    val chain = List(s.readInt()) { cert() }
                    if (name.equals(alias, ignoreCase = true)) return decode(data, keyPassword, chain) to chain
                } else cert()
            }
        }
        error("İmza anahtarı bulunamadı: $alias")
    }

    private fun pkcs12(file: File, alias: String, storePassword: String, keyPassword: String): Pair<PrivateKey, List<X509Certificate>> {
        val store = java.security.KeyStore.getInstance("PKCS12")
        file.inputStream().use { store.load(it, storePassword.toCharArray()) }
        return (store.getKey(alias, keyPassword.toCharArray()) as PrivateKey) to
            store.getCertificateChain(alias).map { it as X509Certificate }
    }

    /** EncryptedPrivateKeyInfo içindeki son OCTET STRING: 20 bayt tuz + şifreli anahtar + 20 bayt özet. */
    private fun decode(info: ByteArray, password: String, chain: List<X509Certificate>): PrivateKey {
        var at = 0
        fun header(): Int {
            at++
            var length = info[at++].toInt() and 0xFF
            if (length > 127) {
                var full = 0
                repeat(length - 128) { full = (full shl 8) or (info[at++].toInt() and 0xFF) }
                length = full
            }
            return length
        }
        header() // dış dizi
        val algorithm = header()
        at += algorithm
        val length = header()
        val data = info.copyOfRange(at, at + length)
        val pass = password.toByteArray(Charsets.UTF_16BE)
        val sha = MessageDigest.getInstance("SHA-1")
        var stream = data.copyOfRange(0, 20)
        val plain = ByteArray(data.size - 40)
        for (i in plain.indices) {
            if (i % 20 == 0) { sha.update(pass); stream = sha.digest(stream) }
            plain[i] = (data[20 + i].toInt() xor stream[i % 20].toInt()).toByte()
        }
        sha.update(pass)
        check(sha.digest(plain).contentEquals(data.copyOfRange(data.size - 20, data.size))) { "Anahtar parolası yanlış" }
        return KeyFactory.getInstance(chain.first().publicKey.algorithm).generatePrivate(PKCS8EncodedKeySpec(plain))
    }
}
