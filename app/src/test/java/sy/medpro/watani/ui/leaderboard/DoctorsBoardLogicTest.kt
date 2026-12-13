package sy.medpro.watani.ui.leaderboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 1.2.78 — لوحة «الطبيبات ضد الأطباء»: تحويل حالة الجولة
 * إلى حالة العرض، وحساب النسب، وتنسيق العد التنازلي.
 */
class DoctorsBoardLogicTest {

    private val sampleBody = """
        {"ok":true,"weekStart":"2026-12-06","weekEnd":"2026-12-13",
        "isPreviousWeek":false,"status":"in_progress",
        "female":{"points":12480},"male":{"points":11230},
        "femaleShare":53,"maleShare":47,"gap":1250,
        "leader":"female","endsInSeconds":302400}
    """.trimIndent()

    @Test
    fun parseSampleContractBody() {
        val data = parseDoctorsBoard(sampleBody)!!
        assertEquals(12480, data.femalePoints)
        assertEquals(11230, data.malePoints)
        assertEquals(53, data.femaleShare)
        assertEquals(47, data.maleShare)
        assertEquals(1250, data.gap)
        assertEquals(GENDER_FEMALE, data.leader)
        assertEquals(DoctorsBoardStatus.IN_PROGRESS, data.status)
        assertEquals(302400L, data.endsInSeconds)
        assertEquals(false, data.isPreviousWeek)
    }

    @Test
    fun parseRejectsNotOkAndBlank() {
        assertNull(parseDoctorsBoard(null))
        assertNull(parseDoctorsBoard(""))
        assertNull(parseDoctorsBoard("""{"ok":false}"""))
        assertNull(parseDoctorsBoard("not json"))
    }

    @Test
    fun parseMissingFieldsFallBackToDefaults() {
        val data = parseDoctorsBoard("""{"ok":true,"status":"final","leader":"male"}""")!!
        assertEquals(0, data.femalePoints)
        assertEquals(0, data.malePoints)
        // بلا نقاط: النسب 50/50، والنتيجة النهائية بصفرين تعادل.
        assertEquals(50, data.femaleShare)
        assertEquals(50, data.maleShare)
        assertEquals(DoctorsBoardStatus.TIE, data.status)
        assertNull(data.leader)
    }

    @Test
    fun parseComputesSharesWhenServerOmitsThem() {
        val data = parseDoctorsBoard(
            """{"ok":true,"status":"in_progress","female":{"points":750},"male":{"points":250}}"""
        )!!
        assertEquals(75, data.femaleShare)
        assertEquals(25, data.maleShare)
        assertEquals(500, data.gap)
        assertEquals(GENDER_FEMALE, data.leader)
    }

    @Test
    fun statusMapping() {
        assertEquals(
            DoctorsBoardStatus.IN_PROGRESS,
            boardStatusOf("in_progress", 100, 90)
        )
        assertEquals(DoctorsBoardStatus.FINAL, boardStatusOf("final", 100, 90))
        assertEquals(DoctorsBoardStatus.TIE, boardStatusOf("tie", 100, 100))
        // نص غير معروف = جولة جارية.
        assertEquals(DoctorsBoardStatus.IN_PROGRESS, boardStatusOf("weird", 100, 90))
        // نهائية بنقطتين متساويتين = تعادل دفاعيًا.
        assertEquals(DoctorsBoardStatus.TIE, boardStatusOf("final", 100, 100))
    }

    @Test
    fun sharesFromServerWinOverComputed() {
        assertEquals(53 to 47, computeShares(12480, 11230, 53))
        assertEquals(75 to 25, computeShares(750, 250, -1))
        assertEquals(50 to 50, computeShares(0, 0, -1))
        assertEquals(100 to 0, computeShares(10, 0, -1))
    }

    @Test
    fun pointsUseWesternDigitsWithGrouping() {
        assertEquals("12,480", formatBoardPoints(12480))
        assertEquals("11,230", formatBoardPoints(11230))
        assertEquals("1,250", formatBoardPoints(1250))
        assertEquals("0", formatBoardPoints(0))
    }

