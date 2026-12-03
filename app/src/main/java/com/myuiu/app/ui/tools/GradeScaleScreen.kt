package com.myuiu.app.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.myuiu.app.ui.BackTopBar
import com.myuiu.app.ui.format2
import com.myuiu.app.ui.toDecimalOrNull
import com.myuiu.core.GradeScale

@Composable
fun GradeScaleScreen(onBack: () -> Unit) {
    var marks by rememberSaveable { mutableStateOf("") }
    val value = marks.toDecimalOrNull()
    val grade = value?.let(GradeScale::fromMarks)

    Scaffold(topBar = { BackTopBar("Marks to Grade", onBack) }) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                OutlinedTextField(
                    value = marks,
                    onValueChange = { marks = it },
                    label = { Text("Total marks out of 100") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        when {
                            marks.isBlank() -> Text("Type your marks to see the grade.")
                            grade == null -> Text("Marks must be a number from 0 to 100.")
                            else -> {
                                Text(grade.letter, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                                Text("Grade point ${grade.point.format2()}")
                            }
                        }
                    }
                }
            }
            item {
                Text("UIU grading scale", style = MaterialTheme.typography.titleMedium)
            }
            item { ScaleRow("Grade", "Marks", "Point", header = true) }
            items(GradeScale.grades) { g ->
                HorizontalDivider()
                ScaleRow(
                    g.letter,
                    "${g.minMarks}–${g.maxMarks}",
                    g.point.format2(),
                    highlighted = g == grade,
                )
            }
        }
    }
}

@Composable
private fun ScaleRow(
    grade: String,
    marks: String,
    point: String,
    header: Boolean = false,
    highlighted: Boolean = false,
) {
    val weight = if (header || highlighted) FontWeight.Bold else FontWeight.Normal
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (highlighted) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .padding(vertical = 10.dp, horizontal = 8.dp),
    ) {
        Text(grade, Modifier.weight(1f), fontWeight = weight)
        Text(marks, Modifier.weight(1f), fontWeight = weight)
        Text(point, Modifier.weight(1f), fontWeight = weight)
    }
}
