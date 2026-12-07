package co.adityarajput.notifilter.data.models

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NotificationTest {
    private val notification = Notification(
        title = "Weekly report",
        content = "Your expenses are ready",
        origin = "com.example.mail",
        timestamp = 0L,
    )

    private val packages = listOf(App("Example Mail", "com.example.mail"))

    @Test
    fun matchesQuery_blankQuery_matchesEverything() {
        assertTrue(notification.matchesQuery("", packages))
        assertTrue(notification.matchesQuery("   ", packages))
    }

    @Test
    fun matchesQuery_matchesTitleContentAppAndPackage() {
        assertTrue(notification.matchesQuery("weekly", packages))
        assertTrue(notification.matchesQuery("EXPENSES", packages))
        assertTrue(notification.matchesQuery("example mail", packages))
        assertTrue(notification.matchesQuery("example.mail", packages))
    }

    @Test
    fun matchesQuery_unknownTerm_returnsFalse() {
        assertFalse(notification.matchesQuery("invoice", packages))
    }
}
