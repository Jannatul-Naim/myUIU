package com.myuiu.ui.tools

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.myuiu.domain.grades.CgpaCalculator
import com.myuiu.domain.grades.CgpaResult
import com.myuiu.domain.grades.CourseEntry
import com.myuiu.domain.grades.GradeScale
import com.myuiu.platform.KeyValueStore
import com.myuiu.ui.toDecimalOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

data class CourseRow(
    val id: Long,
    val name: String = "",
    val credits: String = "3",
    val grade: String = "A",
    val retake: Boolean = false,
    val previousGrade: String = "C",
)

sealed interface CgpaOutcome {
    data class Ok(val result: CgpaResult) : CgpaOutcome
    data class Invalid(val message: String) : CgpaOutcome
}

/** Calculator inputs, saved between launches (same format as app version 1.0). */
class CgpaState(private val store: KeyValueStore) {

    @Serializable
    private data class SavedCourse(
        val name: String = "",
        val credits: String = "3",
        val grade: String = "A",
        val retake: Boolean = false,
        val previousGrade: String = "C",
    )

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val listSerializer = ListSerializer(SavedCourse.serializer())

    var completedCredits by mutableStateOf("")
        private set
    var currentCgpa by mutableStateOf("")
        private set
    val courses = mutableStateListOf<CourseRow>()

    private var nextId = 0L

    init {
        restore()
        if (courses.isEmpty()) repeat(3) { courses.add(CourseRow(id = nextId++)) }
    }

    fun onCompletedCreditsChange(value: String) { completedCredits = value; persist() }
    fun onCurrentCgpaChange(value: String) { currentCgpa = value; persist() }

    fun addCourse() {
        courses.add(CourseRow(id = nextId++))
        persist()
    }

    fun updateCourse(row: CourseRow) {
        val index = courses.indexOfFirst { it.id == row.id }
        if (index >= 0) courses[index] = row
        persist()
    }

    fun removeCourse(id: Long) {
        courses.removeAll { it.id == id }
        persist()
    }

    fun reset() {
        completedCredits = ""
        currentCgpa = ""
        courses.clear()
        repeat(3) { courses.add(CourseRow(id = nextId++)) }
        persist()
    }

    fun outcome(): CgpaOutcome {
        val completed = if (completedCredits.isBlank()) 0.0 else completedCredits.toDecimalOrNull()
            ?: return CgpaOutcome.Invalid("Completed credits must be a number")
        val cgpa = if (currentCgpa.isBlank()) 0.0 else currentCgpa.toDecimalOrNull()
            ?: return CgpaOutcome.Invalid("Current CGPA must be a number")
        if (completed < 0) return CgpaOutcome.Invalid("Completed credits can't be negative")
        if (cgpa !in 0.0..4.0) return CgpaOutcome.Invalid("Current CGPA must be between 0.00 and 4.00")
        if (completed > 0 && currentCgpa.isBlank()) return CgpaOutcome.Invalid("Enter your current CGPA")
        if (courses.isEmpty()) return CgpaOutcome.Invalid("Add at least one course")

        val entries = courses.mapIndexed { i, row ->
            val credits = row.credits.toDecimalOrNull()
            if (credits == null || credits <= 0.0) {
                return CgpaOutcome.Invalid("Course ${i + 1}: enter credits greater than 0")
            }
            val grade = GradeScale.byLetter(row.grade)
                ?: return CgpaOutcome.Invalid("Course ${i + 1}: choose a grade")
            val previous = if (row.retake) GradeScale.byLetter(row.previousGrade) else null
            CourseEntry(credits, grade, previous)
        }
        val retakeCredits = entries.filter { it.isRetake }.sumOf { it.credits }
        if (retakeCredits > completed) {
            return CgpaOutcome.Invalid("Retake credits can't be more than your completed credits")
        }
        return CgpaOutcome.Ok(CgpaCalculator.calculate(completed, cgpa, entries))
    }

    private fun persist() {
        val saved = courses.map { SavedCourse(it.name, it.credits, it.grade, it.retake, it.previousGrade) }
        store.putString("completedCredits", completedCredits)
        store.putString("currentCgpa", currentCgpa)
        store.putString("courses", json.encodeToString(listSerializer, saved))
    }

    private fun restore() {
        completedCredits = store.getString("completedCredits").orEmpty()
        currentCgpa = store.getString("currentCgpa").orEmpty()
        val saved = store.getString("courses")?.let { runCatching { json.decodeFromString(listSerializer, it) }.getOrNull() }
            ?: return
        saved.forEach {
            courses.add(CourseRow(nextId++, it.name, it.credits, it.grade, it.retake, it.previousGrade))
        }
    }
}
