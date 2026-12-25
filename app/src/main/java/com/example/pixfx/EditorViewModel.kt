package com.example.pixfx

import com.example.pixfx.data.IbisBrush
import android.widget.Toast
import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.PointF
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.pixfx.data.DafontRepository
import com.example.pixfx.data.ExportOptions
import com.example.pixfx.data.ExportResult
import com.example.pixfx.engine.Effect
import com.example.pixfx.engine.EffectKind
import com.example.pixfx.engine.Preset
import com.example.pixfx.engine.Solid3D
import com.example.pixfx.engine.Solid3DKind
import com.example.pixfx.engine.Solid3DSpec
import com.example.pixfx.model.Compositor
import com.example.pixfx.model.GroupType
import androidx.compose.runtime.mutableIntStateOf
import com.example.pixfx.data.Exporter
import com.example.pixfx.data.InstalledFont
import com.example.pixfx.model.EditorState
import com.example.pixfx.model.ImageFilter
import com.example.pixfx.model.Layer
import com.example.pixfx.model.LayerRenderer
import com.example.pixfx.model.LayerType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.pixfx.data.ProjectIO
import com.example.pixfx.data.ProjectMeta
import com.example.pixfx.data.ProjectStore
import com.example.pixfx.model.TemplateDef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import com.example.pixfx.model.Stickers
import com.example.pixfx.model.VectorSticker
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.min

enum class Tool { SELECT, PEN }

class EditorViewModel(app: Application) : AndroidViewModel(app) {
    var state by mutableStateOf(EditorState()); private set
    var tool by mutableStateOf(Tool.SELECT)
    var draft by mutableStateOf<List<PointF>>(emptyList()); private set
    var penColor by mutableStateOf(Color.BLACK)
    var penWidth by mutableStateOf(12f)
    var penStyle by mutableStateOf(0)
    var penOpacity by mutableStateOf(1f)

    fun importIbisBrush(uri: Uri) {
        viewModelScope.launch {
            val brush = withContext(Dispatchers.IO) {
                runCatching { IbisBrush.read(decode(uri)!!) }.getOrNull()
            }
            val app = getApplication<Application>()
            if (brush != null) { penWidth = brush.width; penOpacity = brush.opacity }
            Toast.makeText(app, if (brush != null) "Brush diimpor: ${brush.width.toInt()} px, ${(brush.opacity * 100).toInt()}%"
                else "QR brush ibisPaint tidak terbaca", Toast.LENGTH_LONG).show()
        }
    }
    var canUndo by mutableStateOf(false); private set
    var canRedo by mutableStateOf(false); private set
    var messageRes by mutableStateOf<Int?>(null)
    /** Naik setiap kali raster latar selesai -> kanvas menggambar ulang. */
    var renderTick by mutableIntStateOf(0); private set
    private var clipboard: List<Layer> = emptyList()
    var hasClipboard by mutableStateOf(false); private set
    var exporting by mutableStateOf(false); private set
    // Input controller Bluetooth (DualShock 4 / Android gamepad)
    var controllerZoom by mutableStateOf(1f)
    var controllerSettingsRequested by mutableStateOf(false)

    init { Compositor.onInvalidate = { renderTick++ } }

    val fontRepo = DafontRepository(app)
    val store = ProjectStore(app)
    var projects by mutableStateOf<List<ProjectMeta>>(emptyList()); private set
    var currentId by mutableStateOf<String?>(null); private set
    var currentName by mutableStateOf(""); private set
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var saveJob: Job? = null
    var fonts by mutableStateOf(fontRepo.installed()); private set

    private val undoStack = ArrayDeque<EditorState>()
    private val redoStack = ArrayDeque<EditorState>()
    private var pending: EditorState? = null   // snapshot untuk perubahan "live" (slider, gestur)
    private var nextId = 1L

    private fun ctxString(@StringRes id: Int) = getApplication<Application>().getString(id)

