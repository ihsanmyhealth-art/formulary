package com.example.formulary

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.formulary.data.DrugDao
import com.example.formulary.data.DrugEntity
import com.example.formulary.data.FormularyDatabase
import org.json.JSONArray

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dao = FormularyDatabase.get(this).drugDao()

        setContent {
            var isDark by remember { mutableStateOf(true) }
            val scheme = if (isDark) {
                darkColorScheme(
                    primary = Color(0xFF2DD4BF),
                    secondary = Color(0xFF5EEAD4),
                    background = Color(0xFF0B1220),
                    surface = Color(0xFF131C2E),
                    surfaceVariant = Color(0xFF1E293B),
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF0F766E),
                    secondary = Color(0xFF14B8A6),
                    background = Color(0xFFF8FAFC),
                    surface = Color(0xFFFFFFFF),
                    surfaceVariant = Color(0xFFE2E8F0),
                )
            }

            MaterialTheme(colorScheme = scheme) {
                FormularyScreen(
                    dao = dao,
                    isDark = isDark,
                    onToggleTheme = { isDark = !isDark }
                )
            }
        }
    }
}

private fun parseBrands(jsonStr: String): List<String> = try {
    val arr = JSONArray(jsonStr)
    List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
} catch (_: Exception) {
    emptyList()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormularyScreen(
    dao: DrugDao,
    isDark: Boolean,
    onToggleTheme: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedSource by remember { mutableStateOf("ALL") }
    var selectedDrug by remember { mutableStateOf<DrugEntity?>(null) }

    val clean = query.trim()
    val ftsQuery = clean
        .replace(Regex("[^A-Za-z0-9 ]"), " ")
        .trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .joinToString(" ") { "$it*" }

    val results by remember(ftsQuery, clean) {
        when {
            clean.isEmpty() -> dao.browseInitial()
            ftsQuery.isNotBlank() -> dao.searchFts(ftsQuery)
            else -> dao.searchLike(clean)
        }
    }.collectAsState(initial = emptyList())

    val filtered = remember(results, selectedSource) {
        if (selectedSource == "ALL") results
        else results.filter { it.source.equals(selectedSource, ignoreCase = true) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Formulary", fontWeight = FontWeight.Bold)
                        Text(
                            if (clean.isEmpty()) "Offline Generic & Brand Lookup"
                            else "${filtered.size} matches",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onToggleTheme) {
                        Icon(
                            if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = "Toggle theme"
                        )
                    }
                }
            )
        }
    ) { pad ->
        Column(
            modifier = Modifier
                .padding(pad)
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                        }
                    }
                },
                placeholder = { Text("Search generic name, brand, or indication") }
            )

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("ALL", "HDOK", "HRPB", "HTAA", "HPJB", "MSF").forEach { src ->
                    FilterChip(
                        selected = selectedSource == src,
                        onClick = { selectedSource = src },
                        label = { Text(src) }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "No medicines found for \"$clean\"",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(filtered, key = { it.drug_id }) { drug ->
                        DrugCard(drug = drug, onClick = { selectedDrug = drug })
                    }
                }
            }
        }

        selectedDrug?.let { d ->
            val brands = remember(d.brand_names_json) { parseBrands(d.brand_names_json) }
            ModalBottomSheet(onDismissRequest = { selectedDrug = null }) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        d.drug_name_clean,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(onClick = {}, label = { Text("${d.source} ${d.source_year}") })
                        if (d.prescriber_category.isNotBlank()) {
                            AssistChip(onClick = {}, label = { Text("Cat: ${d.prescriber_category}") })
                        }
                    }

                    if (d.mdc_code.isNotBlank()) {
                        DetailSection("MDC Code", d.mdc_code)
                    }
                    if (brands.isNotEmpty()) {
                        DetailSection("Registered Brands (${brands.size})", brands.joinToString("\n• ", prefix = "• "))
                    }
                    if (d.indications.isNotBlank()) {
                        DetailSection("Indications", d.indications)
                    }
                    if (d.dosage.isNotBlank()) {
                        DetailSection("Dosage", d.dosage)
                    }
                    if (d.restrictions_or_warnings.isNotBlank()) {
                        DetailSection("Restrictions / Warnings", d.restrictions_or_warnings)
                    }
                    if (d.remarks.isNotBlank()) {
                        DetailSection("Remarks", d.remarks)
                    }

                    Text(
                        "Reference aid only. Verify dosing and registered product status before prescribing.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }
}

@Composable
private fun DrugCard(drug: DrugEntity, onClick: () -> Unit) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                drug.drug_name_clean,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                buildString {
                    append("${drug.source} (${drug.source_year})")
                    if (drug.prescriber_category.isNotBlank()) append("  •  Cat ${drug.prescriber_category}")
                    if (drug.mdc_code.isNotBlank()) append("  •  ${drug.mdc_code}")
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            if (drug.brand_names_text.isNotBlank()) {
                Text(
                    "Brands: ${drug.brand_names_text}",
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DetailSection(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(body, style = MaterialTheme.typography.bodyMedium)
    }
}
