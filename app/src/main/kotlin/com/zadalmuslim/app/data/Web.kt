package com.zadalmuslim.app.data

import android.os.Build
import com.zadalmuslim.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.cert.CertificateFactory
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory

/** The connections of the app, for the streets under the map, the pages of the mushaf and the list of the muezzins. */
internal object Web {
    private var factory: SSLSocketFactory? = null

    /** [roots] are the certificates in assets/roots.pem. */
    @Throws(IOException::class)
    fun open(address: String, roots: () -> InputStream): HttpURLConnection {
        val connection = URL(address).openConnection() as? HttpURLConnection ?: throw IOException("not the web")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O && connection is HttpsURLConnection) {
            connection.sslSocketFactory = withNewer(roots)
        }
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("User-Agent", "ZadAlMuslim/${BuildConfig.VERSION_NAME}")
        return connection
    }

    /** Runs [work] and closes the connection after it, or at once when nobody waits for it any more. */
    suspend fun <T> using(connection: HttpURLConnection, work: suspend CoroutineScope.() -> T): T = coroutineScope {
        // Reading waits for the network and does not notice that it was called off.
        val end = launch(Dispatchers.IO) {
            try {
                awaitCancellation()
            } finally {
                connection.disconnect()
            }
        }
        try {
            work()
        } finally {
            end.cancel()
            // Once more, as on Android 6 the first time does nothing while it still connects.
            connection.disconnect()
        }
    }

    /**
     * Android 6 and 7 were made before some of the authorities that sign most of the web today, such as
     * Let's Encrypt. Theirs are trusted there together with those that the phone knows itself.
     */
    @Synchronized
    private fun withNewer(roots: () -> InputStream): SSLSocketFactory = factory ?: try {
        val all = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null) }
        val phone = KeyStore.getInstance("AndroidCAStore").apply { load(null) }
        for (name in phone.aliases()) if (name.startsWith("system:")) all.setCertificateEntry(name, phone.getCertificate(name))
        val newer = roots().use { CertificateFactory.getInstance("X.509").generateCertificates(it) }
        newer.forEachIndexed { i, root -> all.setCertificateEntry("app:$i", root) }
        val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(all) }
        SSLContext.getInstance("TLS").apply { init(null, trust.trustManagers, null) }.socketFactory
    } catch (_: GeneralSecurityException) {
        HttpsURLConnection.getDefaultSSLSocketFactory()
    } catch (_: IOException) {
        HttpsURLConnection.getDefaultSSLSocketFactory()
    }.also { factory = it }
}