    // ---------- riwayat ----------
    private fun flags() { canUndo = undoStack.isNotEmpty(); canRedo = redoStack.isNotEmpty() }

    private fun pushHistory(snapshot: EditorState) {
        undoStack.addLast(snapshot)
        if (undoStack.size > 60) undoStack.removeFirst()
        redoStack.clear()
        flags()
        scheduleSave()
    }

    fun commitLive() {
        pending?.let { pushHistory(it) }
        pending = null
    }

    private fun mutate(f: (EditorState) -> EditorState) {
        commitLive()
        pushHistory(state)
        state = f(state)
    }

    fun undo() {
        commitLive()
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(state); state = prev; flags(); scheduleSave()
    }

    fun redo() {
        commitLive()
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(state); state = next; flags(); scheduleSave()
    }

    /** Ubah layer terpilih tanpa langsung membuat entri undo (digabung sampai [commitLive]). */
    fun live(f: (Layer) -> Layer) {
        val id = state.selectedId ?: return
        if (pending == null) pending = state
        state = state.copy(layers = state.layers.map { l ->
            if (l.id == id) f(l).let { if (it.type == LayerType.TEXT) LayerRenderer.measureText(it) else it } else l
        })
    }

    private fun change(f: (Layer) -> Layer) { commitLive(); live(f); commitLive() }

    // ---------- menambah layer ----------
    private fun add(l: Layer) = mutate { it.copy(layers = it.layers + l, selectedId = l.id) }

    fun addText() {
        val s = state
        add(LayerRenderer.measureText(Layer(
            id = nextId++, type = LayerType.TEXT, name = "Text", x = s.docW / 2f, y = s.docH / 2f,
            w = 100f, h = 100f, text = ctxString(R.string.default_text), fill = Color.BLACK, textSize = 110f,
        )))
    }

    fun addShape(type: LayerType) {
        val s = state
        val base = Layer(id = nextId++, type = type, name = type.name, x = s.docW / 2f, y = s.docH / 2f, w = 400f, h = 400f,
            fill = 0xFF3F51B5.toInt(), stroke = Color.BLACK)
        add(when (type) {
            LayerType.RECT -> base.copy(w = 520f, h = 340f, corner = 24f)
            LayerType.LINE -> base.copy(w = 600f, h = 1f, strokeWidth = 14f)
            else -> base
        })
    }

    fun addBasicShape(type: LayerType, w: Float, h: Float, corner: Float = 0f) {
        val s = state
        add(Layer(id = nextId++, type = type, name = type.name, x = s.docW / 2f, y = s.docH / 2f, w = w, h = h, fill = 0xFF2563FF.toInt(),
            stroke = Color.WHITE, corner = corner, strokeWidth = if (type == LayerType.LINE) 14f else 0f))
    }

    fun setScaleLive(v: Float) = live { it.copy(scale = v.coerceIn(0.05f, 20f)) }

    fun setStretchLive(sx: Float? = null, sy: Float? = null) = live { it.copy(sx = (sx ?: it.sx).coerceIn(0.05f, 20f), sy = (sy ?: it.sy).coerceIn(0.05f, 20f)) }

