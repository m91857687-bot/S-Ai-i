package com.sai.app.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight

private data class CountryFlagEntry(
    val name: String,
    val flag: String,
    val isArabic: Boolean
)

private val COUNTRY_FLAG_ENTRIES: List<CountryFlagEntry> = listOf(
    // Longer multi-word names first so they match before shorter substrings
    CountryFlagEntry("المملكة العربية السعودية", "🇸🇦", true),
    CountryFlagEntry("الإمارات العربية المتحدة", "🇦🇪", true),
    CountryFlagEntry("الامارات العربية المتحدة", "🇦🇪", true),
    CountryFlagEntry("الولايات المتحدة الأمريكية", "🇺🇸", true),
    CountryFlagEntry("الولايات المتحدة الامريكية", "🇺🇸", true),
    CountryFlagEntry("الولايات المتحدة", "🇺🇸", true),
    CountryFlagEntry("المملكة المتحدة", "🇬🇧", true),
    CountryFlagEntry("سلطنة عمان", "🇴🇲", true),
    CountryFlagEntry("سلطنة عُمان", "🇴🇲", true),
    CountryFlagEntry("كوريا الجنوبية", "🇰🇷", true),
    CountryFlagEntry("جزر القمر", "🇰🇲", true),
    CountryFlagEntry("السعودية", "🇸🇦", true),
    CountryFlagEntry("السعوديه", "🇸🇦", true),
    CountryFlagEntry("الإمارات", "🇦🇪", true),
    CountryFlagEntry("الامارات", "🇦🇪", true),
    CountryFlagEntry("الكويت", "🇰🇼", true),
    CountryFlagEntry("قطر", "🇶🇦", true),
    CountryFlagEntry("البحرين", "🇧🇭", true),
    CountryFlagEntry("عُمان", "🇴🇲", true),
    CountryFlagEntry("اليمن", "🇾🇪", true),
    CountryFlagEntry("مصر", "🇪🇬", true),
    CountryFlagEntry("الأردن", "🇯🇴", true),
    CountryFlagEntry("الاردن", "🇯🇴", true),
    CountryFlagEntry("العراق", "🇮🇶", true),
    CountryFlagEntry("سوريا", "🇸🇾", true),
    CountryFlagEntry("لبنان", "🇱🇧", true),
    CountryFlagEntry("فلسطين", "🇵🇸", true),
    CountryFlagEntry("السودان", "🇸🇩", true),
    CountryFlagEntry("ليبيا", "🇱🇾", true),
    CountryFlagEntry("تونس", "🇹🇳", true),
    CountryFlagEntry("الجزائر", "🇩🇿", true),
    CountryFlagEntry("المغرب", "🇲🇦", true),
    CountryFlagEntry("موريتانيا", "🇲🇷", true),
    CountryFlagEntry("الصومال", "🇸🇴", true),
    CountryFlagEntry("جيبوتي", "🇩🇯", true),
    CountryFlagEntry("تركيا", "🇹🇷", true),
    CountryFlagEntry("أمريكا", "🇺🇸", true),
    CountryFlagEntry("امريكا", "🇺🇸", true),
    CountryFlagEntry("بريطانيا", "🇬🇧", true),
    CountryFlagEntry("فرنسا", "🇫🇷", true),
    CountryFlagEntry("ألمانيا", "🇩🇪", true),
    CountryFlagEntry("المانيا", "🇩🇪", true),
    CountryFlagEntry("إيطاليا", "🇮🇹", true),
    CountryFlagEntry("ايطاليا", "🇮🇹", true),
    CountryFlagEntry("إسبانيا", "🇪🇸", true),
    CountryFlagEntry("اسبانيا", "🇪🇸", true),
    CountryFlagEntry("البرتغال", "🇵🇹", true),
    CountryFlagEntry("روسيا", "🇷🇺", true),
    CountryFlagEntry("الصين", "🇨🇳", true),
    CountryFlagEntry("اليابان", "🇯🇵", true),
    CountryFlagEntry("الهند", "🇮🇳", true),
    CountryFlagEntry("باكستان", "🇵🇰", true),
    CountryFlagEntry("إندونيسيا", "🇮🇩", true),
    CountryFlagEntry("اندونيسيا", "🇮🇩", true),
    CountryFlagEntry("ماليزيا", "🇲🇾", true),
    CountryFlagEntry("كندا", "🇨🇦", true),
    CountryFlagEntry("أستراليا", "🇦🇺", true),
    CountryFlagEntry("استراليا", "🇦🇺", true),
    CountryFlagEntry("البرازيل", "🇧🇷", true),
    CountryFlagEntry("الأرجنتين", "🇦🇷", true),
    CountryFlagEntry("سويسرا", "🇨🇭", true),
    CountryFlagEntry("هولندا", "🇳🇱", true),
    CountryFlagEntry("السويد", "🇸🇪", true),
    CountryFlagEntry("النرويج", "🇳🇴", true),
    CountryFlagEntry("اليونان", "🇬🇷", true),
    CountryFlagEntry("إيران", "🇮🇷", true),
    // English country names
    CountryFlagEntry("United Arab Emirates", "🇦🇪", false),
    CountryFlagEntry("United States", "🇺🇸", false),
    CountryFlagEntry("United Kingdom", "🇬🇧", false),
    CountryFlagEntry("Saudi Arabia", "🇸🇦", false),
    CountryFlagEntry("South Korea", "🇰🇷", false),
    CountryFlagEntry("UAE", "🇦🇪", false),
    CountryFlagEntry("USA", "🇺🇸", false),
    CountryFlagEntry("Egypt", "🇪🇬", false),
    CountryFlagEntry("Yemen", "🇾🇪", false),
    CountryFlagEntry("Qatar", "🇶🇦", false),
    CountryFlagEntry("Kuwait", "🇰🇼", false),
    CountryFlagEntry("Bahrain", "🇧🇭", false),
    CountryFlagEntry("Oman", "🇴🇲", false),
    CountryFlagEntry("Jordan", "🇯🇴", false),
    CountryFlagEntry("Iraq", "🇮🇶", false),
    CountryFlagEntry("Syria", "🇸🇾", false),
    CountryFlagEntry("Lebanon", "🇱🇧", false),
    CountryFlagEntry("Palestine", "🇵🇸", false),
    CountryFlagEntry("Sudan", "🇸🇩", false),
    CountryFlagEntry("Libya", "🇱🇾", false),
    CountryFlagEntry("Tunisia", "🇹🇳", false),
    CountryFlagEntry("Algeria", "🇩🇿", false),
    CountryFlagEntry("Morocco", "🇲🇦", false),
    CountryFlagEntry("Turkey", "🇹🇷", false),
    CountryFlagEntry("France", "🇫🇷", false),
    CountryFlagEntry("Germany", "🇩🇪", false),
    CountryFlagEntry("Italy", "🇮🇹", false),
    CountryFlagEntry("Spain", "🇪🇸", false),
    CountryFlagEntry("Portugal", "🇵🇹", false),
    CountryFlagEntry("Russia", "🇷🇺", false),
    CountryFlagEntry("China", "🇨🇳", false),
    CountryFlagEntry("Japan", "🇯🇵", false),
    CountryFlagEntry("India", "🇮🇳", false),
    CountryFlagEntry("Pakistan", "🇵🇰", false),
    CountryFlagEntry("Indonesia", "🇮🇩", false),
    CountryFlagEntry("Malaysia", "🇲🇾", false),
    CountryFlagEntry("Canada", "🇨🇦", false),
    CountryFlagEntry("Australia", "🇦🇺", false),
    CountryFlagEntry("Brazil", "🇧🇷", false)
)

