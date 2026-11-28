package lt.vilniustech.gsk.mkdf_23_3.dovydas.ui.booth

import android.graphics.Bitmap
import android.graphics.Paint
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import lt.vilniustech.gsk.mkdf_23_3.dovydas.R
import lt.vilniustech.gsk.mkdf_23_3.dovydas.ui.common.startExternal
import kotlin.math.min

private val PALETTE = listOf(
    Color.White, Color.Black, Color(0xFFE53935), Color(0xFFFF7A1A),
    Color(0xFFFFD600), Color(0xFF43A047), Color(0xFF1E88E5), Color(0xFF8E24AA),
)

private enum class Tool { DRAW, MOVE }

private enum class EditorDialog { STICKER, TEXT }

@Composable
fun PhotoBoothScreen(viewModel: PhotoBoothViewModel) {
    val photo = viewModel.photo
    when {
        viewModel.stage == Stage.CAMERA || photo == null -> CameraCapture(viewModel::onCaptured)
        viewModel.stage == Stage.REVIEW -> Review(photo, onRetake = viewModel::retake, onUse = viewModel::confirm)
        else -> PhotoEditor(viewModel, photo)
    }
}

@Composable
private fun Review(photo: Bitmap, onRetake: () -> Unit, onUse: () -> Unit) {
    val image = remember(photo) { photo.asImageBitmap() }
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Image(image, contentDescription = null, Modifier.weight(1f).fillMaxWidth(), contentScale = ContentScale.Fit)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onRetake, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.booth_retake)) }
            Button(onClick = onUse, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.booth_use_photo)) }
        }
    }
}

