package com.example.pixfx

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
import com.example.pixfx.data.ExportFormat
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
    var canUndo by mutableStateOf(false); private set
    var canRedo by mutableStateOf(false); private set
    var messageRes by mutableStateOf<Int?>(null)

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

    fun addImage(uri: Uri) {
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
        while (max(bounds.outWidth, bounds.outHeight) / sample > 2400) sample *= 2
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
            points = pts.map { PointF(it.x - cx, it.y - cy) }))
    }

    // ---------- seleksi & transformasi ----------
    fun pickAt(x: Float, y: Float) {
        val hit = state.layers.lastOrNull { it.visible && LayerRenderer.hit(it, x, y) }
        state = state.copy(selectedId = hit?.id)
    }

    fun select(id: Long) { state = state.copy(selectedId = id) }

    fun transformSelected(dx: Float, dy: Float, zoom: Float, rotDeg: Float) {
        live { it.copy(x = it.x + dx, y = it.y + dy, scale = (it.scale * zoom).coerceIn(0.05f, 20f), rotation = it.rotation + rotDeg) }
    }

    fun deleteSelected() { val id = state.selectedId ?: return
        mutate { it.copy(layers = it.layers.filter { l -> l.id != id }, selectedId = null) } }

    fun duplicateSelected() { val l = state.selected ?: return
        val copy = l.copy(id = nextId++, x = l.x + 40f, y = l.y + 40f)
        mutate { it.copy(layers = it.layers + copy, selectedId = copy.id) } }

    fun moveOrder(delta: Int) {
        val i = state.layers.indexOfFirst { it.id == state.selectedId }
        val j = i + delta
        if (i < 0 || j !in state.layers.indices) return
        mutate { s -> s.copy(layers = s.layers.toMutableList().also { val t = it[i]; it[i] = it[j]; it[j] = t }) }
    }

    fun toggleVisible(id: Long) = mutate { s -> s.copy(layers = s.layers.map { if (it.id == id) it.copy(visible = !it.visible) else it }) }

    fun setBackground(c: Int) = mutate { it.copy(background = c) }
    fun setCanvas(w: Int, h: Int) = mutate { it.copy(docW = w, docH = h) }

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
    fun export(format: ExportFormat) {
        val snapshot = state
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { Exporter.save(getApplication<Application>(), snapshot, format) }.isSuccess }
            messageRes = if (ok) R.string.saved else R.string.save_failed
        }
    }
}
