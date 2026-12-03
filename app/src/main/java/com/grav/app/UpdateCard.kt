package com.grav.app

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.io.File

private sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: AppRelease) : UpdateState
    data class Downloading(val release: AppRelease, val progress: Float) : UpdateState
    data class Ready(val release: AppRelease, val file: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/** Settings card for manual updates from GitHub Releases. Nothing is contacted until the user taps. */
@Composable
fun UpdateCard() {
    val c = LocalGrav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<UpdateState>(UpdateState.Idle) }
    val failedGeneric = stringResource(R.string.update_failed)

    fun check() {
        state = UpdateState.Checking
        scope.launch {
            state = try {
                val latest = AppUpdater.latest()
                if (latest != null && isNewerVersion(latest.version, BuildConfig.VERSION_NAME)) {
                    UpdateState.Available(latest)
                } else {
                    UpdateState.UpToDate
                }
            } catch (e: Exception) {
                android.util.Log.w("GravUpdate", "Update check failed: $e", e)
                UpdateState.Failed(failedGeneric)
            }
        }
    }

    fun install(release: AppRelease, file: File) {
        if (AppUpdater.canInstall(context)) AppUpdater.install(context, file)
        else AppUpdater.openInstallPermission(context)
        state = UpdateState.Ready(release, file)
    }

    fun download(release: AppRelease) {
        state = UpdateState.Downloading(release, 0f)
        scope.launch {
            try {
                val file = AppUpdater.download(context, release) { p ->
                    state = UpdateState.Downloading(release, p)
                }
                install(release, file)
            } catch (e: Exception) {
                android.util.Log.w("GravUpdate", "Update download failed: $e", e)
                state = UpdateState.Failed(e.message ?: failedGeneric)
            }
        }
    }

    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), color = c.card, contentColor = c.ink) {
        Column(Modifier.animateContentSize().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(42.dp).clip(cloverShape()).background(c.primary.container),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.SystemUpdate, null, tint = c.primary.accent, modifier = Modifier.size(21.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.update_title), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(stringResource(R.string.update_version, BuildConfig.VERSION_NAME), color = c.muted, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            val s = state
            Text(
                when (s) {
                    UpdateState.Idle -> stringResource(R.string.update_privacy)
                    UpdateState.Checking -> stringResource(R.string.update_checking)
                    UpdateState.UpToDate -> stringResource(R.string.update_latest)
                    is UpdateState.Available -> stringResource(R.string.update_available, s.release.version)
                    is UpdateState.Downloading -> stringResource(R.string.update_downloading, s.release.version)
                    is UpdateState.Ready -> if (AppUpdater.canInstall(context)) stringResource(R.string.update_ready) else stringResource(R.string.update_permission)
                    is UpdateState.Failed -> s.message
                },
                color = if (s is UpdateState.Failed) c.danger else c.muted,
                fontSize = 13.sp,
                lineHeight = 18.sp,
            )
            if (s is UpdateState.Available && s.release.notes.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(s.release.notes, fontSize = 12.sp, color = c.muted, maxLines = 6)
            }
            if (s is UpdateState.Downloading) {
                Spacer(Modifier.height(12.dp))
                WavyLinearProgress(progress = s.progress, color = c.primary.accent, trackColor = c.track)
            }
            Spacer(Modifier.height(14.dp))
            when (s) {
                is UpdateState.Available -> Button(
                    onClick = { download(s.release) },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = CircleShape,
                ) { Text(stringResource(R.string.update_install, s.release.version), fontWeight = FontWeight.Bold) }
                is UpdateState.Ready -> Button(
                    onClick = { install(s.release, s.file) },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = CircleShape,
                ) { Text(stringResource(R.string.update_open_installer), fontWeight = FontWeight.Bold) }
                UpdateState.Checking, is UpdateState.Downloading -> {}
                else -> FilledTonalButton(
                    onClick = ::check,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = c.cardTonal, contentColor = c.ink),
                ) { Text(stringResource(R.string.update_check), fontWeight = FontWeight.Bold) }
            }
        }
    }
}