    /**
     * Tarik handle seleksi. Sudut = ubah skala proporsional. Sisi = stretch satu sumbu dengan sisi seberangnya tetap.
     * [b] adalah kondisi layer saat tarikan dimulai, jadi hasilnya stabil dan tidak menumpuk.
     */
    fun dragHandle(b: Layer, idx: Int, qx: Float, qy: Float, viewScale: Float) {
        val pad = 5f / viewScale
        val a = Math.toRadians(b.rotation.toDouble()); val ca = cos(a).toFloat(); val sa = sin(a).toFloat()
        val bw = max(b.w, 40f) / 2f; val bh = max(b.h, 40f) / 2f
        val rx = qx - b.x; val ry = qy - b.y
        val u = rx * ca + ry * sa          // posisi pointer sepanjang sumbu X layer
        val v = -rx * sa + ry * ca         // sepanjang sumbu Y layer
        val hw0 = bw * b.scale * b.sx; val hh0 = bh * b.scale * b.sy
        when (idx) {
            0, 2, 4, 6 -> {
                val ratio = Math.hypot(rx.toDouble(), ry.toDouble()).toFloat() / Math.hypot((hw0 + pad).toDouble(), (hh0 + pad).toDouble()).toFloat()
                live { it.copy(scale = (b.scale * ratio).coerceIn(0.05f, 20f)) }
            }
            3, 7 -> {
                val dir = if (idx == 3) 1f else -1f
                val fixed = -dir * hw0
                val moving = u - dir * pad
                val half = (abs(moving - fixed) / 2f).coerceIn(bw * b.scale * 0.05f, bw * b.scale * 20f)
                val center = fixed + dir * half
                live { it.copy(sx = half / (bw * b.scale), x = b.x + ca * center, y = b.y + sa * center) }
            }
            1, 5 -> {
                val dir = if (idx == 5) 1f else -1f
                val fixed = -dir * hh0
                val moving = v - dir * pad
                val half = (abs(moving - fixed) / 2f).coerceIn(bh * b.scale * 0.05f, bh * b.scale * 20f)
                val center = fixed + dir * half
                live { it.copy(sy = half / (bh * b.scale), x = b.x - sa * center, y = b.y + ca * center) }
            }
        }
    }

