package com.violinsheet.feature.annotation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UndoStackTest {
    private val list = mutableListOf<String>()
    private val stack = UndoStack()

    /** Adds [items] to [list]; undo takes them all out. */
    private inner class Add(private vararg val items: String) : Command {
        override fun apply() {
            list += items
        }

        override fun revert() {
            list -= items.toSet()
        }
    }

    @Test fun undoAndRedoGoInReverseOrder() {
        stack.perform(Add("a"))
        stack.perform(Add("b"))
        stack.perform(Add("c"))

        stack.undo()
        stack.undo()
        assertEquals(listOf("a"), list)

        stack.redo()
        assertEquals(listOf("a", "b"), list)
        stack.redo()
        assertEquals(listOf("a", "b", "c"), list)
    }

    @Test fun newCommandClearsRedo() {
        stack.perform(Add("a"))
        stack.undo()
        stack.perform(Add("b"))

        assertFalse(stack.canRedo.value)
        stack.redo()
        assertEquals(listOf("b"), list)
    }

    @Test fun undoAndRedoOnEmptyStackDoNothing() {
        stack.undo()
        stack.redo()
        assertEquals(emptyList(), list)
        assertFalse(stack.canUndo.value)
        assertFalse(stack.canRedo.value)
    }

    @Test fun canUndoAndCanRedoTrackTheStack() {
        stack.perform(Add("a"))
        assertTrue(stack.canUndo.value)
        assertFalse(stack.canRedo.value)

        stack.undo()
        assertFalse(stack.canUndo.value)
        assertTrue(stack.canRedo.value)

        stack.redo()
        assertTrue(stack.canUndo.value)
        assertFalse(stack.canRedo.value)
    }

    @Test fun commandCoveringSeveralItemsReversesThemAll() {
        stack.perform(Add("a"))
        stack.perform(Add("b", "c", "d"))

        stack.undo()
        assertEquals(listOf("a"), list)
        stack.redo()
        assertEquals(listOf("a", "b", "c", "d"), list)
    }

    @Test fun recordedCommandIsUndoneButNotAppliedAgain() {
        stack.perform(Add("a"))
        stack.undo()
        list += "b" // already done, as an erase is while the pen moves
        stack.record(Add("b"))

        assertEquals(listOf("b"), list)
        assertTrue(stack.canUndo.value)
        assertFalse(stack.canRedo.value) // recording drops the redo, like a new edit
        stack.undo()
        assertEquals(emptyList(), list)
        stack.redo()
        assertEquals(listOf("b"), list)
    }

    private val log = mutableListOf<String>()

    private inner class Logged(private val name: String) : Command {
        override fun apply() {
            log += "apply $name"
        }

        override fun revert() {
            log += "revert $name"
        }
    }

    @Test fun anEmptyGroupRecordsNothing() {
        stack.together { }

        assertFalse(stack.canUndo.value)
    }

    @Test fun aGroupOfOneRecordsItBare() {
        val one = Logged("a")
        stack.together { stack.perform(one) }
        stack.perform(Logged("b"))
        log.clear()

        stack.undo()
        stack.undo()
        assertEquals(listOf("revert b", "revert a"), log)
        assertFalse(stack.canUndo.value)
    }

    @Test fun aGroupOfTwoIsOneStepRevertedInReverseAndRedoneInOrder() {
        stack.together {
            stack.perform(Logged("a"))
            stack.record(Logged("b"))
        }
        assertEquals(listOf("apply a"), log, "perform applies once, record not at all")
        log.clear()

        stack.undo()
        assertEquals(listOf("revert b", "revert a"), log)
        assertFalse(stack.canUndo.value)
        log.clear()

        stack.redo()
        assertEquals(listOf("apply a", "apply b"), log)
        assertFalse(stack.canRedo.value)
    }

    @Test fun nothingInAGroupReachesTheHistoryBeforeItCloses() {
        stack.perform(Add("a"))
        stack.undo()
        val group = stack.openGroup()
        stack.record(Add("b"))

        assertFalse(stack.canUndo.value)
        assertTrue(stack.canRedo.value)
        group.close()
        assertTrue(stack.canUndo.value)
        assertFalse(stack.canRedo.value, "closing drops the redo")
    }

    @Test fun groupOpenOnlyBetweenOpenAndClose() {
        assertFalse(stack.groupOpen)
        val group = stack.openGroup()
        assertTrue(stack.groupOpen)
        group.close()
        assertFalse(stack.groupOpen)
    }

    @Test fun togetherClosesAfterAThrow() {
        runCatching { stack.together { stack.record(Add("a")); error("boom") } }

        assertFalse(stack.groupOpen)
        assertTrue(stack.canUndo.value)
    }
}
