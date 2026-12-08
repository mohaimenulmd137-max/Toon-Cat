package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AnimationProject
import com.example.domain.model.CartoonCharacter
import com.example.domain.model.LightingMood
import com.example.domain.model.MotionPreset
import com.example.domain.model.SceneBackground
import com.example.domain.model.StudioScene
import com.example.domain.model.WeatherType
import com.example.engine.ReadyStoryTemplate
import com.example.engine.StoryTemplateCatalog
import com.example.ui.theme.NleGold
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioMint
import com.example.ui.theme.StudioObsidian

@Composable
fun EasyStoryBuilderPanel(
    project: AnimationProject,
    scene: StudioScene,
    characterLibrary: List<CartoonCharacter>,
    onSwitchScene: (Int) -> Unit,
    onAddScene: (String, SceneBackground) -> Unit,
    onDuplicateScene: () -> Unit,
    onDeleteScene: (Int) -> Unit,
    onSelectCharacterInstance: (String) -> Unit,
    onAddCharacterToScene: (CartoonCharacter) -> Unit,
    onApplyQuickPosture: (MotionPreset) -> Unit,
    onScheduleCharacterAction: (String, MotionPreset, Long, Long, Int, Boolean, Boolean) -> Unit,
    onDeleteMotionClip: (String) -> Unit,
    onSeekTo: (Long) -> Unit,
    onApplyEasySceneEnvironment: (SceneBackground, LightingMood, WeatherType, Boolean) -> Unit,
    onApplyReadyStoryTemplate: (ReadyStoryTemplate) -> Unit,
    onAppendReadySceneFromTemplate: (ReadyStoryTemplate) -> Unit,
    onGoToExport: () -> Unit,
    onOpenVoiceDirector: () -> Unit = {}
) {
    var tabIdx by remember { mutableIntStateOf(0) }
    var selectedBg by remember(scene.id) { mutableStateOf(scene.background) }
    var selectedLighting by remember(scene.id) { mutableStateOf(scene.lighting) }
    var selectedWeather by remember(scene.id) { mutableStateOf(scene.weather) }
    var autoCamera by remember(scene.id) { mutableStateOf(true) }

    var actionCharId by remember(scene.id, scene.characters.size) {
        mutableStateOf(scene.characters.firstOrNull()?.id ?: "")
    }
    var selectedPreset by remember { mutableStateOf(MotionPreset.WALK) }
    var actionDirection by remember { mutableIntStateOf(1) }
    val sceneMaxSec = ((scene.durationMs / 1000f).coerceAtLeast(30f)).coerceAtMost(600f)
    var startSec by remember(scene.id) { mutableFloatStateOf(0f) }
    var endSec by remember(scene.id) { mutableFloatStateOf(4f.coerceAtMost(sceneMaxSec)) }
    var silentLipTalk by remember { mutableStateOf(false) }
    var focusCamOnAction by remember { mutableStateOf(true) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tabIdx) {
            Tab(
                selected = tabIdx == 0,
                onClick = { tabIdx = 0 },
                text = { Text("সহজ অ্যাকশন ও সময়সূচী", maxLines = 1) },
                modifier = Modifier.testTag("easy_tab_story")
            )
            Tab(
                selected = tabIdx == 1,
                onClick = { tabIdx = 1 },
                text = { Text("রেডিমেট টেমপ্লেট (${StoryTemplateCatalog.templates.size})", maxLines = 1) },
                modifier = Modifier.testTag("easy_tab_templates")
            )
        }

        if (tabIdx == 0) {
            val orderedBgs = remember {
                SceneBackground.entries
                    .filter { it != SceneBackground.CUSTOM_IMAGE && it != SceneBackground.DYNAMIC_PROCEDURAL }
                    .sortedByDescending { it.category == "বাংলাদেশ" }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 0. Voice AI Story & Command Director Shortcut
                item {
                    Button(
                        onClick = onOpenVoiceDirector,
                        colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioObsidian),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("easy_voice_director_btn")
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("মুখে বলুন — AI নিজেই দৃশ্য, চরিত্র ও ভিডিও বানাবে", fontWeight = FontWeight.Bold)
                    }
                }

                // 1. Multi-scene switcher & add/copy/delete
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("সিনেমার দৃশ্যসমূহ (${project.scenes.size}টি)", style = MaterialTheme.typography.titleSmall, color = StudioCyan)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FilledTonalButton(
                                        onClick = { onAddScene("দৃশ্য ${project.scenes.size + 1}", selectedBg) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.testTag("easy_add_scene_btn")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("নতুন দৃশ্য", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = onDuplicateScene,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "কপি", modifier = Modifier.size(13.dp))
                                    }
                                    if (project.scenes.size > 1) {
                                        IconButton(
                                            onClick = { onDeleteScene(project.activeSceneIndex) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "দৃশ্য মুছুন", tint = StudioCoral, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(project.scenes.size) { idx ->
                                    val sc = project.scenes[idx]
                                    FilterChip(
                                        selected = idx == project.activeSceneIndex,
                                        onClick = { onSwitchScene(idx) },
                                        label = {
                                            Text(
                                                "${idx + 1}. ${sc.name.take(18)}",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Background & Environment Picker + Auto Camera
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("দৃশ্যের জায়গা, আলো ও আবহাওয়া", style = MaterialTheme.typography.titleSmall, color = NleGold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(orderedBgs, key = { it.name }) { bg ->
                                    FilterChip(
                                        selected = selectedBg == bg,
                                        onClick = { selectedBg = bg },
                                        label = { Text(bg.label, maxLines = 1) }
                                    )
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(LightingMood.entries, key = { it.name }) { mood ->
                                    FilterChip(
                                        selected = selectedLighting == mood,
                                        onClick = { selectedLighting = mood },
                                        label = { Text(mood.label, maxLines = 1) }
                                    )
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(WeatherType.entries, key = { it.name }) { w ->
                                    FilterChip(
                                        selected = selectedWeather == w,
                                        onClick = { selectedWeather = w },
                                        label = { Text(w.label, maxLines = 1) }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("অ্যাকশন অনুযায়ী অটো ক্যামেরা ফোকাস", style = MaterialTheme.typography.bodySmall)
                                Switch(checked = autoCamera, onCheckedChange = { autoCamera = it })
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        onApplyEasySceneEnvironment(selectedBg, selectedLighting, selectedWeather, autoCamera)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = NleGold, contentColor = StudioObsidian),
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .testTag("easy_env_apply_btn")
                                ) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("দৃশ্য ও ক্যামেরা আপডেট", fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = onGoToExport,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("easy_go_export_btn")
                                ) {
                                    Icon(Icons.Default.Movie, contentDescription = null, tint = StudioCyan, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("সিনেমা MP4", maxLines = 1)
                                }
                            }
                        }
                    }
                }

                // 3. Visual Action & Timing Scheduler ("কে, কী করবে ও কখন থেকে কত সময়")
                item {
                    val activeChar = scene.characters.find { it.id == actionCharId } ?: scene.characters.firstOrNull()
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("চরিত্র যোগ ও অ্যাকশন সময়সূচী (ভয়েস ছাড়া ভিজুয়াল)", style = MaterialTheme.typography.titleSmall, color = StudioMint)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(characterLibrary, key = { it.id }) { ch ->
                                    OutlinedButton(
                                        onClick = { onAddCharacterToScene(ch) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("+ ${ch.name.substringBefore(" (")}", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }

                            if (scene.characters.isNotEmpty()) {
                                val charLibMap = remember(characterLibrary) { characterLibrary.associateBy { it.id } }
                                Text("কোন চরিত্র কাজ করবে?", style = MaterialTheme.typography.labelMedium, color = Color.White)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(scene.characters, key = { it.id }) { inst ->
                                        val isSel = inst.id == activeChar?.id
                                        FilterChip(
                                            selected = isSel,
                                            onClick = {
                                                actionCharId = inst.id
                                                onSelectCharacterInstance(inst.id)
                                            },
                                            label = { Text(inst.name) },
                                            leadingIcon = {
                                                charLibMap[inst.characterId]?.let { model ->
                                                    com.example.ui.components.CartoonAvatarThumb(
                                                        character = model,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }

                                Text("কী কাজ / অ্যাকশন করবে?", style = MaterialTheme.typography.labelMedium, color = Color.White)
                                val directorActions = remember {
                                    listOf(
                                        MotionPreset.WEIGH_GOODS,
                                        MotionPreset.PACK_INTO_BAG,
                                        MotionPreset.PAY_MONEY,
                                        MotionPreset.CAST_FISHING_NET,
                                        MotionPreset.POUR_TEA,
                                        MotionPreset.TEACH_BOARD,
                                        MotionPreset.GREET_SALAM,
                                        MotionPreset.GIVE_OBJECT,
                                        MotionPreset.RECEIVE_OBJECT,
                                        MotionPreset.RAISE_HAND,
                                        MotionPreset.RIDE_BIKE,
                                        MotionPreset.WALK,
                                        MotionPreset.RUN,
                                        MotionPreset.SPRINT,
                                        MotionPreset.SLIDE,
                                        MotionPreset.JUMP,
                                        MotionPreset.SOMERSAULT,
                                        MotionPreset.HANG_ROD,
                                        MotionPreset.DODGE,
                                        MotionPreset.CREEP_GAP,
                                        MotionPreset.SNATCH,
                                        MotionPreset.ROLL_PUSH,
                                        MotionPreset.TALK_SILENT,
                                        MotionPreset.PANT_SMILE,
                                        MotionPreset.TALK_ON_PHONE,
                                        MotionPreset.DRINK,
                                        MotionPreset.EAT,
                                        MotionPreset.RIDE_RICKSHAW,
                                        MotionPreset.DRIVE_CAR,
                                        MotionPreset.SIT,
                                        MotionPreset.STAND,
                                        MotionPreset.WAVE
                                    )
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(directorActions, key = { it.name }) { preset ->
                                        FilterChip(
                                            selected = selectedPreset == preset,
                                            onClick = { selectedPreset = preset },
                                            label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("দিক:", style = MaterialTheme.typography.labelMedium)
                                    FilterChip(
                                        selected = actionDirection == 1,
                                        onClick = { actionDirection = 1 },
                                        label = { Text("ডানে →") }
                                    )
                                    FilterChip(
                                        selected = actionDirection == -1,
                                        onClick = { actionDirection = -1 },
                                        label = { Text("← বামে") }
                                    )
                                    if (activeChar != null && (selectedPreset == MotionPreset.STAND || selectedPreset == MotionPreset.SIT)) {
                                        OutlinedButton(
                                            onClick = {
                                                onSelectCharacterInstance(activeChar.id)
                                                onApplyQuickPosture(selectedPreset)
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text("ভঙ্গি সেট", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }

                                val maxRangeSec = maxOf(sceneMaxSec, endSec + 5f).coerceAtMost(360f)
                                LabeledSlider(
                                    label = "কখন শুরু হবে",
                                    value = startSec.coerceIn(0f, maxRangeSec - 1f),
                                    range = 0f..(maxRangeSec - 1f),
                                    valueFormat = { formatMinutesSeconds(it.toLong() * 1000L) }
                                ) { sVal ->
                                    startSec = sVal
                                    if (endSec <= sVal + 0.5f) {
                                        endSec = (sVal + 3f).coerceAtMost(maxRangeSec)
                                    }
                                }
                                LabeledSlider(
                                    label = "কত সময় পর্যন্ত চলবে (শেষ)",
                                    value = endSec.coerceIn(startSec + 1f, maxRangeSec),
                                    range = (startSec + 1f)..maxRangeSec,
                                    valueFormat = { formatMinutesSeconds(it.toLong() * 1000L) }
                                ) { eVal ->
                                    endSec = eVal
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(2f to "+২সে.", 4f to "+৪সে.", 8f to "+৮সে.", 15f to "+১৫সে.").forEach { (durSec, lbl) ->
                                        FilterChip(
                                            selected = kotlin.math.abs((endSec - startSec) - durSec) < 0.6f,
                                            onClick = { endSec = (startSec + durSec).coerceAtMost(360f) },
                                            label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("সাথে নীরবে ঠোঁট নড়া (ভয়েস ছাড়া কথা)", style = MaterialTheme.typography.bodySmall)
                                    Switch(checked = silentLipTalk, onCheckedChange = { silentLipTalk = it })
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("এই অ্যাকশনে ক্যামেরা ফোকাস", style = MaterialTheme.typography.bodySmall)
                                    Switch(checked = focusCamOnAction, onCheckedChange = { focusCamOnAction = it })
                                }

                                Button(
                                    onClick = {
                                        activeChar?.let { ch ->
                                            val stMs = (startSec * 1000L).toLong()
                                            val enMs = (endSec * 1000L).toLong().coerceAtLeast(stMs + 600L)
                                            onScheduleCharacterAction(
                                                ch.id,
                                                selectedPreset,
                                                stMs,
                                                enMs,
                                                actionDirection,
                                                silentLipTalk,
                                                focusCamOnAction
                                            )
                                            startSec = (enMs / 1000f).coerceAtMost(355f)
                                            endSec = (startSec + 4f).coerceAtMost(360f)
                                        }
                                    },
                                    enabled = activeChar != null,
                                    colors = ButtonDefaults.buttonColors(containerColor = StudioMint, contentColor = StudioObsidian),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("easy_add_action_beat_btn")
                                ) {
                                    Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "${activeChar?.name ?: "চরিত্র"} • ${selectedPreset.label} যোগ করুন",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Chronological Visual Action Cue List ("কখন কে কী করছে")
                if (scene.motionClips.isNotEmpty()) {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("এই দৃশ্যের অ্যাকশন তালিকা (${scene.motionClips.size}টি)", style = MaterialTheme.typography.titleSmall, color = StudioCyan)
                                scene.motionClips.sortedBy { it.startTimeMs }.forEach { clip ->
                                    val ownerName = scene.characters.find { it.id == clip.characterInstanceId }?.name ?: "চরিত্র"
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${formatMinutesSeconds(clip.startTimeMs)}–${formatMinutesSeconds(clip.endTimeMs)} • $ownerName",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = NleGold
                                                )
                                                Text(
                                                    text = clip.displayName,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Row {
                                                IconButton(
                                                    onClick = {
                                                        onSelectCharacterInstance(clip.characterInstanceId)
                                                        onSeekTo(clip.startTimeMs)
                                                    },
                                                    modifier = Modifier.size(32.dp)
                                                ) {
                                                    Icon(Icons.Default.PlayArrow, contentDescription = "এখানে দেখুন", tint = StudioCyan, modifier = Modifier.size(18.dp))
                                                }
                                                IconButton(
                                                    onClick = { onDeleteMotionClip(clip.id) },
                                                    modifier = Modifier.size(32.dp)
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = "মুছুন", tint = StudioCoral, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Ready-Made Bangladeshi Story Templates
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(StoryTemplateCatalog.templates, key = { it.id }) { tmpl ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, StudioCyan.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(tmpl.title, style = MaterialTheme.typography.titleSmall, color = Color.White)
                                Surface(
                                    color = StudioAmber.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = tmpl.badgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NleGold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(tmpl.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onApplyReadyStoryTemplate(tmpl) },
                                    colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioObsidian),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sheet_template_${tmpl.id}")
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("চালু করুন", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { onAppendReadySceneFromTemplate(tmpl) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("+ দৃশ্য যোগ", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatMinutesSeconds(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
