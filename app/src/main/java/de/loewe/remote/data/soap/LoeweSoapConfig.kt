package de.loewe.remote.data.soap

/**
 * HTTP-Protokollversion für den Loewe-TV-Endpunkt.
 * Laut Spezifikation ist HTTP/1.0 verpflichtend, HTTP/1.1 optional.
 */
enum class LoeweHttpProtocol(val wireValue: String) {
    HTTP_1_0("HTTP/1.0"),
    HTTP_1_1("HTTP/1.1"),
}

/**
 * Zentrale Konfiguration für den Loewe SOAP-Client.
 *
 * Hinweis zur Spezifikation (remote_api_1.0.47_Loewe.pdf):
 * Auf echten SL220/SL320/SL420-Geräten lautet der SOAP-Namespace
 * `urn:loewe.de:RemoteTV:Tablet` (ohne Leerzeichen) und das RC-Alphabet `l2700`
 * (kleines L). Beides ist hier konfigurierbar, um bei abweichenden Firmwares
 * oder Test-Mocks flexibel zu bleiben.
 */
data class LoeweSoapConfig(
    val port: Int = DEFAULT_PORT,
    val endpointPath: String = DEFAULT_ENDPOINT_PATH,
    val soapNamespace: String = DEFAULT_SOAP_NAMESPACE,
    val httpProtocol: LoeweHttpProtocol = LoeweHttpProtocol.HTTP_1_0,
    val connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
    val readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
    val defaultRcAlphabet: String = DEFAULT_RC_ALPHABET,
    val restrictToLocalNetwork: Boolean = true,
    val cacheTtlMs: Long = DEFAULT_CACHE_TTL_MS,
    val maxDiagnosticLogs: Int = DEFAULT_MAX_DIAGNOSTIC_LOGS,
    val experimentalTimerActionsEnabled: Boolean = false,
) {
    companion object {
        const val DEFAULT_PORT: Int = 905
        const val DEFAULT_ENDPOINT_PATH: String = "/loewe_tablet_0001"
        const val SOAP_ENVELOPE_NAMESPACE: String = "http://schemas.xmlsoap.org/soap/envelope/"
        const val DEFAULT_SOAP_NAMESPACE: String = "urn:loewe.de:RemoteTV:Tablet"
        const val DEFAULT_RC_ALPHABET: String = "l2700"
        const val HDR_RC_ALPHABET: String = "l2700-hdr"
        const val DEFAULT_CONNECT_TIMEOUT_MS: Int = 4_000
        const val DEFAULT_READ_TIMEOUT_MS: Int = 12_000
        const val DEFAULT_CACHE_TTL_MS: Long = 30_000L
        const val DEFAULT_MAX_DIAGNOSTIC_LOGS: Int = 50
    }
}
