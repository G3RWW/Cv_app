package lt.vilniustech.gsk.mkdf_23_3.photostudio.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditHistoryTest {
    private fun text(id: Long, x: Float = 0.5f) = Layer.Text(id, "Hi", Offset(x, 0.5f), 0.1f, Color.White)

    @Test
    fun undoAndRedoWalkThroughCommits() {
        val history = EditHistory()
        val one = EditorDoc().add(text(1))
        val two = one.copy(filter = PhotoFilter.SEPIA)
        history.commit(one)
        history.commit(two)

        history.undo()
        assertEquals(one, history.current)
        history.undo()
        assertEquals(EditorDoc(), history.current)
        assertFalse(history.canUndo)

        history.redo()
        history.redo()
        assertEquals(two, history.current)
        assertFalse(history.canRedo)
    }

    @Test
    fun newCommitClearsRedo() {
        val history = EditHistory()
        history.commit(EditorDoc().add(text(1)))
        history.undo()
        assertTrue(history.canRedo)
        history.commit(EditorDoc(filter = PhotoFilter.GRAYSCALE))
        assertFalse(history.canRedo)
    }

    @Test
    fun wholeDragIsOneUndoStep() {
        val history = EditHistory()
        val start = EditorDoc().add(text(1, x = 0.1f))
        history.commit(start)
        // A finger drag previews many intermediate positions...
        for (i in 2..9) history.preview(start.replace(text(1, x = i / 10f)))
        history.endGesture()
        assertEquals(0.9f, (history.current.layers.single() as Layer.Text).center.x, 0.0001f)
        // ...but a single undo puts the text back where the drag started.
        history.undo()
        assertEquals(start, history.current)
    }

    @Test
    fun gestureThatChangesNothingAddsNoUndoStep() {
        val history = EditHistory()
        history.preview(EditorDoc())
        history.endGesture()
        assertFalse(history.canUndo)
    }

    @Test
    fun historyIsLimited() {
        val history = EditHistory(limit = 3)
        repeat(10) { history.commit(EditorDoc().add(text(it.toLong()))) }
        var undos = 0
        while (history.canUndo) { history.undo(); undos++ }
        assertEquals(3, undos)
    }

    @Test
    fun fitRectCentresAndKeepsAspect() {
        val rect = fitRect(androidx.compose.ui.geometry.Size(400f, 300f), androidx.compose.ui.geometry.Size(1000f, 1000f))
        assertEquals(1000f, rect.width, 0.01f)
        assertEquals(750f, rect.height, 0.01f)
        assertEquals(125f, rect.top, 0.01f)
    }
}
