package com.personal.cameracoach.ui.ideas

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.cameracoach.ideas.EmbeddingModelManager
import com.personal.cameracoach.ideas.IdeasResult
import com.personal.cameracoach.ideas.IdeasSourceMode
import com.personal.cameracoach.ideas.ImportedModelInfo
import com.personal.cameracoach.ideas.RankedMatch
import com.personal.cameracoach.ideas.ShotRecipe
import com.personal.cameracoach.ideas.StyleGalleryStore
import com.personal.cameracoach.ideas.StylePhoto
import com.personal.cameracoach.ui.theme.CameraAmber
import com.personal.cameracoach.ui.theme.CameraEmerald
import kotlinx.coroutines.Dispatchers
import com.personal.cameracoach.hunter.SobelBlueprintExtractor
import kotlinx.coroutines.withContext
import java.util.Locale

data class ShotIdeasUiState(
    val isVisible: Boolean = false,
    val sourceMode: IdeasSourceMode = IdeasSourceMode.RECIPES,
    val modelInfo: ImportedModelInfo? = null,
    val stylePhotos: List<StylePhoto> = emptyList(),
    val isBusy: Boolean = false,
    val statusText: String? = null,
    val errorText: String? = null,
    val lastResult: IdeasResult? = null,
    val activeGuidePhoto: StylePhoto? = null,
    val blueprintPhoto: StylePhoto? = null,
    val blueprintOpacity: Float = 0.20f
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShotIdeasSheet(
    state: ShotIdeasUiState,
    onDismiss: () -> Unit,
    onSelectSourceMode: (IdeasSourceMode) -> Unit,
    onImportModelClick: () -> Unit,
    onRunCoachMe: () -> Unit,
    onPickStylePhotos: () -> Unit,
    onRemoveStylePhoto: (String) -> Unit,
    onClearStylePhotos: () -> Unit,
    onToggleGuidePhoto: (StylePhoto?) -> Unit,
    onSelectBlueprintPhoto: (StylePhoto?) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0F131A),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = CameraEmerald,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Coach Me · Shot Ideas",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close",
                        tint = Color.White.copy(alpha = 0.75f)
                    )
                }
            }

            // Explicit framing badge per spec: ideas, not detected flaws
            Surface(
                color = CameraAmber.copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Creative ideas to try — not detected flaws. Runs 100% offline on CPU.",
                    color = CameraAmber,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            // Toggle: Shot Recipes (60) vs My Style (reference photos)
            SourceModeToggle(
                selected = state.sourceMode,
                styleCount = state.stylePhotos.size,
                onSelect = onSelectSourceMode
            )

            // Model status & import card
            ModelStatusCard(
                modelInfo = state.modelInfo,
                enabled = !state.isBusy,
                onImportClick = onImportModelClick
            )

            // My Style photo manager section (when My Style tab is selected)
            if (state.sourceMode == IdeasSourceMode.MY_STYLE) {
                MyStyleSection(
                    photos = state.stylePhotos,
                    activeGuideId = state.activeGuidePhoto?.id,
                    activeBlueprintId = state.blueprintPhoto?.id,
                    enabled = !state.isBusy,
                    onPickPhotos = onPickStylePhotos,
                    onRemovePhoto = onRemoveStylePhoto,
                    onClearAll = onClearStylePhotos,
                    onToggleGuide = { photo ->
                        if (state.activeGuidePhoto?.id == photo.id) {
                            onToggleGuidePhoto(null)
                        } else {
                            onToggleGuidePhoto(photo)
                        }
                    },
                    onSelectBlueprint = { photo ->
                        if (state.blueprintPhoto?.id == photo.id) {
                            onSelectBlueprintPhoto(null)
                        } else {
                            onSelectBlueprintPhoto(photo)
                        }
                    }
                )
            }

            // Primary action button
            Button(
                onClick = onRunCoachMe,
                enabled = !state.isBusy && state.modelInfo != null,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CameraEmerald,
                    contentColor = Color(0xFF052E16),
                    disabledContainerColor = Color(0xFF1E293B),
                    disabledContentColor = Color.White.copy(alpha = 0.45f)
                ),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (state.sourceMode == IdeasSourceMode.RECIPES) {
                        "Match Live Frame to 60 Shot Ideas"
                    } else {
                        "Find Top 3 My Style Guides"
                    },
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            // Progress indicator
            if (state.isBusy) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        color = CameraEmerald,
                        trackColor = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    )
                    state.statusText?.let {
                        Text(
                            text = it,
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 12.sp
                        )
                    }
                }
            }

            // Non-fatal error banner (Live Coach continues working!)
            state.errorText?.let { error ->
                Surface(
                    color = Color(0x44991B1B),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = error,
                        color = Color(0xFFFCA5A5),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Results section
            when (val result = state.lastResult) {
                is IdeasResult.Recipes -> {
                    if (state.sourceMode == IdeasSourceMode.RECIPES && result.matches.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Top 3 Ideas to Try",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = if (result.usedCacheOnly) "Cached vectors" else "Freshly indexed",
                                fontSize = 11.sp,
                                color = CameraEmerald
                            )
                        }
                        result.matches.forEachIndexed { index, match ->
                            RecipeCard(rank = index + 1, match = match)
                        }
                    }
                }

                is IdeasResult.StyleGuides -> {
                    if (state.sourceMode == IdeasSourceMode.MY_STYLE && result.matches.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Top 3 Framing Guides",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "Tap to overlay on preview",
                                fontSize = 11.sp,
                                color = CameraEmerald
                            )
                        }
                        result.matches.forEachIndexed { index, match ->
                            StyleGuideMatchCard(
                                rank = index + 1,
                                match = match,
                                isOverlayActive = state.activeGuidePhoto?.id == match.item.id,
                                isBlueprintActive = state.blueprintPhoto?.id == match.item.id,
                                onToggleOverlay = {
                                    if (state.activeGuidePhoto?.id == match.item.id) {
                                        onToggleGuidePhoto(null)
                                    } else {
                                        onToggleGuidePhoto(match.item)
                                    }
                                },
                                onTraceOverlay = {
                                    if (state.blueprintPhoto?.id == match.item.id) {
                                        onSelectBlueprintPhoto(null)
                                    } else {
                                        onSelectBlueprintPhoto(match.item)
                                    }
                                }
                            )
                        }
                    }
                }

                null -> Unit
            }
        }
    }
}

