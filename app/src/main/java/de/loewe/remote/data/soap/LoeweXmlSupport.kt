package de.loewe.remote.data.soap

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.util.Locale

/**
 * Hilfsfunktionen für sicheres XML-Escaping, SOAP-Envelope-Erzeugung,
 * fehlertolerante Vor-Bereinigung bekannter Loewe-Spec-/Firmware-Defekte
 * sowie namespace- und case-insensitives XmlPullParser-Parsing.
 */
object LoeweXmlSupport {

    /**
     * Escapt dynamische Textwerte und Attributwerte für XML 1.0 und entfernt
     * ungültige Steuerzeichen (< 0x20 außer Tab/LF/CR).
     */
    fun escapeXml(input: String): String {
        if (input.isEmpty()) return ""
        val sb = StringBuilder(input.length + 16)
        for (ch in input) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                '\t', '\n', '\r' -> sb.append(ch)
                else -> if (ch.code >= 0x20) sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Erzeugt einen standardkonformen SOAP 1.1 Envelope für die Loewe Remote API.
     */
    fun buildSoapEnvelope(
        action: String,
        soapNamespace: String = LoeweSoapConfig.DEFAULT_SOAP_NAMESPACE,
        bodyContentXml: String,
    ): String {
        val safeNs = escapeXml(soapNamespace)
        val safeAction = escapeXml(action)
        return buildString(256 + bodyContentXml.length) {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
            append("<env:Envelope xmlns:env=\"")
            append(LoeweSoapConfig.SOAP_ENVELOPE_NAMESPACE)
            append("\" xmlns:ltv=\"")
            append(safeNs)
            append("\">")
            append("<env:Body>")
            append("<ltv:").append(safeAction).append('>')
            append(bodyContentXml)
            append("</ltv:").append(safeAction).append('>')
            append("</env:Body>")
            append("</env:Envelope>")
        }
    }

    /**
     * Erzeugt ein einfaches Kind-Element mit XML-escaptem Wert.
     */
    fun xmlElement(tag: String, value: String, prefix: String? = null): String {
        val qName = if (prefix.isNullOrBlank()) tag else "$prefix:$tag"
        return "<$qName>${escapeXml(value)}</$qName>"
    }

    /**
     * Bereinigt bekannte XML-Defekte aus der Loewe-Spezifikation (1.0.47) und
     * realer SL320/SL420-Firmware, bevor `XmlPullParser` das Dokument einliest:
     *
     * 1. BOM / führender Text vor dem ersten `<`.
     * 2. Leerzeichen in Tag-Namen wie `<Result TimerList>` / `</Result TimerList>` (Kap. 9.13.1).
     * 3. Nicht-escapte `&`-Zeichen in Sender-/Sendungstiteln (z. B. `NDR & WDR`).
     * 4. Falsch schließende Tags (z. B. `<m:GetVolumesResponse>...</m:GetSettingsResponse>` aus Kap. 9.20
     *    oder abweichende Groß-/Kleinschreibung zwischen Start- und End-Tag).
     */
    fun sanitizeLoeweXml(rawXml: String): String {
        if (rawXml.isBlank()) return ""

        // 1. BOM und eventuellen Vorlauf vor '<' entfernen
        var xml = rawXml.removePrefix("\uFEFF")
        val firstLt = xml.indexOf('<')
        if (firstLt > 0) {
            xml = xml.substring(firstLt)
        } else if (firstLt < 0) {
            return ""
        }

        // 2. Bekannter Tippfehler mit Leerzeichen im Tag-Namen: <Result TimerList> -> <ResultTimerList>
        xml = RESULT_TIMER_LIST_REGEX.replace(xml) { match ->
            val slash = match.groupValues[1]
            val prefix = match.groupValues[2]
            "<$slash${prefix}ResultTimerList"
        }

        // 3. Nicht-escapte '&'-Zeichen in Text-/Attributwerten sichern
        xml = BARE_AMPERSAND_REGEX.replace(xml, "&amp;")

        // 4. Mismatched Closing Tags (z. B. GetVolumesResponse -> </m:GetSettingsResponse>) reparieren
        xml = repairMismatchedClosingTags(xml)

        return xml
    }

    /**
     * Repariert falsch geschriebene oder verwechselte End-Tags anhand eines offenen Tag-Stacks.
     * Beispiel: `<m:GetVolumesResponse>...</m:GetSettingsResponse>` wird zu
     * `<m:GetVolumesResponse>...</m:GetVolumesResponse>` korrigiert, sodass XmlPullParser
     * ohne Abbruch bis zum Ende parsen kann.
     */
    internal fun repairMismatchedClosingTags(xml: String): String {
        val stack = ArrayDeque<String>()
        val result = StringBuilder(xml.length + 32)
        var lastIndex = 0

        for (match in XML_TAG_REGEX.findAll(xml)) {
            result.append(xml, lastIndex, match.range.first)
            val fullTag = match.value

            when {
                fullTag.startsWith("<?") || fullTag.startsWith("<!") -> {
                    result.append(fullTag)
                }

                fullTag.startsWith("</") -> {
                    val closingName = match.groupValues[2]
                    if (stack.isEmpty()) {
                        result.append(fullTag)
                    } else if (stack.last() == closingName) {
                        stack.removeLast()
                        result.append(fullTag)
                    } else {
                        val expectedOpen = stack.last()
                        val expectedLocal = normalizeTagName(expectedOpen)
                        val closingLocal = normalizeTagName(closingName)

                        when {
                            // Fall A: Nur Prefix oder Case weicht ab (z. B. <ClientId>...</clientid>)
                            expectedLocal == closingLocal -> {
                                stack.removeLast()
                                result.append("</").append(expectedOpen).append('>')
                            }
                            // Fall B: Bekannter Spec-Fehler: Response-Wrapper schließt mit anderem *Response-Tag
                            // (z. B. <m:GetVolumesResponse> schließt mit </m:GetSettingsResponse>)
                            expectedLocal.endsWith("response") && closingLocal.endsWith("response") -> {
                                stack.removeLast()
                                result.append("</").append(expectedOpen).append('>')
                            }
                            // Fall C: Das Closing-Tag schließt ein weiter oben liegendes Element -> fehlende Zwischentags schließen
                            stack.any { normalizeTagName(it) == closingLocal } -> {
                                while (stack.isNotEmpty() && normalizeTagName(stack.last()) != closingLocal) {
                                    val unclosed = stack.removeLast()
                                    result.append("</").append(unclosed).append('>')
                                }
                                if (stack.isNotEmpty()) {
                                    val matchedOpen = stack.removeLast()
                                    result.append("</").append(matchedOpen).append('>')
                                }
                            }
                            // Fall D: Unbekannter Tippfehler im direkten End-Tag -> an oberstes offenes Tag angleichen
                            else -> {
                                stack.removeLast()
                                result.append("</").append(expectedOpen).append('>')
                            }
                        }
                    }
                }

                else -> {
                    val isSelfClosing = fullTag.endsWith("/>")
                    val openingName = match.groupValues[2]
                    if (!isSelfClosing && openingName.isNotEmpty()) {
                        stack.addLast(openingName)
                    }
                    result.append(fullTag)
                }
            }
            lastIndex = match.range.last + 1
        }

        if (lastIndex < xml.length) {
            result.append(xml, lastIndex, xml.length)
        }
        return result.toString()
    }

    /**
     * Normalisiert Tag-Namen namespace- und case-insensitiv.
     * Fängt auch das Spec-Artefakt `Itv.fcid` / `ltv.fcid` ab.
     */
    fun normalizeTagName(rawName: String?): String {
        if (rawName.isNullOrBlank()) return ""
        val withoutPrefix = rawName.substringAfterLast(':').trim().lowercase(Locale.ROOT)
        return when (withoutPrefix) {
            "itv.fcid", "ltv.fcid" -> "fcid"
            else -> withoutPrefix
        }
    }

    /**
     * Parst ein XML-Dokument mithilfe von `XmlPullParser` in einen einfachen,
     * namespace- und case-insensitiven Knotenbaum.
     */
    fun parseToNode(
        xml: String,
        parserFactory: () -> XmlPullParser = ::createPullParser,
    ): XmlNode? {
        if (xml.isBlank()) return null
        return try {
            val parser = parserFactory()
            // Namespace-Verarbeitung deaktivieren, damit fehlende xmlns-Deklarationen
            // (häufig bei Embedded-SOAP-Servern) keinen XmlPullParserException auslösen.
            runCatching {
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            }
            parser.setInput(StringReader(xml))

            val stack = ArrayDeque<MutableXmlNode>()
            var root: MutableXmlNode? = null

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        val rawName = parser.name.orEmpty()
                        val attrs = LinkedHashMap<String, String>()
                        for (i in 0 until parser.attributeCount) {
                            val attrName = normalizeTagName(parser.getAttributeName(i))
                            val attrVal = parser.getAttributeValue(i).orEmpty()
                            if (attrName.isNotEmpty()) {
                                attrs[attrName] = attrVal
                            }
                        }
                        val node = MutableXmlNode(
                            rawName = rawName,
                            localName = normalizeTagName(rawName),
                            attributes = attrs,
                        )
                        if (stack.isNotEmpty()) {
                            stack.last().children.add(node)
                        } else if (root == null) {
                            root = node
                        }
                        stack.addLast(node)
                    }

                    XmlPullParser.TEXT, XmlPullParser.CDSECT -> {
                        val text = parser.text
                        if (!text.isNullOrEmpty() && stack.isNotEmpty()) {
                            stack.last().textBuilder.append(text)
                        }
                    }

                    XmlPullParser.END_TAG -> {
                        if (stack.isNotEmpty()) {
                            stack.removeLast()
                        }
                    }
                }
                eventType = parser.next()
            }
            root?.toImmutable()
        } catch (e: XmlPullParserException) {
            throw LoeweXmlParseException("XML-Parsing fehlgeschlagen: ${e.message}", e)
        } catch (e: Exception) {
            throw LoeweXmlParseException("Unerwarteter Fehler beim XML-Parsing: ${e.message}", e)
        }
    }

    private fun createPullParser(): XmlPullParser {
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = false
        return factory.newPullParser()
    }

    private class MutableXmlNode(
        val rawName: String,
        val localName: String,
        val attributes: Map<String, String>,
        val textBuilder: StringBuilder = StringBuilder(),
        val children: MutableList<MutableXmlNode> = mutableListOf(),
    ) {
        fun toImmutable(): XmlNode = XmlNode(
            rawName = rawName,
            localName = localName,
            attributes = attributes,
            text = textBuilder.toString().trim(),
            children = children.map { it.toImmutable() },
        )
    }

    private val RESULT_TIMER_LIST_REGEX =
        Regex("<(/?)((?:[A-Za-z_][\\w.-]*:)?)Result\\s+TimerList(?=[\\s/>])", RegexOption.IGNORE_CASE)

    private val BARE_AMPERSAND_REGEX =
        Regex("&(?!amp;|lt;|gt;|quot;|apos;|#[0-9]+;|#x[0-9a-fA-F]+;)")

    private val XML_TAG_REGEX =
        Regex("<\\?.*?\\?>|<!--.*?-->|<!\\[CDATA\\[.*?]]>|<![^>]*>|<(/?)([A-Za-z_][\\w.:-]*)(?:\\s[^<>]*?)?/?>", RegexOption.DOT_MATCHES_ALL)
}

