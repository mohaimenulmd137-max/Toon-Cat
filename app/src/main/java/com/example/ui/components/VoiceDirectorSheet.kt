package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.engine.VoiceDirectorMode
import com.example.engine.VoiceListenState
import com.example.ui.theme.NleBackground
import com.example.ui.theme.NleBorder
import com.example.ui.theme.NleGold
import com.example.ui.theme.NleSurface
import com.example.ui.theme.NleSurfaceElevated
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioMint
import com.example.ui.theme.StudioObsidian

data class VoiceDirectorReport(
    val title: String,
    val summary: String,
    val steps: List<String> = emptyList()
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceDirectorSheet(
    listenState: VoiceListenState,
    mode: VoiceDirectorMode,
    lastReport: VoiceDirectorReport?,
    onModeChange: (VoiceDirectorMode) -> Unit,
    onStartListening: (Boolean) -> Unit,
    onStopListening: () -> Unit,
    onDraftTextChange: (String) -> Unit,
    onExecuteCommand: (String, VoiceDirectorMode) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var permissionDeniedMsg by remember { mutableStateOf<String?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedMsg = null
            onStartListening(false)
        } else {
            permissionDeniedMsg = "মাইক্রোফোন অনুমতি না দিলেও নিচের বক্সে বাংলায় লিখে সব নিয়ন্ত্রণ করতে পারবেন।"
        }
    }

    fun requestOrToggleListening(append: Boolean = false) {
        if (listenState.isListening) {
            onStopListening()
            return
        }
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            permissionDeniedMsg = null
            onStartListening(append)
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NleSurface
    ) {
        VoiceDirectorContent(
            listenState = listenState,
            mode = mode,
            lastReport = lastReport,
            permissionDeniedMsg = permissionDeniedMsg,
            onModeChange = onModeChange,
            onToggleMic = { append -> requestOrToggleListening(append) },
            onDraftTextChange = onDraftTextChange,
            onExecuteCommand = onExecuteCommand,
            onDismiss = onDismiss
        )
    }
}