private val PROTECTED_SEGMENTS_REGEX = Regex("(`[^`]+`|https?://[^\\s)\\]]+)")

internal fun enrichCountryFlags(raw: String): String {
    if (raw.isBlank()) return raw
    val parts = PROTECTED_SEGMENTS_REGEX.split(raw)
    val matches = PROTECTED_SEGMENTS_REGEX.findAll(raw).map { it.value }.toList()
    val builder = StringBuilder(raw.length + 16)
    parts.forEachIndexed { idx, segment ->
        builder.append(enrichPlainSegmentWithFlags(segment))
        if (idx < matches.size) builder.append(matches[idx])
    }
    return builder.toString()
}

private fun enrichPlainSegmentWithFlags(segment: String): String {
    var result = segment
    for (entry in COUNTRY_FLAG_ENTRIES) {
        if (!result.contains(entry.name, ignoreCase = !entry.isArabic)) continue
        val pattern = if (entry.isArabic) {
            Regex("(?<![\\p{L}\\p{N}_])([وفبكل])?(${Regex.escape(entry.name)})(?![\\p{L}\\p{N}_])")
        } else {
            Regex("\\b(${Regex.escape(entry.name)})\\b", RegexOption.IGNORE_CASE)
        }
        result = pattern.replace(result) { match ->
            val before = result.substring((match.range.first - 6).coerceAtLeast(0), match.range.first)
            val after = result.substring(match.range.last + 1, (match.range.last + 7).coerceAtMost(result.length))
            if (before.contains(entry.flag) || after.contains(entry.flag)) {
                match.value
            } else {
                "${match.value} ${entry.flag}"
            }
        }
    }
    return result
}

private val CODE_KEYWORDS = setOf(
    "fun", "val", "var", "class", "interface", "object", "enum", "sealed", "data", "return",
    "if", "else", "when", "for", "while", "do", "try", "catch", "finally", "throw",
    "import", "package", "private", "public", "internal", "protected", "override", "suspend",
    "async", "await", "function", "const", "let", "export", "default", "from", "switch", "case",
    "def", "lambda", "with", "as", "pass", "yield", "True", "False", "None", "null", "true", "false",
    "SELECT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE", "CREATE", "TABLE",
    "select", "from", "where", "insert", "into", "values", "update", "set", "delete", "create", "table",
    "int", "long", "double", "float", "boolean", "void", "new", "static", "final", "this", "super",
    "struct", "impl", "fn", "pub", "mut", "match", "use", "mod"
)

