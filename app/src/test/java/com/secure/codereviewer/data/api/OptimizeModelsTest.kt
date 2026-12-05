package com.secure.codereviewer.data.api

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Optimize button silently loses the backend's evidence when a field name
 * drifts. This pins the exact snake_case contract, including the two sections
 * the web playground shows and the Android screen now shows too.
 */
class OptimizeModelsTest {

    private val gson = Gson()

    @Test
    fun `optimize response keeps changes, annotated code and checks`() {
        val optimize = gson.fromJson(
            """
            {
              "input_code": "int main() { return 0; }",
              "code": "int main() { return 0; }",
              "commented_code": "/** Function: main */\nint main() { return 0; }",
              "changed": true,
              "verified": false,
              "speedup": 0,
              "note": "Candidate generated (not verified)",
              "changes": [
                {
                  "kind": "removed",
                  "line": 8,
                  "code": "int d = 100;",
                  "reason": "unused variable 'd'",
                  "rule": "unused_variable"
                }
              ],
              "changes_summary": "1 line removed, with a reason from the checks."
            }
            """.trimIndent(),
            OptimizeResponse::class.java
        )

        assertTrue(optimize.commented_code!!.startsWith("/** Function: main */"))
        assertEquals("unused variable 'd'", optimize.changes!!.single().reason)
        assertEquals("unused_variable", optimize.changes!!.single().rule)
        assertEquals(8, optimize.changes!!.single().line)
        assertEquals("1 line removed, with a reason from the checks.", optimize.changes_summary)
        assertEquals(false, optimize.verified)
    }

    @Test
    fun `defects response keeps dead code findings`() {
        val defects = gson.fromJson(
            """
            {
              "input_code": "int main() { return 0; }",
              "compile_error": null,
              "findings": [
                {
                  "rule": "unreachable_code",
                  "line": 8,
                  "code": "cout << \"never\";",
                  "message": "this statement cannot be reached",
                  "certain": true,
                  "tier": 3
                }
              ],
              "tiers_run": {"1": true, "2": false, "3": true, "4": true}
            }
            """.trimIndent(),
            DefectsResponse::class.java
        )

        val finding = defects.findings!!.single()
        assertEquals("unreachable_code", finding.rule)
        assertEquals(8, finding.line)
        assertTrue(finding.certain)
        assertEquals(3, finding.tier)
        assertEquals(true, defects.tiers_run!!["3"])
    }
}
