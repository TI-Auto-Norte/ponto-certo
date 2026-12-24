package app.pontocerto.email

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

data class ParsedPunch(
    val dateTime: LocalDateTime,
    val nsr: String?,
    /** true quando o horário veio da data de recebimento do e-mail, e não do conteúdo. */
    val fromReceivedTime: Boolean,
)

/**
 * Extrai data/hora da marcação de um comprovante de ponto (TOTVS Clock In / Carol e similares).
 *
 * O formato exato do e-mail pode variar entre empresas, por isso o parser é tolerante:
 * procura "dd/MM/aaaa ... HH:mm", "HH:mm ... dd/MM/aaaa" e ISO "aaaa-MM-dd HH:mm",
 * prioriza trechos próximos de palavras como "marcação", "registro", "batida" e
 * penaliza datas de "emissão"/"envio". Se nada for encontrado, pode usar o horário
 * em que o e-mail chegou.
 */
object PunchEmailParser {

    private val dateThenTime = Regex(
        """(\d{1,2})[/.-](\d{1,2})[/.-](\d{2,4})\D{0,40}?(\d{1,2})\s?[:hH]\s?(\d{2})(?::(\d{2}))?"""
    )
    private val timeThenDate = Regex(
        """(\d{1,2}):(\d{2})(?::(\d{2}))?\D{0,40}?(\d{1,2})/(\d{1,2})/(\d{4})"""
    )
    private val iso = Regex("""(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})(?::(\d{2}))?""")
    private val timeOnly = Regex(
        """(?i)(hora|hor[áa]rio|marca[çc][ãa]o|registro|batida)\D{0,25}?(\d{1,2}):(\d{2})(?::(\d{2}))?"""
    )
    private val nsrRegex = Regex("""(?i)\bNSR\b\D{0,6}(\d{3,})""")

    private val positive = Regex("""(?i)marca[çc][ãa]o|registr|batida|ponto|hora|entrada|sa[íi]da""")
    private val negative = Regex("""(?i)emiss|emitid|gerad|envi|impress|validade""")

    /** Formato do TOTVS RH Clock-In (Carol): "NSR: 123456 ... DATA: 17/12/2026 HORA: 19:58". */
    private val clockIn = Regex(
        """(?i)DATA\s*:?\s*(\d{1,2})\s*/\s*(\d{1,2})\s*/\s*(\d{4})\D{0,40}?HORA\s*:?\s*(\d{1,2})\s*[:hH]\s*(\d{2})(?:\s*:\s*(\d{2}))?"""
    )

    /** Início de cada comprovante dentro do e-mail. */
    private val blockStart = Regex("""(?i)COMPROVANTE\s+DE\s+REGISTRO""")

    /**
     * Extrai todas as batidas do e-mail. Um e-mail da Carol pode trazer mais de um
     * comprovante; cada bloco "DATA/HORA" vira uma batida, com o NSR do próprio bloco.
     * Se o formato Clock-In não for encontrado, usa o leitor genérico ([parse]).
     */
    fun parseAll(
        subject: String,
        bodies: List<String>,
        received: LocalDateTime?,
        allowReceivedFallback: Boolean,
    ): List<ParsedPunch> {
        val text = (listOf(subject) + bodies).joinToString("\n") { normalize(it) }

        // 1) Cada comprovante começa com "COMPROVANTE DE REGISTRO DE PONTO": lê bloco a bloco,
        //    com o NSR e o horário do próprio bloco. Mais robusto quando um bloco vem
        //    formatado diferente dos outros (e-mails com vários comprovantes).
        val starts = blockStart.findAll(text).map { it.range.first }.toList()
        if (starts.isNotEmpty()) {
            val fromBlocks = starts.mapIndexedNotNull { i, start ->
                val block = text.substring(start, starts.getOrNull(i + 1) ?: text.length)
                parseBlock(block)
            }
            if (fromBlocks.isNotEmpty()) return fromBlocks.distinctBy { it.nsr ?: it.dateTime.toString() }
        }

        // 2) Sem cabeçalho de comprovante: pares "DATA: ... HORA: ..." soltos no texto.
        val matches = clockIn.findAll(text).toList()
        if (matches.isNotEmpty()) {
            val nsrs = nsrRegex.findAll(text).toList()
            var prevEnd = 0
            return matches.mapNotNull { m ->
                val g = m.groupValues
                val dt = build(g[3], g[2], g[1], g[4], g[5], g[6])
                val nsr = nsrs.lastOrNull { it.range.first in prevEnd until m.range.first }?.groupValues?.get(1)
                prevEnd = m.range.last
                dt?.let { ParsedPunch(it, nsr, fromReceivedTime = false) }
            }.distinctBy { it.nsr ?: it.dateTime.toString() }
        }
        return listOfNotNull(parse(subject, bodies, received, allowReceivedFallback))
    }

    /** Um bloco de comprovante: "DATA: dd/mm/aaaa HORA: hh:mm", ou qualquer data seguida de hora. */
    private fun parseBlock(block: String): ParsedPunch? {
        val nsr = nsrRegex.find(block)?.groupValues?.get(1)
        clockIn.find(block)?.let { m ->
            val g = m.groupValues
            build(g[3], g[2], g[1], g[4], g[5], g[6])?.let { return ParsedPunch(it, nsr, fromReceivedTime = false) }
        }
        dateThenTime.findAll(block).forEach { m ->
            val g = m.groupValues
            build(g[3], g[2], g[1], g[4], g[5], g[6])?.let { return ParsedPunch(it, nsr, fromReceivedTime = false) }
        }
        return null
    }

