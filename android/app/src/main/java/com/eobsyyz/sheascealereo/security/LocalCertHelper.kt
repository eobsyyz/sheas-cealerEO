package com.eobsyyz.sheascealereo.security

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.http.SslCertificate
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.security.KeyChain
import java.io.ByteArrayInputStream
import java.io.File
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Date

object LocalCertHelper {
    @Volatile
    private var localRootCa: X509Certificate? = null

    fun setLocalCaPem(pem: String) {
        if (pem.isBlank()) return
        runCatching {
            val cf = CertificateFactory.getInstance("X.509")
            val cert = cf.generateCertificate(ByteArrayInputStream(pem.toByteArray(Charsets.UTF_8))) as X509Certificate
            localRootCa = cert
        }
    }

    fun setLocalCaDer(der: ByteArray?) {
        if (der == null || der.isEmpty()) return
        runCatching {
            val cf = CertificateFactory.getInstance("X.509")
            val cert = cf.generateCertificate(ByteArrayInputStream(der)) as X509Certificate
            localRootCa = cert
        }
    }

    /**
     * Strict anchor-pinned verification against ONLY our local proxy Root CA.
     * Never blindly trusts arbitrary certificates.
     */
    fun isSignedByLocalCa(sslCert: SslCertificate?): Boolean {
        val ca = localRootCa ?: return false
        if (sslCert == null) return false
        return runCatching {
            val x509 = extractX509(sslCert) ?: return false
            val now = Date()
            x509.checkValidity(now)
            ca.checkValidity(now)
            x509.verify(ca.publicKey)
            true
        }.getOrDefault(false)
    }

    private fun extractX509(sslCert: SslCertificate): X509Certificate? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return sslCert.x509Certificate
        }
        val bundle = SslCertificate.saveState(sslCert)
        val bytes = bundle.getByteArray("x509-certificate") ?: return null
        val cf = CertificateFactory.getInstance("X.509")
        return cf.generateCertificate(ByteArrayInputStream(bytes)) as? X509Certificate
    }

    /**
     * Checks if the local proxy CA is already installed and trusted in Android's user CA store.
     */
    fun isLocalCaInstalledInSystem(): Boolean {
        val ca = localRootCa ?: return false
        return runCatching {
            val ks = KeyStore.getInstance("AndroidCAStore")
            ks.load(null)
            val aliases = ks.aliases()
            while (aliases.hasMoreElements()) {
                val alias = aliases.nextElement()
                if (!alias.startsWith("user:")) continue
                val cert = ks.getCertificate(alias) as? X509Certificate ?: continue
                if (cert.encoded.contentEquals(ca.encoded)) {
                    return@runCatching true
                }
            }
            false
        }.getOrDefault(false)
    }

    fun createInstallIntent(derBytes: ByteArray): Intent {
        return KeyChain.createInstallIntent().apply {
            putExtra(KeyChain.EXTRA_CERTIFICATE, derBytes)
            putExtra(KeyChain.EXTRA_NAME, "sheas-cealerEO Local CA")
        }
    }

    fun exportCaToDownloads(context: Context, pemBytes: ByteArray): Result<String> = runCatching {
        val fileName = "sheas-cealerEO-CA.crt"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/x-x509-ca-cert")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("无法创建下载文件")
            resolver.openOutputStream(uri)?.use { it.write(pemBytes) }
                ?: error("无法写入证书文件")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            "下载/$fileName"
        } else {
            @Suppress("DEPRECATION")
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!dir.exists()) dir.mkdirs()
            val out = File(dir, fileName)
            out.writeBytes(pemBytes)
            out.absolutePath
        }
    }
}
