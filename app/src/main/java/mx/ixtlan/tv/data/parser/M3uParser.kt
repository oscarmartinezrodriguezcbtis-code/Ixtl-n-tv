package mx.ixtlan.tv.data.parser

import java.io.BufferedReader
import java.io.StringReader

data class M3uEntry(
    val name: String,
    val url: String,
    val tvgId: String?,
    val tvgName: String?,
    val logo: String?,
    val group: String?,
    val headers: Map<String, String>,
)

/**
 * Parser M3U / M3U8 (formato IPTV extendido) en streaming, línea por línea,
 * para soportar listas de decenas de miles de canales sin cargar todo en memoria.
 *
 * Soporta:
 *  - #EXTINF:-1 tvg-id="" tvg-name="" tvg-logo="" group-title="",Nombre
 *  - #EXTGRP:Grupo
 *  - #EXTVLCOPT:http-user-agent=... / http-referrer=... / http-origin=...
 *  - URL con sufijo Kodi: http://host/stream.m3u8|User-Agent=xxx&Referer=yyy
 */
object M3uParser {

    private val attrRegex = Regex("""([A-Za-z0-9_\-]+)\s*=\s*"([^"]*)"""")

    fun parse(text: String): List<M3uEntry> = BufferedReader(StringReader(text)).use { parse(it) }

    fun parse(reader: BufferedReader): List<M3uEntry> {
        val out = ArrayList<M3uEntry>(1024)
        var pendingInfo: String? = null
        var pendingGroup: String? = null
        val pendingHeaders = LinkedHashMap<String, String>()

        reader.lineSequence().forEach { raw ->
            val line = raw.trim().removePrefix("﻿")
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXTM3U", ignoreCase = true) -> Unit
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    pendingInfo = line
                    pendingGroup = null
                    pendingHeaders.clear()
                }
                line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                    pendingGroup = line.substringAfter(':').trim().ifBlank { null }
                }
                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val opt = line.substringAfter(':')
                    val key = opt.substringBefore('=').trim().lowercase()
                    val value = opt.substringAfter('=', "").trim()
                    if (value.isNotEmpty()) when (key) {
                        "http-user-agent" -> pendingHeaders["User-Agent"] = value
                        "http-referrer", "http-referer" -> pendingHeaders["Referer"] = value
                        "http-origin" -> pendingHeaders["Origin"] = value
                    }
                }
                line.startsWith("#") -> Unit
                else -> {
                    out += buildEntry(pendingInfo, pendingGroup, pendingHeaders, line)
                    pendingInfo = null
                    pendingGroup = null
                    pendingHeaders.clear()
                }
            }
        }
        return out
    }

    private fun buildEntry(
        info: String?,
        extGroup: String?,
        vlcHeaders: Map<String, String>,
        urlLine: String,
    ): M3uEntry {
        // URL con headers estilo Kodi "url|User-Agent=..&Referer=.."
        val headers = LinkedHashMap(vlcHeaders)
        val url: String
        if ('|' in urlLine) {
            url = urlLine.substringBefore('|').trim()
            urlLine.substringAfter('|').split('&').forEach { pair ->
                val k = pair.substringBefore('=').trim()
                val v = java.net.URLDecoder.decode(pair.substringAfter('=', ""), "UTF-8").trim()
                if (k.isNotEmpty() && v.isNotEmpty()) {
                    when (k.lowercase()) {
                        "user-agent" -> headers["User-Agent"] = v
                        "referer", "referrer" -> headers["Referer"] = v
                        "origin" -> headers["Origin"] = v
                        else -> headers[k] = v
                    }
                }
            }
        } else {
            url = urlLine
        }

        var attrs: Map<String, String> = emptyMap()
        var title = ""
        if (info != null) {
            val (attrPart, titlePart) = splitInfo(info)
            attrs = attrRegex.findAll(attrPart).associate { it.groupValues[1].lowercase() to it.groupValues[2].trim() }
            title = titlePart
        }

        val tvgName = attrs["tvg-name"]?.ifBlank { null }
        val name = title.ifBlank { tvgName ?: url.substringAfterLast('/').substringBefore('?') }

        return M3uEntry(
            name = name,
            url = url,
            tvgId = attrs["tvg-id"]?.ifBlank { null },
            tvgName = tvgName,
            logo = (attrs["tvg-logo"] ?: attrs["logo"])?.ifBlank { null },
            group = (attrs["group-title"]?.ifBlank { null }) ?: extGroup,
            headers = headers,
        )
    }

    /** Separa atributos y título buscando la primera coma fuera de comillas. */
    private fun splitInfo(info: String): Pair<String, String> {
        val body = info.substringAfter(':', "")
        var inQuotes = false
        for (i in body.indices) {
            when (body[i]) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) return body.substring(0, i) to body.substring(i + 1).trim()
            }
        }
        return body to ""
    }
}
