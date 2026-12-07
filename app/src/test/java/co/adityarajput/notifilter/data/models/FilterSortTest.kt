package co.adityarajput.notifilter.data.models

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FilterSortTest {
    private val mail = App("Mail", "com.example.mail")
    private val chat = App("Chat", "com.example.chat")

    private val mailMute = Filter(mail, "invoice", Action.MUTE, id = 1, priority = 2)
    private val chatDismiss = Filter(chat, "hello", Action.DISMISS, id = 2, priority = 0)
    private val mailAlert = Filter(mail, "receipt", Action.ALERT(), id = 3, priority = 1)
    private val anyReplace =
        Filter(Any, "poll", Action.REPLACE("a", "b"), id = 4, priority = 3)

    private val filters = listOf(mailMute, chatDismiss, mailAlert, anyReplace)

    @Test
    fun applySort_priority_ordersByPriority() {
        assertEquals(
            listOf(chatDismiss, mailAlert, mailMute, anyReplace),
            filters.applySort(FilterSort.PRIORITY),
        )
    }

    @Test
    fun applySort_newestAndOldest_orderById() {
        assertEquals(
            listOf(anyReplace, mailAlert, chatDismiss, mailMute),
            filters.applySort(FilterSort.NEWEST),
        )
        assertEquals(
            listOf(mailMute, chatDismiss, mailAlert, anyReplace),
            filters.applySort(FilterSort.OLDEST),
        )
    }

    @Test
    fun applySort_app_ordersByNameThenPriority() {
        assertEquals(
            listOf(anyReplace, chatDismiss, mailAlert, mailMute),
            filters.applySort(FilterSort.APP),
        )
    }

    @Test
    fun applySort_action_ordersByActionTypeThenPriority() {
        assertEquals(
            listOf(mailAlert, chatDismiss, mailMute, anyReplace),
            filters.applySort(FilterSort.ACTION),
        )
    }

    @Test
    fun groupByApp_preservesSortOrder() {
        val groups = filters.applySort(FilterSort.APP).groupByApp()

        assertEquals(listOf(Any, chat, mail), groups.map { it.app })
        assertEquals(listOf(1, 1, 2), groups.map { it.filters.size })
        assertEquals(listOf(mailAlert, mailMute), groups.last().filters)
    }

    @Test
    fun matchesQuery_matchesAppPatternAndAction() {
        assertTrue(mailMute.matchesQuery("mail"))
        assertTrue(mailMute.matchesQuery("com.example.mail"))
        assertTrue(mailMute.matchesQuery("invoice"))
        assertTrue(mailMute.matchesQuery("mute"))
        assertTrue(chatDismiss.matchesQuery("dismiss"))
        assertFalse(mailMute.matchesQuery("dismiss"))
    }

    @Test
    fun matchesQuery_matchesMultiWordAction() {
        val tapNotification =
            Filter(chat, "ping", Action.TAP_NOTIFICATION, id = 5)

        assertTrue(tapNotification.matchesQuery("tap notification"))
        assertTrue(tapNotification.matchesQuery("TAP"))
    }

    @Test
    fun matchesQuery_blankQueryMatchesEverything() {
        filters.forEach {
            assertTrue(it.matchesQuery(""))
            assertTrue(it.matchesQuery("   "))
        }
    }
}
