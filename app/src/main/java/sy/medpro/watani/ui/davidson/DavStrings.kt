package sy.medpro.watani.ui.davidson

import sy.medpro.watani.data.DavidsonAccess

/**
 * Build 1.2.57 — every student-facing Davidson string, chosen
 * by the LANGUAGE TRACK (never hardcoded English inside the
 * Arabic track or the reverse — the phase-0 display fix). The
 * tracks-home cards are bilingual by design (each card speaks
 * its own track's language) and stay fixed below.
 */
class DavStrings(lang: String) {

    val ar: Boolean = lang == DavidsonAccess.LANG_AR

    // ── Shared ──
    val back = if (ar) "رجوع" else "Back"
    val chapterWord = if (ar) "الفصل" else "Chapter"
    val bookPagesWord = if (ar) "صفحات الكتاب" else "Book pages"
    val offlineChip = if (ar) "أوف لاين" else "Offline"
    val offlineOkChip = if (ar) "أوف لاين ✓" else "Offline ✓"
    val loadFailedUnit = if (ar) "تعذّر تحميل هذه الوحدة." else "Could not load this unit."
    // 1.2.70 O6: every Davidson error/empty state carries this retry.
    val retry = if (ar) "إعادة المحاولة" else "Retry"

    // ── Track home (mockup 1) ──
    val trackName = if (ar) "دافيدسون — العربية" else "Davidson — English"
    val downloadTrack = if (ar) "تحميل المسار كاملًا (أوف لاين)" else "Download the whole track (offline)"
    val downloaded = if (ar) "تم التحميل ✓" else "Downloaded ✓"
    // 1.2.72 D2: the track download's decided failure text.
    // (Its live counter text is the top-level
    // davDownloadProgressText below — this class sits at
    // detekt's TooManyFunctions threshold.)
    val downloadFailed = if (ar) {
        "فشل تحميل المسار — تحقق من الاتصال وحاول مجددًا."
    } else {
        "Track download failed — check your connection and retry."
    }
    val loadFailedIndex = if (ar) {
        "تعذّر تحميل فهرس المسار — تحقق من الاتصال وحاول مجددًا."
    } else {
        "Could not load the track index — check your connection and retry."
    }
    val journeyTitle = if (ar) "رحلة المريض في هذا الفصل" else "The patient's journey in this chapter"
    val journeySub = if (ar) "أسلوب دافيدسون نفسه" else "Davidson's own way of organising"
    val problemsTitle = if (ar) "المشكلات المُظهِرة" else "Presenting problems"
    val skillsTitle = if (ar) "الفحص والمهارات" else "Examination & skills"
    val unitRowTitle = if (ar) "وحدة الفصل الكاملة" else "The full chapter unit"
    val emergencyRowTitle = if (ar) "الطوارئ والحالة المتفرعة" else "Emergencies & the branching case"
    val inProgress = if (ar) "جارية الآن" else "In progress"
    val notStarted = if (ar) "لم تبدأ" else "Not started"
    val kitTitle = if (ar) "عدّة الفصل" else "Chapter kit"
    val kitSub = if (ar) "كلها داخل التطبيق" else "All inside the app"
    val kitProblems = if (ar) "مشكلات مُظهِرة" else "Presenting problems"
    val kitDrills = if (ar) "تدريبات طوارئ" else "Emergency drills"
    val kitSkills = if (ar) "محطات مهارات" else "Skills stations"
    val kitTerms = if (ar) "مصطلحًا مترجمًا" else "Translated terms"
    val continueTitle = if (ar) "أكمل من حيث توقفت" else "Continue where you stopped"
    val startChapter = if (ar) "ابدأ الفصل" else "Start the chapter"
    val stoppedAtWord = if (ar) "توقفت عند" else "You stopped at"
    val heroUnitChip = if (ar) "وحدة كاملة" else "Full unit"
    val heroBookletChip = if (ar) "كتيّب PDF" else "PDF booklet"
    val bookletTitle = if (ar) "كتيّب الفصل" else "Chapter booklet"

    fun doneChip(done: Int, total: Int): String =
        if (ar) "أُنجزت " + done + "/" + total else "Done " + done + "/" + total

    fun seenChip(done: Int, total: Int): String = done.toString() + "/" + total

    fun drillsChip(total: Int): String =
        if (ar) total.toString() + " تدريبات" else total.toString() + " drills"

