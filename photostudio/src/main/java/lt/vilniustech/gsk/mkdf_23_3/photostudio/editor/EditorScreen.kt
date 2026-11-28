package lt.vilniustech.gsk.mkdf_23_3.photostudio.editor

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.FilterFrames
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.core.content.ContextCompat
import lt.vilniustech.gsk.mkdf_23_3.designsystem.SpaceFox
import lt.vilniustech.gsk.mkdf_23_3.photostudio.R
import lt.vilniustech.gsk.mkdf_23_3.photostudio.StudioConfig
import lt.vilniustech.gsk.mkdf_23_3.photostudio.StudioViewModel
import lt.vilniustech.gsk.mkdf_23_3.photostudio.Tool

private enum class Panel { NONE, STICKERS, FRAMES, COLOR, FILTERS }

private val PALETTE = listOf(
    SpaceFox.Orange, SpaceFox.Violet, SpaceFox.Cyan, Color.White,
    Color(0xFF1A1030), Color(0xFFFF4F7B), Color(0xFFFFC531), Color(0xFF4CD964),
)

/** Photo editor: the photo with every edit on top, a tool bar, and the panel of the active tool. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(vm: StudioViewModel, config: StudioConfig, onBack: () -> Unit, onOpenHistory: () -> Unit) {
    val context = LocalContext.current
    var panel by rememberSaveable { mutableStateOf(Panel.NONE) }
    var showTextDialog by rememberSaveable { mutableStateOf(false) }
    var confirmLeave by rememberSaveable { mutableStateOf(false) }

    val emailSubject = stringResource(R.string.studio_email_subject)
    val emailBody = stringResource(R.string.studio_email_body, config.stamp)
    // Android 9 and older need the storage permission to write to Pictures/.
    val askStorage = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.save(config.album) else vm.message(R.string.studio_message_save_failed)
    }
    val save = {
        val needsPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) askStorage.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) else vm.save(config.album)
    }
    val leave = { if (vm.canUndo) confirmLeave = true else onBack() }
    BackHandler(onBack = leave)

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            TopActions(vm, config, onBack = leave, onSave = save, onEmail = { vm.email(context, config.stamp, emailSubject, emailBody) }, onOpenHistory = onOpenHistory)
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val wide = maxWidth > maxHeight && maxWidth >= 600.dp
                val tools = @Composable {
                    ToolBar(vm, panel, onPanel = { panel = if (panel == it) Panel.NONE else it }, onText = { showTextDialog = true })
                }
                if (wide) {
                    Row(Modifier.fillMaxSize()) {
                        EditorCanvas(vm, Modifier.weight(1f).fillMaxHeight())
                        Column(
                            Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SelectedLayerPanel(vm)
                            PanelContent(vm, panel)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) { tools() }
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        EditorCanvas(vm, Modifier.weight(1f).fillMaxWidth())
                        SelectedLayerPanel(vm)
                        PanelContent(vm, panel)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp)) { tools() }
                    }
                }
            }
        }
        if (vm.busy) {
            Box(Modifier.fillMaxSize().background(Color(0x88000000)), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = SpaceFox.Orange)
            }
        }
    }

    if (showTextDialog) {
        TextDialog(onAdd = { vm.addText(it); showTextDialog = false }, onDismiss = { showTextDialog = false })
    }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(stringResource(R.string.studio_leave_title)) },
            text = { Text(stringResource(R.string.studio_leave_text)) },
            confirmButton = { TextButton(onClick = { confirmLeave = false; onBack() }) { Text(stringResource(R.string.studio_action_discard)) } },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text(stringResource(R.string.studio_action_cancel)) } },
        )
    }
}

@Composable
private fun TopActions(
    vm: StudioViewModel,
    config: StudioConfig,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onEmail: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.studio_action_back)) }
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.End) {
            IconButton(onClick = vm::undo, enabled = vm.canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.studio_action_undo)) }
            IconButton(onClick = vm::redo, enabled = vm.canRedo) { Icon(Icons.AutoMirrored.Filled.Redo, stringResource(R.string.studio_action_redo)) }
            IconButton(onClick = onOpenHistory) { Icon(Icons.Default.Collections, stringResource(R.string.studio_action_history)) }
            IconButton(onClick = onSave) { Icon(Icons.Default.Save, stringResource(R.string.studio_action_save)) }
            IconButton(onClick = onEmail) { Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.studio_action_email)) }
            config.onUseAsProfilePhoto?.let { use ->
                IconButton(onClick = { vm.export(use) }) {
                    Icon(Icons.Default.AccountCircle, stringResource(R.string.studio_action_use_as_profile), tint = SpaceFox.Orange)
                }
            }
        }
    }
}

/** The photo, its layers, and all touch handling: draw with a finger, or select, drag, pinch and twist layers. */
@Composable
private fun EditorCanvas(vm: StudioViewModel, modifier: Modifier) {
    val image = vm.filteredPhoto
    val density = LocalDensity.current
    var area by remember { mutableStateOf(Size.Zero) }
    val photoRect = if (image == null) Rect.Zero else fitRect(Size(image.width.toFloat(), image.height.toFloat()), area)
    val currentRect by rememberUpdatedState(photoRect)
    val touchSlop = with(density) { 14.dp.toPx() }

    Box(
        modifier
            .clipToBounds()
            .onSizeChanged { area = it.toSize() }
            .pointerInput(vm.tool) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val rect = currentRect
                    if (rect.width <= 0f) return@awaitEachGesture
                    fun toPhoto(p: Offset) = Offset((p.x - rect.left) / rect.width, (p.y - rect.top) / rect.height)

                    if (vm.tool == Tool.DRAW) {
                        var stroke = Layer.Stroke(vm.nextId(), listOf(toPhoto(down.position)), vm.color, vm.lineWidth)
                        vm.preview(vm.doc.add(stroke))
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            stroke = stroke.copy(points = stroke.points + toPhoto(change.position))
                            vm.preview(vm.doc.replace(stroke))
                            change.consume()
                        }
                        vm.endGesture()
                    } else {
                        var layer = hitTest(vm.doc, down.position, rect, vm.stickers, touchSlop)
                        vm.selectedId = layer?.id
                        if (layer == null) return@awaitEachGesture
                        do {
                            val event = awaitPointerEvent()
                            val pan = event.calculatePan()
                            val zoom = event.calculateZoom()
                            val rotation = event.calculateRotation()
                            if (pan != Offset.Zero || zoom != 1f || rotation != 0f) {
                                layer = transform(layer!!, Offset(pan.x / rect.width, pan.y / rect.height), zoom, rotation)
                                vm.preview(vm.doc.replace(layer!!))
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                        vm.endGesture()
                    }
                }
            },
    ) {
        if (image != null) {
            Canvas(Modifier.fillMaxSize()) {
                drawImage(
                    image,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(image.width, image.height),
                    dstOffset = IntOffset(photoRect.left.toInt(), photoRect.top.toInt()),
                    dstSize = IntSize(photoRect.width.toInt(), photoRect.height.toInt()),
                )
                clipRect(photoRect.left, photoRect.top, photoRect.right, photoRect.bottom) {
                    drawLayers(vm.doc, photoRect, vm.stickers, vm.selectedId)
                }
            }
        } else {
            CircularProgressIndicator(Modifier.align(Alignment.Center), color = SpaceFox.Orange)
        }
    }
}