@Composable
private fun PhotoEditor(vm: PhotoBoothViewModel, photo: Bitmap) {
    var tool by rememberSaveable { mutableStateOf(Tool.DRAW) }
    var color by rememberSaveable { mutableIntStateOf(PALETTE[2].toArgb()) }
    var size by rememberSaveable { mutableFloatStateOf(0.3f) }
    var dialog by rememberSaveable { mutableStateOf<EditorDialog?>(null) }

    val center = Offset(photo.width / 2f, photo.height / 2f)
    val add: (Layer) -> Unit = { layer ->
        val e = vm.edit
        vm.commit(e.copy(layers = e.layers + layer, selected = e.layers.size))
        tool = Tool.MOVE // ready to drag it into place
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight
        val canvas = @Composable { modifier: Modifier -> PhotoCanvas(vm, photo, tool, color, size, modifier) }
        val controls = @Composable { modifier: Modifier ->
            Column(modifier.verticalScroll(rememberScrollState()).padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                EditorControls(
                    vm = vm,
                    tool = tool, onTool = { tool = it },
                    color = color, onColor = { color = it },
                    size = size, onSize = { size = it },
                    onSticker = { dialog = EditorDialog.STICKER },
                    onText = { dialog = EditorDialog.TEXT },
                    onFrame = { add(Frame(center, color, size)) },
                )
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                canvas(Modifier.weight(1f).fillMaxHeight())
                controls(Modifier.width(360.dp).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                canvas(Modifier.weight(1f).fillMaxWidth())
                controls(Modifier.fillMaxWidth())
            }
        }
    }

    when (dialog) {
        EditorDialog.STICKER -> StickerDialog(
            onDismiss = { dialog = null },
            onPick = { res ->
                dialog = null
                add(Sticker(res, center, size))
            },
        )
        EditorDialog.TEXT -> TextDialog(
            onDismiss = { dialog = null },
            onAdd = { text ->
                dialog = null
                add(Label(text, center, color, size))
            },
        )
        null -> Unit
    }
}

/** Scale and offset that fit the photo inside [container], centred. */
private fun fit(container: Size, photo: Bitmap): Pair<Float, Offset> {
    val k = min(container.width / photo.width, container.height / photo.height)
    return k to Offset((container.width - photo.width * k) / 2, (container.height - photo.height * k) / 2)
}

@Composable
private fun PhotoCanvas(vm: PhotoBoothViewModel, photo: Bitmap, tool: Tool, color: Int, size: Float, modifier: Modifier) {
    val currentColor by rememberUpdatedState(color)
    val currentSize by rememberUpdatedState(size)
    val bitmapPaint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }

    Canvas(
        modifier
            .pointerInput(tool, photo) {
                fun toPhoto(p: Offset): Offset {
                    val (k, o) = fit(this.size.toSize(), photo)
                    return (p - o) / k
                }
                if (tool == Tool.DRAW) {
                    detectDragGestures(
                        onDragStart = { p ->
                            val e = vm.edit
                            vm.commit(e.copy(layers = e.layers + Stroke(listOf(toPhoto(p)), currentColor, currentSize), selected = -1))
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val e = vm.edit
                            val stroke = e.layers.lastOrNull() as? Stroke ?: return@detectDragGestures
                            vm.replace(e.copy(layers = e.layers.dropLast(1) + stroke.copy(points = stroke.points + toPhoto(change.position))))
                        },
                    )
                } else {
                    var dragging = -1
                    detectDragGestures(
                        onDragStart = { p ->
                            val e = vm.edit
                            dragging = vm.renderer.hitTest(e.layers, photo.width, toPhoto(p))
                            if (dragging >= 0) vm.commit(e.copy(selected = dragging))
                        },
                        onDrag = { change, drag ->
                            if (dragging < 0) return@detectDragGestures
                            change.consume()
                            val k = fit(this.size.toSize(), photo).first
                            val e = vm.edit
                            vm.replace(e.copy(layers = e.layers.toMutableList().also { it[dragging] = it[dragging].moved(drag / k) }))
                        },
                        onDragEnd = { dragging = -1 },
                        onDragCancel = { dragging = -1 },
                    )
                }
            }
            .pointerInput(tool, photo) {
                if (tool != Tool.MOVE) return@pointerInput
                detectTapGestures { p ->
                    val (k, o) = fit(this.size.toSize(), photo)
                    val e = vm.edit
                    val hit = vm.renderer.hitTest(e.layers, photo.width, (p - o) / k)
                    if (hit != e.selected) vm.commit(e.copy(selected = hit))
                }
            },
    ) {
        val (k, o) = fit(this.size, photo)
        val e = vm.edit
        val base = vm.filtered ?: photo
        drawIntoCanvas { c ->
            val n = c.nativeCanvas
            n.save()
            n.translate(o.x, o.y)
            n.scale(k, k)
            n.drawBitmap(base, 0f, 0f, bitmapPaint)
            vm.renderer.draw(n, photo.width, e.layers)
            e.layers.getOrNull(e.selected)?.let { vm.renderer.drawSelection(n, photo.width, it, k) }
            n.restore()
        }
    }
}

