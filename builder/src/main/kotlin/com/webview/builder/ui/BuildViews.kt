package com.webview.builder.ui

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webview.builder.BuilderApp
import com.webview.builder.build.BuildJob
import com.webview.builder.build.BuildStep
import com.webview.builder.build.JobStatus
import com.webview.builder.data.AppProject
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

//========== RUNNING BUILD ==========

/** Share of the steps the job has reached. */
private val BuildJob.share: Float
    get() = when (status) {
        JobStatus.WAITING -> 0f
        JobStatus.RUNNING -> (step?.let { it.ordinal + 1f } ?: 0f) / (BuildStep.entries.size + 1f)
        else -> 1f
    }

@Composable
fun BuildRunning(app: BuilderApp, state: HomeState, projects: List<AppProject>, tabs: @Composable (Boolean) -> Unit) {
    val builds = app.builds
    val jobs = builds.jobs
    val done = jobs.count { it.status != JobStatus.WAITING && it.status != JobStatus.RUNNING }
    val current = jobs.firstOrNull { it.status == JobStatus.RUNNING }
    val step = current?.step?.label ?: if (current != null || done == 0) "Starting…" else "Finishing…"
    ScreenFrame(
        head = {
            Title("Build ${builds.buildNumber}")
            Text("${elapsedText(builds.startedAt)} elapsed", Modifier.weight(1f).padding(top = 4.dp), color = palette.soft, maxLines = 1)
            Btn(if (state.details) "Show icons" else "Details", { state.details = !state.details })
        },
        dock = {
            DockActions {
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text("Building ${minOf(done + 1, jobs.size)} of ${jobs.size}", style = Type.strong, maxLines = 1)
                    val text = if (current != null) "${labelOf(current.project, projects)} · $step" else step
                    Text(text, style = Type.small, color = palette.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Btn("Cancel", builds::cancel)
            }
            tabs(false)
        },
    ) {
        if (state.details) Sheet(gap = 18.dp) { BuildDetails(app, jobs, current, projects) }
        else IconGrid {
            items(projects, key = { it.folder }) { project ->
                val job = jobs.firstOrNull { it.project.folder == project.folder }
                AppIcon(
                    app, project, labelOf(project, projects),
                    ring = when (job?.status) {
                        null -> Ring.None
                        JobStatus.DONE -> Ring.Solid(palette.ok)
                        JobStatus.FAILED, JobStatus.CANCELLED -> Ring.Solid(palette.bad)
                        JobStatus.RUNNING -> Ring.Progress(job.share)
                        JobStatus.WAITING -> Ring.Solid(palette.rest)
                    },
                    badge = job?.let { statusBadge(it.status, palette.ground) },
                    faded = job == null,
                )
            }
        }
    }
}

/** The badge of a finished app; null while it waits or builds. */
@Composable
private fun statusBadge(status: JobStatus, border: Color): (@Composable () -> Unit)? = when (status) {
    JobStatus.DONE -> ({ Badge(AppIcons.CheckBold, palette.ok, palette.onOk, border) })
    JobStatus.FAILED -> ({ Badge(AppIcons.CrossBold, palette.bad, palette.onBad, border) })
    JobStatus.CANCELLED -> ({ Badge(AppIcons.CrossBold, palette.soft, palette.sheet, border) })
    else -> null
}

/** "0:00:07", counting while it is shown. */
@Composable
private fun elapsedText(startedAt: Long): String {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(startedAt) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(500)
        }
    }
    val s = ((now - startedAt) / 1000).coerceAtLeast(0)
    return "%d:%02d:%02d".format(Locale.ROOT, s / 3600, s / 60 % 60, s % 60)
}

