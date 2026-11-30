package com.secure.codereviewer.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Covers the history path: the server stores commented code, not functions[],
 * so the client rebuilds the list from the Doxygen markers.
 */
class FunctionFallbackTest {

    private val commented = """
        #include <iostream>

        /**
         * Function: calculateTotal
         * Summary: Computes the sum of elements.
         * Inputs: const vector<double>& marks
         * Process: Iterates through elements.
         * Returns: double
         */
        double calculateTotal(const vector<double>& marks) {
            double sum = 0;
            for (double m : marks) sum += m;
            return sum;
        }

        /**
         * Function: main
         * Summary: Main entry point of the program.
         * Inputs: None (takes no parameters)
         * Process: Coordinates operations.
         * Returns: int
         */
        int main() {
            return 0;
        }
    """.trimIndent()

    @Test
    fun `rebuilds every marked function in order`() {
        val functions = deriveFunctionsFromCommentedCode(commented)

        assertEquals(listOf("calculateTotal", "main"), functions.map { it.name })
    }

    @Test
    fun `line ranges point at the commented code`() {
        val first = deriveFunctionsFromCommentedCode(commented).first()

        assertEquals(3, first.start_line)
        assertEquals(14, first.end_line)
    }

    @Test
    fun `commented code includes the Doxygen block, raw code does not`() {
        val first = deriveFunctionsFromCommentedCode(commented).first()

        assertTrue(first.commented_code.startsWith("/**"))
        assertTrue(first.commented_code.contains("Function: calculateTotal"))
        assertTrue(first.commented_code.contains("return sum;"))
        assertTrue(first.code.startsWith("double calculateTotal"))
        assertTrue(!first.code.contains("/**"))
    }

    @Test
    fun `slices stop at the next function`() {
        val second = deriveFunctionsFromCommentedCode(commented)[1]

        assertTrue(second.commented_code.contains("int main()"))
        assertTrue(!second.commented_code.contains("calculateTotal"))
    }

    @Test
    fun `documentation is parsed from the marker`() {
        val first = deriveFunctionsFromCommentedCode(commented).first()

        assertEquals("calculateTotal", first.documentation?.function)
        assertEquals("Computes the sum of elements.", first.documentation?.description)
        assertEquals(listOf("const vector<double>& marks"), first.documentation?.parameters)
        assertEquals("double", first.documentation?.returns)
        assertNull(first.explanation)
    }

    @Test
    fun `a None input line produces no parameters`() {
        val second = deriveFunctionsFromCommentedCode(commented)[1]

        assertNull(second.documentation?.parameters)
    }

    @Test
    fun `a one line marker is supported`() {
        val code = """
            /** Function: sum */
            double sum(int a, int b) { return a + b; }
        """.trimIndent()

        val functions = deriveFunctionsFromCommentedCode(code)

        assertEquals(1, functions.size)
        assertEquals("sum", functions.first().name)
        assertTrue(functions.first().code.startsWith("double sum"))
    }

    @Test
    fun `code without markers yields no functions`() {
        assertTrue(deriveFunctionsFromCommentedCode("int main() { return 0; }").isEmpty())
        assertTrue(deriveFunctionsFromCommentedCode("").isEmpty())
        assertTrue(deriveFunctionsFromCommentedCode("   ").isEmpty())
    }
}
