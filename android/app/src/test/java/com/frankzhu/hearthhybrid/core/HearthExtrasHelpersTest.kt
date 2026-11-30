package com.frankzhu.hearthhybrid.core

import com.frankzhu.hearthhybrid.data.InboxMessageSummary
import com.frankzhu.hearthhybrid.data.MemoryNote
import com.frankzhu.hearthhybrid.data.Reminder
import com.frankzhu.hearthhybrid.data.Skill
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HearthExtrasHelpersTest {

    @Test
    fun groupMemoryByKindOrdersCanonicalSectionsAndDefaultsUnknownToNotes() {
        val notes = listOf(
            MemoryNote(key = "wifi", value = "guest123", kind = "note"),
            MemoryNote(key = "mia_doctor", value = "Dr. Sarah Lin", kind = "PERSON"),
            MemoryNote(key = "library", value = "Redmond Regional", kind = "place"),
            MemoryNote(key = "household", value = "Family of four", kind = "profile"),
            MemoryNote(key = "morning", value = "School dropoff 8:10am", kind = "daily"),
            MemoryNote(key = "gardening", value = "Dahlias in spring", kind = "topic"),
            MemoryNote(key = "misc", value = "Spare key hook", kind = "unexpected_kind"),
        )

        val groups = HearthHelpers.groupMemoryByKind(notes) { it.kind }

        assertEquals(
            listOf("Profile", "People", "Places", "Topics", "Daily", "Notes"),
            groups.map { it.label },
        )
        assertEquals(
            listOf("profile", "person", "place", "topic", "daily", "note"),
            groups.map { it.kind },
        )
        val notesGroup = groups.last()
        assertEquals(listOf("wifi", "misc"), notesGroup.items.map { it.key })
    }

    @Test
    fun groupMemoryByKindOmitsEmptyGroups() {
        val notes = listOf(
            MemoryNote(key = "park", value = "Marymoor Park", kind = "place"),
            MemoryNote(key = "pediatrician", value = "Dr. Lin", kind = "person"),
        )

        val groups = HearthHelpers.groupMemoryByKind(notes) { it.kind }

        assertEquals(listOf("People", "Places"), groups.map { it.label })
        assertTrue(HearthHelpers.groupMemoryByKind(emptyList<MemoryNote>()) { it.kind }.isEmpty())
    }

    @Test
    fun filterByQueryMatchesRemindersInboxAndSkillsClientSide() {
        val reminders = listOf(
            Reminder(
                id = "r1",
                deviceId = "d1",
                title = "Pack soccer cleats",
                body = "Field 3 at Marymoor",
                dueAt = "2026-11-30T18:00:00Z",
                status = "scheduled",
                createdAt = "2026-11-30T01:00:00Z",
                repeat = "weekly",
            ),
            Reminder(
                id = "r2",
                deviceId = "d1",
                title = "Pay water bill",
                body = "City portal",
                dueAt = "2026-12-01T17:00:00Z",
                status = "scheduled",
                createdAt = "2026-11-30T01:00:00Z",
            ),
        )
        assertEquals(2, HearthHelpers.filterByQuery(reminders, "   ") { listOf(it.title, it.body) }.size)
        val matchedReminders = HearthHelpers.filterByQuery(reminders, "soccer marymoor") {
            listOf(it.title, it.body, it.repeat)
        }
        assertEquals(listOf("r1"), matchedReminders.map { it.id })

        val inbox = listOf(
            InboxMessageSummary(id = "m1", from = "Coach Sam", subject = "Saturday practice", preview = "Bring shin guards"),
            InboxMessageSummary(id = "m2", from = "Library", subject = "Hold ready", preview = "Pick up by Friday"),
        )
        val matchedInbox = HearthHelpers.filterByQuery(inbox, "SHIN coach") {
            listOf(it.from, it.subject, it.preview)
        }
        assertEquals(listOf("m1"), matchedInbox.map { it.id })

        val skills = listOf(
            Skill(id = "s1", title = "Weekly meal plan", description = "5 vegetarian dinners", prompt = "Plan dinners", builtin = true),
            Skill(id = "s2", title = "Weekend outing", description = "Seattle family parks", prompt = "Find activities", builtin = false),
        )
        val matchedSkills = HearthHelpers.filterByQuery(skills, "seattle") {
            listOf(it.title, it.description, it.prompt)
        }
        assertEquals(listOf("s2"), matchedSkills.map { it.id })
        assertTrue(HearthHelpers.filterByQuery(skills, "nonexistent") { listOf(it.title) }.isEmpty())
    }

    @Test
    fun validateCreateReminderArgsAcceptsValidIsoAndRepeatAndRejectsInvalid() {
        val valid = HearthHelpers.validateCreateReminderArgs(
            title = "  Soccer pickup  ",
            dueAt = "2026-11-30T16:30:00-08:00",
            repeat = "Weekly",
        )
        assertNotNull(valid)
        assertEquals("Soccer pickup", valid?.title)
        assertEquals("2026-12-01T00:30:00Z", valid?.dueAt)
        assertEquals("weekly", valid?.repeat)

        val defaultRepeat = HearthHelpers.validateCreateReminderArgs(
            title = "Call dentist",
            dueAt = "2026-11-30T15:00:00Z",
            repeat = null,
        )
        assertNotNull(defaultRepeat)
        assertEquals("none", defaultRepeat?.repeat)

        assertNull(HearthHelpers.validateCreateReminderArgs("", "2026-11-30T15:00:00Z", "none"))
        assertNull(HearthHelpers.validateCreateReminderArgs("Call dentist", "tomorrow afternoon", "none"))
        assertNull(HearthHelpers.validateCreateReminderArgs("Call dentist", "2026-11-30", "none"))
        assertNull(HearthHelpers.validateCreateReminderArgs("Call dentist", "2026-11-30T15:00:00Z", "hourly"))
    }

    @Test
    fun validateSaveMemoryArgsAcceptsKnownKindsAndRejectsBlankOrUnknownKind() {
        val valid = HearthHelpers.validateSaveMemoryArgs(
            key = "  mia_coach ",
            value = " Coach Sam ",
            kind = "PERSON",
        )
        assertNotNull(valid)
        assertEquals("mia_coach", valid?.key)
        assertEquals("Coach Sam", valid?.value)
        assertEquals("person", valid?.kind)

        val defaultKind = HearthHelpers.validateSaveMemoryArgs(
            key = "gate_hint",
            value = "Lift latch slightly",
            kind = "",
        )
        assertNotNull(defaultKind)
        assertEquals("note", defaultKind?.kind)

        assertNull(HearthHelpers.validateSaveMemoryArgs("   ", "value", "note"))
        assertNull(HearthHelpers.validateSaveMemoryArgs("key", "   ", "note"))
        assertNull(HearthHelpers.validateSaveMemoryArgs("key", "value", "invalid_kind"))
    }
}
