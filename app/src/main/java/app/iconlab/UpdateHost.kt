package app.iconlab

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import java.io.File

/** One-slot hand-off from the Settings update button to the offer dialog. */
object ManualUpdate {
    var offer by mutableStateOf<UpdateInfo?>(null)
}

private sealed interface UpdateUi {
    data class Offer(val info: UpdateInfo) : UpdateUi
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateUi
    data class Failed(val message: String) : UpdateUi
}

private var checkedThisProcess = false

/** The always-on update check: asks GitHub once per cold open, offers the update, and stays quiet when offline. Adapted from BingeMote. */
@Composable
fun UpdateHost() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("ui", Context.MODE_PRIVATE) }
    var updateUi by remember { mutableStateOf<UpdateUi?>(null) }
    var updateJob by remember { mutableStateOf<Job?>(null) }
    val current = remember { Updater.currentVersion(context) }

    fun launchInstaller(f: File) {
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", f)
            context.startActivity(
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            )
        } catch (e: Exception) { updateUi = UpdateUi.Failed("Could not open the installer.") }
    }

    fun startUpdate(info: UpdateInfo) {
        updateUi = UpdateUi.Downloading(info, 0f)
        updateJob = scope.launch {
            try {
                val f = withContext(Dispatchers.IO) {
                    val existing = File(Updater.updateDir(context), "IconLab-update.apk")
                    if (existing.exists()) {
                        try { Updater.verify(context, existing); return@withContext existing } catch (e: Exception) { existing.delete() }
                    }
                    val file = Updater.download(context, info, { pr -> updateUi = UpdateUi.Downloading(info, pr.coerceIn(0f, 1f)) }, { !isActive })
                    try { Updater.verify(context, file) } catch (e: Updater.Failure) { file.delete(); throw e }
                    file
                }
                updateUi = null
                if (context.packageManager.canRequestPackageInstalls()) launchInstaller(f)
                else {
                    updateUi = UpdateUi.Failed("Allow Icon Lab to install updates, then check for updates again in Settings.")
                    context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
                }
            } catch (e: Updater.Failure) {
                updateUi = if (e.msg == "cancelled") null else UpdateUi.Failed(e.msg)
            } catch (e: CancellationException) {
                Updater.clean(context); updateUi = null
            } catch (e: Exception) {
                Updater.clean(context); updateUi = UpdateUi.Failed("The update could not be installed.")
            }
        }
    }

    LaunchedEffect(Unit) {
        if (checkedThisProcess) return@LaunchedEffect
        checkedThisProcess = true
        val info = withContext(Dispatchers.IO) { Updater.check(current) } ?: return@LaunchedEffect
        if (info.versionName == prefs.getString("skipped_update", null)) return@LaunchedEffect
        updateUi = UpdateUi.Offer(info)
    }

    // A manual ask always shows the offer, even for a version skipped before.
    LaunchedEffect(ManualUpdate.offer) {
        ManualUpdate.offer?.let { updateUi = UpdateUi.Offer(it); ManualUpdate.offer = null }
    }

    updateUi?.let { u ->
        val dialogShape = RoundedCornerShape(22.dp)   // 20 to 24dp
        when (u) {
            is UpdateUi.Offer -> AlertDialog(
                onDismissRequest = { updateUi = null },
                containerColor = C.Surface, shape = dialogShape,
                title = { Text("Icon Lab ${u.info.versionName} is available", style = T.Heading) },
                text = {
                    Column {
                        Text("You have $current.", style = T.Caption.copy(color = C.Muted))
                        if (u.info.notes.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            val maxNotes = (LocalConfiguration.current.screenHeightDp * 0.38f).dp
                            Column(Modifier.heightIn(max = maxNotes).verticalScroll(rememberScrollState())) {
                                u.info.notes.forEach {
                                    if (it.startsWith("## ")) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(it.drop(3), style = T.BodyStrong.copy(fontWeight = FontWeight.Bold))
                                    } else Text("\u2022 $it", style = T.Body.copy(color = C.Muted, fontSize = 14.sp))
                                    Spacer(Modifier.height(4.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        DialogButton("Update", primary = true) { startUpdate(u.info) }
                        Spacer(Modifier.height(8.dp))
                        DialogButton("Later") { updateUi = null }
                        Spacer(Modifier.height(8.dp))
                        DialogButton("Skip this version") { prefs.edit().putString("skipped_update", u.info.versionName).apply(); updateUi = null }
                    }
                },
                confirmButton = {},
            )
            is UpdateUi.Downloading -> AlertDialog(
                onDismissRequest = {},
                containerColor = C.Surface, shape = dialogShape,
                title = { Text("Downloading ${u.info.versionName}", style = T.Heading) },
                text = {
                    Column {
                        LinearProgressIndicator(progress = { u.progress }, modifier = Modifier.fillMaxWidth(), color = C.Accent, trackColor = C.Outline)
                        Spacer(Modifier.height(8.dp))
                        Text("${(u.progress * 100).toInt()}%", style = T.Caption.copy(color = C.Muted))
                        Spacer(Modifier.height(14.dp))
                        DialogButton("Cancel") { updateJob?.cancel() }
                    }
                },
                confirmButton = {},
            )
            is UpdateUi.Failed -> AlertDialog(
                onDismissRequest = { updateUi = null },
                containerColor = C.Surface, shape = dialogShape,
                title = { Text("Update not installed", style = T.Heading) },
                text = {
                    Column {
                        Text(u.message, style = T.Body.copy(color = C.Muted, fontSize = 14.sp))
                        Spacer(Modifier.height(14.dp))
                        DialogButton("OK", primary = true) { updateUi = null }
                    }
                },
                confirmButton = {},
            )
        }
    }
}

/** Dialog buttons: the confirm is the accent ombre button, a dismiss is a flat dark button (14dp corners, 48dp tall, 14sp bold). */
@Composable
private fun DialogButton(text: String, primary: Boolean = false, onClick: () -> Unit) {
    if (primary) PrimaryButton(text, true, Modifier.fillMaxWidth(), corner = 14.dp, minHeight = 48.dp, fontSize = 14.sp, onClick = onClick)
    else {
        val tap = rememberTap()
        val shape = RoundedCornerShape(14.dp)
        Box(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).focusRing(shape).clip(shape).background(C.HeaderBtn).clickable { tap(); onClick() },
            contentAlignment = androidx.compose.ui.Alignment.Center
        ) { Text(text, style = T.Heading.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = C.Text)) }
    }
}
