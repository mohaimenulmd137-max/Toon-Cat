package com.example.ui.screens

import android.content.Intent
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.example.domain.model.ExportAspectRatio
import com.example.domain.model.PlannedRealScene
import com.example.domain.model.RealVideoBuildState
import com.example.domain.model.RealVideoMusicMood
import com.example.domain.model.RealVideoQuality
import com.example.engine.ExportResult
import com.example.engine.StockVideoRepository
import com.example.ui.theme.NleGold
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioMint
import com.example.ui.theme.StudioObsidian

@Composable
fun RealVideoStudioScreen(
    buildState: RealVideoBuildState,
    onSearchOnly: (String, RealVideoQuality, ExportAspectRatio, Int?) -> Unit,
    onAutoBuildAndStitch: (String, RealVideoQuality, ExportAspectRatio, RealVideoMusicMood, Int?) -> Unit,
    onStitchPrepared: (List<PlannedRealScene>, RealVideoQuality, ExportAspectRatio, RealVideoMusicMood, String) -> Unit,
    onCycleSceneCandidate: (Int) -> Unit,
    onSaveToGallery: (ExportResult) -> Unit,
    onCancel: () -> Unit,
    onReset: () -> Unit
) {
    val context = LocalContext.current
    var scriptText by remember {
        mutableStateOf(
            "দৃশ্য ১: সকালে সবুজ গ্রাম ও নদীর ঘাটে সূর্যোদয়।\nদৃশ্য ২: বাজারে মানুষের কেনাকাটা ও তাজা সবজি।\nদৃশ্য ৩: সন্ধ্যায় শহরের রাস্তায় বৃষ্টি ও আলো।"
        )
    }
    var quality by remember { mutableStateOf(RealVideoQuality.HD_720P) }
    var aspectRatio by remember { mutableStateOf(ExportAspectRatio.LANDSCAPE_16_9) }
    var musicMood by remember { mutableStateOf(RealVideoMusicMood.AMBIENT) }
    var selectedDurationSec by remember { mutableStateOf<Int?>(null) }

    val durationOptions = remember {
        listOf(
            null to "অটো",
            30 to "৩০ সে.",
            60 to "১ মি.",
            180 to "৩ মি.",
            300 to "৫ মি.",
            600 to "১০ মি."
        )
    }

    val samplePrompts = remember {
        listOf(
            "বাংলাদেশ প্রকৃতি" to "দৃশ্য ১: ভোরের সবুজ গ্রাম ও নদীর ঘাটে নৌকা।\nদৃশ্য ২: পাহাড়ি ঝরনা ও বন।\nদৃশ্য ৩: বিকেলে সোনালি সূর্যাস্ত, পুরো ভিডিও ১ মিনিট",
            "মহাকাশ ও বিজ্ঞান" to "দৃশ্য ১: মহাকাশে রকেট উৎক্ষেপণ ও তারা।\nদৃশ্য ২: চাঁদ ও গ্রহের অদেখা দৃশ্য।\nদৃশ্য ৩: সমুদ্রের তলদেশে প্রবাল ও মাছ, পুরো ভিডিও ২ মিনিট",
            "শহর ও বৃষ্টি গল্প" to "দৃশ্য ১: ব্যস্ত শহরের রাস্তা ও গাড়ি।\nদৃশ্য ২: রাস্তায় বৃষ্টি ও চায়ের দোকানে আড্ডা।\nদৃশ্য ৩: রাতের ঝলমলে শহর, পুরো ভিডিও ১ মিনিট",
            "ভ্রমণ ডকুমেন্টারি" to "দৃশ্য ১: রেলস্টেশন ও ট্রেন যাত্রা।\nদৃশ্য ২: বরফের পাহাড় ও তুষারপাত।\nদৃশ্য ৩: মরুভূমি ও ক্যাম্পফায়ার রাত, পুরো ভিডিও ৩ মিনিট"
        )
    }

    val isBusy = buildState is RealVideoBuildState.Searching || buildState is RealVideoBuildState.Assembling
    val hasPexelsOrPixabay = StockVideoRepository.hasPexelsKey() || StockVideoRepository.hasPixabayKey()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.VideoLibrary, contentDescription = null, tint = StudioCyan, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("রিয়েল ভিডিও অটো-এডিটর (আলাদা মোড)", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "লেখা অনুযায়ী অনলাইন থেকে ফ্রি বাস্তব ভিডিও খুঁজে, এডিট ও জোড়া লাগিয়ে MP4 বানান",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioMint
                    )
                }
            }
        }

        item {
            Surface(
                color = if (hasPexelsOrPixabay) StudioMint.copy(alpha = 0.12f) else StudioCyan.copy(alpha = 0.12f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (hasPexelsOrPixabay) StudioMint.copy(alpha = 0.4f) else StudioCyan.copy(alpha = 0.4f),
                        RoundedCornerShape(12.dp)
                    )
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Info,
                        contentDescription = null,
                        tint = if (hasPexelsOrPixabay) StudioMint else StudioCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (hasPexelsOrPixabay) {
                            "ফ্রি স্টক সোর্স সক্রিয়: Pexels / Pixabay HD + Wikimedia Commons + Internet Archive"
                        } else {
                            "ওপেন ফ্রি ভিডিও সোর্স চালু: Wikimedia Commons ও Internet Archive (আরও HD ক্লিপ পেতে AI Studio Secrets-এ ফ্রি PEXELS_API_KEY / PIXABAY_API_KEY যোগ করতে পারেন)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFE2E8F0)
                    )
                }
            }
        }

        // Script Input Card
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("১. পুরো ভিডিওর বিবরণ বা দৃশ্য-বাই-দৃশ্য স্ক্রিপ্ট লিখুন", style = MaterialTheme.typography.titleSmall, color = StudioCyan)
                    OutlinedTextField(
                        value = scriptText,
                        onValueChange = { scriptText = it },
                        enabled = !isBusy,
                        label = { Text("গল্প / দৃশ্যের বিবরণ (বাংলা বা ইংরেজি)") },
                        placeholder = { Text("উদাহরণ:\nদৃশ্য ১: সবুজ গ্রাম ও নদী\nদৃশ্য ২: ব্যস্ত শহর ও বৃষ্টি...") },
                        minLines = 4,
                        maxLines = 9,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("real_video_script_input")
                    )
                    Text("রেডি উদাহরণ (১ ট্যাপে বসান):", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(samplePrompts) { (label, prompt) ->
                            SuggestionChip(
                                onClick = { if (!isBusy) scriptText = prompt },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        // Quality, Aspect Ratio, Duration & BGM Controls
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("২. ভিডিও কোয়ালিটি ও অটো-এডিট সেটিংস", style = MaterialTheme.typography.titleSmall, color = StudioAmber)

                    Text("ভিডিও কোয়ালিটি (সব ক্লিপ একই মানে সাজবে)", style = MaterialTheme.typography.labelMedium)
                    EnumChipRow(RealVideoQuality.entries, quality, { it.label }) {
                        if (!isBusy) quality = it
                    }

                    Text("স্ক্রিন ফরম্যাট", style = MaterialTheme.typography.labelMedium)
                    EnumChipRow(ExportAspectRatio.entries, aspectRatio, { it.label }) {
                        if (!isBusy) aspectRatio = it
                    }

                    Text("মোট ভিডিওর সময়কাল (১–১০ মিনিট পর্যন্ত)", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(durationOptions) { (sec, label) ->
                            FilterChip(
                                selected = selectedDurationSec == sec,
                                onClick = { if (!isBusy) selectedDurationSec = sec },
                                label = { Text(label) },
                                modifier = Modifier.testTag("real_dur_${sec ?: "auto"}")
                            )
                        }
                    }

                    Text("ব্যাকগ্রাউন্ড মিউজিক", style = MaterialTheme.typography.labelMedium)
                    EnumChipRow(RealVideoMusicMood.entries, musicMood, { it.label }) {
                        if (!isBusy) musicMood = it
                    }
                }
            }
        }

        // Main Action Buttons
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        onAutoBuildAndStitch(
                            scriptText,
                            quality,
                            aspectRatio,
                            musicMood,
                            selectedDurationSec
                        )
                    },
                    enabled = !isBusy && scriptText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = NleGold, contentColor = StudioObsidian),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("real_video_auto_build_btn")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("অটো খুঁজে, এডিট ও জোড়া লাগিয়ে MP4 বানান", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        onSearchOnly(scriptText, quality, aspectRatio, selectedDurationSec)
                    },
                    enabled = !isBusy && scriptText.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("real_video_search_preview_btn")
                ) {
                    Icon(Icons.Default.Search, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("আগে দৃশ্য অনুযায়ী ফ্রি ভিডিওগুলো দেখুন")
                }
            }
        }

        // State Feedback, Storyboard Preview & Final Video Player/Download
        when (buildState) {
            is RealVideoBuildState.Idle -> {}

            is RealVideoBuildState.Searching -> {
                item {
                    ProgressStatusCard(
                        title = "অনলাইনে ফ্রি রিয়েল ভিডিও খোঁজা হচ্ছে...",
                        status = buildState.status,
                        progress = buildState.progress,
                        onCancel = onCancel
                    )
                }
            }

            is RealVideoBuildState.Assembling -> {
                item {
                    ProgressStatusCard(
                        title = "ভিডিও ডাউনলোড, ট্রিম ও জোড়া লাগানো হচ্ছে...",
                        status = buildState.status,
                        progress = buildState.progress,
                        onCancel = onCancel
                    )
                }
                itemsIndexed(buildState.scenes) { _, sc ->
                    RealSceneCard(scene = sc, canSwap = false, onSwap = {})
                }
            }

            is RealVideoBuildState.ReadyToStitch -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = StudioCyan.copy(alpha = 0.12f)),
                        modifier = Modifier.border(1.dp, StudioCyan.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(buildState.infoText, style = MaterialTheme.typography.titleSmall, color = StudioCyan)
                            Button(
                                onClick = {
                                    onStitchPrepared(
                                        buildState.scenes,
                                        quality,
                                        aspectRatio,
                                        musicMood,
                                        scriptText.take(24)
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = StudioMint, contentColor = StudioObsidian),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("real_video_stitch_btn")
                            ) {
                                Icon(Icons.Default.Movie, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("এখনই সব দৃশ্য একসাথে জোড়া লাগান", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                itemsIndexed(buildState.scenes) { idx, sc ->
                    RealSceneCard(scene = sc, canSwap = sc.candidates.size > 1) {
                        onCycleSceneCandidate(idx)
                    }
                }
            }

            is RealVideoBuildState.Completed -> {
                val res = buildState.result
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        modifier = Modifier.border(1.5.dp, StudioMint, RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StudioMint)
                                Spacer(Modifier.width(8.dp))
                                Text("আপনার রিয়েল ভিডিও সম্পূর্ণ প্রস্তুত!", style = MaterialTheme.typography.titleMedium, color = StudioMint)
                            }
                            Text(
                                text = "${buildState.scenes.size}টি দৃশ্য • ${res.width}×${res.height} • ${(res.durationMs / 1000L)} সে. • ${(res.fileSizeBytes / 1024L)} KB",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFE2E8F0)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            ) {
                                AndroidView(
                                    factory = { ctx ->
                                        VideoView(ctx).apply {
                                            setVideoPath(res.localFile.absolutePath)
                                            val mc = MediaController(ctx)
                                            mc.setAnchorView(this)
                                            setMediaController(mc)
                                            setOnPreparedListener { mp ->
                                                mp.isLooping = true
                                                start()
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Button(
                                onClick = { onSaveToGallery(res) },
                                colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioObsidian),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("real_video_download_btn")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("গ্যালারিতে ডাউনলোড ও সেভ করুন (MP4)", fontWeight = FontWeight.Bold)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val shareUri = FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            res.localFile
                                        )
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "video/mp4"
                                            putExtra(Intent.EXTRA_STREAM, shareUri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "রিয়েল ভিডিও শেয়ার করুন"))
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("শেয়ার")
                                }
                                OutlinedButton(
                                    onClick = onReset,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("নতুন ভিডিও")
                                }
                            }
                        }
                    }
                }
                itemsIndexed(buildState.scenes) { _, sc ->
                    RealSceneCard(scene = sc, canSwap = false, onSwap = {})
                }
            }

            is RealVideoBuildState.Error -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = StudioCoral.copy(alpha = 0.14f)),
                        modifier = Modifier.border(1.dp, StudioCoral, RoundedCornerShape(14.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = StudioCoral)
                                Spacer(Modifier.width(8.dp))
                                Text("ভিডিও তৈরি করা যায়নি", style = MaterialTheme.typography.titleSmall, color = StudioCoral)
                            }
                            Text(buildState.message, style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = onReset, modifier = Modifier.height(48.dp)) {
                                Text("আবার চেষ্টা করুন")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgressStatusCard(
    title: String,
    status: String,
    progress: Float,
    onCancel: () -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = StudioCyan)
            Text(status, style = MaterialTheme.typography.bodySmall)
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                OutlinedButton(onClick = onCancel, modifier = Modifier.height(48.dp)) {
                    Icon(Icons.Default.Cancel, contentDescription = null, tint = StudioCoral)
                    Spacer(Modifier.width(4.dp))
                    Text("বাতিল")
                }
            }
        }
    }
}

@Composable
private fun RealSceneCard(
    scene: PlannedRealScene,
    canSwap: Boolean,
    onSwap: () -> Unit
) {
    val clip = scene.selectedClip
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = scene.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = StudioAmber,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${scene.targetDurationMs / 1000L} সে.",
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioCyan
                )
            }
            Text(
                text = scene.description,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (clip != null) {
                    "সোর্স: ${clip.source.label} • ${clip.width}×${clip.height} • সার্চ: \"${scene.searchQueryEn}\" (${scene.selectedIndex + 1}/${scene.candidates.size})"
                } else {
                    "সার্চ কীওয়ার্ড: \"${scene.searchQueryEn}\" — কোনো ক্লিপ পাওয়া যায়নি"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (clip != null) StudioMint else StudioCoral
            )
            if (canSwap) {
                FilledTonalButton(
                    onClick = onSwap,
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("অন্য ফ্রি ক্লিপ দেখুন")
                }
            }
        }
    }
}
