package edu.edupredict

import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.plugins.cors.routing.*
import io.ktor.server.response.*
import io.ktor.server.request.*
import io.ktor.server.routing.*
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

@Serializable
data class StudentInput(
    val name: String,
    val studentId: String = "",
    val className: String = "Class 10-A",
    val attendance: Double,
    val marks: Double,
    val assignmentCompletion: Double,
    val studyHours: Double
)

@Serializable
data class Student(
    val id: Int,
    val name: String,
    val studentId: String,
    val className: String,
    val attendance: Double,
    val marks: Double,
    val assignmentCompletion: Double,
    val studyHours: Double,
    val performanceBand: String,
    val riskLevel: String,
    val recommendation: String,
    val factors: List<String>
)

@Serializable
data class Summary(
    val totalStudents: Int,
    val averageMarks: Double,
    val averageAttendance: Double,
    val highRisk: Int,
    val mediumRisk: Int,
    val lowRisk: Int
)

@Serializable
data class CategoryCount(val category: String, val count: Int)

@Serializable
data class ClassPerformance(
    val className: String,
    val students: Int,
    val averageMarks: Double,
    val averageAttendance: Double
)

@Serializable
data class Analytics(
    val averageAssignmentCompletion: Double,
    val averageStudyHours: Double,
    val attendanceBelowTarget: Int,
    val assignmentsBelowTarget: Int,
    val lowStudyHours: Int,
    val performanceBands: List<CategoryCount>,
    val classPerformance: List<ClassPerformance>
)

@Serializable
data class ErrorResponse(val error: String)

@Serializable
data class DeleteResponse(val deleted: Boolean, val id: Int)

@Serializable
data class HealthResponse(
    val status: String,
    val service: String,
    val storage: String,
    val storageConnected: Boolean
)

private val sequence = AtomicInteger(1001)
private val students = ConcurrentHashMap<Int, Student>()
private val storageLock = Any()
private lateinit var database: Connection

private fun predict(id: Int, input: StudentInput): Student {
    val factors = mutableListOf<String>()
    var score = input.marks * 0.50 +
        input.attendance * 0.25 +
        input.assignmentCompletion * 0.15 +
        (input.studyHours.coerceIn(0.0, 10.0) * 10.0) * 0.10

    if (input.attendance < 75) factors += "Attendance is below the 75% high-risk threshold"
    else if (input.attendance < 85) factors += "Attendance is below the 85% target"
    if (input.marks < 50) factors += "Assessment marks are below the 50% high-risk threshold"
    else if (input.marks < 65) factors += "Assessment marks are below the 65% target"
    if (input.assignmentCompletion < 70) factors += "Assignment completion is below the 70% target"
    if (input.studyHours < 2) factors += "Study time is below 2 hours/day"
    if (factors.isEmpty()) factors += "All tracked indicators are within the expected range"

    val risk = when {
        input.attendance < 75 || input.marks < 50 -> "HIGH"
        input.attendance < 85 || input.marks < 65 ||
            input.assignmentCompletion < 70 || input.studyHours < 2 -> "MEDIUM"
        else -> "LOW"
    }
    val band = when {
        score >= 80 -> "Excellent"
        score >= 70 -> "Good"
        score >= 60 -> "Average"
        else -> "Needs Improvement"
    }
    val recommendation = when (risk) {
        "HIGH" -> "Arrange a faculty check-in, review attendance, and create a short recovery plan."
        "MEDIUM" -> "Monitor progress weekly and encourage assignment completion and regular study."
        else -> "Maintain current study habits and set a stretch learning goal."
    }
    return Student(
        id, input.name.trim(), input.studentId.ifBlank { "STU-$id" },
        input.className, input.attendance, input.marks,
        input.assignmentCompletion, input.studyHours,
        band, risk, recommendation, factors
    )
}