/** Moves a layer by [delta] (photo units), scales it by [zoom] and turns stickers by [rotation] degrees. */
private fun transform(layer: Layer, delta: Offset, zoom: Float, rotation: Float): Layer = when (layer) {
    is Layer.Image -> layer.copy(center = layer.center + delta, size = (layer.size * zoom).coerceIn(0.04f, 2f), rotation = layer.rotation + rotation)
    is Layer.Text -> layer.copy(center = layer.center + delta, size = (layer.size * zoom).coerceIn(0.02f, 0.3f))
    is Layer.Frame -> layer.copy(center = layer.center + delta, size = (layer.size * zoom).coerceIn(0.15f, 1.2f))
    is Layer.Stroke -> layer.copy(points = layer.points.map { it + delta })
}

@Composable
private fun ToolBar(vm: StudioViewModel, panel: Panel, onPanel: (Panel) -> Unit, onText: () -> Unit) {
    ToolButton(Icons.Default.PanTool, R.string.studio_tool_select, selected = vm.tool == Tool.SELECT && panel == Panel.NONE) {
        vm.tool = Tool.SELECT
        onPanel(Panel.NONE)
    }
    ToolButton(Icons.Default.Brush, R.string.studio_tool_draw, selected = vm.tool == Tool.DRAW) {
        vm.tool = if (vm.tool == Tool.DRAW) Tool.SELECT else Tool.DRAW
        vm.selectedId = null
        if (vm.tool == Tool.DRAW && panel != Panel.COLOR) onPanel(Panel.COLOR)
    }
    ToolButton(Icons.Default.EmojiEmotions, R.string.studio_tool_stickers, selected = panel == Panel.STICKERS) { onPanel(Panel.STICKERS) }
    ToolButton(Icons.Default.TextFields, R.string.studio_tool_text, selected = false, onClick = onText)
    ToolButton(Icons.Default.FilterFrames, R.string.studio_tool_frame, selected = panel == Panel.FRAMES) { onPanel(Panel.FRAMES) }
    ToolButton(Icons.Default.Palette, R.string.studio_tool_color, selected = panel == Panel.COLOR) { onPanel(Panel.COLOR) }
    ToolButton(Icons.Default.AutoFixHigh, R.string.studio_tool_filter, selected = panel == Panel.FILTERS) { onPanel(Panel.FILTERS) }
    ToolButton(Icons.Default.Pets, R.string.studio_tool_fox, selected = false, accent = true, onClick = vm::foxify)
}