    fun unitRowSub(blocks: Int): String = if (ar) {
        blocks.toString() + " كتلة: شرح وصناديق وجداول مقارنة وفحص مصوّر"
    } else {
        blocks.toString() + " blocks: text, boxes, comparison tables and illustrated examination"
    }

    // ── Unit player (mockup 2) ──
    val bookBox = if (ar) "صندوق الكتاب" else "Book box"
    val fromTheChapter = if (ar) "من قلب الفصل" else "From the heart of the chapter"
    val boxKindEmergency = if (ar) "طوارئ" else "Emergency"
    val boxKindEvidence = if (ar) "دليل" else "Evidence"
    val examMapLabel = if (ar) "افحص نفسك — خريطة الفحص" else "Check yourself — examination map"
    val figureLabel = if (ar) "شكل من الكتاب" else "Figure from the book"
    val termHint = if (ar) {
        "المصطلح المظلَّل يفتح بطاقة المصطلحات بترجمته وشرحه."
    } else {
        "A highlighted term opens its term card with its translation and note."
    }
    val termCardTitle = if (ar) "بطاقة مصطلح" else "Term card"
    val cardsTile = if (ar) "بطاقة مراجعة" else "Review cards"
    val caseTile = if (ar) "الحالة المتفرعة" else "Branching case"
    val exitTile = if (ar) "اختبار الخروج" else "Exit test"
    val passWord = if (ar) "النجاح" else "Pass at"

    fun blockOf(current: Int, total: Int): String =
        if (ar) "الكتلة " + current + " من " + total else "Block " + current + " of " + total

    fun stepsLabel(count: Int): String =
        if (ar) count.toString() + " خطوات" else count.toString() + " steps"

    fun questionsLabel(count: Int): String = when {
        ar -> count.toString() + " سؤالًا"
        count == 1 -> "1 question"
        else -> count.toString() + " questions"
    }

    // ── Study screens ──
    val cardsHeading = if (ar) "بطاقات المراجعة" else "Flashcards"
    val termsHeading = if (ar) "المصطلحات" else "Terms"
    val gradeButton = if (ar) "تصحيح اختبار الخروج" else "Grade exit test"
    val cumulativeTile = if (ar) "الاختبار التراكمي" else "Cumulative test"
    val cumulativeIntro = if (ar) {
        "أسئلة مختلطة من اختبارات خروج الفصول التي أتممتها فقط — تتجدد المجموعة في كل مرة."
    } else {
        "Mixed questions from the exit tests of chapters you completed only — a fresh set every time."
    }
    val cumulativeGrade = if (ar) "تصحيح الاختبار التراكمي" else "Grade cumulative test"
    val cumulativeRegen = if (ar) "مجموعة جديدة" else "New set"
    val cumulativeEmpty = if (ar) {
        "لا توجد فصول منجزة بعد — أنجز فصلًا أولًا ليظهر الاختبار التراكمي."
    } else {
        "No completed chapters yet — finish a chapter first to unlock the cumulative test."
    }
    val passedWord = if (ar) "ناجح ✓" else "Passed ✓"
    val tapToFlip = if (ar) "انقر لقلب البطاقة" else "Tap to flip the card"
    val correctChoice = if (ar) "إجابة صحيحة" else "Correct answer"
    val wrongChoice = if (ar) "ليست الأفضل" else "Not the best choice"
    val layerUnavailable = if (ar) "هذه الطبقة غير متاحة بعد." else "This layer is not available yet."

    fun notPassedWord(percent: Int): String =
        if (ar) "لم يصل إلى " + percent + "% بعد" else "Not at " + percent + "% yet"

    fun exitSubLabel(count: Int): String =
        questionsLabel(count) + " · " + passWord + " " + DavidsonAccess.EXIT_PASS_PERCENT + "%"

