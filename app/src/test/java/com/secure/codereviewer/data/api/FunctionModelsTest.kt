package com.secure.codereviewer.data.api

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the JSON contract for the per-function breakdown.
 *
 * These are the exact field names the backend emits (snake_case). A typo in a
 * @SerializedName would silently produce an empty list in the UI — which looks
 * just like "the backend did not send functions", so a test is the only cheap
 * way to tell the two apart.
 */
class FunctionModelsTest {

    private val gson = Gson()

    @Test
    fun `analyze response parses per-function breakdown`() {
        val json = """
            {
              "input_code": "int sum(int n) { return n; }",
              "commented_code": "/** Function: sum */\nint sum(int n) { return n; }",
              "explanation": "Purpose: sum numbers.",
              "needs_review": false,
              "review_reasons": [],
              "functions": [
                {
                  "name": "sum",
                  "start_line": 1,
                  "end_line": 3,
                  "code": "int sum(int n) {\n  return n;\n}",
                  "commented_code": "/**\n * Function: sum\n * Summary: Recursively sums.\n */\nint sum(int n) {\n  return n;\n}",
                  "documentation": {
                    "function": "sum",
                    "description": "Contains loops (depth 1).",
                    "parameters": ["n"],
                    "returns": "int"
                  },
                  "explanation": "Purpose: sum numbers."
                }
              ]
            }
        """.trimIndent()

        val response = gson.fromJson(json, AnalyzeResponse::class.java)

        assertEquals(1, response.functions?.size)
        val fn = response.functions!!.first()
        assertEquals("sum", fn.name)
        assertEquals(1, fn.start_line)
        assertEquals(3, fn.end_line)
        assertTrue(fn.commented_code.startsWith("/**"))
        assertEquals(listOf("n"), fn.documentation?.parameters)
        assertEquals("int", fn.documentation?.returns)
        assertEquals("Purpose: sum numbers.", fn.explanation)
    }

    @Test
    fun `optimize response parses per-function diff`() {
        val json = """
            {
              "input_code": "int sum(int n) { return n; }",
              "code": "int sum(int n) { int a = 0; return a; }",
              "changed": true,
              "verified": true,
              "speedup": 2.5,
              "note": "Converted recursion to loop.",
              "explanation": "Loop rewrite.",
              "functions": [
                {
                  "name": "sum",
                  "start_line": 1,
                  "end_line": 1,
                  "original_code": "int sum(int n) { return n; }",
                  "optimized_code": "int sum(int n) { int a = 0; return a; }",
                  "changed": true,
                  "verified": true,
                  "speedup": 2.5,
                  "note": "Converted recursion to loop.",
                  "diff": [
                    { "kind": "context", "old_line": 1, "new_line": 1, "text": "int sum(int n) {" },
                    { "kind": "removed", "old_line": 2, "new_line": null, "text": "return n;" },
                    { "kind": "added", "old_line": null, "new_line": 2, "text": "int a = 0;" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val response = gson.fromJson(json, OptimizeResponse::class.java)

        assertEquals(1, response.functions?.size)
        val fn = response.functions!!.first()
        assertTrue(fn.changed)
        assertEquals(2.5, fn.speedup, 0.0)
        assertEquals(3, fn.diff?.size)
        assertEquals("removed", fn.diff!![1].kind)
        assertEquals(null, fn.diff!![1].new_line)
        assertEquals("added", fn.diff!![2].kind)
    }

    @Test
    fun `old servers and history rows produce empty function lists`() {
        val json = """
            {
              "input_code": "int main() { return 0; }",
              "commented_code": "int main() { return 0; }",
              "explanation": "Entry point."
            }
        """.trimIndent()

        val response = gson.fromJson(json, AnalyzeResponse::class.java)

        assertTrue(response.functions.orEmpty().isEmpty())
        assertTrue(response.review_reasons.orEmpty().isEmpty())
        assertEquals(false, response.needs_review ?: false)
    }
}