private val CODE_BASE_COLOR = Color(0xFFE6EDF3)
private val CODE_KEYWORD_COLOR = Color(0xFFFF7B72)
private val CODE_TYPE_COLOR = Color(0xFFFFA657)
private val CODE_STRING_COLOR = Color(0xFFA5D6FF)
private val CODE_NUMBER_COLOR = Color(0xFF79C0FF)
private val CODE_COMMENT_COLOR = Color(0xFF8B949E)
private val CODE_ANNOTATION_COLOR = Color(0xFFD2A8FF)

internal fun highlightCodeSyntax(code: String, language: String): AnnotatedString {
    val lang = language.lowercase().trim()
    val hashCommentLang = lang in setOf("python", "py", "bash", "sh", "yaml", "yml", "ruby", "rb", "toml", "")
    return buildAnnotatedString {
        var i = 0
        val n = code.length
        while (i < n) {
            val ch = code[i]
            // Line comment // or #
            if ((ch == '/' && i + 1 < n && code[i + 1] == '/') ||
                (ch == '#' && hashCommentLang && (i == 0 || code[i - 1].isWhitespace() || code[i - 1] == ';'))
            ) {
                val end = code.indexOf('\n', i).let { if (it < 0) n else it }
                pushStyle(SpanStyle(color = CODE_COMMENT_COLOR, fontStyle = FontStyle.Italic))
                append(code.substring(i, end))
                pop()
                i = end
                continue
            }
            // Block comment /* ... */
            if (ch == '/' && i + 1 < n && code[i + 1] == '*') {
                val end = code.indexOf("*/", i + 2).let { if (it < 0) n else it + 2 }
                pushStyle(SpanStyle(color = CODE_COMMENT_COLOR, fontStyle = FontStyle.Italic))
                append(code.substring(i, end))
                pop()
                i = end
                continue
            }
            // Strings "..." or '...' or `...`
            if (ch == '"' || ch == '\'' || ch == '`') {
                var j = i + 1
                while (j < n) {
                    if (code[j] == '\\' && j + 1 < n) {
                        j += 2
                        continue
                    }
                    if (code[j] == ch) {
                        j++
                        break
                    }
                    if (code[j] == '\n' && ch != '`') break
                    j++
                }
                pushStyle(SpanStyle(color = CODE_STRING_COLOR))
                append(code.substring(i, j))
                pop()
                i = j
                continue
            }
            // Annotations @Composable, @Serializable
            if (ch == '@' && i + 1 < n && code[i + 1].isLetter()) {
                var j = i + 1
                while (j < n && (code[j].isLetterOrDigit() || code[j] == '_')) j++
                pushStyle(SpanStyle(color = CODE_ANNOTATION_COLOR))
                append(code.substring(i, j))
                pop()
                i = j
                continue
            }
            // Numbers
            if (ch.isDigit() && (i == 0 || !code[i - 1].isLetterOrDigit())) {
                var j = i
                while (j < n && (code[j].isLetterOrDigit() || code[j] == '.' || code[j] == '_')) j++
                pushStyle(SpanStyle(color = CODE_NUMBER_COLOR))
                append(code.substring(i, j))
                pop()
                i = j
                continue
            }
            // Identifiers (keywords / types)
            if (ch.isLetter() || ch == '_') {
                var j = i + 1
                while (j < n && (code[j].isLetterOrDigit() || code[j] == '_')) j++
                val word = code.substring(i, j)
                when {
                    word in CODE_KEYWORDS -> {
                        pushStyle(SpanStyle(color = CODE_KEYWORD_COLOR, fontWeight = FontWeight.SemiBold))
                        append(word)
                        pop()
                    }
                    word.first().isUpperCase() && word.length > 1 -> {
                        pushStyle(SpanStyle(color = CODE_TYPE_COLOR))
                        append(word)
                        pop()
                    }
                    else -> {
                        pushStyle(SpanStyle(color = CODE_BASE_COLOR))
                        append(word)
                        pop()
                    }
                }
                i = j
                continue
            }
            pushStyle(SpanStyle(color = CODE_BASE_COLOR))
            append(ch)
            pop()
            i++
        }
    }
}

internal fun formatTableAsCsv(headers: List<String>, rows: List<List<String>>): String {
    fun escapeCell(value: String): String {
        val clean = value.replace("**", "")
        return if (clean.contains(',') || clean.contains('"') || clean.contains('\n')) {
            "\"${clean.replace("\"", "\"\"")}\""
        } else {
            clean
        }
    }
    val allRows = buildList {
        if (headers.isNotEmpty()) add(headers)
        addAll(rows)
    }
    return allRows.joinToString("\n") { row -> row.joinToString(",") { escapeCell(it) } }
}
