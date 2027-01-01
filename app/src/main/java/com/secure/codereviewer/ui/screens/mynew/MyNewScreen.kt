package com.secure.codereviewer.ui.screens.mynew

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.secure.codereviewer.data.api.AnalyzeRequest
import com.secure.codereviewer.data.api.AnalyzeResponse
import com.secure.codereviewer.data.api.RetrofitClient
import kotlinx.coroutines.launch

// Sample C++ code sent to POST /analyze when this screen opens.
private const val SAMPLE_CODE = """int sumArray(const int numbers[], int size) {
    int total = 0;
    for (int i = 0; i < size; ++i) {
        total += numbers[i];
    }
    return total;
}"""

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyNewScreen(
    onBack: () -> Unit // Called when the user taps the Back arrow in the top bar
) {
    // Coroutine scope lets us launch async API calls from button clicks
    val scope = rememberCoroutineScope()

    // --- API state ---
    var responseData by remember { mutableStateOf<AnalyzeResponse?>(null) } // Stores the JSON response from /analyze
    var isLoading by remember { mutableStateOf(false) }                     // True while waiting for the server
    var errorMessage by remember { mutableStateOf<String?>(null) }          // Holds any HTTP or network error text

    // --- Dropdown options matching the /analyze JSON keys ---
    // "All" combines every section into one view.
    val allOptions = listOf(
        "All",
        "Input Code",
        "Commented Code",
        "Explanation",
        "Functions",
        "Documentation",
        "Needs Review",
        "Review Reasons"
    )

    // --- Search & dropdown state ---
    var searchQuery by remember { mutableStateOf("") }                     // Text typed in the search box
    var expanded by remember { mutableStateOf(false) }                     // Controls whether dropdown menu is open
    var selectedOption by remember { mutableStateOf(allOptions.first()) }  // Currently chosen option ("All" by default)

    // Recompute the visible dropdown items whenever searchQuery changes.
    // Blank search shows every option; otherwise keeps case-insensitive matches.
    val filteredOptions = remember(searchQuery) {
        if (searchQuery.isBlank()) allOptions
        else allOptions.filter { it.contains(searchQuery, ignoreCase = true) }
    }

    // Calls the backend POST /analyze endpoint and updates UI state.
    fun runAnalyze() {
        scope.launch {
            isLoading = true
            errorMessage = null
            try {
                // Send SAMPLE_CODE to the backend using the shared Retrofit client
                val res = RetrofitClient.api.analyzeCode(AnalyzeRequest(code = SAMPLE_CODE))
                if (res.isSuccessful) {
                    responseData = res.body()
                } else {
                    // Server responded with an error status (e.g. 400, 500)
                    errorMessage = "Server error: ${res.code()}"
                }
            } catch (e: Exception) {
                // Network failure, timeout, or bad URL
                errorMessage = "Network error: ${e.message}"
            } finally {
                // Always stop the loading indicator when done
                isLoading = false
            }
        }
    }

    // Run the API call automatically once when this screen first appears.
    LaunchedEffect(Unit) { runAnalyze() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Analyze Response") },
                navigationIcon = {
                    // Go back to the previous screen (Dashboard)
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()), // Makes the screen scrollable for long code
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Button to re-send the request manually; disabled while already loading
            Button(
                onClick = { runAnalyze() },
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isLoading) "Analyzing..." else "Re-run Analyze API")
            }

            // Show a progress bar while the API request is in flight
            if (isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Show error message in red if the API call failed
            errorMessage?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }

            // --- 1. Search box that filters the dropdown list live ---
            OutlinedTextField(
                value = searchQuery,
                onValueChange = {
                    searchQuery = it
                    expanded = true // Automatically open dropdown as the user types
                },
                label = { Text("Search section (e.g. Documentation)") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    // Show a clear (X) button only when there is text to clear
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // --- 2. Dropdown menu showing the filtered JSON fields ---
            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = !expanded } // Toggle open/close on tap
            ) {
                // Read-only text box that displays the currently selected option
                OutlinedTextField(
                    value = selectedOption,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Select JSON Field") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    modifier = Modifier
                        .menuAnchor() // Connects this field to the dropdown popup below
                        .fillMaxWidth()
                )

                // Popup list of options
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false } // Close when tapping outside
                ) {
                    if (filteredOptions.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text("No matching option") },
                            onClick = { expanded = false }
                        )
                    } else {
                        filteredOptions.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option) },
                                onClick = {
                                    selectedOption = option // Save chosen field
                                    searchQuery = option    // Sync search text with choice
                                    expanded = false        // Close the dropdown
                                }
                            )
                        }
                    }
                }
            }

            // --- 3. Output card showing the selected section's data ---
            responseData?.let { data ->
                // Use monospace font for raw code views so indentation lines up nicely
                val isCode = selectedOption == "Input Code" || selectedOption == "Commented Code"

                // Format the functions[] array into readable text blocks
                val functionsText = data.functions.orEmpty().joinToString("\n\n") { fn ->
                    "Name: ${fn.name}\nLines: ${fn.start_line}-${fn.end_line}\nExplanation: ${fn.explanation ?: "N/A"}\n\n${fn.code}"
                }.ifBlank { "No functions found." }

                // Format each function's documentation object into readable text blocks
                val documentationText = data.functions.orEmpty().joinToString("\n\n") { fn ->
                    val doc = fn.documentation
                    "Function: ${doc?.function ?: fn.name}\n" +
                        "Description: ${doc?.description ?: "N/A"}\n" +
                        "Parameters: ${doc?.parameters?.joinToString(", ") ?: "none"}\n" +
                        "Returns: ${doc?.returns ?: "N/A"}"
                }.ifBlank { "No documentation found." }

                // Format review_reasons[] as a bulleted list (or "None" if empty)
                val reviewReasonsText = data.review_reasons.orEmpty()
                    .joinToString("\n• ")
                    .let { if (it.isBlank()) "None" else "• $it" }

                // Pick which text to display based on the selected dropdown option
                val displayText = when (selectedOption) {
                    "All" -> buildString {
                        appendLine("=== Input Code ===")
                        appendLine(data.input_code)
                        appendLine("\n=== Commented Code ===")
                        appendLine(data.commented_code)
                        appendLine("\n=== Explanation ===")
                        appendLine(data.explanation)
                        appendLine("\n=== Functions ===")
                        appendLine(functionsText)
                        appendLine("\n=== Documentation ===")
                        appendLine(documentationText)
                        appendLine("\n=== Needs Review ===")
                        appendLine((data.needs_review == true).toString())
                        appendLine("\n=== Review Reasons ===")
                        append(reviewReasonsText)
                    }
                    "Input Code" -> data.input_code
                    "Commented Code" -> data.commented_code
                    "Explanation" -> data.explanation
                    "Functions" -> functionsText
                    "Documentation" -> documentationText
                    "Needs Review" -> (data.needs_review == true).toString()
                    "Review Reasons" -> reviewReasonsText
                    else -> ""
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(selectedOption, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = displayText,
                            fontFamily = if (isCode) FontFamily.Monospace else FontFamily.Default,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}