    /** Quantos comprovantes o texto parece ter (para o diagnóstico). */
    fun countBlocks(subject: String, bodies: List<String>): Int {
        val text = (listOf(subject) + bodies).joinToString("\n") { normalize(it) }
        return blockStart.findAll(text).count()
    }

    /** Trechos dos comprovantes que não puderam ser lidos (para o diagnóstico). */
    fun unreadableBlocks(subject: String, bodies: List<String>): List<String> {
        val text = (listOf(subject) + bodies).joinToString("\n") { normalize(it) }
        val starts = blockStart.findAll(text).map { it.range.first }.toList()
        return starts.mapIndexedNotNull { i, start ->
            val block = text.substring(start, starts.getOrNull(i + 1) ?: text.length)
            if (parseBlock(block) == null) block.take(400) else null
        }
    }

    private data class Candidate(val dt: LocalDateTime, val start: Int, var score: Int = 0)

    fun parse(
        subject: String,
        bodies: List<String>,
        received: LocalDateTime?,
        allowReceivedFallback: Boolean,
    ): ParsedPunch? {
        val text = (listOf(subject) + bodies).joinToString("\n") { normalize(it) }
        val nsr = nsrRegex.find(text)?.groupValues?.get(1)

        val candidates = mutableListOf<Candidate>()
        dateThenTime.findAll(text).forEach { m ->
            val g = m.groupValues
            build(g[3], g[2], g[1], g[4], g[5], g[6])?.let { candidates += Candidate(it, m.range.first) }
        }
        timeThenDate.findAll(text).forEach { m ->
            val g = m.groupValues
            build(g[6], g[5], g[4], g[1], g[2], g[3])?.let { candidates += Candidate(it, m.range.first) }
        }
        iso.findAll(text).forEach { m ->
            val g = m.groupValues
            build(g[1], g[2], g[3], g[4], g[5], g[6])?.let { candidates += Candidate(it, m.range.first) }
        }

        if (candidates.isNotEmpty()) {
            candidates.forEach { c ->
                val ctx = text.substring((c.start - 60).coerceAtLeast(0), c.start)
                if (positive.containsMatchIn(ctx)) c.score += 2
                if (negative.containsMatchIn(ctx)) c.score -= 3
                // Data muito distante do recebimento é suspeita (ex.: data de admissão).
                if (received != null) {
                    val days = kotlin.math.abs(java.time.Duration.between(c.dt, received).toDays())
                    if (days > 3) c.score -= 4
                }
            }
            val best = candidates.sortedWith(compareByDescending<Candidate> { it.score }.thenBy { it.start }).first()
            if (best.score > -4) return ParsedPunch(best.dt, nsr, fromReceivedTime = false)
        }

        // Só a hora, com a data do recebimento.
        if (received != null) {
            timeOnly.find(text)?.let { m ->
                val g = m.groupValues
                val t = time(g[2], g[3], g[4])
                if (t != null) return ParsedPunch(received.toLocalDate().atTime(t), nsr, false)
            }
            if (allowReceivedFallback) {
                return ParsedPunch(received.withSecond(0).withNano(0), nsr, fromReceivedTime = true)
            }
        }
        return null
    }

    private fun build(y: String, mo: String, d: String, h: String, mi: String, s: String?): LocalDateTime? {
        val year = y.toIntOrNull()?.let { if (it < 100) 2000 + it else it } ?: return null
        val date = runCatching { LocalDate.of(year, mo.toInt(), d.toInt()) }.getOrNull() ?: return null
        val t = time(h, mi, s) ?: return null
        return date.atTime(t)
    }

    private fun time(h: String, mi: String, s: String?): LocalTime? = runCatching {
        LocalTime.of(h.toInt(), mi.toInt(), s?.takeIf { it.isNotEmpty() }?.toInt() ?: 0)
    }.getOrNull()

    /** Remove HTML, entidades e espaços repetidos. */
    fun normalize(raw: String): String {
        var s = raw
        // Quoted-printable que chegou sem decodificar ("=3D", quebras "=" no fim da linha).
        if (s.contains("=3D", ignoreCase = true) && Regex("=\r?\n").containsMatchIn(s)) {
            s = s.replace(Regex("=\r?\n"), "")
                .replace(Regex("=([0-9A-Fa-f]{2})")) { m -> m.groupValues[1].toInt(16).toChar().toString() }
        }
        if (s.contains('<') && s.contains('>')) {
            s = s.replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ")
                .replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</tr>|</td>|</li>"), "\n")
                .replace(Regex("<[^>]+>"), " ")
        }
        s = s.replace(Regex("[\\u200B-\\u200D\\u2060\\uFEFF\\u00AD]"), "")
            .replace(Regex("[\\u2000-\\u200A\\u202F\\u205F\\u3000]"), " ")
            .replace(Regex("(?i)&#x([0-9a-f]+);")) { m -> m.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: "" }
        // Espaços com nome (a Carol usa "&emsp;" entre a data e a hora).
        s = s.replace(Regex("(?i)&(emsp|ensp|thinsp|nbsp|emsp13|emsp14|numsp|puncsp|hairsp|MediumSpace);"), " ")
        s = s.replace("&nbsp;", " ").replace("&amp;", "&").replace("&#58;", ":")
            .replace("&aacute;", "á").replace("&atilde;", "ã").replace("&ccedil;", "ç")
            .replace("&eacute;", "é").replace("&iacute;", "í").replace("&oacute;", "ó")
            .replace(Regex("&#(\\d+);")) { m -> m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: "" }
        return s.replace(Regex("[ \\t\\u00A0]+"), " ").replace(Regex("\\n\\s*\\n+"), "\n").trim()
    }
}
