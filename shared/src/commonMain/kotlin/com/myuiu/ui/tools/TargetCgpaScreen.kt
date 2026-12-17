package com.myuiu.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.myuiu.ui.BackTopBar
import com.myuiu.ui.format2
import com.myuiu.ui.toDecimalOrNull
import com.myuiu.domain.grades.CgpaCalculator
import com.myuiu.domain.grades.GradeScale

@Composable
fun TargetCgpaScreen(onBack: () -> Unit) {
    var completed by rememberSaveable { mutableStateOf("") }
    var current by rememberSaveable { mutableStateOf("") }
    var upcoming by rememberSaveable { mutableStateOf("") }
    var target by rememberSaveable { mutableStateOf("") }

    Scaffold(topBar = { BackTopBar("Target CGPA", onBack) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Find the average GPA you need this trimester to reach your goal.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("Credits done", completed, { completed = it }, Modifier.weight(1f))
                NumberField("Current CGPA", current, { current = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("Credits this trimester", upcoming, { upcoming = it }, Modifier.weight(1f))
                NumberField("Target CGPA", target, { target = it }, Modifier.weight(1f))
            }

            TargetResult(
                completed = completed.toDecimalOrNull() ?: 0.0,
                current = current.toDecimalOrNull() ?: 0.0,
                upcoming = upcoming.toDecimalOrNull(),
                target = target.toDecimalOrNull(),
            )
        }
    }
}

@Composable
private fun NumberField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

@Composable
private fun TargetResult(completed: Double, current: Double, upcoming: Double?, target: Double?) {
    val message: String
    var headline: String? = null
    when {
        upcoming == null || target == null -> message = "Enter this trimester's credits and your target CGPA."
        upcoming <= 0.0 -> message = "Credits this trimester must be more than 0."
        completed < 0.0 -> message = "Completed credits can't be negative."
        current !in 0.0..4.0 || target !in 0.0..4.0 -> message = "CGPA values must be between 0.00 and 4.00."
        else -> {
            val needed = CgpaCalculator.requiredGpa(completed, current, upcoming, target)
            headline = needed.format2()
            message = when {
                needed > 4.0 -> "Not reachable this trimester: even straight A's (4.00) won't get you there. " +
                    "Try spreading the goal over more trimesters."
                needed <= 0.0 -> "You're already there. Any passing result keeps you at or above your target."
                else -> {
                    val grade = GradeScale.grades.filter { it.point >= needed }.minByOrNull { it.point }
                    "You need a trimester GPA of at least ${needed.format2()}" +
                        (grade?.let { " — about a ${it.letter} average in every course." } ?: ".")
                }
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            headline?.let {
                Text("Required GPA", style = MaterialTheme.typography.labelMedium)
                Text(it, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            }
            Text(message, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