    @Test
    fun countdownDaysAndHours() {
        // 302400 ثانية = 3 أيام و 12 ساعة.
        assertEquals("تنتهي الجولة خلال 3 أيام و 12 ساعة", formatBoardCountdown(302400L))
        assertEquals("تنتهي الجولة خلال يوم واحد و ساعة واحدة", formatBoardCountdown(90000L))
        assertEquals("تنتهي الجولة خلال يومان و ساعتان", formatBoardCountdown(180000L))
        assertEquals("تنتهي الجولة خلال 3 أيام", formatBoardCountdown(259200L))
        assertEquals("تنتهي الجولة خلال 11 يومًا", formatBoardCountdown(950400L))
    }

    @Test
    fun countdownUnderOneDayShowsHoursOnly() {
        assertEquals("تنتهي الجولة خلال 5 ساعات", formatBoardCountdown(18000L))
        assertEquals("تنتهي الجولة خلال ساعة واحدة", formatBoardCountdown(3600L))
        assertEquals("تنتهي الجولة خلال 14 ساعة", formatBoardCountdown(50400L))
        assertEquals("تنتهي الجولة قريبًا", formatBoardCountdown(0L))
        assertEquals("تنتهي الجولة قريبًا", formatBoardCountdown(-5L))
    }

    @Test
    fun gapLineOnlyWhileInProgressAndUntied() {
        val inProgress = DoctorsBoardData(
            femalePoints = 8420, malePoints = 7910, femaleShare = 52, maleShare = 48,
            gap = 510, leader = GENDER_FEMALE, status = DoctorsBoardStatus.IN_PROGRESS,
            endsInSeconds = 302400L, isPreviousWeek = false
        )
        assertEquals("الفارق الحالي: 510 نقطة لصالح الطبيبات", boardGapLine(inProgress))
        val tied = inProgress.copy(femalePoints = 10000, malePoints = 10000, gap = 0, leader = null)
        assertNull(boardGapLine(tied))
        val final = inProgress.copy(status = DoctorsBoardStatus.FINAL)
        assertNull(boardGapLine(final))
        val maleLeads = inProgress.copy(malePoints = 9000, gap = 580, leader = GENDER_MALE)
        assertEquals("الفارق الحالي: 580 نقطة لصالح الأطباء", boardGapLine(maleLeads))
    }

    @Test
    fun finalResultTitleAndSubtitle() {
        val femaleWin = DoctorsBoardData(
            femalePoints = 12480, malePoints = 11230, femaleShare = 53, maleShare = 47,
            gap = 1250, leader = GENDER_FEMALE, status = DoctorsBoardStatus.FINAL,
            endsInSeconds = 0L, isPreviousWeek = false
        )
        assertEquals("فازت الطبيبات هذا الأسبوع", boardResultTitle(femaleWin))
        assertEquals(
            "بفارق 1,250 نقطة — الجولة القادمة تبدأ الأحد",
            boardResultSubtitle(femaleWin)
        )
        val maleWin = femaleWin.copy(leader = GENDER_MALE)
        assertEquals("فاز الأطباء هذا الأسبوع", boardResultTitle(maleWin))
        val inProgress = femaleWin.copy(status = DoctorsBoardStatus.IN_PROGRESS)
        assertNull(boardResultTitle(inProgress))
        assertNull(boardResultSubtitle(inProgress))
    }

    @Test
    fun crownOnlyForFinalWinner() {
        val final = DoctorsBoardData(
            femalePoints = 12480, malePoints = 11230, femaleShare = 53, maleShare = 47,
            gap = 1250, leader = GENDER_FEMALE, status = DoctorsBoardStatus.FINAL,
            endsInSeconds = 0L, isPreviousWeek = false
        )
        assertEquals(true, isBoardWinner(final, GENDER_FEMALE))
        assertEquals(false, isBoardWinner(final, GENDER_MALE))
        val inProgress = final.copy(status = DoctorsBoardStatus.IN_PROGRESS)
        assertEquals(false, isBoardWinner(inProgress, GENDER_FEMALE))
        val tie = final.copy(status = DoctorsBoardStatus.TIE, leader = null)
        assertEquals(false, isBoardWinner(tie, GENDER_FEMALE))
    }

    @Test
    fun oneSidedWeekParsesWithZeroShare() {
        // حالة الانهيار (بلاغ المالك 2026-12-08): فريق واحد بلا
        // نقاط إطلاقًا — الخادم يرسل 0/100، والتحليل يقبلها.
        val body = """{"ok":true,"status":"in_progress","female":{"points":0},""" +
            """"male":{"points":500},"femaleShare":0,"maleShare":100,"gap":500,"leader":"male","endsInSeconds":302400}"""
        val data = parseDoctorsBoard(body)!!
        assertEquals(0, data.femaleShare)
        assertEquals(100, data.maleShare)
        assertEquals(500, data.gap)
        assertEquals(GENDER_MALE, data.leader)
    }

