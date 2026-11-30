import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.HTMLInputElement
import org.w3c.dom.HTMLFormElement
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLSelectElement
import org.w3c.dom.HTMLOptionElement
import org.w3c.dom.asList
import org.w3c.dom.events.Event
import kotlin.js.Promise

private const val API = "http://localhost:8080/api"

private fun el(id: String) = document.getElementById(id)!!
private fun value(id: String) = (el(id) as HTMLInputElement).value

private fun request(path: String, method: String = "GET", body: String? = null): Promise<dynamic> {
    val options: dynamic = js("({})")
    options.method = method
    options.headers = js("({ 'Content-Type': 'application/json' })")
    if (body != null) options.body = body
    return window.fetch("$API$path", options).then { response: dynamic ->
        if (!response.ok) {
            response.json().then { data: dynamic -> throw js("new Error(data.error || 'Request failed')") }
        } else response.json()
    }
}

private fun refresh(query: String = "") {
    request("/students" + if (query.isBlank()) "" else "?q=${encodeURIComponent(query)}")
        .then { data: dynamic ->
            updateClassFilter(data)
            renderStudents(data)
            data
        }
        .then { _: dynamic -> request("/students") }
        .then { data: dynamic -> renderSupportQueue(data); request("/summary") }
        .then { summary: dynamic -> renderSummary(summary); request("/analytics") }
        .then { analytics: dynamic -> renderAnalytics(analytics); null }
        .catch { error: dynamic ->
            el("studentRows").innerHTML = "<tr><td colspan='5'>Could not connect to Kotlin API. Start the backend on port 8080.</td></tr>"
        }
}

private fun encodeURIComponent(s: String): String = js("encodeURIComponent(s)") as String

private fun updateClassFilter(data: dynamic) {
    val select = el("classFilter") as HTMLSelectElement
    val selected = select.value
    val classes = mutableSetOf<String>()
    val count = data.length as Int
    for (i in 0 until count) classes += data[i].className.toString()

    select.innerHTML = "<option value=\"\">All classes</option>"
    classes.toList().sorted().forEach { className ->
        val option = document.createElement("option") as HTMLOptionElement
        option.value = className
        option.textContent = className
        select.appendChild(option)
    }
    select.value = selected
}

private fun renderStudents(data: dynamic) {
    val rows = mutableListOf<String>()
    val total = (data.length as Int)
    val riskFilter = (el("riskFilter") as HTMLSelectElement).value
    val classFilter = (el("classFilter") as HTMLSelectElement).value
    for (i in 0 until total) {
        val s = data[i]
        if (riskFilter.isNotBlank() && s.riskLevel.toString() != riskFilter) continue
        if (classFilter.isNotBlank() && s.className.toString() != classFilter) continue
        val id = s.id.toString()
        rows += """
          <tr data-student="$i"><td><strong>${s.name}</strong><br><span class="muted">${s.studentId} · ${s.className}</span></td>
          <td>${s.attendance}%</td><td><strong>${s.marks}%</strong></td>
          <td>${s.assignmentCompletion}%</td><td>${s.studyHours}h</td>
          <td>${s.performanceBand}</td><td><span class="pill ${s.riskLevel}">${s.riskLevel}</span></td>
          <td><button class="btn danger" data-delete="$id">Delete</button></td></tr>
        """.trimIndent()
    }
    el("studentRows").innerHTML = if (rows.isEmpty()) "<tr><td colspan='8' class='empty'>No matching students found.</td></tr>" else rows.joinToString("")
    el("count").textContent = "(${rows.size} records)"
    el("directoryLabel").textContent = "Student Directory"
    document.querySelectorAll("[data-delete]").asList().forEach { node ->
        node.addEventListener("click", {
            val id = (node as HTMLElement).getAttribute("data-delete")
            request("/students/$id", "DELETE").then { _: dynamic -> refresh(value("search")); null }
            null
        })
    }
    document.querySelectorAll("[data-student]").asList().forEach { node ->
        node.addEventListener("click", { event: Event ->
            val target = event.target as HTMLElement
            if (target.getAttribute("data-delete") == null) {
                val index = (node as HTMLElement).getAttribute("data-student")?.toIntOrNull() ?: 0
                if (index in 0 until total) showStudentDetails(data[index])
            }
            null
        })
    }
}

private fun showStudentDetails(s: dynamic) {
    val factors = js("s.factors.join(' · ')") as String
    el("studentDetails").innerHTML = """
        <strong>${s.name}</strong>
        <div class="muted">${s.performanceBand} · ${s.riskLevel} risk</div>
        <div style="margin-top:8px">${s.recommendation}</div>
        <div class="muted" style="margin-top:6px">$factors</div>
    """.trimIndent()
}

private fun renderSupportQueue(data: dynamic) {
    val cards = mutableListOf<String>()
    val total = data.length as Int
    for (i in 0 until total) {
        val student = data[i]
        val risk = student.riskLevel.toString()
        if (risk == "LOW") continue
        val factors = js("student.factors.join(' · ')") as String
        cards += """
            <article class="support-card $risk">
              <div class="support-title"><strong>${student.name} <span class="muted">· ${student.studentId} · ${student.className}</span></strong>
                <span class="pill $risk">$risk RISK</span></div>
              <div class="muted" style="margin-top:8px">Attendance ${student.attendance}% · Marks ${student.marks}% · Assignments ${student.assignmentCompletion}% · Study ${student.studyHours}h/day</div>
              <div style="margin-top:10px"><strong>Recommended follow-up:</strong> ${student.recommendation}</div>
              <div class="muted" style="margin-top:6px">Indicators: $factors</div>
            </article>
        """.trimIndent()
    }
    el("supportList").innerHTML = if (cards.isEmpty()) {
        "<div class='empty'>No students currently need prioritized academic support.</div>"
    } else cards.joinToString("")
    el("supportCount").textContent = "${cards.size} students need follow-up (high or medium risk). Review each recommendation with faculty."
}

