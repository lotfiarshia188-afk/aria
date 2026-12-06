package com.example

import com.example.domain.LocalCommandResolver
import com.example.domain.LocalCommandResult
import com.example.domain.PersianCalendarHelper
import com.example.domain.WakePhraseMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AriaDomainTest {

    @Test
    fun gregorianToJalali_dec6_2026_isAzar15_1405() {
        val (jy, jm, jd) = PersianCalendarHelper.gregorianToJalali(2026, 12, 6)
        assertEquals(1405, jy)
        assertEquals(9, jm)
        assertEquals(15, jd)
    }

    @Test
    fun wakePhraseMatcher_detectsSalamAriaAndExtractsTrailingCommand() {
        val exact = WakePhraseMatcher.match("سلام آریا")
        assertTrue(exact.detected)
        assertEquals("", exact.trailingCommand)

        val arabicChars = WakePhraseMatcher.match("سلام آريا ساعت چنده؟")
        assertTrue(arabicChars.detected)
        assertEquals("ساعت چنده", arabicChars.trailingCommand)

        val nonWake = WakePhraseMatcher.match("هوا چطوره؟")
        assertFalse(nonWake.detected)
    }

    @Test
    fun localCommandResolver_handlesTimeDateAndDelegatesGeneralQuestions() {
        val timeRes = LocalCommandResolver.resolve("ساعت چنده؟")
        assertTrue(timeRes is LocalCommandResult.TimeReply)

        val dateRes = LocalCommandResolver.resolve("تاریخ امروز چیه؟")
        assertTrue(dateRes is LocalCommandResult.DateReply)

        val generalRes = LocalCommandResolver.resolve("چرا آسمان آبی است؟")
        assertNull(generalRes)

        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 6, 14, 30, 0)
        }
        val info = PersianCalendarHelper.now(cal)
        assertEquals("۱۴:۳۰", info.timeFormatted24)
        assertTrue(info.jalaliFormatted.contains("آذر"))
        assertNotNull(info.seasonName)
    }
}
