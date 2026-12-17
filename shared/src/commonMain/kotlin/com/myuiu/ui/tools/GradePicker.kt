package com.myuiu.ui.tools

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.myuiu.ui.format2
import com.myuiu.domain.grades.GradeScale

@Composable
fun GradePicker(
    selected: String,
    onSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }) {
            Text(selected)
            Icon(Icons.Filled.ArrowDropDown, contentDescription = "Choose grade")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            GradeScale.grades.forEach { grade ->
                DropdownMenuItem(
                    text = { Text("${grade.letter}  (${grade.point.format2()})") },
                    onClick = {
                        onSelected(grade.letter)
                        open = false
                    },
                )
            }
        }
    }
}
