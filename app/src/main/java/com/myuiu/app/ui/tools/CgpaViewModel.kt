package com.myuiu.app.ui.tools

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.myuiu.app.ui.toDecimalOrNull
import com.myuiu.core.CgpaCalculator
import com.myuiu.core.CgpaResult
import com.myuiu.core.CourseEntry
import com.myuiu.core.GradeScale
import org.json.JSONArray
import org.json.JSONObject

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

/** Holds the calculator inputs and keeps them saved between app launches. */
class CgpaViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("cgpa_calculator", Context.MODE_PRIVATE)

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
        if (completed > 0 && currentCgpa.isBlank()) {
            return CgpaOutcome.Invalid("Enter your current CGPA")
        }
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
        val array = JSONArray()
        courses.forEach {
            array.put(
                JSONObject()
                    .put("name", it.name)
                    .put("credits", it.credits)
                    .put("grade", it.grade)
                    .put("retake", it.retake)
                    .put("previousGrade", it.previousGrade),
            )
        }
        prefs.edit()
            .putString("completedCredits", completedCredits)
            .putString("currentCgpa", currentCgpa)
            .putString("courses", array.toString())
            .apply()
    }

    private fun restore() {
        completedCredits = prefs.getString("completedCredits", "").orEmpty()
        currentCgpa = prefs.getString("currentCgpa", "").orEmpty()
        val array = runCatching { JSONArray(prefs.getString("courses", "[]")) }.getOrNull() ?: return
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            courses.add(
                CourseRow(
                    id = nextId++,
                    name = o.optString("name"),
                    credits = o.optString("credits", "3"),
                    grade = o.optString("grade", "A"),
                    retake = o.optBoolean("retake"),
                    previousGrade = o.optString("previousGrade", "C"),
                ),
            )
        }
    }
}