    /**
     * Geser urutan tumpukan layer satu langkah ([delta] > 0 = ke atas) di antara layer sejajar (satu induk).
     * Tanpa entri undo per langkah: digabung sampai [commitLive]. Mengembalikan jumlah baris tampilan yang
     * dilewati (1 + turunan sibling yang dilangkahi), 0 jika sudah mentok.
     */
    fun moveLayerLive(id: Long, delta: Int): Int {
        val l = state.layers.firstOrNull { it.id == id } ?: return 0
        val sibs = state.layers.filter { it.parentId == l.parentId }
        val i = sibs.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in sibs.indices) return 0
        val other = sibs[j]
        val a = state.layers.indexOfFirst { it.id == id }
        val b = state.layers.indexOfFirst { it.id == other.id }
        if (pending == null) pending = state
        state = state.copy(layers = state.layers.toMutableList().also { val t = it[a]; it[a] = it[b]; it[b] = t })
        return 1 + (if (other.type == LayerType.GROUP) state.descendantsOf(other.id).size else 0)
    }

    fun setFlip(h: Boolean?, v: Boolean?) = change { it.copy(flipH = h ?: it.flipH, flipV = v ?: it.flipV) }

    fun resetTransform() = change { it.copy(rotation = 0f, scale = 1f, sx = 1f, sy = 1f, flipH = false, flipV = false, x = state.docW / 2f, y = state.docH / 2f) }

    /** Ganti isi proyek dengan template (ukuran kanvas ikut template). */
    fun applyTemplate(t: TemplateDef) {
        val built = t.build(getApplication<Application>())
        commitLive()
        pushHistory(state)
        state = built
        nextId = (built.layers.maxOfOrNull { it.id } ?: 0L) + 1
    }

    fun addShapePath(name: String, d: String, color: Int, sides: Float = 1f) {
        val s = state
        add(Layer(id = nextId++, type = LayerType.SHAPE, name = name, x = s.docW / 2f, y = s.docH / 2f, w = 420f, h = 420f * sides,
            fill = color, stroke = Color.BLACK, strokeWidth = 0f, pathData = d))
    }

    fun addImage(uri: Uri) = addImages(listOf(uri))

    fun addImages(uris: List<Uri>) {
        viewModelScope.launch {
            for (uri in uris) {
                val bmp = withContext(Dispatchers.IO) { runCatching { decode(uri) }.getOrNull() }
                if (bmp == null) { messageRes = R.string.import_failed; continue }
                val s = state
                val fit = min(s.docW * 0.9f / bmp.width, s.docH * 0.9f / bmp.height)
                add(Layer(id = nextId++, type = LayerType.IMAGE, name = "Photo", x = s.docW / 2f, y = s.docH / 2f,
                    w = bmp.width * fit, h = bmp.height * fit, bitmap = bmp))
            }
        }
    }

    /** Dari beranda: buat proyek baru berukuran sama dengan foto pertama, lalu masukkan semua foto sebagai layer. */
    fun createFromImages(uris: List<Uri>, onReady: () -> Unit) {
        viewModelScope.launch {
            val bmps = withContext(Dispatchers.IO) { uris.mapNotNull { runCatching { decode(it) }.getOrNull() } }
            if (bmps.isEmpty()) { messageRes = R.string.import_failed; return@launch }
            val first = bmps.first()
            val k = min(1f, 4096f / max(first.width, first.height))
            val dw = (first.width * k).toInt(); val dh = (first.height * k).toInt()
            val layers = bmps.mapIndexed { i, b ->
                val fit = if (i == 0) dw / b.width.toFloat() else min(dw * 0.8f / b.width, dh * 0.8f / b.height)
                Layer(id = i + 1L, type = LayerType.IMAGE, name = "Photo ${i + 1}", x = dw / 2f, y = dh / 2f, w = b.width * fit, h = b.height * fit, bitmap = b)
            }
            val st = EditorState(layers = layers, docW = dw, docH = dh)
            val name = ctxString(R.string.untitled) + " " + (projects.size + 1)
            val id = withContext(Dispatchers.IO) { store.create(name, st) }
            enter(id, name, st); onReady()
        }
    }

    private fun addImageLegacy(uri: Uri) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) { runCatching { decode(uri) }.getOrNull() } ?: run {
                messageRes = R.string.save_failed; return@launch
            }
            val s = state
            val fit = min(s.docW * 0.9f / bmp.width, s.docH * 0.9f / bmp.height)
            add(Layer(id = nextId++, type = LayerType.IMAGE, name = "Photo", x = s.docW / 2f, y = s.docH / 2f,
                w = bmp.width * fit, h = bmp.height * fit, bitmap = bmp))
        }
    }

    private fun decode(uri: Uri): Bitmap? {
        val cr = getApplication<Application>().contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > 3072) sample *= 2
        val bmp = cr.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val orientation = cr.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            else -> return bmp
        }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    // ---------- pena bebas ----------
    fun penStart(x: Float, y: Float) { draft = listOf(PointF(x, y)) }
    fun penMove(x: Float, y: Float) {
        val last = draft.lastOrNull() ?: return
        if (Math.hypot((x - last.x).toDouble(), (y - last.y).toDouble()) > 3.0) draft = draft + PointF(x, y)
    }
    fun penEnd() {
        val pts = draft; draft = emptyList()
        if (pts.size < 2) return
        val minX = pts.minOf { it.x }; val maxX = pts.maxOf { it.x }
        val minY = pts.minOf { it.y }; val maxY = pts.maxOf { it.y }
        val cx = (minX + maxX) / 2; val cy = (minY + maxY) / 2
        add(Layer(id = nextId++, type = LayerType.PATH, name = "Path", x = cx, y = cy,
            w = max(maxX - minX, 1f), h = max(maxY - minY, 1f), stroke = penColor, strokeWidth = penWidth,
            points = pts.map { PointF(it.x - cx, it.y - cy) }, brush = penStyle, opacity = penOpacity))
    }

    // ---------- seleksi & transformasi ----------
    private fun topAncestor(l: Layer): Layer {
        var cur = l
        while (cur.parentId != null) cur = state.layers.firstOrNull { it.id == cur.parentId } ?: break
        return cur
    }

    private fun hiddenByAncestor(l: Layer): Boolean {
        var cur: Layer? = l
        while (cur != null) { if (!cur.visible) return true; cur = cur.parentId?.let { pid -> state.layers.firstOrNull { it.id == pid } } }
        return false
    }

    fun pickAt(x: Float, y: Float) {
        val hit = state.layers.lastOrNull { !hiddenByAncestor(it) && LayerRenderer.hit(it, x, y) }
        state = state.copy(selectedId = hit?.let { topAncestor(it).id })
    }

    fun select(id: Long) { state = state.copy(selectedId = id) }

    fun selectAdjacentLayer(delta: Int) {
        val layers = state.layers.filter { !it.locked }
        if (layers.isEmpty()) return
        val index = layers.indexOfFirst { it.id == state.selectedId }.let { if (it < 0) 0 else it }
        val next = (index + delta).mod(layers.size)
        select(layers[next].id)
    }

    fun transformSelected(dx: Float, dy: Float, zoom: Float, rotDeg: Float) {
        val sel = state.selected ?: return
        if (sel.locked) return
        if (sel.type == LayerType.GROUP) {
            if (pending == null) pending = state
            val ids = state.descendantsOf(sel.id).map { it.id }.toSet()
            val a = Math.toRadians(rotDeg.toDouble()); val ca = cos(a).toFloat(); val sa = sin(a).toFloat()
            state = state.copy(layers = state.layers.map { l ->
                when {
                    l.id == sel.id -> l.copy(x = l.x + dx, y = l.y + dy)
                    l.id in ids -> {
                        val rx = (l.x - sel.x) * zoom; val ry = (l.y - sel.y) * zoom
                        l.copy(x = sel.x + rx * ca - ry * sa + dx, y = sel.y + rx * sa + ry * ca + dy,
                            scale = (l.scale * zoom).coerceIn(0.05f, 20f), rotation = l.rotation + rotDeg)
                    }
                    else -> l
                }
            })
            return
        }
        live { it.copy(x = it.x + dx, y = it.y + dy, scale = (it.scale * zoom).coerceIn(0.05f, 20f), rotation = it.rotation + rotDeg) }
    }

    /** Salin [root] beserta seluruh turunannya dengan ID baru. */
    private fun cloneTree(root: Layer, source: List<Layer>, dx: Float, dy: Float, parent: Long?): List<Layer> {
        val newId = nextId++
        val head = root.copy(id = newId, parentId = parent, x = root.x + dx, y = root.y + dy, name = root.name)
        val kids = source.filter { it.parentId == root.id }.flatMap { cloneTree(it, source, dx, dy, newId) }
        return listOf(head) + kids
    }

    fun deleteSelected() {
        val sel = state.selected ?: return
        val ids = (state.descendantsOf(sel.id).map { it.id } + sel.id).toSet()
        mutate { it.copy(layers = it.layers.filter { l -> l.id !in ids }, selectedId = null) }
    }

    fun duplicateSelected() {
        val l = state.selected ?: return
        val copy = cloneTree(l, state.layers, 40f, 40f, l.parentId)
        mutate { it.copy(layers = it.layers + copy, selectedId = copy.first().id) }
    }

    fun copySelected() {
        val l = state.selected ?: return
        clipboard = listOf(l) + state.descendantsOf(l.id)
        hasClipboard = true
    }

    fun pasteLayer() {
        if (clipboard.isEmpty()) return
        val root = clipboard.first()
        val copy = cloneTree(root, clipboard, 30f, 30f, null)
        mutate { it.copy(layers = it.layers + copy, selectedId = copy.first().id) }
    }

    fun renameLayer(id: Long, name: String) {
        if (name.isBlank()) return
        mutate { s -> s.copy(layers = s.layers.map { if (it.id == id) it.copy(name = name.trim()) else it }) }
    }

    fun toggleLock(id: Long) = mutate { s -> s.copy(layers = s.layers.map { if (it.id == id) it.copy(locked = !it.locked) else it }) }

    fun moveOrder(delta: Int) {
        val sel = state.selected ?: return
        val sibs = state.layers.filter { it.parentId == sel.parentId }
        val i = sibs.indexOfFirst { it.id == sel.id }
        val j = i + delta
        if (i < 0 || j !in sibs.indices) return
        val a = state.layers.indexOfFirst { it.id == sel.id }
        val b = state.layers.indexOfFirst { it.id == sibs[j].id }
        mutate { s -> s.copy(layers = s.layers.toMutableList().also { val t = it[a]; it[a] = it[b]; it[b] = t }) }
    }

    // ---------- grup & mask ----------
    fun groupSelected(type: GroupType) {
        val sel = state.selected ?: return
        val g = Layer(id = nextId++, type = LayerType.GROUP, name = when (type) {
            GroupType.NORMAL -> "Group"; GroupType.MASK_ON -> "Mask On Group"; GroupType.MASK_OFF -> "Mask Off Group" },
            x = sel.x, y = sel.y, w = sel.w, h = sel.h, parentId = sel.parentId, groupType = type)
        mutate { s ->
            val idx = s.layers.indexOfFirst { it.id == sel.id }
            val list = s.layers.toMutableList()
            list[idx] = sel.copy(parentId = g.id)
            list.add(idx, g)
            s.copy(layers = list, selectedId = g.id)
        }
    }

    fun setGroupType(id: Long, type: GroupType) = mutate { s -> s.copy(layers = s.layers.map { if (it.id == id) it.copy(groupType = type) else it }) }

    /** Pindahkan layer ke dalam grup (di atas anak lain, jadi anak pertama tetap menjadi mask) atau keluar (null). */
    fun setParent(layerId: Long, groupId: Long?) {
        val l = state.layers.firstOrNull { it.id == layerId } ?: return
        if (groupId != null && (groupId == layerId || state.descendantsOf(layerId).any { it.id == groupId })) return
        mutate { s ->
            val list = s.layers.filter { it.id != layerId }.toMutableList()
            val moved = l.copy(parentId = groupId)
            val at = if (groupId == null) list.size else {
                val last = list.indexOfLast { it.parentId == groupId || it.id == groupId }
                last + 1
            }
            list.add(at.coerceIn(0, list.size), moved)
            s.copy(layers = list)
        }
    }

    fun ungroupSelected() {
        val g = state.selected ?: return
        if (g.type != LayerType.GROUP) return
        mutate { s -> s.copy(layers = s.layers.filter { it.id != g.id }.map { if (it.parentId == g.id) it.copy(parentId = g.parentId) else it }, selectedId = null) }
    }

    // ---------- efek ----------
    fun addEffect(kind: EffectKind) = change { it.copy(effects = it.effects + Effect(nextId++, kind)) }
    fun addPreset(p: Preset) = change { it.copy(effects = it.effects + p.build { nextId++ }) }
    fun updateEffect(id: Long, f: (Effect) -> Effect) = live { it.copy(effects = it.effects.map { e -> if (e.id == id) f(e) else e }) }
    fun toggleEffect(id: Long) = change { it.copy(effects = it.effects.map { e -> if (e.id == id) e.copy(enabled = !e.enabled) else e }) }
    fun removeEffect(id: Long) = change { it.copy(effects = it.effects.filter { e -> e.id != id }) }
    fun moveEffect(id: Long, delta: Int) = change { l ->
        val i = l.effects.indexOfFirst { it.id == id }; val j = i + delta
        if (i < 0 || j !in l.effects.indices) l else l.copy(effects = l.effects.toMutableList().also { val t = it[i]; it[i] = it[j]; it[j] = t })
    }

    // ---------- objek 3D ----------
    fun addSolid(kind: Solid3DKind) {
        val s = state
        add(Layer(id = nextId++, type = LayerType.SOLID3D, name = kind.title, x = s.docW / 2f, y = s.docH / 2f, w = 520f, h = 520f, solid = Solid3D.defaultFor(kind)))
    }
    fun updateSolid(f: (Solid3DSpec) -> Solid3DSpec) = live { it.copy(solid = f(it.solid ?: Solid3DSpec())) }

    fun toggleVisible(id: Long) = mutate { s -> s.copy(layers = s.layers.map { if (it.id == id) it.copy(visible = !it.visible) else it }) }

    fun setBackground(c: Int) = mutate { it.copy(background = c) }

    /** Ubah ukuran kanvas. Jika [scaleContent], isi diskalakan seragam dan dipusatkan agar tetap utuh. */
    fun setCanvas(w: Int, h: Int, scaleContent: Boolean = true) = mutate { s ->
        val nw = w.coerceIn(16, 8192); val nh = h.coerceIn(16, 8192)
        if (!scaleContent) s.copy(docW = nw, docH = nh) else {
            val f = min(nw / s.docW.toFloat(), nh / s.docH.toFloat())
            s.copy(docW = nw, docH = nh, layers = s.layers.map { l ->
                l.copy(x = (l.x - s.docW / 2f) * f + nw / 2f, y = (l.y - s.docH / 2f) * f + nh / 2f, scale = l.scale * f)
            })
        }
    }

    // ---------- foto ----------
    fun setFilter(f: (ImageFilter) -> ImageFilter) = live { it.copy(filter = f(it.filter)) }
    fun resetFilter() = change { it.copy(filter = ImageFilter()) }

    fun transformBitmap(rotate90: Boolean, flipH: Boolean) {
        val l = state.selected ?: return
        val b = l.bitmap ?: return
        val m = Matrix()
        if (flipH) m.postScale(-1f, 1f)
        if (rotate90) m.postRotate(90f)
        val nb = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
        change { it.copy(bitmap = nb, w = if (rotate90) it.h else it.w, h = if (rotate90) it.w else it.h) }
    }

    // ---------- font ----------
    fun refreshFonts() { fonts = fontRepo.installed() }
    fun applyFont(f: InstalledFont?) = change { it.copy(fontPath = f?.path, fontName = f?.name) }

    // ---------- stiker ----------
    fun addEmoji(e: String) {
        val s = state
        add(LayerRenderer.measureText(Layer(id = nextId++, type = LayerType.TEXT, name = "Sticker", x = s.docW / 2f, y = s.docH / 2f,
            w = 100f, h = 100f, text = e, fill = Color.BLACK, textSize = 260f)))
    }

    fun addVectorSticker(v: VectorSticker) {
        val s = state
        add(Layer(id = nextId++, type = LayerType.SHAPE, name = "Sticker", x = s.docW / 2f, y = s.docH / 2f,
            w = 420f, h = 420f, fill = v.color, stroke = Color.BLACK, strokeWidth = 0f, pathData = v.pathData))
    }

    // ---------- crop foto ----------
    /** Pecahan (0..1) yang dipotong dari kiri, atas, kanan, bawah. Posisi isi foto di kanvas tetap. */
    fun cropSelected(fl: Float, ft: Float, fr: Float, fb: Float) {
        val l = state.selected ?: return
        val b = l.bitmap ?: return
        val x = (fl * b.width).toInt().coerceIn(0, b.width - 1)
        val y = (ft * b.height).toInt().coerceIn(0, b.height - 1)
        val cw = ((1 - fl - fr) * b.width).toInt().coerceIn(1, b.width - x)
        val ch = ((1 - ft - fb) * b.height).toInt().coerceIn(1, b.height - y)
        if (cw == b.width && ch == b.height) return
        val nb = Bitmap.createBitmap(b, x, y, cw, ch)
        val a = Math.toRadians(l.rotation.toDouble())
        val dx = l.w * (fl - fr) / 2.0
        val dy = l.h * (ft - fb) / 2.0
        val sx = ((dx * cos(a) - dy * sin(a)) * l.scale).toFloat()
        val sy = ((dx * sin(a) + dy * cos(a)) * l.scale).toFloat()
        change { it.copy(bitmap = nb, w = it.w * (1 - fl - fr), h = it.h * (1 - ft - fb), x = it.x + sx, y = it.y + sy) }
    }

    // ---------- proyek (tersimpan otomatis di penyimpanan aplikasi) ----------
    fun refreshProjects() {
        viewModelScope.launch { projects = withContext(Dispatchers.IO) { store.list() } }
    }

    private fun enter(id: String, name: String, s: EditorState) {
        commitLive(); saveJob?.cancel()
        undoStack.clear(); redoStack.clear(); flags()
        state = s
        nextId = (s.layers.maxOfOrNull { it.id } ?: 0L) + 1
        tool = Tool.SELECT; draft = emptyList()
        currentId = id; currentName = name
    }

    fun createProject(name: String, w: Int, h: Int, template: TemplateDef?, onReady: () -> Unit) {
        viewModelScope.launch {
            val s = withContext(Dispatchers.Default) {
                template?.build(getApplication<Application>()) ?: EditorState(docW = w, docH = h)
            }
            val id = withContext(Dispatchers.IO) { store.create(name, s) }
            enter(id, name, s); onReady()
        }
    }

    fun openProject(meta: ProjectMeta, onReady: () -> Unit) {
        viewModelScope.launch {
            val s = withContext(Dispatchers.IO) { store.load(meta.id, fontRepo::fontPath) }
            if (s == null) { messageRes = R.string.project_failed; return@launch }
            enter(meta.id, meta.name, s); onReady()
        }
    }

    /** Impor berkas .vpx menjadi proyek baru di daftar. */
    fun importProject(uri: Uri, onReady: () -> Unit) {
        viewModelScope.launch {
            val s = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openInputStream(uri)!!.use { ProjectIO.read(it, fontRepo::fontPath) }
                }.getOrNull()
            }
            if (s == null) { messageRes = R.string.project_failed; return@launch }
            val name = ctxString(R.string.imported_project)
            val id = withContext(Dispatchers.IO) { store.create(name, s) }
            enter(id, name, s); onReady()
        }
    }

    /** Ekspor proyek aktif ke berkas .vpx pilihan pengguna (cadangan). */
    fun saveProject(uri: Uri) {
        val snap = state
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { ProjectIO.write(snap, it) } }.isSuccess
            }
            messageRes = if (ok) R.string.project_saved else R.string.project_failed
        }
    }

    fun closeProject(onDone: () -> Unit) {
        viewModelScope.launch {
            commitLive(); saveJob?.cancel()
            val id = currentId; val s = state; val n = currentName
            if (id != null) withContext(Dispatchers.IO) { store.save(id, n, s) }
            currentId = null
            projects = withContext(Dispatchers.IO) { store.list() }
            onDone()
        }
    }

    /** Dipanggil saat aplikasi ke latar belakang. */
    fun saveNow() {
        val id = currentId ?: return
        commitLive(); saveJob?.cancel()
        val s = state; val n = currentName
        saveJob = ioScope.launch { store.save(id, n, s) }
    }

    private fun scheduleSave() {
        val id = currentId ?: return
        saveJob?.cancel()
        saveJob = ioScope.launch { delay(1200); store.save(id, currentName, state) }
    }

    fun renameProject(id: String, name: String) {
        val n = name.trim()
        if (n.isEmpty()) return
        if (id == currentId) currentName = n
        viewModelScope.launch { withContext(Dispatchers.IO) { store.rename(id, n) }; refreshProjects() }
    }

    fun duplicateProject(meta: ProjectMeta) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.duplicate(meta.id, meta.name + " " + ctxString(R.string.copy_suffix)) }
            refreshProjects()
        }
    }

    fun deleteProject(meta: ProjectMeta) {
        viewModelScope.launch { withContext(Dispatchers.IO) { store.delete(meta.id) }; refreshProjects() }
    }

    // ---------- ekspor ----------
    fun exportWith(o: ExportOptions, onDone: (ExportResult?) -> Unit) {
        val snapshot = state
        exporting = true
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Exporter.save(getApplication<Application>(), snapshot, o) }.getOrNull() }
            exporting = false
            messageRes = if (r != null) R.string.saved else R.string.save_failed
            onDone(r)
        }
    }
}