private fun renderSummary(s: dynamic) {
    el("total").textContent = s.totalStudents.toString()
    el("avgmarks").textContent = "${s.averageMarks}%"
    el("avgatt").textContent = "${s.averageAttendance}%"
    el("high").textContent = s.highRisk.toString()
    el("reportCount").textContent = s.totalStudents.toString()
    el("reportHigh").textContent = s.highRisk.toString()
    el("reportMedium").textContent = s.mediumRisk.toString()
}

private fun renderAnalytics(s: dynamic) {
    el("avgAssignments").textContent = "${s.averageAssignmentCompletion}%"
    el("avgStudy").textContent = "${s.averageStudyHours}h"
    el("attendanceBelowTarget").textContent = s.attendanceBelowTarget.toString()
    el("assignmentsBelowTarget").textContent = s.assignmentsBelowTarget.toString()
    el("lowStudyHours").textContent = s.lowStudyHours.toString()

    val bands = s.performanceBands
    val bandCount = bands.length as Int
    var total = 0
    for (i in 0 until bandCount) total += bands[i].count as Int
    total = total.coerceAtLeast(1)
    val bars = mutableListOf<String>()
    for (i in 0 until bandCount) {
        val band = bands[i]
        val count = band.count as Int
        val percentage = count * 100 / total
        bars += "<div class='barrow'><span>${band.category}</span><div class='track'><div class='fill' style='width:$percentage%'></div></div><strong>$count</strong></div>"
    }
    el("bandDistribution").innerHTML = bars.joinToString("")

    val classes = s.classPerformance
    val classCount = classes.length as Int
    val rows = mutableListOf<String>()
    for (i in 0 until classCount) {
        val item = classes[i]
        rows += "<tr><td>${item.className}</td><td>${item.students}</td><td>${item.averageMarks}%</td><td>${item.averageAttendance}%</td></tr>"
    }
    el("classRows").innerHTML = if (rows.isEmpty()) "<tr><td colspan='4' class='empty'>No class data available.</td></tr>" else rows.joinToString("")
}

fun main() {
    document.querySelectorAll("[data-view]").asList().forEach { node ->
        node.addEventListener("click", { event: Event ->
            event.preventDefault()
            val selected = node as HTMLElement
            val view = selected.getAttribute("data-view")
            document.querySelectorAll("[data-view]").asList().forEach { it ->
                (it as HTMLElement).classList.remove("active")
            }
            selected.classList.add("active")
            val main = el("appMain") as HTMLElement
            main.classList.remove("single-view")
            document.querySelectorAll(".selected-view-panel").asList().forEach { panel ->
                (panel as HTMLElement).classList.remove("selected-view-panel")
            }
            if (view != "dashboard") {
                main.classList.add("single-view")
                val panelId = when (view) {
                    "directory" -> "directory"
                    "analytics" -> "analytics"
                    "at-risk" -> "supportQueue"
                    else -> "insights"
                }
                el(panelId).classList.add("selected-view-panel")
            }
            window.scrollTo(0.0, 0.0)
            null
        })
    }
    el("addBtn").addEventListener("click", { el("modal").classList.add("show"); null })
    el("closeBtn").addEventListener("click", { el("modal").classList.remove("show"); null })
    el("search").addEventListener("input", {
        refresh(value("search"))
        null
    })
    el("riskFilter").addEventListener("change", {
        refresh(value("search"))
        null
    })
    el("classFilter").addEventListener("change", {
        refresh(value("search"))
        null
    })
    (el("studentForm") as HTMLFormElement).addEventListener("submit", { event: Event ->
        event.preventDefault()
        val form = el("studentForm") as HTMLFormElement
        fun field(name: String) = (form.elements.namedItem(name) as HTMLInputElement).value
        val payload = js("({})")
        payload.name = field("name")
        payload.studentId = field("studentId")
        payload.className = field("className")
        payload.attendance = field("attendance").toDoubleOrNull() ?: 0.0
        payload.marks = field("marks").toDoubleOrNull() ?: 0.0
        payload.assignmentCompletion = field("assignmentCompletion").toDoubleOrNull() ?: 0.0
        payload.studyHours = field("studyHours").toDoubleOrNull() ?: 0.0
        val json = JSON.stringify(payload) as String
        request("/students", "POST", json).then { _: dynamic ->
            el("modal").classList.remove("show")
            form.reset()
            el("formError").textContent = ""
            refresh(value("search"))
            null
        }.catch { error: dynamic ->
            el("formError").textContent = error.message as? String ?: "Unable to save student."
        }
        null
    })
    request("/health").then { _: dynamic ->
        el("studentRows").innerHTML = "<tr><td colspan='5'>Connected to Kotlin backend. Loading student records...</td></tr>"
        refresh()
        null
    }.catch { _: dynamic ->
        el("studentRows").innerHTML = "<tr><td colspan='5'>Backend offline. Start the Kotlin backend first.</td></tr>"
    }
}
