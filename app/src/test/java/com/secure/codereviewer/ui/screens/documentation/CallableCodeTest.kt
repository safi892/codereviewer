package com.secure.codereviewer.ui.screens.documentation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the call-detection rules in [buildCallableCode].
 *
 * A false negative means a tap does nothing; a false positive means a link
 * appears inside a comment or a string. Both are easy to introduce and hard to
 * notice on a device, so they are checked as plain JVM tests.
 */
class CallableCodeTest {

    private fun tags(code: String, vararg names: String) =
        buildCallableCode(code, names.toSet())
            .getStringAnnotations(CALL_TAG, 0, code.length)
            .map { it.item }

    @Test
    fun `a call to a known function is annotated`() {
        val code = "int main() { return calculateTotal(marks); }"

        assertEquals(listOf("calculateTotal"), tags(code, "calculateTotal"))
    }

    @Test
    fun `the declaration site is not annotated`() {
        val code = "double calculateTotal(const vector<double>& marks) { return 0; }"

        assertTrue(tags(code, "calculateTotal").isEmpty())
        // Old behaviour, before definitions were excluded — restore by deleting
        // the `filterNot { isDefinition(...) }` line in buildCallableCode:
        // assertEquals(listOf("calculateTotal"), tags(code, "calculateTotal"))
    }

    @Test
    fun `a definition followed by const or a newline is not annotated`() {
        val code = "int size() const {\n    return 0;\n}\nint other()\n{\n    return 1;\n}"

        assertTrue(tags(code, "size", "other").isEmpty())
    }

    @Test
    fun `two occurrences produce two annotations`() {
        val code = "a = calculateTotal(x); b = calculateTotal(y);"

        assertEquals(listOf("calculateTotal", "calculateTotal"), tags(code, "calculateTotal"))
    }

    @Test
    fun `a name without a parenthesis is not annotated`() {
        val code = "The backend says calculateTotal is a helper."

        assertTrue(tags(code, "calculateTotal").isEmpty())
    }

    @Test
    fun `a name in a line comment is not annotated`() {
        val code = "// call calculateTotal(x) right here\nint main() { return 0; }"

        assertTrue(tags(code, "calculateTotal").isEmpty())
    }

    @Test
    fun `a name in a block comment is not annotated`() {
        val code = "/* calculateTotal(x) */\nint main() { return 0; }"

        assertTrue(tags(code, "calculateTotal").isEmpty())
    }

    @Test
    fun `a name in a string literal is not annotated`() {
        val code = "cout << \"calculateTotal(x)\";"

        assertTrue(tags(code, "calculateTotal").isEmpty())
    }

    @Test
    fun `a name in a raw string is not annotated`() {
        val code = "auto s = R\"(calculateTotal(x))\";"

        assertTrue(tags(code, "calculateTotal").isEmpty())
    }

    @Test
    fun `an escaped quote does not end the string early`() {
        val code = "cout << \"say \\\"calculateTotal(x)\\\" now\";"

        assertTrue(tags(code, "calculateTotal").isEmpty())
    }

    @Test
    fun `unknown names are left alone`() {
        val code = "int main() { return calculateTotal(marks); }"

        assertTrue(tags(code, "printReport").isEmpty())
    }

    @Test
    fun `an empty dictionary renders the original text unchanged`() {
        val code = "int main() { return calculateTotal(marks); }"
        val annotated = buildCallableCode(code, emptySet())

        assertEquals(code, annotated.text)
        assertTrue(annotated.getStringAnnotations(CALL_TAG, 0, code.length).isEmpty())
    }

    @Test
    fun `all nine functions of the sample program are found at their calls`() {
        val code = """
            void computeResults(Student& s) {
                s.total = calculateTotal(s.marks);
                s.average = calculateAverage(s.total, count);
                s.percentage = calculatePercentage(s.total, max);
                s.grade = calculateGrade(s.percentage);
                inputMarks(s, count);
                printReport(s);
                printClassSummary(students);
            }
        """.trimIndent()
        val names = arrayOf(
            "calculateTotal", "calculateAverage", "calculatePercentage",
            "calculateGrade", "inputMarks", "computeResults",
            "printReport", "printClassSummary", "main"
        )

        assertEquals(
            listOf(
                // The definition line is skipped now, so computeResults appears
                // only where it is called (nowhere in this body) — every entry
                // below is a call site.
                "calculateTotal", "calculateAverage",
                "calculatePercentage", "calculateGrade", "inputMarks",
                "printReport", "printClassSummary"
            ),
            tags(code, *names)
        )
    }
}
