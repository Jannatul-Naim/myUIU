package com.myuiu.app.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myuiu.app.ui.BackTopBar
import com.myuiu.app.ui.format2
import com.myuiu.app.ui.formatCredits

@Composable
fun CgpaCalculatorScreen(onBack: () -> Unit, vm: CgpaViewModel = viewModel()) {
    Scaffold(
        topBar = {
            BackTopBar("CGPA Calculator", onBack) {
                IconButton(onClick = vm::reset) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = "Clear all")
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { ResultCard(vm.outcome()) }

            item {
                Text("Before this trimester", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Leave empty if this is your first trimester.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = vm.completedCredits,
                        onValueChange = vm::onCompletedCreditsChange,
                        label = { Text("Credits done") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = vm.currentCgpa,
                        onValueChange = vm::onCurrentCgpaChange,
                        label = { Text("Current CGPA") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            item {
                Text(
                    "This trimester's courses",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            itemsIndexed(vm.courses, key = { _, row -> row.id }) { index, row ->
                CourseCard(
                    index = index,
                    row = row,
                    onChange = vm::updateCourse,
                    onRemove = { vm.removeCourse(row.id) },
                )
            }
            item {
                FilledTonalButton(onClick = vm::addCourse, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add course")
                }
            }
            item {
                Text(
                    "Retake: the new grade replaces the old one and the course's credits " +
                        "are not counted twice. Check UCAM for your official CGPA.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ResultCard(outcome: CgpaOutcome) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        when (outcome) {
            is CgpaOutcome.Invalid -> Text(
                outcome.message,
                modifier = Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
            is CgpaOutcome.Ok -> Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceAround,
            ) {
                Stat("New CGPA", outcome.result.cgpa.format2(), big = true)
                Stat("Trimester GPA", outcome.result.termGpa.format2())
                Stat("Total credits", outcome.result.totalCredits.formatCredits())
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, big: Boolean = false) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = if (big) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
private fun CourseCard(
    index: Int,
    row: CourseRow,
    onChange: (CourseRow) -> Unit,
    onRemove: () -> Unit,
) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = row.name,
                    onValueChange = { onChange(row.copy(name = it)) },
                    label = { Text("Course ${index + 1} (optional)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onRemove) {
                    Icon(Icons.Filled.Delete, contentDescription = "Remove course ${index + 1}")
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = row.credits,
                    onValueChange = { onChange(row.copy(credits = it)) },
                    label = { Text("Credits") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.width(96.dp),
                )
                Text("Grade", style = MaterialTheme.typography.bodyMedium)
                GradePicker(row.grade, onSelected = { onChange(row.copy(grade = it)) })
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Switch(checked = row.retake, onCheckedChange = { onChange(row.copy(retake = it)) })
                Text("Retake", style = MaterialTheme.typography.bodyMedium)
            }
            if (row.retake) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Previous grade", style = MaterialTheme.typography.bodyMedium)
                    GradePicker(row.previousGrade, onSelected = { onChange(row.copy(previousGrade = it)) })
                }
            }
        }
    }
}
