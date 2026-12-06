package sy.medpro.watani.ui.girls

/**
 * The 100 motivational phrases for the Girls share cards (1.2.75).
 *
 * Source of truth: `~/workspace/medpro-watani/girls-cards/PHRASES.md`
 * — exactly 100 phrases, 50 Arabic + 50 English, 5 AR + 5 EN per theme,
 * 10 themes. The ids here (1–100) match the numbering in that file, and
 * the theme of phrase [id] is the design family `(id - 1) / 10` in
 * [GirlsDesigns]. Original writing for Syrian medical students; no
 * internal bank or programming wording anywhere.
 */
enum class GirlsPhraseLanguage { ARABIC, ENGLISH }

data class GirlsPhrase(
    val id: Int,
    val language: GirlsPhraseLanguage,
    val text: String
)

object GirlsPhrases {
    val all: List<GirlsPhrase> = listOf(
        // المجموعة 1: هوية الطبيبة (1–10)
        GirlsPhrase(1, GirlsPhraseLanguage.ARABIC, "أنا لستُ فتاة عادية، أنا طبيبة"),
        GirlsPhrase(2, GirlsPhraseLanguage.ENGLISH, "I'm not just a girl, I'm a doctor"),
        GirlsPhrase(3, GirlsPhraseLanguage.ARABIC, "سأوقّع يوماً ما: الدكتورة..."),
        GirlsPhrase(4, GirlsPhraseLanguage.ENGLISH, "My white coat is already waiting for me"),
        GirlsPhrase(5, GirlsPhraseLanguage.ARABIC, "لقب \"دكتورة\" ليس حلماً، إنه موعد"),
        GirlsPhrase(6, GirlsPhraseLanguage.ENGLISH, "I wear ambition like a second skin"),
        GirlsPhrase(7, GirlsPhraseLanguage.ARABIC, "أنا لا أدرس الطب، أنا أصنع طبيبة"),
        GirlsPhrase(8, GirlsPhraseLanguage.ENGLISH, "One day, 'Doctor' will be my name"),
        GirlsPhrase(9, GirlsPhraseLanguage.ARABIC, "ستُناديكِ الممرضة يوماً: \"دكتورة\""),
        GirlsPhrase(10, GirlsPhraseLanguage.ENGLISH, "Born to heal, built to study"),
        // المجموعة 2: الحلم والطموح (11–20)
        GirlsPhrase(11, GirlsPhraseLanguage.ARABIC, "حلمي أكبر من تعبي"),
        GirlsPhrase(12, GirlsPhraseLanguage.ENGLISH, "Dream big, study hard"),
        GirlsPhrase(13, GirlsPhraseLanguage.ARABIC, "أحلم بثوب أبيض، وأسعى إليه كل يوم"),
        GirlsPhrase(14, GirlsPhraseLanguage.ENGLISH, "My dream is too big to quit on"),
        GirlsPhrase(15, GirlsPhraseLanguage.ARABIC, "حلمي ليس بعيداً، إنه بعد الامتحان"),
        GirlsPhrase(16, GirlsPhraseLanguage.ENGLISH, "I chase my dream one page at a time"),
        GirlsPhrase(17, GirlsPhraseLanguage.ARABIC, "سأصل، مهما طال الطريق"),
        GirlsPhrase(18, GirlsPhraseLanguage.ENGLISH, "The white coat is my dream, the exam is my road"),
        GirlsPhrase(19, GirlsPhraseLanguage.ARABIC, "الحلم الذي لا يفارقني يستحق التعب"),
        GirlsPhrase(20, GirlsPhraseLanguage.ENGLISH, "My dream has a deadline: the exam day"),
        // المجموعة 3: التعب والاجتهاد (21–30)
        GirlsPhrase(21, GirlsPhraseLanguage.ARABIC, "لا أخاف التعب، أخاف الندم"),
        GirlsPhrase(22, GirlsPhraseLanguage.ENGLISH, "Today's effort is tomorrow's title"),
        GirlsPhrase(23, GirlsPhraseLanguage.ARABIC, "التعب يزول، والإنجاز يبقى"),
        GirlsPhrase(24, GirlsPhraseLanguage.ENGLISH, "Tired today, doctor tomorrow"),
        GirlsPhrase(25, GirlsPhraseLanguage.ARABIC, "عرقي اليوم، فخري غداً"),
        GirlsPhrase(26, GirlsPhraseLanguage.ENGLISH, "Sweat now, pride later"),
        GirlsPhrase(27, GirlsPhraseLanguage.ARABIC, "كل ساعة دراسة تقرّبني من هدفي"),
        GirlsPhrase(28, GirlsPhraseLanguage.ENGLISH, "I study while others sleep — that is my edge"),
        GirlsPhrase(29, GirlsPhraseLanguage.ARABIC, "اجتهادي اليوم هو نجاحي غداً"),
        GirlsPhrase(30, GirlsPhraseLanguage.ENGLISH, "The books are heavy, but my dream is heavier"),
        // المجموعة 4: القوة والصبر (31–40)
        GirlsPhrase(31, GirlsPhraseLanguage.ARABIC, "قوية كوردةٍ تثبت وسط العاصفة"),
        GirlsPhrase(32, GirlsPhraseLanguage.ENGLISH, "Strong women heal the world"),
        GirlsPhrase(33, GirlsPhraseLanguage.ARABIC, "لا تستسلمي، أنتِ أقرب مما تظنين"),
        GirlsPhrase(34, GirlsPhraseLanguage.ENGLISH, "I bend, I never break"),
        GirlsPhrase(35, GirlsPhraseLanguage.ARABIC, "أنا لا أنكسر، أنا أزهر"),
        GirlsPhrase(36, GirlsPhraseLanguage.ENGLISH, "Stronger than the hardest question"),
        GirlsPhrase(37, GirlsPhraseLanguage.ARABIC, "أنا أقوى مما أظن"),
        GirlsPhrase(38, GirlsPhraseLanguage.ENGLISH, "My patience outlasts every exam"),
        GirlsPhrase(39, GirlsPhraseLanguage.ARABIC, "قوتي في استمراري"),
        GirlsPhrase(40, GirlsPhraseLanguage.ENGLISH, "Storms don't scare roses that know their roots"),
        // المجموعة 5: النجاح في الامتحان الوطني (41–50)
        GirlsPhrase(41, GirlsPhraseLanguage.ARABIC, "سأجتاز الوطني، وأرفع رأس أهلي"),
        GirlsPhrase(42, GirlsPhraseLanguage.ENGLISH, "The national exam is a door, not a wall"),
        GirlsPhrase(43, GirlsPhraseLanguage.ARABIC, "النجاح في الوطني قرار، وليس حظاً"),
        GirlsPhrase(44, GirlsPhraseLanguage.ENGLISH, "One exam stands between me and my title"),
        GirlsPhrase(45, GirlsPhraseLanguage.ARABIC, "سأخرج من قاعة الامتحان طبيبة"),
        GirlsPhrase(46, GirlsPhraseLanguage.ENGLISH, "I didn't study this hard to stop now"),
        GirlsPhrase(47, GirlsPhraseLanguage.ARABIC, "يوم النتيجة، سأبتسم وأقول: نجحت"),
        GirlsPhrase(48, GirlsPhraseLanguage.ENGLISH, "Pressure makes doctors, not excuses"),
        GirlsPhrase(49, GirlsPhraseLanguage.ARABIC, "الوطني سؤاله صعب، وإرادتي أصعب"),
        GirlsPhrase(50, GirlsPhraseLanguage.ENGLISH, "I came this far to finish, not to fear"),
        // المجموعة 6: المستقبل (51–60)
        GirlsPhrase(51, GirlsPhraseLanguage.ARABIC, "مستقبلي يبدأ من هذا الكتاب"),
        GirlsPhrase(52, GirlsPhraseLanguage.ENGLISH, "The future is mine"),
        GirlsPhrase(53, GirlsPhraseLanguage.ARABIC, "الغد يحمل لي ثوباً أبيض"),
        GirlsPhrase(54, GirlsPhraseLanguage.ENGLISH, "Tomorrow wears a white coat"),
        GirlsPhrase(55, GirlsPhraseLanguage.ARABIC, "سأكون الطبيبة التي يحتاجها وطني"),
        GirlsPhrase(56, GirlsPhraseLanguage.ENGLISH, "The future belongs to those who prepare today"),
        GirlsPhrase(57, GirlsPhraseLanguage.ARABIC, "أنا أبني مستقبلي بيدي"),
        GirlsPhrase(58, GirlsPhraseLanguage.ENGLISH, "My future self is already proud of me"),
        GirlsPhrase(59, GirlsPhraseLanguage.ARABIC, "سأكتب قصتي بنفسي"),
        GirlsPhrase(60, GirlsPhraseLanguage.ENGLISH, "Every chapter I finish builds my tomorrow"),
        // المجموعة 7: الثقة بالنفس (61–70)
        GirlsPhrase(61, GirlsPhraseLanguage.ARABIC, "أنا قادرة، وسأثبت ذلك"),
        GirlsPhrase(62, GirlsPhraseLanguage.ENGLISH, "I don't need permission to be great"),
        GirlsPhrase(63, GirlsPhraseLanguage.ARABIC, "أنا أستحق أن أكون طبيبة"),
        GirlsPhrase(64, GirlsPhraseLanguage.ENGLISH, "I trust my mind, my hands, and my heart"),
        GirlsPhrase(65, GirlsPhraseLanguage.ARABIC, "أنا فخورة بنفسي وبما وصلت إليه"),
        GirlsPhrase(66, GirlsPhraseLanguage.ENGLISH, "Doubt is a question I already answered"),
        GirlsPhrase(67, GirlsPhraseLanguage.ARABIC, "ثقتي لا تهزها صعوبة سؤال"),
        GirlsPhrase(68, GirlsPhraseLanguage.ENGLISH, "I stand tall in my own story"),
        GirlsPhrase(69, GirlsPhraseLanguage.ARABIC, "أنا أعرف ما أريد، وسأصل إليه"),
        GirlsPhrase(70, GirlsPhraseLanguage.ENGLISH, "Believe in yourself, future doctor"),
        // المجموعة 8: التحدي (71–80)
        GirlsPhrase(71, GirlsPhraseLanguage.ARABIC, "التحدي صعب، وأنا أصعب"),
        GirlsPhrase(72, GirlsPhraseLanguage.ENGLISH, "The challenge is hard. I am harder."),
        GirlsPhrase(73, GirlsPhraseLanguage.ARABIC, "الصعاب تصنع الطبيبات"),
        GirlsPhrase(74, GirlsPhraseLanguage.ENGLISH, "I don't run from challenges — I face them"),
        GirlsPhrase(75, GirlsPhraseLanguage.ARABIC, "لا مستحيل أمام إرادتي"),
        GirlsPhrase(76, GirlsPhraseLanguage.ENGLISH, "I collect victories, not excuses"),
        GirlsPhrase(77, GirlsPhraseLanguage.ARABIC, "التحدي وقودي، والنجاح وجهتي"),
        GirlsPhrase(78, GirlsPhraseLanguage.ENGLISH, "Obstacles are just exams in disguise"),
        GirlsPhrase(79, GirlsPhraseLanguage.ARABIC, "كل صعوبة درس، وكل درس قوة"),
        GirlsPhrase(80, GirlsPhraseLanguage.ENGLISH, "Nothing is impossible for a determined heart"),
        // المجموعة 9: الوردة والأنوثة (81–90)
        GirlsPhrase(81, GirlsPhraseLanguage.ARABIC, "وردةٌ تحمل مشرطاً وقلباً"),
        GirlsPhrase(82, GirlsPhraseLanguage.ENGLISH, "A rose with a scalpel and a heart"),
        GirlsPhrase(83, GirlsPhraseLanguage.ARABIC, "أنوثتي قوتي، لا ضعفي"),
        GirlsPhrase(84, GirlsPhraseLanguage.ENGLISH, "Bloom where you are planted"),
        GirlsPhrase(85, GirlsPhraseLanguage.ARABIC, "رقة الوردة، وصلابة الطبيبة"),
        GirlsPhrase(86, GirlsPhraseLanguage.ENGLISH, "I bloom where I am planted — even in hospitals"),
        GirlsPhrase(87, GirlsPhraseLanguage.ARABIC, "كالوردة، أزهر رغم كل شيء"),
        GirlsPhrase(88, GirlsPhraseLanguage.ENGLISH, "Elegance is my armour, knowledge is my sword"),
        GirlsPhrase(89, GirlsPhraseLanguage.ARABIC, "وردةٌ بثوبٍ أبيض"),
        GirlsPhrase(90, GirlsPhraseLanguage.ENGLISH, "I bloom through everything"),
        // المجموعة 10: النور والأمل (91–100)
        GirlsPhrase(91, GirlsPhraseLanguage.ARABIC, "النور في نهاية النفق قريب"),
        GirlsPhrase(92, GirlsPhraseLanguage.ENGLISH, "Keep shining"),
        GirlsPhrase(93, GirlsPhraseLanguage.ARABIC, "بعد كل ليلٍ دراسة، فجرُ نجاح"),
        GirlsPhrase(94, GirlsPhraseLanguage.ENGLISH, "After every night of study, a dawn of success"),
        GirlsPhrase(95, GirlsPhraseLanguage.ARABIC, "النور الذي في داخلي لا ينطفئ"),
        GirlsPhrase(96, GirlsPhraseLanguage.ENGLISH, "I carry my own sunrise"),
        GirlsPhrase(97, GirlsPhraseLanguage.ARABIC, "الأمل لا يموت في قلبٍ مجتهد"),
        GirlsPhrase(98, GirlsPhraseLanguage.ENGLISH, "Every sunrise is a second chance"),
        GirlsPhrase(99, GirlsPhraseLanguage.ARABIC, "سأضيء طريقي بنفسي"),
        GirlsPhrase(100, GirlsPhraseLanguage.ENGLISH, "My light grows brighter with every page")
    )

    fun byId(id: Int): GirlsPhrase? = all.firstOrNull { it.id == id }
}