fun main() {
    initializeStorage()

    embeddedServer(Netty, port = 8080) {
        install(ContentNegotiation) { json(Json { prettyPrint = true; ignoreUnknownKeys = true }) }
        install(CORS) {
            anyHost()
            allowHeader(io.ktor.http.HttpHeaders.ContentType)
            allowMethod(io.ktor.http.HttpMethod.Get)
            allowMethod(io.ktor.http.HttpMethod.Post)
            allowMethod(io.ktor.http.HttpMethod.Delete)
            allowMethod(io.ktor.http.HttpMethod.Options)
        }
        routing {
            get("/") { call.respondText("EduPredictAI Kotlin API is running.") }
            get("/api/health") {
                val connected = synchronized(storageLock) {
                    database.createStatement().use { statement ->
                        statement.executeQuery("SELECT 1").use { result -> result.next() }
                    }
                }
                call.respond(HealthResponse(
                    status = if (connected) "ok" else "degraded",
                    service = "EduPredictAI Kotlin API",
                    storage = "SQLite",
                    storageConnected = connected
                ))
            }
            get("/api/students") {
                val q = call.request.queryParameters["q"]?.trim()?.lowercase().orEmpty()
                val result = students.values.sortedBy { it.id }.filter {
                    q.isBlank() || it.name.lowercase().contains(q) ||
                        it.studentId.lowercase().contains(q) || it.className.lowercase().contains(q)
                }
                call.respond(result)
            }
            get("/api/summary") {
                val all = students.values.toList()
                call.respond(Summary(
                    totalStudents = all.size,
                    averageMarks = all.map { it.marks }.averageOrZero(),
                    averageAttendance = all.map { it.attendance }.averageOrZero(),
                    highRisk = all.count { it.riskLevel == "HIGH" },
                    mediumRisk = all.count { it.riskLevel == "MEDIUM" },
                    lowRisk = all.count { it.riskLevel == "LOW" }
                ))
            }
            get("/api/analytics") {
                val all = students.values.toList()
                val bands = listOf("Excellent", "Good", "Average", "Needs Improvement").map { band ->
                    CategoryCount(band, all.count { it.performanceBand == band })
                }
                val classes = all.groupBy { it.className }.toSortedMap().map { (className, records) ->
                    ClassPerformance(
                        className = className,
                        students = records.size,
                        averageMarks = records.map { it.marks }.averageOrZero(),
                        averageAttendance = records.map { it.attendance }.averageOrZero()
                    )
                }
                call.respond(Analytics(
                    averageAssignmentCompletion = all.map { it.assignmentCompletion }.averageOrZero(),
                    averageStudyHours = all.map { it.studyHours }.averageOrZero(),
                    attendanceBelowTarget = all.count { it.attendance < 75 },
                    assignmentsBelowTarget = all.count { it.assignmentCompletion < 70 },
                    lowStudyHours = all.count { it.studyHours < 2 },
                    performanceBands = bands,
                    classPerformance = classes
                ))
            }
            get("/api/reports/students.csv") {
                val rows = students.values.sortedBy { it.id }.map { student ->
                    listOf(
                        student.studentId, student.name, student.className,
                        student.attendance.toString(), student.marks.toString(),
                        student.assignmentCompletion.toString(), student.studyHours.toString(),
                        student.performanceBand, student.riskLevel,
                        student.factors.joinToString("; "), student.recommendation
                    ).joinToString(",") { csvCell(it) }
                }
                val csv = (listOf(
                    listOf(
                        "Student ID", "Name", "Class", "Attendance (%)", "Marks (%)",
                        "Assignment Completion (%)", "Study Hours/Day", "Performance Band",
                        "Risk Level", "Risk Factors", "Recommendation"
                    ).joinToString(",")
                ) + rows).joinToString("\r\n")
                call.response.header(HttpHeaders.ContentDisposition, "attachment; filename=\"edupredict-students.csv\"")
                call.respondText(csv, ContentType.Text.CSV)
            }
            post("/api/students") {
                val input = call.receive<StudentInput>()
                val invalid = when {
                    input.name.isBlank() -> "Student name is required."
                    input.attendance !in 0.0..100.0 -> "Attendance must be between 0 and 100."
                    input.marks !in 0.0..100.0 -> "Marks must be between 0 and 100."
                    input.assignmentCompletion !in 0.0..100.0 -> "Assignment completion must be between 0 and 100."
                    input.studyHours !in 0.0..24.0 -> "Study hours must be between 0 and 24."
                    else -> null
                }
                if (invalid != null) {
                    call.respond(io.ktor.http.HttpStatusCode.BadRequest, ErrorResponse(invalid))
                } else {
                    val id = sequence.getAndIncrement()
                    val student = predict(id, input)
                    storeStudent(id, input)
                    students[id] = student
                    call.respond(io.ktor.http.HttpStatusCode.Created, student)
                }
            }
            delete("/api/students/{id}") {
                val id = call.parameters["id"]?.toIntOrNull()
                val removed = id?.let { deleteStoredStudent(it) }
                if (removed == null) call.respond(io.ktor.http.HttpStatusCode.NotFound, ErrorResponse("Student not found."))
                else call.respond(DeleteResponse(deleted = true, id = id))
            }
        }
    }.start(wait = true)
}