@Composable
private fun SourceModeToggle(
    selected: IdeasSourceMode,
    styleCount: Int,
    onSelect: (IdeasSourceMode) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1A202C), RoundedCornerShape(999.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ToggleTab(
            label = "Shot Ideas (60)",
            selected = selected == IdeasSourceMode.RECIPES,
            onClick = { onSelect(IdeasSourceMode.RECIPES) },
            modifier = Modifier.weight(1f)
        )
        ToggleTab(
            label = "My Style ($styleCount)",
            selected = selected == IdeasSourceMode.MY_STYLE,
            onClick = { onSelect(IdeasSourceMode.MY_STYLE) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ToggleTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) CameraEmerald else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Color(0xFF052E16) else Color.White.copy(alpha = 0.8f),
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun ModelStatusCard(
    modelInfo: ImportedModelInfo?,
    enabled: Boolean,
    onImportClick: () -> Unit
) {
    Surface(
        color = Color(0xFF161B24),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (modelInfo != null) "Model Ready" else "Import EmbeddingGemma 2",
                    color = if (modelInfo != null) CameraEmerald else Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (modelInfo != null) {
                        val mb = modelInfo.sizeBytes / (1024f * 1024f)
                        String.format(Locale.US, "%s (%.0f MB)", modelInfo.fileName, mb)
                    } else {
                        "Pick the CPU .litertlm file from ${EmbeddingModelManager.HF_MODEL_REPO} (~388 MB)"
                    },
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            OutlinedButton(
                onClick = onImportClick,
                enabled = enabled,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (modelInfo != null) "Replace" else "Import",
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun MyStyleSection(
    photos: List<StylePhoto>,
    activeGuideId: String?,
    activeBlueprintId: String?,
    enabled: Boolean,
    onPickPhotos: () -> Unit,
    onRemovePhoto: (String) -> Unit,
    onClearAll: () -> Unit,
    onToggleGuide: (StylePhoto) -> Unit,
    onSelectBlueprint: (StylePhoto) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Saved Reference Photos (${photos.size}/${StyleGalleryStore.MAX_PHOTOS})",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (photos.isNotEmpty()) {
                    TextButton(
                        onClick = onClearAll,
                        enabled = enabled,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = Color(0xFFFCA5A5),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear", color = Color(0xFFFCA5A5), fontSize = 12.sp)
                    }
                }
                OutlinedButton(
                    onClick = onPickPhotos,
                    enabled = enabled && photos.size < StyleGalleryStore.MAX_PHOTOS,
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AddPhotoAlternate,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Photos", fontSize = 12.sp)
                }
            }
        }

        if (photos.size < StyleGalleryStore.MIN_RECOMMENDED_PHOTOS) {
            Text(
                text = "Pick 5–50 favorite shots. Private resized thumbnails are saved inside the app so they remain after restarts.",
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }

        if (photos.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(photos, key = { it.id }) { photo ->
                    val bitmap = rememberStyleBitmap(photo.filePath)
                    val isGuide = photo.id == activeGuideId
                    val isBlueprint = photo.id == activeBlueprintId
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    width = if (isGuide || isBlueprint) 2.dp else 1.dp,
                                    color = if (isBlueprint) Color(0xFF38BDF8) else if (isGuide) CameraEmerald else Color.White.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .background(Color(0xFF1E293B))
                                .clickable { onToggleGuide(photo) }
                        ) {
                            if (bitmap != null) {
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = "Style reference",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(3.dp)
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.72f))
                                    .clickable(enabled = enabled) { onRemovePhoto(photo.id) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Remove photo",
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                        Surface(
                            color = if (isBlueprint) Color(0xFF0C4A6E) else Color(0xFF1A202C),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .border(
                                    1.dp,
                                    if (isBlueprint) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.2f),
                                    RoundedCornerShape(999.dp)
                                )
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onSelectBlueprint(photo) }
                        ) {
                            Text(
                                text = if (isBlueprint) "Tracing" else "Trace Overlay",
                                color = if (isBlueprint) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.85f),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecipeCard(
    rank: Int,
    match: RankedMatch<ShotRecipe>
) {
    val recipe = match.item
    val pct = ((match.score.coerceIn(0f, 1f)) * 100f).toInt()

    Surface(
        color = Color(0xFF161B24),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "#$rank",
                        color = CameraEmerald,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = recipe.title,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    color = CameraEmerald.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "${recipe.category} · $pct%",
                        color = CameraEmerald,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            recipe.steps.forEachIndexed { idx, step ->
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        text = "${idx + 1}.",
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(18.dp)
                    )
                    Text(
                        text = step,
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun StyleGuideMatchCard(
    rank: Int,
    match: RankedMatch<StylePhoto>,
    isOverlayActive: Boolean,
    isBlueprintActive: Boolean,
    onToggleOverlay: () -> Unit,
    onTraceOverlay: () -> Unit
) {
    val bitmap = rememberStyleBitmap(match.item.filePath)
    val pct = ((match.score.coerceIn(0f, 1f)) * 100f).toInt()

    Surface(
        color = Color(0xFF161B24),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isOverlayActive || isBlueprintActive) 2.dp else 1.dp,
                color = if (isBlueprintActive) Color(0xFF38BDF8) else if (isOverlayActive) CameraEmerald else Color.Transparent,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onToggleOverlay)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .aspectRatio(3f / 4f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1E293B))
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Framing guide #$rank",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Reference Match #$rank ($pct%)",
                    color = CameraEmerald,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Compare angle, distance, and placement against your saved shot.",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Layers,
                            contentDescription = null,
                            tint = if (isOverlayActive) CameraEmerald else Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isOverlayActive) "Ghost On" else "Ghost",
                            color = if (isOverlayActive) CameraEmerald else Color.White.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Surface(
                        color = if (isBlueprintActive) Color(0xFF0C4A6E) else Color(0xFF1F2937),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .border(
                                1.dp,
                                if (isBlueprintActive) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.25f),
                                RoundedCornerShape(999.dp)
                            )
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onTraceOverlay)
                    ) {
                        Text(
                            text = if (isBlueprintActive) "Tracing" else "Trace Overlay",
                            color = if (isBlueprintActive) Color(0xFF38BDF8) else Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun rememberStyleBitmap(filePath: String?): Bitmap? {
    var bitmap by remember(filePath) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(filePath) {
        bitmap = if (filePath == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching { BitmapFactory.decodeFile(filePath) }.getOrNull()
            }
        }
    }
    return bitmap
}

@Composable
fun rememberBlueprintBitmap(filePath: String?): Bitmap? {
    var bitmap by remember(filePath) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(filePath) {
        bitmap = if (filePath == null) {
            null
        } else {
            withContext(Dispatchers.Default) {
                runCatching {
                    val src = BitmapFactory.decodeFile(filePath) ?: return@runCatching null
                    try {
                        SobelBlueprintExtractor.extractBlueprintBitmap(src, maxDimPx = 360)
                    } finally {
                        if (!src.isRecycled) src.recycle()
                    }
                }.getOrNull()
            }
        }
    }
    return bitmap
}