    // ── Emergency mode (mockup 3) ──
    val emergencyModeLabel = if (ar) "وضع الطوارئ — دافيدسون" else "Emergency mode — Davidson"
    val currentDrillLabel = if (ar) "التدريب الحالي" else "Current drill"
    val drillsTagline = if (ar) {
        "قرارات سريعة بإجابات فورية من صناديق الكتاب"
    } else {
        "Fast decisions with instant answers from the book's boxes"
    }
    val drillWord = if (ar) "التدريب" else "Drill"
    val revealAnswer = if (ar) "اكشف إجابة الكتاب" else "Reveal the book's answer"
    val answerLabel = if (ar) "الإجابة" else "The book's answer"
    val knowIt = if (ar) "أعرفها تمامًا" else "I know this well"
    val reviewLater = if (ar) "راجعها معي لاحقًا" else "Review it with me later"
    val nextDrill = if (ar) "التدريب التالي" else "Next drill"
    val finishDrills = if (ar) "إنهاء وضع الطوارئ" else "Finish emergency mode"
    val drillsFooter = if (ar) {
        "كل تدريب مربوط بصندوقه في الكتاب — ترجع له بنقرة واحدة"
    } else {
        "Every drill is tied to its box in the book — one tap takes you back to it"
    }
    val statElapsed = if (ar) "منذ بدء التدريب" else "Since you started"
    val statKnown = if (ar) "أعرفها" else "Known"
    val statReview = if (ar) "للمراجعة" else "To review"
    val allDrillsDone = if (ar) "أنهيت تدريبات هذا الفصل" else "You finished this chapter's drills"

    fun drillOf(current: Int, total: Int): String =
        if (ar) "التدريب " + current + " من " + total else "Drill " + current + " of " + total

    // ── Unit finale (build 1.2.58): the chapter zubda, the in-
    // reading checks, the big chapter case and the chapters the
    // book itself cross-references. ──
    val zubdaTile = if (ar) "زبدة الفصل" else "Chapter zubda"
    val zubdaHeading = if (ar) "زبدة الفصل — مراجعة سريعة" else "Chapter zubda — quick review"
    val bigCaseTile = if (ar) "حالة الفصل الكبيرة" else "The big chapter case"
    val finaleTitle = if (ar) "خاتمة الوحدة" else "Unit finale"
    val relatedTitle = if (ar) "فصول ذات صلة" else "Related chapters"
    val relatedSub = if (ar) {
        "يحيل إليها هذا الفصل نفسه في الكتاب"
    } else {
        "This chapter itself points to them in the book"
    }
    val relatedUpcoming = if (ar) "قادم في خريطة الكورس" else "Coming in the course map"
    val checkLabel = if (ar) "افحص نفسك" else "Check yourself"

}

/** The cumulative tile's subtitle: the completed-chapter
 * count its question pool is drawn from. */
fun DavStrings.cumulativeSub(done: Int): String =
    if (ar) "من " + done + " فصل منجز" else "From " + done + " completed chapter(s)"

/** The zubda tile's subtitle: how many sections it holds. */
fun DavStrings.zubdaSub(count: Int): String =
    if (ar) count.toString() + " أقسام" else count.toString() + " sections"

/** «Chapter 27» / «الفصل 27» for the related-chapters cards. */
fun DavStrings.chapterLabel(chapter: Int): String =
    if (ar) "الفصل " + chapter else "Chapter " + chapter

/** The course map's title (build 1.2.60 — the track screen
 * is now the map of the book's sections and chapters). */
val DavStrings.courseMapTitle: String
    get() = if (ar) "خريطة الكورس" else "Course map"

/** The course map's subtitle (build 1.2.60). */
val DavStrings.courseMapSub: String
    get() = if (ar) {
        "خريطة الكورس — أقسام الكتاب وفصوله بترتيب الكتاب"
    } else {
        "Course map — the book's sections and chapters, in book order"
    }

/** A chapter card's unit count: «8 وحدات» / "8 units". */
fun DavStrings.unitsCountLabel(count: Int): String = when {
    ar -> count.toString() + " وحدات"
    count == 1 -> "1 unit"
    else -> count.toString() + " units"
}

/** The chapter home's units-list title (build 1.2.60). */
val DavStrings.chapterUnitsTitle: String
    get() = if (ar) "وحدات الفصل" else "The chapter's units"

/** The chapter home's units-list subtitle. */
val DavStrings.chapterUnitsSub: String
    get() = if (ar) {
        "افتح أي وحدة واقرأها كاملة — بترتيب الكتاب"
    } else {
        "Open any unit and read it whole — in book order"
    }

/** 1.2.72 D2: the track download's live file counter text. */
internal fun davDownloadProgressText(ar: Boolean, done: Int, total: Int): String =
    if (ar) "جارٍ التحميل $done/$total" else "Downloading $done/$total"
