package com.secure.codereviewer.ui.screens.documentation

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.ClickableText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.secure.codereviewer.ui.theme.CppThemePrimary
import com.secure.codereviewer.ui.theme.CppThemeTextPrimary

/** Annotation tag used to carry the callee name from the rendered code back to the click handler. */
const val CALL_TAG = "function_call"

/**
 * Turn plain code into an [AnnotatedString] whose function calls are tappable.
 *
 * This is deliberately a pure function: the tricky part is deciding which
 * occurrences are real calls, and that decision is unit-testable without a
 * device or a Compose test rule.
 *
 * Two rules keep the number of false links low:
 *  1. A name only counts when it is followed by `(` — so Doxygen prose like
 *     "Function: calculateTotal" is left alone.
 *  2. Matches inside comments, string literals and raw strings are discarded
 *     using [codeMask]. The backend *adds* a lot of comments to the code we
 *     display, so skipping them matters here more than it would in normal code.
 *  3. The function's own definition is skipped too, so only the places where a
 *     function is *called* look tappable. Everything else in the block stays
 *     plain text.
 *
 * See `docs/CALLABLE_CODE.md` for the old behaviour and how to restore it.
 */
fun buildCallableCode(code: String, names: Set<String>): AnnotatedString {
    if (names.isEmpty()) return AnnotatedString(code)

    val pattern = Regex("\\b(" + names.joinToString("|") { Regex.escape(it) } + ")\\s*\\(")
    val mask = codeMask(code)
    val matches = pattern.findAll(code)
        .filter { match -> mask[match.range.first] }
        // Definition sites are not linked. To restore the old behaviour (where
        // the declaration was tappable too), delete the next line.
        .filterNot { match -> isDefinition(code, mask, match) }
        .toList()

    if (matches.isEmpty()) return AnnotatedString(code)

    return buildAnnotatedString {
        append(code)
        matches.forEach { match ->
            // Annotate only the identifier, not the following '('.
            val name = match.groupValues[1]
            val start = match.range.first
            val end = start + name.length
            addStringAnnotation(tag = CALL_TAG, annotation = name, start = start, end = end)
            addStyle(
                style = SpanStyle(
                    color = CppThemePrimary,
                    textDecoration = TextDecoration.Underline
                ),
                start = start,
                end = end
            )
        }
    }
}

/**
 * True when this `name(` occurrence is the function's own definition rather
 * than a call to it.
 *
 * No parser is involved: the check walks the argument list to its closing `)`
 * (ignoring parentheses inside comments and strings via [mask]), then looks at
 * the next real character. A definition is followed by `{`, possibly with
 * `const` / `noexcept` / `override` / `final` in between. A call is followed by
 * `;`, `)`, `,`, an operator, or nothing at all.
 *
 * Known gap: a bare prototype (`int add(int, int);`) still looks like a call.
 * Generated code in this app never prints prototypes, so it is not handled.
 */
private fun isDefinition(code: String, mask: BooleanArray, match: MatchResult): Boolean {
    var i = match.range.last + 1
    // The regex already consumed the opening `(`, so start at depth 1.
    var depth = 1

    while (i < code.length) {
        if (mask[i]) {
            when (code[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) {
                        i++
                        break
                    }
                }
            }
        }
        i++
    }
    if (depth != 0) return false

    while (i < code.length) {
        val c = code[i]
        if (c.isWhitespace() || !mask[i]) {
            i++
            continue
        }
        if (c == '{') return true
        if (c.isLetter() || c == '_') {
            val start = i
            while (i < code.length && (code[i].isLetterOrDigit() || code[i] == '_')) i++
            if (code.substring(start, i) !in DEFINITION_TAIL_WORDS) return false
            continue
        }
        return false
    }
    return false
}

/** Words that may sit between a definition's `)` and its opening `{`. */
private val DEFINITION_TAIL_WORDS = setOf("const", "noexcept", "override", "final")

/**
 * One flag per character: `true` where the character is real code, `false`
 * where it belongs to a comment or a string literal.
 *
 * This is a small scanner rather than a regex because C++ comments and strings
 * can nest in awkward ways (escaped quotes, `/* ... */` spanning lines, raw
 * strings). It is short, linear, and easier to reason about than a regex that
 * tries to do the same thing.
 */
private fun codeMask(code: String): BooleanArray {
    val mask = BooleanArray(code.length) { true }
    var i = 0

    while (i < code.length) {
        val c = code[i]

        // Raw string: R"( ... )" — ends at )" rather than at a lone quote.
        if (c == 'R' && i + 1 < code.length && code[i + 1] == '"') {
            mask[i] = false
            mask[i + 1] = false
            i += 2
            while (i < code.length) {
                mask[i] = false
                if (code[i] == ')' && i + 1 < code.length && code[i + 1] == '"') {
                    mask[i + 1] = false
                    i += 2
                    break
                }
                i++
            }
            continue
        }

        if (c == '/' && i + 1 < code.length) {
            when (code[i + 1]) {
                // Line comment: everything up to the newline.
                '/' -> {
                    while (i < code.length && code[i] != '\n') {
                        mask[i] = false
                        i++
                    }
                    continue
                }
                // Block comment: everything up to the first */.
                '*' -> {
                    mask[i] = false
                    mask[i + 1] = false
                    i += 2
                    while (i < code.length) {
                        mask[i] = false
                        if (code[i] == '*' && i + 1 < code.length && code[i + 1] == '/') {
                            mask[i + 1] = false
                            i += 2
                            break
                        }
                        i++
                    }
                    continue
                }
            }
        }

        // Ordinary string or character literal. The prefix (L, u8, ...) stays
        // as code; the quote and everything up to the matching quote does not.
        if (c == '"' || c == '\'') {
            val quote = c
            mask[i] = false
            i++
            while (i < code.length) {
                mask[i] = false
                if (code[i] == '\\') {
                    // Skip the escaped character so "\\\"" does not end a string early.
                    i++
                    if (i < code.length) {
                        mask[i] = false
                        i++
                    }
                    continue
                }
                if (code[i] == quote) {
                    i++
                    break
                }
                i++
            }
            continue
        }

        i++
    }

    return mask
}

/**
 * Read-only code block with tappable function calls.
 *
 * The visual style is identical to the plain `Text(monospace)` blocks used
 * elsewhere in the documentation screen. [ClickableText] is deprecated in
 * favour of link annotations, but it is still available on this project's
 * Compose 1.7.x BOM and is the simplest way to hit-test an offset within a
 * horizontally scrollable, monospace block.
 *
 * Use [names] = an empty set to render plain text with no links. History rows
 * and old server responses take that path, so they look exactly as before.
 */
@Composable
fun CallableCodeBlock(
    code: String,
    names: Set<String>,
    onCallClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val annotated = remember(code, names) { buildCallableCode(code, names) }

    ClickableText(
        text = annotated,
        modifier = modifier
            .padding(18.dp)
            .horizontalScroll(rememberScrollState()),
        style = TextStyle(
            fontFamily = FontFamily.Monospace,
            fontSize = 12.5.sp,
            lineHeight = 20.sp,
            color = CppThemeTextPrimary
        ),
        onClick = { offset ->
            annotated.getStringAnnotations(tag = CALL_TAG, start = offset, end = offset)
                .firstOrNull()
                ?.let { onCallClick(it.item) }
        }
    )
}
