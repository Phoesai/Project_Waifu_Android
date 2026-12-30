package com.phoesai.waifuagent.core

import com.phoesai.waifuagent.core.tasks.TaskCommand
import com.phoesai.waifuagent.core.tasks.TaskCommandConstants
import com.phoesai.waifuagent.core.tasks.parseTaskCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskCommandParserTest {

    @Test
    fun parsesEnglishCompleteCommands() {
        assertEquals(TaskCommand.Complete("buy milk"), parseTaskCommand("complete buy milk"))
        assertEquals(TaskCommand.Complete("report"), parseTaskCommand("done report"))
        assertEquals(TaskCommand.Complete("X"), parseTaskCommand("mark task X as done"))
        assertEquals(TaskCommand.Complete("submit invoice"), parseTaskCommand("Finish the task submit invoice!"))
        assertEquals(TaskCommand.Complete("call mom"), parseTaskCommand("check off my task call mom"))
        assertEquals(TaskCommand.Complete("quarterly review"), parseTaskCommand("Mark \"quarterly review\" as completed"))
    }

    @Test
    fun parsesBurmeseCompleteCommands() {
        assertEquals(TaskCommand.Complete("X"), parseTaskCommand("X ပြီးပြီ"))
        assertEquals(TaskCommand.Complete("X"), parseTaskCommand("X ကို ပြီးကြောင်းမှတ်"))
        assertEquals(TaskCommand.Complete("နို့ဝယ်ရန်"), parseTaskCommand("နို့ဝယ်ရန် ကို ပြီးကြောင်းမှတ်ပေးပါ။"))
        assertEquals(TaskCommand.Complete("အစီရင်ခံစာ"), parseTaskCommand("အစီရင်ခံစာ ပြီးသွားပြီ"))
        assertEquals(TaskCommand.Complete("အစီရင်ခံစာ"), parseTaskCommand("အစီရင်ခံစာ ကို ပြီးပြီလို့မှတ်ပေး"))
    }

    @Test
    fun parsesEnglishAndBurmeseDeleteCommandsWithApprovalRequired() {
        val en = parseTaskCommand("delete X")
        assertTrue(en is TaskCommand.Delete)
        assertEquals("X", (en as TaskCommand.Delete).target)
        assertTrue(en.requiresApproval)

        val enRemove = parseTaskCommand("remove the task old draft")
        assertEquals(TaskCommand.Delete("old draft", requiresApproval = true), enRemove)

        val myKo = parseTaskCommand("X ကို ဖျက်")
        assertEquals(TaskCommand.Delete("X", requiresApproval = true), myKo)

        val myBare = parseTaskCommand("X ဖျက်ပေး")
        assertEquals(TaskCommand.Delete("X", requiresApproval = true), myBare)

        val myPolite = parseTaskCommand("မလိုတော့တဲ့ဖိုင် ကို ပယ်ဖျက်ပေးပါ။")
        assertEquals(TaskCommand.Delete("မလိုတော့တဲ့ဖိုင်", requiresApproval = true), myPolite)
    }

    @Test(expected = IllegalArgumentException::class)
    fun deleteCannotBypassApprovalRequirement() {
        TaskCommand.Delete(target = "X", requiresApproval = false)
    }

    @Test
    fun parsesEnglishSetPriorityCommands() {
        assertEquals(
            TaskCommand.SetPriority("X", TaskCommandConstants.PRIORITY_HIGH),
            parseTaskCommand("set priority high for X"),
        )
        assertEquals(
            TaskCommand.SetPriority("X", TaskCommandConstants.PRIORITY_HIGH),
            parseTaskCommand("X priority high"),
        )
        assertEquals(
            TaskCommand.SetPriority("deploy fix", TaskCommandConstants.PRIORITY_HIGH),
            parseTaskCommand("set task deploy fix priority to urgent"),
        )
        assertEquals(
            TaskCommand.SetPriority("buy groceries", TaskCommandConstants.PRIORITY_MEDIUM),
            parseTaskCommand("set buy groceries to normal"),
        )
        assertEquals(
            TaskCommand.SetPriority("clean desk", TaskCommandConstants.PRIORITY_LOW),
            parseTaskCommand("mark task clean desk as low priority"),
        )
    }

    @Test
    fun parsesBurmeseSetPriorityCommands() {
        assertEquals(
            TaskCommand.SetPriority("X", TaskCommandConstants.PRIORITY_HIGH),
            parseTaskCommand("X ကို အရေးကြီးထား"),
        )
        assertEquals(
            TaskCommand.SetPriority("အလုပ်အစီရင်ခံစာ", TaskCommandConstants.PRIORITY_LOW),
            parseTaskCommand("အလုပ်အစီရင်ခံစာ ကို အရေးမကြီးထားပေး"),
        )
        assertEquals(
            TaskCommand.SetPriority("X", TaskCommandConstants.PRIORITY_MEDIUM),
            parseTaskCommand("X ကို ပုံမှန်သတ်မှတ်ပါ"),
        )
        assertEquals(
            TaskCommand.SetPriority("X", TaskCommandConstants.PRIORITY_HIGH),
            parseTaskCommand("X ကို ဦးစားပေး မြင့်ပြောင်း"),
        )
    }

    @Test
    fun parsesEnglishAndBurmeseRescheduleCommands() {
        assertEquals(
            TaskCommand.Reschedule("X", "tomorrow"),
            parseTaskCommand("reschedule X to tomorrow"),
        )
        assertEquals(
            TaskCommand.Reschedule("dentist appointment", "next Monday 10:00"),
            parseTaskCommand("move task dentist appointment to next Monday 10:00"),
        )
        assertEquals(
            TaskCommand.Reschedule("X", "မနက်ဖြန်"),
            parseTaskCommand("X ကို မနက်ဖြန် ရွှေ့"),
        )
        assertEquals(
            TaskCommand.Reschedule("အစည်းအဝေး", "သောကြာနေ့"),
            parseTaskCommand("အစည်းအဝေး ကို သောကြာနေ့ သို့ ရွှေ့ပေးပါ။"),
        )
    }

    @Test
    fun trimsAndCollapsesExtraWhitespace() {
        assertEquals(
            TaskCommand.Complete("buy milk"),
            parseTaskCommand("   complete   buy   milk   "),
        )
        assertEquals(
            TaskCommand.Reschedule("X", "tomorrow"),
            parseTaskCommand("\t reschedule   task   X   to   tomorrow \n"),
        )
        assertEquals(
            TaskCommand.SetPriority("X", TaskCommandConstants.PRIORITY_HIGH),
            parseTaskCommand("  X   ကို   အရေးကြီးထား  "),
        )
    }

    @Test
    fun returnsNullForEmptyConversationalAndAmbiguousInputs() {
        val nonCommands = listOf(
            "",
            "   ",
            "\n\t",
            "complete",
            "delete",
            "how do I complete this task?",
            "what is due tomorrow?",
            "can you explain how to reschedule tasks",
            "why should I delete this",
            "X ပြီးပြီလား",
            "ဘာလုပ်ရမလဲ?",
            "hello alice, how are you today?",
            "tell me a story about a cat",
            "mark task done",
        )
        for (input in nonCommands) {
            assertNull("Expected null for input: '$input'", parseTaskCommand(input))
        }
    }
}
