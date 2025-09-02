// app/src/main/java/com/key1993/ptz_controller/onvif/OnvifClient.kt
package com.key1993.ptz_controller.onvif

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.*
import java.util.regex.Pattern

data class OnvifConfig(
    val deviceServiceUrl: String,   // e.g. http://192.168.1.100/onvif/device_service
    val username: String,
    val password: String,
    val profileIndex: Int = 0
)

class OnvifClient(private val cfg: OnvifConfig) {

    suspend fun forceKeyframe(): Boolean = withContext(Dispatchers.IO) {
        try {
            val mediaXAddr = getMediaXAddr(cfg.deviceServiceUrl) ?: return@withContext false
            val token = getProfileTokens(mediaXAddr).getOrNull(cfg.profileIndex) ?: return@withContext false
            setSynchronizationPoint(mediaXAddr, token)
        } catch (_: Throwable) { false }
    }

    // ---- SOAP calls ----

    private fun getMediaXAddr(deviceServiceUrl: String): String? {
        val body = """
            <s:Envelope xmlns:s="http://www.w3.org/2003/05/soap-envelope">
              <s:Body>
                <GetCapabilities xmlns="http://www.onvif.org/ver10/device/wsdl">
                  <Category>All</Category>
                </GetCapabilities>
              </s:Body>
            </s:Envelope>
        """.trimIndent()
        val resp = httpPost(deviceServiceUrl, "http://www.onvif.org/ver10/device/wsdl/GetCapabilities", body) ?: return null
        val p = Pattern.compile("<tt:Media>.*?<tt:XAddr>(.*?)</tt:XAddr>.*?</tt:Media>", Pattern.DOTALL)
        val m = p.matcher(resp)
        return if (m.find()) m.group(1) else null
    }

    private fun getProfileTokens(mediaUrl: String): List<String> {
        val body = """
        <s:Envelope xmlns:s="http://www.w3.org/2003/05/soap-envelope">
          <s:Body>
            <GetProfiles xmlns="http://www.onvif.org/ver10/media/wsdl"/>
          </s:Body>
        </s:Envelope>
    """.trimIndent()

        val resp = httpPost(mediaUrl, "http://www.onvif.org/ver10/media/wsdl/GetProfiles", body)
            ?: return emptyList()

        val tokens = mutableListOf<String>()
        val p = Pattern.compile("<(?:tt|trt):Profiles\\s+token=\"([^\"]+)\"")
        val m = p.matcher(resp)
        while (m.find()) {
            m.group(1)?.let { tokens.add(it) }   // <- null-safe add
        }
        return tokens
    }

    private fun setSynchronizationPoint(mediaUrl: String, profileToken: String): Boolean {
        val body = """
            <s:Envelope xmlns:s="http://www.w3.org/2003/05/soap-envelope">
              <s:Body>
                <SetSynchronizationPoint xmlns="http://www.onvif.org/ver10/media/wsdl">
                  <ProfileToken>${xmlEscape(profileToken)}</ProfileToken>
                </SetSynchronizationPoint>
              </s:Body>
            </s:Envelope>
        """.trimIndent()
        val resp = httpPost(mediaUrl, "http://www.onvif.org/ver10/media/wsdl/SetSynchronizationPoint", body)
        return resp?.contains("<s:Body") == true
    }

    // ---- HTTP with Digest/Basic auth ----

    private fun httpPost(urlStr: String, soapAction: String, body: String): String? {
        // First try (no auth) – many cams 401 with WWW-Authenticate
        var res = doPost(urlStr, soapAction, body, null)
        if (res.code in 200..299) return res.body

        val challenge = res.headers["WWW-Authenticate"]
        val digest = challenge?.let { DigestAuth.parse(it) }
        if (digest != null) {
            val method = "POST"
            val uri = URL(urlStr).path
            val hdr = digest.buildHeader(cfg.username, cfg.password, method, uri)
            res = doPost(urlStr, soapAction, body, hdr)
            if (res.code in 200..299) return res.body
        }

        // Fallback: Basic auth
        val basicCreds = "${cfg.username}:${cfg.password}".toByteArray()
        val basic = "Basic " + Base64.encodeToString(basicCreds, Base64.NO_WRAP)
        res = doPost(urlStr, soapAction, body, basic)
        return if (res.code in 200..299) res.body else null
    }

    private data class HttpRes(val code: Int, val body: String?, val headers: Map<String, String>)

    private fun doPost(urlStr: String, soapAction: String, body: String, authHeader: String?): HttpRes {
        val url = URL(urlStr)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 2000
            readTimeout    = 3000
            doOutput = true
            setRequestProperty("Content-Type", "application/soap+xml; charset=utf-8")
            setRequestProperty("SOAPAction", soapAction)
            if (authHeader != null) setRequestProperty("Authorization", authHeader)
        }
        conn.outputStream.use { it.write(body.toByteArray()) }
        val code = conn.responseCode
        val headers = conn.headerFields
            .filterKeys { it != null }
            .mapValues { it.value?.firstOrNull().orEmpty() }
        val stream = try { conn.inputStream } catch (_: Throwable) { conn.errorStream }
        val text = stream?.bufferedReader()?.use(BufferedReader::readText)
        conn.disconnect()
        return HttpRes(code, text, headers)
    }

    private fun xmlEscape(s: String) =
        s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;")

    private class DigestAuth(
        val realm: String,
        val nonce: String,
        val qop: String?,
        val opaque: String?,
        val algorithm: String?
    ) {
        fun buildHeader(user: String, pass: String, method: String, uri: String): String {
            val nc = "00000001"
            val cnonce = UUID.randomUUID().toString().replace("-","").take(16)
            val ha1 = md5("$user:$realm:$pass")
            val ha2 = md5("$method:$uri")
            val resp = if (qop != null && qop.contains("auth")) {
                md5("$ha1:$nonce:$nc:$cnonce:auth:$ha2")
            } else {
                md5("$ha1:$nonce:$ha2")
            }
            val parts = mutableListOf(
                "username=\"$user\"",
                "realm=\"$realm\"",
                "nonce=\"$nonce\"",
                "uri=\"$uri\"",
                "response=\"$resp\""
            )
            if (opaque != null) parts += "opaque=\"$opaque\""
            if (qop != null && qop.contains("auth")) {
                parts += "qop=auth"
                parts += "nc=$nc"
                parts += "cnonce=\"$cnonce\""
            }
            return "Digest " + parts.joinToString(", ")
        }

        companion object {
            fun parse(h: String): DigestAuth? {
                fun grab(key: String): String? {
                    val r = Regex("""$key="?([^",]+)""")
                    return r.find(h)?.groupValues?.getOrNull(1)
                }
                val realm = grab("realm") ?: return null
                val nonce = grab("nonce") ?: return null
                val qop = grab("qop")
                val opaque = grab("opaque")
                val alg = grab("algorithm")
                return DigestAuth(realm, nonce, qop, opaque, alg)
            }
        }

        private fun md5(s: String): String {
            val md = MessageDigest.getInstance("MD5")
            val d = md.digest(s.toByteArray())
            return d.joinToString("") { "%02x".format(it) }
        }
    }
}
