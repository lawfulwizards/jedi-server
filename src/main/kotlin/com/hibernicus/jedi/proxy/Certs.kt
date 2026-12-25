package com.hibernicus.jedi.proxy

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.BasicConstraints
import org.bouncycastle.asn1.x509.ExtendedKeyUsage
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.asn1.x509.KeyPurposeId
import org.bouncycastle.asn1.x509.KeyUsage
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.openssl.PEMParser
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.FileInputStream
import java.io.InputStreamReader
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.KeyManager
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

object Certs {

    private const val BACKDATE_MS = 3_600_000L
    private const val LIFETIME_MS = 86_400_000L

    private val random = SecureRandom()

    @Volatile private var caKey: PrivateKey? = null
    @Volatile private var caCert: X509Certificate? = null

    private data class Leaf(val manager: KeyManager, val cert: X509Certificate)

    private val leaves = ConcurrentHashMap<String, Leaf>()

    @Synchronized
    fun init(caKeyPath: String, caPemPath: String) {
        if (caKey != null) return
        val key = PEMParser(InputStreamReader(FileInputStream(caKeyPath))).use { parser ->
            parser.readObject() as org.bouncycastle.asn1.pkcs.PrivateKeyInfo
        }
        val keyObj = JcaPEMKeyConverter().getPrivateKey(key)
        val cert = FileInputStream(caPemPath).use { stream ->
            CertificateFactory.getInstance("X.509").generateCertificate(stream) as X509Certificate
        }
        cert.checkValidity()
        caKey = keyObj
        caCert = cert
    }

    fun isVeniceHost(host: String): Boolean {
        val lowered = host.lowercase()
        return lowered == "venice.ai" || lowered.endsWith(".venice.ai")
    }

    fun contextFor(host: String): SSLContext {
        val context = SSLContext.getInstance("TLS")
        context.init(arrayOf(leafFor(host).manager), null, random)
        return context
    }

    fun leaf(host: String): X509Certificate = leafFor(host).cert

    private fun leafFor(host: String): Leaf = leaves.computeIfAbsent(host) { mint(it) }

    private fun mint(host: String): Leaf {
        val signingKey = caKey ?: error("Certs.init has not been called")
        val issuer = caCert ?: error("Certs.init has not been called")

        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"), random)
        val pair = generator.generateKeyPair()

        val now = System.currentTimeMillis()
        val builder = JcaX509v3CertificateBuilder(
            issuer,
            BigInteger(64, random),
            Date(now - BACKDATE_MS),
            Date(now + LIFETIME_MS),
            X500Name("CN=$host"),
            pair.public,
        )
        builder.addExtension(Extension.basicConstraints, false, BasicConstraints(false))
        builder.addExtension(
            Extension.keyUsage,
            true,
            KeyUsage(KeyUsage.digitalSignature or KeyUsage.keyEncipherment),
        )
        builder.addExtension(
            Extension.subjectAlternativeName,
            false,
            GeneralNames(GeneralName(GeneralName.dNSName, host)),
        )
        builder.addExtension(Extension.extendedKeyUsage, false, ExtendedKeyUsage(KeyPurposeId.id_kp_serverAuth))

        val signer = JcaContentSignerBuilder("SHA256withECDSA").build(signingKey)
        val cert = JcaX509CertificateConverter().getCertificate(builder.build(signer))

        val store = KeyStore.getInstance("PKCS12")
        store.load(null, null)
        store.setKeyEntry(host, pair.private, charArrayOf(), arrayOf(cert, issuer))

        val factory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        factory.init(store, charArrayOf())
        return Leaf(factory.keyManagers[0], cert)
    }
}

fun main(args: Array<String>) {
    if (!args.contains("--smoke")) {
        println("usage: CertsKt --smoke")
        return
    }
    val dir = System.getenv("JEDI_PKI") ?: "C:/Users/lawfu/jedi/pki"
    Certs.init("$dir/jedi-ca.key", "$dir/jedi-ca.pem")
    val host = "venice.ai"
    val cert = Certs.leaf(host)
    println("subject: ${cert.subjectX500Principal.name}")
    println("issuer:  ${cert.issuerX500Principal.name}")
    println("valid:   ${cert.notBefore} .. ${cert.notAfter}")
    println("san:     ${cert.subjectAlternativeNames}")
    println("venice:  ${Certs.isVeniceHost(host)} ${Certs.isVeniceHost("api.venice.ai")} ${Certs.isVeniceHost("example.com")}")
    println("protocol:${Certs.contextFor(host).protocol}")
}
