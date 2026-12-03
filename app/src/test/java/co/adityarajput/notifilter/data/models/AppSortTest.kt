package co.adityarajput.notifilter.data.models

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppSortTest {
    private val mail = App("Mail", "com.example.mail")
    private val chat = App("Chat", "com.example.chat")
    private val alpha = App("Alpha", "org.alpha.app")

    private val apps = listOf(mail, chat, alpha)

    @Test
    fun App_matchesQuery_nameAndPackage() {
        assertTrue(mail.matchesQuery("mail"))
        assertTrue(mail.matchesQuery("MAIL"))
        assertTrue(mail.matchesQuery("com.example.mail"))
        assertTrue(mail.matchesQuery("example"))
        assertFalse(mail.matchesQuery("chat"))
    }

    @Test
    fun App_matchesQuery_blankQueryMatchesEverything() {
        apps.forEach {
            assertTrue(it.matchesQuery(""))
            assertTrue(it.matchesQuery("   "))
        }
    }

    @Test
    fun AppSort_applySort_nameAscending() {
        assertEquals(listOf(alpha, chat, mail), apps.applySort(AppSort.NAME_ASC))
    }

    @Test
    fun AppSort_applySort_nameDescending() {
        assertEquals(listOf(mail, chat, alpha), apps.applySort(AppSort.NAME_DESC))
    }

    @Test
    fun AppSort_applySort_packageName() {
        assertEquals(listOf(chat, mail, alpha), apps.applySort(AppSort.PACKAGE))
    }
}
