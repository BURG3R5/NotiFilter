package co.adityarajput.notifilter.services

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotificationDismissalTest {
    private val summary = GroupedNotification("summary", "group", true)
    private val firstChild = GroupedNotification("child-1", "group", false)
    private val secondChild = GroupedNotification("child-2", "group", false)

    @Test
    fun orphanedGroupSummaryKey_returnsNullWithoutGroup() {
        assertNull(orphanedGroupSummaryKey(null, listOf(summary, firstChild)))
        assertNull(orphanedGroupSummaryKey("", listOf(summary, firstChild)))
    }

    @Test
    fun orphanedGroupSummaryKey_returnsSummaryForOrphan() {
        assertEquals(
            "summary",
            orphanedGroupSummaryKey("group", listOf(summary)),
        )
    }

    @Test
    fun orphanedGroupSummaryKey_returnsNullWhenChildrenRemain() {
        assertNull(
            orphanedGroupSummaryKey("group", listOf(summary, firstChild, secondChild)),
        )
    }

    @Test
    fun orphanedGroupSummaryKey_ignoresOtherGroups() {
        val otherChild = GroupedNotification("other", "other-group", false)

        assertEquals(
            "summary",
            orphanedGroupSummaryKey("group", listOf(summary, otherChild)),
        )
        assertNull(
            orphanedGroupSummaryKey("other-group", listOf(summary, otherChild)),
        )
    }

    @Test
    fun orphanedGroupSummaryKey_ignoresChildrenWithoutGroupKey() {
        val ungrouped = GroupedNotification("ungrouped", null, false)

        assertEquals(
            "summary",
            orphanedGroupSummaryKey("group", listOf(summary, ungrouped)),
        )
    }

    @Test
    fun orphanedGroupSummaryKey_returnsNullWithoutSummary() {
        assertNull(
            orphanedGroupSummaryKey("group", listOf(firstChild)),
        )
    }

    @Test
    fun shouldSnoozeAgain_isTrueWhenOriginalPostTimeIsUnknown() {
        assertTrue(shouldSnoozeAgain(100L, null))
    }

    @Test
    fun shouldSnoozeAgain_isFalseForTheSamePost() {
        assertFalse(shouldSnoozeAgain(100L, 100L))
    }

    @Test
    fun shouldSnoozeAgain_isTrueForANewerPost() {
        assertTrue(shouldSnoozeAgain(101L, 100L))
        assertFalse(shouldSnoozeAgain(99L, 100L))
    }
}