private fun initializeStorage() {
    val dbFile = File("backend/data/edupredict.db").absoluteFile
    dbFile.parentFile?.mkdirs()
    database = DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}")
    database.createStatement().use { statement ->
        statement.executeUpdate(
            """
            CREATE TABLE IF NOT EXISTS students (
                id INTEGER PRIMARY KEY,
                name TEXT NOT NULL,
                student_id TEXT NOT NULL,
                class_name TEXT NOT NULL,
                attendance REAL NOT NULL,
                marks REAL NOT NULL,
                assignment_completion REAL NOT NULL,
                study_hours REAL NOT NULL
            )
            """.trimIndent()
        )
    }

    database.prepareStatement(
        "SELECT id, name, student_id, class_name, attendance, marks, assignment_completion, study_hours FROM students ORDER BY id"
    ).use { statement ->
        statement.executeQuery().use { result ->
            while (result.next()) {
                val id = result.getInt("id")
                val input = StudentInput(
                    name = result.getString("name"),
                    studentId = result.getString("student_id"),
                    className = result.getString("class_name"),
                    attendance = result.getDouble("attendance"),
                    marks = result.getDouble("marks"),
                    assignmentCompletion = result.getDouble("assignment_completion"),
                    studyHours = result.getDouble("study_hours")
                )
                students[id] = predict(id, input)
                sequence.updateAndGet { current -> maxOf(current, id + 1) }
            }
        }
    }

    if (students.isEmpty()) seedDemoRecords()
}

private fun seedDemoRecords() {
    val demo = listOf(
        StudentInput("Aarav Sharma", "STU-1001", "Class 9-A", 94.0, 92.0, 96.0, 4.5),
        StudentInput("Vihaan Patel", "STU-1002", "Class 9-A", 88.0, 81.0, 85.0, 3.0),
        StudentInput("Ananya Gupta", "STU-1003", "Class 9-B", 72.0, 58.0, 62.0, 1.5),
        StudentInput("Diya Verma", "STU-1004", "Class 9-B", 68.0, 49.0, 55.0, 1.0),
        StudentInput("Aditya Singh", "STU-1005", "Class 9-B", 84.0, 74.0, 72.0, 2.5)
    )
    demo.forEach { input ->
        val id = sequence.getAndIncrement()
        storeStudent(id, input)
        students[id] = predict(id, input)
    }
}

private fun storeStudent(id: Int, input: StudentInput) {
    synchronized(storageLock) {
        database.prepareStatement(
            """
            INSERT OR REPLACE INTO students
                (id, name, student_id, class_name, attendance, marks, assignment_completion, study_hours)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent()
        ).use { statement ->
            statement.setInt(1, id)
            statement.setString(2, input.name.trim())
            statement.setString(3, input.studentId.ifBlank { "STU-$id" })
            statement.setString(4, input.className)
            statement.setDouble(5, input.attendance)
            statement.setDouble(6, input.marks)
            statement.setDouble(7, input.assignmentCompletion)
            statement.setDouble(8, input.studyHours)
            statement.executeUpdate()
        }
    }
}

private fun deleteStoredStudent(id: Int): Student? = synchronized(storageLock) {
    val deleted = database.prepareStatement("DELETE FROM students WHERE id = ?").use { statement ->
        statement.setInt(1, id)
        statement.executeUpdate()
    }
    if (deleted == 0) null else students.remove(id)
}

private fun List<Double>.averageOrZero(): Double =
    if (isEmpty()) 0.0 else (average() * 10).toInt() / 10.0

private fun csvCell(value: String): String = "\"${value.replace("\"", "\"\"")}\""
