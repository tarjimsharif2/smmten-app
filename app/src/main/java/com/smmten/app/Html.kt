package com.smmten.app

/** Small regex-based HTML helpers for panel pages (no Jsoup dependency). */
object Html {
    fun decode(s: String): String {
        var out = s
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&apos;", "'")
            .replace("&rsquo;", "'")
            .replace("&ldquo;", "\"")
            .replace("&rdquo;", "\"")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&hellip;", "…")
            .replace("&copy;", "©")
        out = Regex("&#(\\d+);").replace(out) {
            it.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: ""
        }
        out = Regex("&#x([0-9a-fA-F]+);").replace(out) {
            it.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: ""
        }
        return out
    }

    /** Visible text of an HTML fragment, whitespace collapsed per line. */
    fun text(html: String): String {
        var s = html
            .replace(Regex("(?is)<script.*?</script>"), " ")
            .replace(Regex("(?is)<style.*?</style>"), " ")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(p|div|li|tr|h[1-6])>"), "\n")
            .replace(Regex("<[^>]+>"), " ")
        s = decode(s)
        return s.lines().map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }.joinToString("\n")
    }

    fun oneLine(html: String): String =
        text(html).replace("\n", " ").replace(Regex("\\s+"), " ").trim()

    /** CSRF token from a Laravel page (hidden _token, meta, or window var). */
    fun csrf(html: String): String {
        Regex("""name="_token"\s+value="([^"]+)"""").find(html)?.let { return it.groupValues[1] }
        Regex("""value="([^"]+)"\s+name="_token"""").find(html)?.let { return it.groupValues[1] }
        Regex("""name="csrf-token"\s+content="([^"]+)"""").find(html)?.let { return it.groupValues[1] }
        Regex("""csrfToken\s*[:=]\s*["']([^"']+)["']""").find(html)?.let { return it.groupValues[1] }
        return ""
    }

    data class Option(val value: String, val label: String, val attrs: String)

    /** Options of the <select> whose id or name matches [key]. */
    fun selectOptions(html: String, key: String): List<Option> {
        val select = Regex(
            """(?is)<select[^>]*(?:id|name)="$key"[^>]*>(.*?)</select>"""
        ).find(html)?.groupValues?.get(1) ?: return emptyList()
        return optionsIn(select)
    }

    fun optionsIn(fragment: String): List<Option> =
        Regex("""(?is)<option([^>]*)>(.*?)</option>""").findAll(fragment).map { m ->
            val attrs = m.groupValues[1]
            val value = Regex("""value="([^"]*)"""").find(attrs)?.groupValues?.get(1) ?: ""
            Option(value, oneLine(m.groupValues[2]), attrs)
        }.toList()

    /** value="" of an input by id or name. */
    fun inputValue(html: String, key: String): String {
        val tag = Regex("""(?is)<input[^>]*(?:id|name)="$key"[^>]*>""").find(html)?.value ?: return ""
        return decode(Regex("""value="([^"]*)"""").find(tag)?.groupValues?.get(1) ?: "")
    }

    /** All tables as rows of cell texts (header row included when present). */
    fun tables(html: String): List<List<List<String>>> {
        val clean = html
            .replace(Regex("(?is)<script.*?</script>"), " ")
            .replace(Regex("(?is)<style.*?</style>"), " ")
        return Regex("""(?is)<table[^>]*>(.*?)</table>""").findAll(clean).map { t ->
            Regex("""(?is)<tr[^>]*>(.*?)</tr>""").findAll(t.groupValues[1]).map { r ->
                Regex("""(?is)<t[dh][^>]*>(.*?)</t[dh]>""").findAll(r.groupValues[1])
                    .map { c -> oneLine(c.groupValues[1]) }.toList()
            }.filter { it.isNotEmpty() }.toList()
        }.filter { it.isNotEmpty() }.toList()
    }

    /** First table whose header row contains [headerHint] (case-insensitive). */
    fun tableWith(html: String, headerHint: String): List<List<String>> =
        tables(html).firstOrNull { rows ->
            rows.firstOrNull()?.any { it.contains(headerHint, true) } == true
        } ?: emptyList()

    /** Links: href -> visible text. */
    fun links(html: String): List<Pair<String, String>> =
        Regex("""(?is)<a[^>]+href="([^"]+)"[^>]*>(.*?)</a>""").findAll(html)
            .map { decode(it.groupValues[1]) to oneLine(it.groupValues[2]) }
            .filter { it.second.isNotEmpty() }.toList()

    /** Flash/alert messages Laravel renders after form posts. */
    fun flash(html: String): String {
        val patterns = listOf(
            Regex("""(?is)class="[^"]*alert[^"]*"[^>]*>(.*?)</div>"""),
            Regex("""(?is)class="[^"]*(?:toast|swal|success-message|error-message)[^"]*"[^>]*>(.*?)</div>"""),
            Regex("""(?is)Swal\.fire\(\{[^}]*?(?:title|text)\s*:\s*['"]([^'"]+)['"]"""),
            Regex("""(?is)toastr\.(?:success|error|warning)\(\s*['"]([^'"]+)['"]""")
        )
        for (p in patterns) {
            val m = p.find(html) ?: continue
            val t = oneLine(m.groupValues[1])
            if (t.length in 3..300) return t
        }
        // Validation error list
        val errs = Regex("""(?is)class="[^"]*(?:invalid-feedback|text-danger|error)[^"]*"[^>]*>(.*?)</(?:div|span|li)>""")
            .findAll(html).map { oneLine(it.groupValues[1]) }
            .filter { it.length in 3..200 }.distinct().take(3).toList()
        return errs.joinToString("\n")
    }

    fun attr(tag: String, name: String): String =
        decode(Regex("""$name="([^"]*)"""").find(tag)?.groupValues?.get(1) ?: "")

    /** Body content between <body> tags, header/footer chrome trimmed by caller. */
    fun body(html: String): String =
        Regex("""(?is)<body[^>]*>(.*)</body>""").find(html)?.groupValues?.get(1) ?: html
}