    @Test
    fun splitBarDropsZeroWeightSegment() {
        // الجانب الصفري يُسقَط فلا يصل weight(0) إلى Compose أبدًا.
        assertEquals(listOf(false to 100f), splitBarSegments(0, 100))
        assertEquals(listOf(true to 100f), splitBarSegments(100, 0))
        assertEquals(listOf(true to 50f, false to 50f), splitBarSegments(50, 50))
        assertEquals(listOf(true to 30f, false to 70f), splitBarSegments(30, 70))
        // دفاعي فقط (المجموع 100 دائمًا): بلا نسبتين تُعاد 50/50.
        assertEquals(listOf(true to 50f, false to 50f), splitBarSegments(0, 0))
    }

    @Test
    fun sundayNewRoundParsesWithPreviousWeekResultSeparate() {
        // عقد الخادم بعد إصلاح 2026-12-13: الأحد جولة جديدة جارية
        // من الصفر، ونتيجة الأسبوع الماضي منفصلة في previousWeek.
        val body = """{"ok":true,"weekStart":"2026-12-13","weekEnd":"2026-12-20",""" +
            """"isPreviousWeek":false,"status":"in_progress",""" +
            """"female":{"points":0},"male":{"points":0},""" +
            """"femaleShare":50,"maleShare":50,"gap":0,"leader":null,""" +
            """"endsInSeconds":518400,""" +
            """"previousWeek":{"weekStart":"2026-12-06","weekEnd":"2026-12-13",""" +
            """"status":"final","female":{"points":6700},"male":{"points":34650},""" +
            """"gap":27950,"leader":"male"}}"""
        val data = parseDoctorsBoard(body)!!
        assertEquals(DoctorsBoardStatus.IN_PROGRESS, data.status)
        assertEquals(false, data.isPreviousWeek)
        assertEquals(0, data.femalePoints)
        assertEquals(0, data.malePoints)
        // لا عبارة فوز على الجولة الجارية؛ الفوز في سطر الأسبوع الماضي فقط.
        assertNull(boardResultTitle(data))
        assertEquals(
            "نتيجة الأسبوع الماضي: فاز الأطباء بفارق 27,950 نقطة",
            boardPreviousWeekLine(data)
        )
    }

    @Test
    fun oldServerSundayFinalIsNamedLastWeekNotThisWeek() {
        // خادم قديم يعرض نتيجة الماضي طوال الأحد final: لا «هذا
        // الأسبوع» ولا «الجولة القادمة تبدأ الأحد» وقد بدأت.
        val sundayFinal = DoctorsBoardData(
            femalePoints = 6700, malePoints = 34650, femaleShare = 16, maleShare = 84,
            gap = 27950, leader = GENDER_MALE, status = DoctorsBoardStatus.FINAL,
            endsInSeconds = 36000L, isPreviousWeek = true
        )
        assertEquals("فاز الأطباء الأسبوع الماضي", boardResultTitle(sundayFinal))
        assertEquals(
            "بفارق 27,950 نقطة — بدأت الجولة الجديدة",
            boardResultSubtitle(sundayFinal)
        )
    }

    @Test
    fun previousWeekLineHiddenWhenAbsentOrZeroZero() {
        val live = DoctorsBoardData(
            femalePoints = 100, malePoints = 90, femaleShare = 53, maleShare = 47,
            gap = 10, leader = GENDER_FEMALE, status = DoctorsBoardStatus.IN_PROGRESS,
            endsInSeconds = 302400L, isPreviousWeek = false
        )
        assertNull(boardPreviousWeekLine(live))
        val zeroZero = live.copy(
            previousWeek = DoctorsBoardPreviousWeek(
                femalePoints = 0, malePoints = 0, gap = 0,
                leader = null, status = DoctorsBoardStatus.TIE
            )
        )
        assertNull(boardPreviousWeekLine(zeroZero))
        val tied = live.copy(
            previousWeek = DoctorsBoardPreviousWeek(
                femalePoints = 500, malePoints = 500, gap = 0,
                leader = null, status = DoctorsBoardStatus.TIE
            )
        )
        assertEquals("نتيجة الأسبوع الماضي: تعادل", boardPreviousWeekLine(tied))
    }
}
