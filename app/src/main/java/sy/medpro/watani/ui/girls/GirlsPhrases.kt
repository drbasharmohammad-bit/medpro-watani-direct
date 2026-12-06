package sy.medpro.watani.ui.girls

/**
 * The 100 motivational phrases for the Girls share cards (1.2.75).
 *
 * Source of truth: `~/workspace/medpro-watani/girls-cards/PHRASES.md`
 * — exactly 100 phrases, 50 Arabic + 50 English, 5 AR + 5 EN per theme,
 * 10 themes. The ids here (1–100) match the numbering in that file, and
 * the theme of phrase [id] is the design family `(id - 1) / 10` in
 * [GirlsDesigns]. 69 phrases written for Syrian medical students + 31
 * real sourced sayings/quotes (11 famous sayings + 20 global quotes
 * from women doctors/scientists); no internal bank or programming
 * wording anywhere.
 */
enum class GirlsPhraseLanguage { ARABIC, ENGLISH }

data class GirlsPhrase(
    val id: Int,
    val language: GirlsPhraseLanguage,
    val text: String
)

object GirlsPhrases {
    // The phrase texts in PHRASES.md order (1-100). The ids are
    // derived from the position, not written out: PHRASES.md
    // numbers the phrases 1-100 in this exact order, so the first
    // entry is id 1, the second id 2, and so on - writing the
    // numbers by hand would only invite a typo, and detekt's
    // MagicNumber flags every one of them.
    private val phraseTexts: List<Pair<GirlsPhraseLanguage, String>> = listOf(
        // المجموعة 1: هوية الطبيبة (1–10)
        GirlsPhraseLanguage.ARABIC to "أنا لستُ فتاة عادية، أنا طبيبة",
        GirlsPhraseLanguage.ENGLISH to "I'm not just a girl, I'm a doctor",
        GirlsPhraseLanguage.ARABIC to "اطلبوا العلم من المهد إلى اللحد",
        GirlsPhraseLanguage.ENGLISH to "I attribute my success to this: I never gave or took any excuse.",
        GirlsPhraseLanguage.ARABIC to "لقب \"دكتورة\" ليس حلماً، إنه موعد",
        GirlsPhraseLanguage.ENGLISH to "Don't ever be afraid to take a leap — work hard and do your best.",
        GirlsPhraseLanguage.ARABIC to "أنا لا أدرس الطب، أنا أصنع طبيبة",
        GirlsPhraseLanguage.ENGLISH to "One day, 'Doctor' will be my name",
        GirlsPhraseLanguage.ARABIC to "ستُناديكِ الممرضة يوماً: \"دكتورة\"",
        GirlsPhraseLanguage.ENGLISH to "Nothing in life is to be feared, it is only to be understood.",
        // المجموعة 2: الحلم والطموح (11–20)
        GirlsPhraseLanguage.ARABIC to "حلمي أكبر من تعبي",
        GirlsPhraseLanguage.ENGLISH to "Dream big, study hard",
        GirlsPhraseLanguage.ARABIC to "أحلم بثوب أبيض، وأسعى إليه كل يوم",
        GirlsPhraseLanguage.ENGLISH to "Above all, don't fear difficult moments. The best comes from them.",
        GirlsPhraseLanguage.ARABIC to "حلمي ليس بعيداً، إنه بعد الامتحان",
        GirlsPhraseLanguage.ENGLISH to "I chase my dream one page at a time",
        GirlsPhraseLanguage.ARABIC to "سأصل، مهما طال الطريق",
        GirlsPhraseLanguage.ENGLISH to "The white coat is my dream, the exam is my road",
        GirlsPhraseLanguage.ARABIC to "من سار على الدرب وصل",
        GirlsPhraseLanguage.ENGLISH to "Don't be discouraged about all your falls and obstacles.",
        // المجموعة 3: التعب والاجتهاد (21–30)
        GirlsPhraseLanguage.ARABIC to "لا أخاف التعب، أخاف الندم",
        GirlsPhraseLanguage.ENGLISH to "Never be limited by other people's limited imaginations.",
        GirlsPhraseLanguage.ARABIC to "التعب يزول، والإنجاز يبقى",
        GirlsPhraseLanguage.ENGLISH to "Tired today, doctor tomorrow",
        GirlsPhraseLanguage.ARABIC to "عرقي اليوم، فخري غداً",
        GirlsPhraseLanguage.ENGLISH to "Sweat now, pride later",
        GirlsPhraseLanguage.ARABIC to "كل ساعة دراسة تقرّبني من هدفي",
        GirlsPhraseLanguage.ENGLISH to "I was taught that the way of progress is neither swift nor easy.",
        GirlsPhraseLanguage.ARABIC to "العلم في الصغر كالنقش على الحجر",
        GirlsPhraseLanguage.ENGLISH to "The books are heavy, but my dream is heavier",
        // المجموعة 4: القوة والصبر (31–40)
        GirlsPhraseLanguage.ARABIC to "العلم نور والجهل ظلام",
        GirlsPhraseLanguage.ENGLISH to "Strong women heal the world",
        GirlsPhraseLanguage.ARABIC to "لا تستسلمي، أنتِ أقرب مما تظنين",
        GirlsPhraseLanguage.ENGLISH to "Don't be afraid of hard work.",
        GirlsPhraseLanguage.ARABIC to "أنا لا أنكسر، أنا أزهر",
        GirlsPhraseLanguage.ENGLISH to "Stronger than the hardest question",
        GirlsPhraseLanguage.ARABIC to "أنا أقوى مما أظن",
        GirlsPhraseLanguage.ENGLISH to "Follow your passion and your heart. Don't settle for less.",
        GirlsPhraseLanguage.ARABIC to "إذا علمت بنتاً فقد علمت أمة",
        GirlsPhraseLanguage.ENGLISH to "If society will not admit of woman's free development, then society must be remodeled.",
        // المجموعة 5: النجاح في الامتحان الوطني (41–50)
        GirlsPhraseLanguage.ARABIC to "سأجتاز الوطني، وأرفع رأس أهلي",
        GirlsPhraseLanguage.ENGLISH to "The national exam is a door, not a wall",
        GirlsPhraseLanguage.ARABIC to "النجاح في الوطني قرار، وليس حظاً",
        GirlsPhraseLanguage.ENGLISH to "One exam stands between me and my title",
        GirlsPhraseLanguage.ARABIC to "سأخرج من قاعة الامتحان طبيبة",
        GirlsPhraseLanguage.ENGLISH to "I didn't study this hard to stop now",
        GirlsPhraseLanguage.ARABIC to "يوم النتيجة، سأبتسم وأقول: نجحت",
        GirlsPhraseLanguage.ENGLISH to "How very little can be done under the spirit of fear.",
        GirlsPhraseLanguage.ARABIC to "الوطني سؤاله صعب، وإرادتي أصعب",
        GirlsPhraseLanguage.ENGLISH to "I came this far to finish, not to fear",
        // المجموعة 6: المستقبل (51–60)
        GirlsPhraseLanguage.ARABIC to "مستقبلي يبدأ من هذا الكتاب",
        GirlsPhraseLanguage.ENGLISH to "The future is mine",
        GirlsPhraseLanguage.ARABIC to "الغد يحمل لي ثوباً أبيض",
        GirlsPhraseLanguage.ENGLISH to "Don't let anyone rob you of your imagination, your creativity, or your curiosity.",
        GirlsPhraseLanguage.ARABIC to "سأكون الطبيبة التي يحتاجها وطني",
        GirlsPhraseLanguage.ENGLISH to "Persistence, focus, and determination will allow you to reach your goal.",
        GirlsPhraseLanguage.ARABIC to "أنا أبني مستقبلي بيدي",
        GirlsPhraseLanguage.ENGLISH to "My future self is already proud of me",
        GirlsPhraseLanguage.ARABIC to "إن لطف الطبيب نصف الدواء",
        GirlsPhraseLanguage.ENGLISH to "Every chapter I finish builds my tomorrow",
        // المجموعة 7: الثقة بالنفس (61–70)
        GirlsPhraseLanguage.ARABIC to "أنا قادرة، وسأثبت ذلك",
        GirlsPhraseLanguage.ENGLISH to "Science and everyday life cannot and should not be separated.",
        GirlsPhraseLanguage.ARABIC to "أنا أستحق أن أكون طبيبة",
        GirlsPhraseLanguage.ENGLISH to "I trust my mind, my hands, and my heart",
        GirlsPhraseLanguage.ARABIC to "أنا فخورة بنفسي وبما وصلت إليه",
        GirlsPhraseLanguage.ENGLISH to "Doubt is a question I already answered",
        GirlsPhraseLanguage.ARABIC to "ثقتي لا تهزها صعوبة سؤال",
        GirlsPhraseLanguage.ENGLISH to "I stand tall in my own story",
        GirlsPhraseLanguage.ARABIC to "أنا أعرف ما أريد، وسأصل إليه",
        GirlsPhraseLanguage.ENGLISH to "Keep going, and make it happen.",
        // المجموعة 8: التحدي (71–80)
        GirlsPhraseLanguage.ARABIC to "التحدي صعب، وأنا أصعب",
        GirlsPhraseLanguage.ENGLISH to "The challenge is hard. I am harder.",
        GirlsPhraseLanguage.ARABIC to "الصعاب تصنع الطبيبات",
        GirlsPhraseLanguage.ENGLISH to "I don't run from challenges — I face them",
        GirlsPhraseLanguage.ARABIC to "لا مستحيل أمام إرادتي",
        GirlsPhraseLanguage.ENGLISH to "I collect victories, not excuses",
        GirlsPhraseLanguage.ARABIC to "التحدي وقودي، والنجاح وجهتي",
        GirlsPhraseLanguage.ENGLISH to "Obstacles are just exams in disguise",
        GirlsPhraseLanguage.ARABIC to "كل صعوبة درس، وكل درس قوة",
        GirlsPhraseLanguage.ENGLISH to "Nothing is impossible for a determined heart",
        // المجموعة 9: أقوال مأثورة واقتباسات عالمية (81–90)
        GirlsPhraseLanguage.ARABIC to "العلم يهتف بالعمل، فإن أجابه وإلا ارتحل",
        GirlsPhraseLanguage.ENGLISH to "Never apologize for excellence.",
        GirlsPhraseLanguage.ARABIC to "من فتح باب مدرسة أغلق باب سجن",
        GirlsPhraseLanguage.ENGLISH to "Reach for the stars! Go for it!",
        GirlsPhraseLanguage.ARABIC to "العلم خير من المال",
        GirlsPhraseLanguage.ENGLISH to "Trust yourself!",
        GirlsPhraseLanguage.ARABIC to "الجاهل صغير وإن كان شيخاً، والعالم كبير ولو كان حدثاً",
        GirlsPhraseLanguage.ENGLISH to "Never underestimate your capabilities.",
        GirlsPhraseLanguage.ARABIC to "لكل داء دواء",
        GirlsPhraseLanguage.ENGLISH to "We must have perseverance and above all confidence in ourselves.",
        // المجموعة 10: النور والأمل (91–100)
        GirlsPhraseLanguage.ARABIC to "النور في نهاية النفق قريب",
        GirlsPhraseLanguage.ENGLISH to "Keep shining",
        GirlsPhraseLanguage.ARABIC to "بعد كل ليلٍ دراسة، فجرُ نجاح",
        GirlsPhraseLanguage.ENGLISH to "After every night of study, a dawn of success",
        GirlsPhraseLanguage.ARABIC to "النور الذي في داخلي لا ينطفئ",
        GirlsPhraseLanguage.ENGLISH to "I carry my own sunrise",
        GirlsPhraseLanguage.ARABIC to "الأمل لا يموت في قلبٍ مجتهد",
        GirlsPhraseLanguage.ENGLISH to "Every sunrise is a second chance",
        GirlsPhraseLanguage.ARABIC to "سأضيء طريقي بنفسي",
        GirlsPhraseLanguage.ENGLISH to "My light grows brighter with every page"
    )

    /** The 100 phrases; the id is the 1-based position in
     * [phraseTexts], so it always matches the PHRASES.md
     * numbering (1-100) as long as the order is kept. */
    val all: List<GirlsPhrase> = phraseTexts.mapIndexed { index, (language, text) ->
        GirlsPhrase(id = index + 1, language = language, text = text)
    }

    fun byId(id: Int): GirlsPhrase? = all.firstOrNull { it.id == id }
}