@Composable
fun VoiceDirectorContent(
    listenState: VoiceListenState,
    mode: VoiceDirectorMode,
    lastReport: VoiceDirectorReport?,
    permissionDeniedMsg: String? = null,
    onModeChange: (VoiceDirectorMode) -> Unit,
    onToggleMic: (Boolean) -> Unit,
    onDraftTextChange: (String) -> Unit,
    onExecuteCommand: (String, VoiceDirectorMode) -> Unit,
    onDismiss: (() -> Unit)? = null
) {
    val pulseTransition = rememberInfiniteTransition(label = "mic_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "mic_scale"
    )
    val effectiveScale = if (listenState.isListening) {
        pulseScale + (listenState.rmsDb * 0.14f)
    } else 1.0f

    val activeText = if (listenState.isListening && listenState.partialText.isNotBlank()) {
        listenState.partialText
    } else {
        listenState.recognizedText
    }

    val storyExamples = remember {
        listOf(
            "চরিত্র:\nআরিফ - নীল জ্যাকেট, হেলমেট, সাহসী\nমায়া - সাদা জ্যাকেট, হাসিখুশি\nদৃশ্য ১: মহাকাশ ও চাঁদের মাটিতে রকেট লঞ্চপ্যাড\nআরিফ: সাবধানে হাঁটবে এবং মহাকাশযান দেখাবে।\nমায়া: খুশিতে হাততালি দেবে ও কথা বলবে।\nদৃশ্য ২: রাতে মরুভূমিতে পিরামিড ও তাঁবুতে আগুন জ্বলছে\nআরিফ: আগুনের পাশে দাঁড়িয়ে গল্প করবে, পুরো ভিডিও ৫ মিনিট",
            "চরিত্র:\nবিচারক - কালো শার্ট, চশমা, গুরুগম্ভীর\nরফিক - সাদা পাঞ্জাবি, কাঁদবে\nদৃশ্য ১: আদালত কক্ষ ও ন্যায়বিচারের কাঠগড়া\nবিচারক: কথা বলবে ও হাত ইশারা করবে।\nরফিক: দুঃখী হয়ে উত্তর দেবে।\nদৃশ্য ২: মসজিদ ও ঈদগাহ প্রাঙ্গণ\nরফিক: সালাম দিয়ে খুশিতে হাত নাড়বে, পুরো ভিডিও ১০ মিনিট",
            "করিম মিয়া বাড়ি থেকে বের হবে, বউ ছেলে মেয়ে তাকে হাতের একটা প্যাকেট দেবে, সে প্যাকেট নেবে হাঁটতে হাঁটতে যাবে বাজারগঞ্জ, রাস্তায় কয়েকজনের সাথে কথা হবে সালাম দিবে, বাজারে অনেক বেচাকেনা হচ্ছে এবার দোকানদারের কাছ থেকে সবজি কিনবে দাঁড়িপাল্লা মাপে ব্যাগের ভিতর পড়ে টাকা দিয়ে বাড়ি ফিরে আসবে, পুরো ভিডিও ৩০ সেকেন্ড",
            "একটা শাড়ি পরা শিক্ষিকা স্কুলে অনেক ছাত্র-ছাত্রীদের সামনে শিক্ষা দিচ্ছে, ছাত্র-ছাত্রী বেঞ্চিতে বসে আছে, ছাত্র হাত তুলে উত্তর দেবে, তারপর চায়ের দোকানে মানুষজন আড্ডা দিচ্ছে মানুষ চা বানাচ্ছে চা খাচ্ছে চা নিচ্ছে",
            "নদীতে জাল ফেলে বেলে মাছ ধরছে, সেই মাছ ঝুড়িতে তুলে বাড়ি নিয়ে যাচ্ছে, তারপর বাজারে দাঁড়িপাল্লায় মেপে বিক্রয় করছে টাকা দিচ্ছে"
        )
    }
    val quickControlCommands = remember {
        listOf(
            "প্লে করো",
            "থামাও",
            "জুম ইন করো",
            "পুরো দৃশ্য দেখাও",
            "বৃষ্টি দাও",
            "রাত করো",
            "অটো ক্যামেরা",
            "হাত নাড়ো",
            "দৌড়াও",
            "আনডু করো",
            "এক্সপোর্ট যাও"
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 620.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = StudioCyan, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "স্মার্ট ভয়েস ও AI ডিরেক্টর",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                    Text(
                        "নিজস্ব অফলাইন সিস্টেম — মুখে বলুন, অ্যাপ চলবে ও পুরো গল্প তৈরি হবে",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioMint
                    )
                }
                if (onDismiss != null) {
                    OutlinedButton(onClick = onDismiss) {
                        Text("বন্ধ")
                    }
                }
            }
        }

        // Mode Selection Chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(VoiceDirectorMode.entries) { m ->
                    FilterChip(
                        selected = mode == m,
                        onClick = { onModeChange(m) },
                        label = { Text(m.label, maxLines = 1) },
                        modifier = Modifier.testTag("voice_mode_${m.name}")
                    )
                }
            }
        }

        // Big Pulsing Mic Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NleSurfaceElevated),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.2.dp,
                        color = if (listenState.isListening) StudioCoral else StudioCyan.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(18.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .scale(effectiveScale)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    if (listenState.isListening) listOf(StudioCoral, Color(0xFF991B1B))
                                    else listOf(StudioCyan, Color(0xFF0284C7))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Button(
                            onClick = { onToggleMic(false) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.Transparent,
                                contentColor = StudioObsidian
                            ),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier
                                .size(72.dp)
                                .testTag("voice_director_mic_btn")
                        ) {
                            Icon(
                                imageVector = if (listenState.isListening) Icons.Default.Stop else Icons.Default.Mic,
                                contentDescription = if (listenState.isListening) "শোনা থামান" else "ভয়েস নির্দেশ দিন",
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }

                    Text(
                        text = when {
                            listenState.isListening -> "শুনছি... বাংলায় আপনার গল্প বা নির্দেশ বলুন"
                            !listenState.isAvailable -> "ভয়েস সার্ভিস পাওয়া যায়নি — নিচে লিখে নির্দেশ দিন"
                            else -> "মাইকে ট্যাপ করে কথা বলুন (শুরু থেকে সব নির্দেশ)"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = if (listenState.isListening) StudioCoral else Color(0xFFE2E8F0)
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { onToggleMic(false) },
                            modifier = Modifier.testTag("voice_new_listen_btn")
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(if (listenState.isListening) "থামান" else "নতুন করে বলুন")
                        }
                        if (activeText.isNotBlank() && !listenState.isListening) {
                            OutlinedButton(
                                onClick = { onToggleMic(true) },
                                modifier = Modifier.testTag("voice_append_listen_btn")
                            ) {
                                Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("আরও যোগ করুন")
                            }
                        }
                    }

                    val err = permissionDeniedMsg ?: listenState.errorMessage
                    if (!err.isNullOrBlank()) {
                        Surface(
                            color = StudioAmber.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioAmber,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }

        // Editable Voice Transcript + Apply Button
        item {
            Text(
                "টিপস: ৫–১০ মিনিটের পূর্ণ মুভি বানাতে 'চরিত্র:' ও 'দৃশ্য ১:', 'দৃশ্য ২:' দিয়ে স্ক্রিপ্ট লিখুন। মহাকাশ, মরুভূমি, পানির নিচে, আদালত বা অদেখা যেকোনো দৃশ্য অ্যাপ নিজেই আঁকবে!",
                style = MaterialTheme.typography.labelSmall,
                color = StudioCyan
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = activeText,
                onValueChange = onDraftTextChange,
                label = { Text("বলা বা লেখা নির্দেশ / ফুল মুভি স্ক্রিপ্ট") },
                placeholder = { Text("উদাহরণ: চরিত্র:\nকরিম - পাঞ্জাবি...\nদৃশ্য ১: মহাকাশ...\nকরিম: ...") },
                minLines = 4,
                maxLines = 16,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("voice_director_input")
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onExecuteCommand(activeText, mode) },
                    enabled = activeText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = NleGold, contentColor = NleBackground),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("voice_execute_btn")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("নির্দেশ / ভিডিও তৈরি করুন", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Quick 1-Tap System Commands
        item {
            Text("এক-ট্যাপ ভয়েস সিস্টেম কমান্ড", style = MaterialTheme.typography.labelMedium, color = StudioCyan)
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(quickControlCommands) { cmd ->
                    SuggestionChip(
                        onClick = {
                            onDraftTextChange(cmd)
                            onExecuteCommand(cmd, VoiceDirectorMode.AUTO_SMART)
                        },
                        label = { Text(cmd, maxLines = 1) }
                    )
                }
            }
        }

        // Ready Natural Human Story Prompts
        item {
            Text("মুখে বলা গল্পের উদাহরণ (১ ট্যাপেই পুরো সিনেমা)", style = MaterialTheme.typography.labelMedium, color = NleGold)
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                storyExamples.forEachIndexed { idx, ex ->
                    Surface(
                        onClick = {
                            onDraftTextChange(ex)
                            onExecuteCommand(ex, VoiceDirectorMode.FULL_MOVIE_STORY)
                        },
                        color = NleSurfaceElevated,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, NleBorder, RoundedCornerShape(12.dp))
                            .testTag("voice_story_sample_$idx")
                    ) {
                        Text(
                            text = ex,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFCBD5E1),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }

        // AI Director Execution Report
        if (lastReport != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = StudioMint.copy(alpha = 0.12f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, StudioMint.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StudioMint, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(lastReport.title, style = MaterialTheme.typography.titleSmall, color = StudioMint)
                        }
                        Text(lastReport.summary, style = MaterialTheme.typography.bodySmall, color = Color.White)
                        lastReport.steps.forEach { step ->
                            Text("• $step", style = MaterialTheme.typography.bodySmall, color = Color(0xFFE2E8F0))
                        }
                    }
                }
            }
        }
    }
}