@Composable
private fun BuildDetails(app: BuilderApp, jobs: List<BuildJob>, current: BuildJob?, projects: List<AppProject>) {
    if (current == null) Text("Finishing…", color = palette.soft)
    else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            RingTile(Ring.Progress(current.share), size = 98.dp, width = 7.dp) { ProjectTile(app, current.project, 84.dp) }
            Column(Modifier.weight(1f)) {
                Text(current.project.appName, style = Type.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${current.project.folder} · v${current.project.versionName}", color = palette.soft)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
            val at = current.step?.ordinal ?: -1
            for (step in BuildStep.entries) StepRow(step.label, done = step.ordinal < at, now = step.ordinal == at)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (job in jobs) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(labelOf(job.project, projects), Modifier.width(92.dp), style = Type.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val color = when (job.status) {
                JobStatus.DONE -> palette.ok
                JobStatus.FAILED, JobStatus.CANCELLED -> palette.bad
                else -> palette.pri
            }
            Track(job.share, color, Modifier.weight(1f))
            val text = when (job.status) {
                JobStatus.WAITING -> "Waiting"
                JobStatus.RUNNING -> "Building…"
                JobStatus.DONE -> "Built in ${secondsText(job.seconds)}"
                JobStatus.FAILED -> "Failed"
                JobStatus.CANCELLED -> "Cancelled"
            }
            Text(text, Modifier.width(92.dp), style = Type.small, color = palette.soft, textAlign = TextAlign.End, maxLines = 1)
        }
    }
}

@Composable
private fun StepRow(label: String, done: Boolean, now: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val line = if (done) palette.ok else if (now) palette.pri else palette.rest
        Box(
            Modifier.size(22.dp).clip(CircleShape).background(if (done) palette.ok else Color.Transparent).border(2.dp, line, CircleShape),
            contentAlignment = Alignment.Center,
        ) { if (done) Icon(AppIcons.CheckBold, contentDescription = "Done", tint = palette.onOk, modifier = Modifier.size(12.dp)) }
        Text(label, style = if (now) Type.strong else Type.body, color = if (done || now) palette.ink else palette.soft)
    }
}

private fun secondsText(seconds: Double) = "%.1f s".format(Locale.ROOT, seconds)

//========== RESULTS ==========

@Composable
fun BuildResults(
    app: BuilderApp,
    projects: List<AppProject>,
    tabs: @Composable (Boolean) -> Unit,
    onMore: () -> Unit,
    onRetry: (String) -> Unit,
) {
    val context = LocalContext.current
    val builds = app.builds
    val jobs = builds.jobs
    val done = jobs.filter { it.status == JobStatus.DONE }
    val title = when {
        jobs.any { it.status == JobStatus.CANCELLED } -> "Build cancelled"
        done.size == jobs.size -> if (done.size == 1) "Your APK is ready" else "All ${done.size} APKs are ready"
        else -> "${done.size} of ${jobs.size} APKs ready"
    }
    ScreenFrame(
        head = {
            Title(title, Modifier.weight(1f))
            Text("Build ${builds.buildNumber}", Modifier.padding(top = 4.dp, end = 6.dp), color = palette.soft, maxLines = 1)
        },
        dock = {
            DockActions {
                Btn("Build more", onMore, Modifier.weight(1f))
                if (done.isNotEmpty()) Btn(
                    if (done.size == 1) "Share" else "Share all",
                    { context.startActivity(builds.shareIntent(done.mapNotNull { it.output })) },
                    Modifier.weight(1f), Kind.OK,
                )
            }
            tabs(true)
        },
    ) {
        Sheet(gap = 8.dp, inset = 16.dp) {
            for (job in jobs) ResultRow(app, job, projects, onRetry)
            if (done.isNotEmpty()) {
                Spacer(Modifier.weight(1f))
                Note(
                    "The first time, Android asks to allow installs from this app. Turn it on once, then tap Install again.",
                    palette.well, palette.ink, AppIcons.Info,
                )
            }
        }
    }
}

@Composable
private fun ResultRow(app: BuilderApp, job: BuildJob, projects: List<AppProject>, onRetry: (String) -> Unit) {
    val context = LocalContext.current
    val project = job.project
    val name = labelOf(project, projects)
    val file = job.output
    Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box {
                Box(Modifier.padding(top = 5.dp, end = 5.dp)) { ProjectTile(app, project, 44.dp) }
                Box(Modifier.align(Alignment.TopEnd)) { statusBadge(job.status, palette.sheet)?.invoke() }
            }
            Column(Modifier.weight(1f)) {
                Text(name, style = Type.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val detail = when (job.status) {
                    JobStatus.DONE -> secondsText(job.seconds) + (file?.let { " · " + com.webview.builder.build.BuiltApk(it).sizeText } ?: "")
                    JobStatus.FAILED -> "Failed"
                    else -> "Cancelled"
                }
                Text(detail, style = Type.small, color = palette.soft, maxLines = 1)
            }
            if (file != null) {
                IconBtn(AppIcons.Share, "Share $name", { context.startActivity(app.builds.shareIntent(listOf(file))) }, small = true)
                Btn("Install", { install(context, app, file) }, kind = Kind.PRIMARY, small = true)
            }
            if (job.status == JobStatus.FAILED) Btn("Retry", { onRetry(project.folder) }, kind = Kind.BAD, small = true)
        }
        if (job.status == JobStatus.FAILED) BadNote(job.error.orEmpty())
    }
}

/** Opens the system installer, or first the setting that allows it. */
fun install(context: Context, app: BuilderApp, file: File) {
    app.builds.install(file)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