@Composable
private fun ColumnScope.EditorControls(
    vm: PhotoBoothViewModel,
    tool: Tool, onTool: (Tool) -> Unit,
    color: Int, onColor: (Int) -> Unit,
    size: Float, onSize: (Float) -> Unit,
    onSticker: () -> Unit,
    onText: () -> Unit,
    onFrame: () -> Unit,
) {
    val context = LocalContext.current
    val edit = vm.edit
    val selected = edit.layers.getOrNull(edit.selected)
    var sliding by remember { mutableStateOf(false) }

    // Tools
    ScrollRow {
        FilterChip(tool == Tool.DRAW, onClick = { onTool(Tool.DRAW) }, label = { Text(stringResource(R.string.booth_draw)) })
        FilterChip(tool == Tool.MOVE, onClick = { onTool(Tool.MOVE) }, label = { Text(stringResource(R.string.booth_move)) })
        AssistChip(onClick = onSticker, label = { Text(stringResource(R.string.booth_sticker)) })
        AssistChip(onClick = onText, label = { Text(stringResource(R.string.booth_text)) })
        AssistChip(onClick = onFrame, label = { Text(stringResource(R.string.booth_frame)) })
        AssistChip(
            onClick = { vm.commit(edit.copy(layers = edit.layers.filterIndexed { i, _ -> i != edit.selected }, selected = -1)) },
            enabled = selected != null,
            label = { Text(stringResource(R.string.action_delete)) },
        )
    }

    // Colour: for new strokes, text and frames, and for the selected one.
    ScrollRow {
        PALETTE.forEachIndexed { i, swatch ->
            val argb = swatch.toArgb()
            val description = stringResource(R.string.booth_color, i + 1)
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(swatch)
                    .border(if (argb == color) 3.dp else 1.dp, if (argb == color) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                    .clickable {
                        onColor(argb)
                        if (selected != null && selected !is Sticker) {
                            vm.commit(edit.copy(layers = edit.layers.toMutableList().also { it[edit.selected] = selected.recolored(argb) }))
                        }
                    }
                    .semantics {
                        contentDescription = description
                        this.selected = argb == color
                    },
            )
        }
    }

    // Size: line width for drawing, size of new items, and resizes the selected one.
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.booth_size), style = MaterialTheme.typography.labelLarge)
        Slider(
            value = size,
            onValueChange = { v ->
                onSize(v)
                if (selected != null) {
                    val next = edit.copy(layers = edit.layers.toMutableList().also { it[edit.selected] = selected.resized(v) })
                    if (sliding) vm.replace(next) else vm.commit(next) // one undo step per slide
                    sliding = true
                }
            },
            onValueChangeFinished = { sliding = false },
            modifier = Modifier.padding(start = 12.dp).weight(1f),
        )
    }

    ScrollRow {
        PhotoFilter.entries.forEach { filter ->
            FilterChip(
                edit.filter == filter,
                onClick = { if (edit.filter != filter) vm.commit(edit.copy(filter = filter)) },
                label = { Text(stringResource(filter.label)) },
            )
        }
    }

    ScrollRow {
        IconButton(onClick = vm::undo, enabled = vm.canUndo) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.booth_undo))
        }
        IconButton(onClick = vm::redo, enabled = vm.canRedo) {
            Icon(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.booth_redo))
        }
        Button(onClick = {
            vm.save { where ->
                val message = if (where != null) context.getString(R.string.booth_saved, where) else context.getString(R.string.booth_save_failed)
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }) { Text(stringResource(R.string.action_save)) }
        Button(onClick = { vm.email { context.startExternal(it, R.string.error_no_email_app) } }) {
            Text(stringResource(R.string.booth_email))
        }
        OutlinedButton(onClick = {
            vm.setAsProfilePhoto { Toast.makeText(context, R.string.booth_profile_set, Toast.LENGTH_SHORT).show() }
        }) { Text(stringResource(R.string.booth_set_profile)) }
        TextButton(onClick = vm::retake) { Text(stringResource(R.string.booth_retake)) }
    }
}

@Composable
private fun ScrollRow(content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

@Composable
private fun StickerDialog(onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        title = { Text(stringResource(R.string.booth_choose_sticker)) },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                STICKERS.forEach { sticker ->
                    Image(
                        painterResource(sticker.res),
                        contentDescription = stringResource(sticker.label),
                        modifier = Modifier
                            .size(56.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(Color.White.copy(alpha = 0.15f))
                            .clickable { onPick(sticker.res) }
                            .padding(4.dp),
                    )
                }
            }
        },
    )
}

@Composable
private fun TextDialog(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    val default = stringResource(R.string.booth_greeting_default)
    var text by rememberSaveable { mutableStateOf(default) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onAdd(text.trim()) }, enabled = text.isNotBlank()) { Text(stringResource(R.string.action_add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        title = { Text(stringResource(R.string.booth_add_text)) },
        text = { OutlinedTextField(text, onValueChange = { text = it }, singleLine = true) },
    )
}