/**
 * Unveränderlicher, namespace- und case-insensitiver XML-Knoten (erzeugt via XmlPullParser).
 */
data class XmlNode(
    val rawName: String,
    val localName: String,
    val attributes: Map<String, String>,
    val text: String,
    val children: List<XmlNode>,
) {
    fun attr(vararg names: String): String? {
        for (name in names) {
            val normalized = LoeweXmlSupport.normalizeTagName(name)
            attributes[normalized]?.let { return it }
        }
        return null
    }

    fun child(vararg names: String): XmlNode? {
        val targets = names.mapTo(HashSet()) { LoeweXmlSupport.normalizeTagName(it) }
        return children.firstOrNull { it.localName in targets }
    }

    fun childrenNamed(vararg names: String): List<XmlNode> {
        val targets = names.mapTo(HashSet()) { LoeweXmlSupport.normalizeTagName(it) }
        return children.filter { it.localName in targets }
    }

    fun findFirstDescendant(vararg names: String): XmlNode? {
        val targets = names.mapTo(HashSet()) { LoeweXmlSupport.normalizeTagName(it) }
        val queue = ArrayDeque<XmlNode>()
        queue.addAll(children)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (current.localName in targets) return current
            queue.addAll(current.children)
        }
        return null
    }

    fun findAllDescendants(vararg names: String): List<XmlNode> {
        val targets = names.mapTo(HashSet()) { LoeweXmlSupport.normalizeTagName(it) }
        val result = mutableListOf<XmlNode>()
        val queue = ArrayDeque<XmlNode>()
        queue.addAll(children)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (current.localName in targets) {
                result.add(current)
            }
            queue.addAll(current.children)
        }
        return result
    }

    fun textOf(vararg names: String): String? {
        // Zuerst direkte Kinder prüfen, danach rekursiv suchen
        child(*names)?.let { if (it.text.isNotEmpty()) return it.text }
        return findFirstDescendant(*names)?.text?.takeIf { it.isNotEmpty() }
    }

    /**
     * Flacht alle Blatt-Knoten als (localName -> text) ab, z. B. für Diagnose-Felder.
     */
    fun flattenLeafFields(): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        fun walk(node: XmlNode) {
            if (node.children.isEmpty() && node.text.isNotEmpty()) {
                map.putIfAbsent(node.localName, node.text)
            } else {
                for (c in node.children) walk(c)
            }
        }
        for (c in children) walk(c)
        return map
    }
}