@Composable
private fun ToolButton(icon: ImageVector, label: Int, selected: Boolean, accent: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .width(68.dp)
            .background(if (selected) colors.primary.copy(alpha = 0.18f) else Color.Transparent, MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = if (selected || accent) colors.primary else colors.onSurface)
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) colors.primary else colors.onSurfaceVariant,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}

/** Size slider and delete button for the selected sticker, text, frame or stroke. */
@Composable
private fun SelectedLayerPanel(vm: StudioViewModel) {
    val layer = vm.doc.layer(vm.selectedId) ?: return
    val range = when (layer) {
        is Layer.Image -> 0.04f..1.5f
        is Layer.Text -> 0.02f..0.3f
        is Layer.Frame -> 0.15f..1.2f
        is Layer.Stroke -> null
    }
    val size = when (layer) {
        is Layer.Image -> layer.size
        is Layer.Text -> layer.size
        is Layer.Frame -> layer.size
        is Layer.Stroke -> 0f
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (range != null) {
            Text(stringResource(R.string.studio_label_size), style = MaterialTheme.typography.labelMedium)
            Slider(
                value = size.coerceIn(range),
                onValueChange = vm::resizeSelected,
                onValueChangeFinished = vm::endGesture,
                valueRange = range,
                modifier = Modifier.weight(1f),
            )
        } else {
            Text(stringResource(R.string.studio_hint_move_stroke), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        }
        IconButton(onClick = vm::deleteSelected) {
            Icon(Icons.Default.Delete, stringResource(R.string.studio_action_delete), tint = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun PanelContent(vm: StudioViewModel, panel: Panel) {
    when (panel) {
        Panel.NONE -> Unit
        Panel.STICKERS -> Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Sticker.entries.forEach { sticker ->
                Box(
                    Modifier
                        .size(72.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.small)
                        .clickable { vm.addSticker(sticker) }
                        .padding(8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(painterResource(sticker.image), contentDescription = stringResource(sticker.label))
                }
            }
        }
        Panel.FRAMES -> Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FrameStyle.entries.forEach { style ->
                    OutlinedButton(onClick = { vm.addFrame(style) }, shape = MaterialTheme.shapes.small) { Text(stringResource(style.label)) }
                }
            }
            Text(stringResource(R.string.studio_hint_frame), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Panel.COLOR -> Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PALETTE.forEach { swatch ->
                    val chosen = swatch == vm.color
                    Box(
                        Modifier
                            .size(36.dp)
                            .border(if (chosen) 3.dp else 1.dp, if (chosen) Color.White else Color(0x66FFFFFF), CircleShape)
                            .padding(4.dp)
                            .background(swatch, CircleShape)
                            .clickable { vm.pickColor(swatch) },
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.studio_label_line_width), style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = vm.lineWidth,
                    onValueChange = vm::changeLineWidth,
                    onValueChangeFinished = vm::endGesture,
                    valueRange = 0.004f..0.06f,
                    modifier = Modifier.weight(1f),
                )
                // Preview dot at the current colour and thickness.
                Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size((4 + vm.lineWidth * 500).dp.coerceAtMost(34.dp)).background(vm.color, CircleShape))
                }
            }
        }
        Panel.FILTERS -> Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PhotoFilter.entries.forEach { filter ->
                FilterChip(
                    selected = vm.doc.filter == filter,
                    onClick = { vm.setFilter(filter) },
                    label = { Text(stringResource(filter.label)) },
                    shape = MaterialTheme.shapes.small,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TextDialog(onAdd: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val presets = listOf(R.string.studio_greeting_hello, R.string.studio_greeting_birthday, R.string.studio_greeting_holidays, R.string.studio_greeting_fox).map { stringResource(it) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.studio_text_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, label = { Text(stringResource(R.string.studio_text_dialog_label)) })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    presets.forEach { preset -> FilterChip(selected = text == preset, onClick = { text = preset }, label = { Text(preset) }) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(text) }, enabled = text.isNotBlank()) { Text(stringResource(R.string.studio_action_add)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.studio_action_cancel)) } },
    )
}
