# حالة البناء المباشر — وطني (watani-direct)

## آخر حالة: 25 أكتوبر 2026 ~22:38 دمشق — خط الأساس ما زال متعثرًا

- سورس CLEANUP مستخرج في `~/workspace/watani-direct/`، و`gradle.properties` أُعيد إلى
  `org.gradle.jvmargs=-Xmx1g -Dfile.encoding=UTF-8` (بعد تجربة حذف السطر).
- Gradle 9.1.0 وGradle 8.7 يفشلان بالخطأ نفسه:
  `The first result from the daemon was empty.`

## التشخيص المؤكد حتى الآن (ليس تخمينًا)

- ديمون Gradle يشتغل فعلًا ويستمع على loopback (127.0.0.1) وينتظر،
  لكنه لا يتلقى أي اتصال أبدًا، ثم يتوقف بعد خمول دقيقتين.
- اختبارات loopback معزولة:
  - بايثون عميل + بايثون خادم: يعمل وينقل البيانات.
  - جافا خادم + بايثون عميل: يعمل وينقل البيانات.
  - جافا عميل + (جافا أو بايثون) خادم: يفشل دائمًا — `connect()` يعود
    بالنجاح شكليًا لكن الاتصال لا يصل إلى `accept()` أبدًا، والقراءة
    تعلق أو تعطي نهاية اتصال فورًا.
  - `ss` أثناء التعليق لا يظهر أي اتصال على المنفذ.
- النتيجة: المشكلة على مستوى عميل شبكة جافا (Temurin 17) في هذه البيئة،
  وليست في المشروع ولا في الذاكرة (المتاح الآن ~1.7GB) ولا في إصدار
  Gradle وحده (8.7 و9.1.0 مصابان معًا). بناء hello-app نجح سابقًا لأنه
  عمل داخل عملية Gradle نفسها بلا ديمون/مصافحة TCP.

## الخطوات التالية المقترحة (لم تُنفذ بعد)

1. تتبع `strace` لاستدعاء `connect()` من عميل جافا لرؤية العنوان الفعلي
   (ملفات الاختبار السابقة كانت في /tmp وضاعت مع إعادة تشغيل الخدمة —
   أي اختبار جديد يوضع في workspace لا في /tmp).
2. تجربة JDK آخر (غير Temurin 17) أو Gradle 9.3.1 (إصدار الـwrapper
   المحدد بالمشروع) — مع العلم أن الدليل الحالي يرجح أن المشكلة بيئية
   لا إصدارية، فلا وعد بالنجاح قبل اختبار حي.
3. إن ثبت أن مصافحة الديمون مستحيلة في هذه البيئة، يعاد تقييم مسار
   البناء كاملًا مع الدكتور قبل حرق وقت إضافي (لا بناء يدوي بلا Gradle
   لمشروع Compose+Firebase — مخاطرة أخطاء أعلى).

## ملاحظات تشغيلية

- ممنوع قتل عمليات البوتات أو لمسها أثناء تحرير الذاكرة.
- لا تعرض مخرجات `env` كاملة: تحوي بيانات اعتماد بروكسي.
- إعادة تشغيل الخدمة 25 أكتوبر ~22:3x مسحت /tmp فقط؛ workspace سليم.

## تصحيح (26 أكتوبر ~02:25، بأمر الدكتور «شبيك نسيت؟»)

- **GitHub Actions ليس اقتراحًا جديدًا — هو المسار المعتمد أصلًا منذ 10 أكتوبر:**
  مستودع خاص `drbasharmohammad-bit/medpro-watani-app` + workflow يبني APK موقّعًا
  عند كل push، ومختبر وناجح (الناتج محليًا:
  `~/workspace/watani-native-app/medpro-watani-v1-github-actions.apk`).
  القرار يومها: البناء السحابي هو المسار المعتمد بدل المحلي.
- **هذا يحل عقدة البناء المحلي مباشرة:** عطل loopback في جافا هنا لا يمس
  عدّاء GitHub (Ubuntu) — البناء هناك لا يعتمد على بيئتنا.
- **لكن workflow القديم لا يصلح كما هو لسورس الاستوديو الحالي:**
  `watani-v3/.github/workflows/build-apk.yml` مبني لتطبيق v1 (Node +
  `android/` + `assembleRelease` + أسرار keystore) — وسورس CLEANUP الحالي
  Kotlin/Compose بجذر Gradle مختلف (AGP 9.1.1، wrapper 9.3.1) فيحتاج
  workflow جديدًا، لا نسخ القديم.
- **لا دفع لأي مستودع قبل كلمة الدكتور** — الدفع قرار حساب/نشر بيديه.

## أسرع طريق (26 أكتوبر ~02:44 — بأمره «أنجز بأسرع وقت، بلا تخطيط 30 يوم»)

- **المسار الأسرع لا ينتظر مفتاح Claude ولا إصلاح جافا المحلي:** بناء
  خط الأساس عبر GitHub Actions مباشرة.
- **workflow جديد جاهز محليًا (بلا دفع):**
  `watani-direct/.github/workflows/build-debug.yml` — يبني Debug APK من
  سورس الاستوديو الحالي.
- **اكتشافان مهمّان أثناء تجهيزه:**
  1. لا يوجد `gradlew` في تصدير الاستوديو — الـworkflow ينزّل Gradle 9.3.1
     (المثبتة بـ`gradle-wrapper.properties`) على العدّاء ويشغّلها مباشرة.
  2. لا يوجد `debug.keystore` في التصدير (و`.gitignore` يستثنيه)، بينما
     `app/build.gradle.kts` يوجّه توقيع debug إليه — الـworkflow يولّد
     واحدًا جديدًا قبل البناء.
- **⛔ عائق صريح بعد أول بناء سحابي:** مفتاح debug الجديد له بصمة SHA-1
  مختلفة عن بصمة الاستوديو المسجلة بـFirebase — الـworkflow يطبعها في
  ملخص المهمة، ويجب تسجيلها بـFirebase (مشروع national-exam-8ecba) قبل
  أن يعمل دخول Google في APK سحابي. باقي التطبيق يُختبر قبل هذه الخطوة،
  ومفتاح الاستوديو نفسه غير موجود بالتصدير فلا بديل عن التسجيل.
- **ما زال بانتظار كلمته:** وجهة الدفع (أي مستودع/فرع) + أمر الدفع نفسه.
  بعدها: بناء خط الأساس أولًا لإثبات خط الأنابيب، ثم الميزات على دفعات
  مع إعادة بناء — لا تقسيم على 30 يوم، ولا انتظار للمفتاح.

## موقفه (26 أكتوبر ~02:47 — تصحيح مهم)

- مسار GitHub مستقل تمامًا عن مسار الاستوديو؛ لا يربط أحدهما الآخر.
  الباك إند (Firebase) واحد، لكن كل توقيع له بصمته، وإضافة بصمة جديدة
  لا تلغي القديمة — نسخة الاستوديو تبقى شغالة.
- تسجيل البصمة إجراء روتيني سبق تنفيذه (11 أكتوبر أُضيفت بصمة واشتغل
  الدخول؛ ونفس الإجراء أصلح دخول HDR عند تغيير مفتاحه) — لا يُعرض
  بعد الآن كعائق، بل كخطوة صغيرة بعد أول بناء سحابي.

## طريقة الإنشاء التي يريدها الدكتور (26 أكتوبر ~02:52)

- **Claude Code — الاسم صحيح:** أداة Anthropic الرسمية لسطر الأوامر،
  تعمل داخل مجلد المشروع على الملفات الحقيقية (قراءة/تعديل/تشغيل
  أوامر/تكرار على الأخطاء) — ليست دردشة مثل duck.ai، ولا بنّاء صندوق
  أسود مثل الاستوديو. لذلك هي الطريقة التي يريدها: إنشاء صحيح على
  السورس الفعلي، مع إمكانية التحقق من الملفات نفسها.
- **تقسيم الأدوار المتفق عليه ضمنًا:** Claude Code للكتابة، وGitHub
  Actions للبناء فقط (السحابة لا تكتب كودًا)، والتحقق مني (مشرف خبير +
  كاشف أخطاء + جسّ dex + توصيل)، والحكم النهائي من جهازه.
- **حالة الإعداد:** Claude Code غير مثبّت هنا بعد (لا `claude` ولا
  `~/.claude`)؛ التثبيت عبر npm عند وصول المفتاح، مع توجيهه لنقطة
  اتصال الوسيط (ANTHROPIC_BASE_URL) إن كان المفتاح من media-booster،
  ومكالمة تجريبية صغيرة أولًا للتحقق من التوافق قبل حرق الرصيد.
- **قيد صريح:** Claude Code لا يستطيع التجميع محليًا هنا (عطل loopback
  نفسه) — حلقة العمل: كتابة محليًا ← دفع ← بناء Actions ← قراءة
  السجلات ← إصلاح. أبطأ من التجميع المحلي لكنها شغالة.

## تثبيت Claude Code (26 أكتوبر ~02:56 — بأمره «نزّل كلود كود وبلّش»)

- **مثبّت وغال:** Node v24.22.1 + npm 10.9.4، و`claude` على
  `/usr/bin/claude` بإصدار **2.1.310 (Claude Code)** — التثبيت نجح من
  أول محاولة، بلا مشكلة.
- **ملف تعليمات المشروع جاهز:** `watani-direct/CLAUDE.md` — يقرأه
  Claude Code تلقائيًا: قواعد عدم الاختراع، منع التجميع المحلي،
  مسار Actions، ترتيب النطاق السبعي، والتحقق من التوصيل.
- **الباقي قبل أول مهمة فعلية:** مفتاح API (بالإدخال الآمن فقط، لا
  بالمحادثة) + توجيهه لنقطة اتصال الوسيط + مكالمة تجريبية صغيرة
  للتحقق من التوافق. بلا مفتاح، الأداة مثبّتة لكنها لا تستطيع العمل.

## مفتاح 10M توكن / 24 ساعة — قادم (26 أكتوبر ~14:48، بأمره «جهز حالك»)

- **جاهز:** خطة التشغيل مكتوبة بـ`watani-direct/CLAUDE_24H_PLAN.md`:
  تسلسل المهام، مكالمة تجريبية أولًا لمعايرة عدّاد الوسيط (الصيغة
  السابقة كانت input + output×5 × نسبة الموديل، فـ«10M» قد لا تعني
  10M خامًا)، سقف لكل مهمة، وشرط توقف بعد 3 جولات تحقق فاشلة.
- **تنبيه الساعة:** إن كان التفعيل يبدأ عدّاد الـ24 ساعة، لا يُفعَّل
  المفتاح إلا لحظة بدء العمل، ويُسجَّل وقت الانتهاء فور وصوله.
- **المطلوب عند وصوله:** المفتاح بالإدخال الآمن فقط + نقطة الاتصال
  إن أعطاها البائع + وقت التفعيل/الانتهاء + وجهة الدفع قبل أول بناء.

## تفعيل مفتاح 10M — تمّ حيًّا (26 أكتوبر ~15:00 دمشق)

- **الكود المُرسل لم يكن مفتاح API بل كود استبدال (redeem):** جرّبته
  كمفتاح Bearer على `api.miraiapi.com/v1/models` فرفضه الخادم
  `401 Invalid token` — إثبات أنه قسيمة لا مفتاح.
- **الذكاء هنا كان تجاوز نموذج البائع (المتصفح) واستخدام API مباشرة:**
  قرأت صفحة `miraiapi.com/usage/` ووجدت نقاط النهاية الحقيقية:
  `GET /api/redeem/preview?code=` (فحص بلا تفعيل) ثم
  `POST /api/redeem/new` (التفعيل وإنتاج المفتاح).
- **نتيجة الفحص قبل التفعيل:** حزمة `Claude 10M tokens · 1D`
  (كود `CLAUDE_10M`)، رصيد 10,000,000، الحالة active (لم تُفعَّل بعد).
- **التفعيل تمّ:** مفتاح جديد (غير مستعاد)، رصيد 10,000,000، واختبار
  المفتاح على `/v1/models` أعطى **200 مع 11 نموذجًا**.
- **انتهاء النافذة: الثلاثاء 27 أكتوبر 2026 الساعة 14:59 دمشق**
  (24 ساعة بالضبط من التفعيل).
- **المفتاح نفسه لا يُطبع ولا يُحفظ بأي ملف:** يُستعاد داخل العملية
  نفسها عبر `POST /api/redeem/new` بالكود (يُرجع المفتاح نفسه بلا
  مضاعفة رصيد ولا تمديد، كما تنص صفحة الوسيط) ثم يُمرَّر متغير بيئة
  لعملية Claude Code فقط، ويموت معها.
- **Claude Code اختفى من `/usr/bin` مع استبدال VM (نمط متكرر):**
  أُعيد تثبيته ببادئة داخل المنزل `~/claude-tools` (يبقى بعد استبدال
  VM)، الإصدار **2.1.310**، والمسار الجديد
  `~/claude-tools/bin/claude` — لا تعتمد على `/usr/bin/claude` بعد الآن.
- **مكالمة تجريبية ناجحة (end-to-end):** Claude Code مع
  `ANTHROPIC_BASE_URL=https://api.miraiapi.com` والموديل
  `claude-sonnet-5` سرد ملفات `watani-direct` صحيحًا، خروج 0، خلال
  ~21 ثانية — التوافق مع الوسيط مثبت، لا افتراض.
- **اختيار الموديل من الكتالوج الحي (`/api/mirai/catalog`):**
  `claude-sonnet-5` نسبته **0.5** (الأرخص بين كلود)، بينما
  `claude-opus-4.6/4.7/4.8` نسبتها 1.5 و`opus-5` نسبتها 2 — لذلك
  Sonnet هو الافتراضي لمعظم العمل، وOpus فقط عند الحاجة القصوى.
  صيغة الخصم المؤكدة: (input + output×5) × نسبة الموديل.
- **المتبقي قبل أول بناء Actions:** وجهة الدفع (قرار الدكتور) — الكتابة
  نفسها لا تحتاج الدفع، فالمهمة الأولى (توصيل اللوحة) انطلقت فورًا
  بعد التفعيل.

## المهمة 1 — توصيل اللوحة: منجزة ومتحقق منها من السورس (26 أكتوبر ~15:12)

- **ملف واحد فقط تغيّر:** `MainActivity.kt` (SHA بعد التعديل يطابق
  `21c7d23d…`، متحقق منه مباشرة لا من تقرير العامل).
- **6 حالات توجيه أُضيفت قبل `else` مباشرة (أسطر 352–357):**
  محطات OSCE ← OsceStationsScreen، مختبر غازات الدم ← AbgLabScreen،
  مدرب تخطيط القلب ← EcgTrainerScreen، محاكاة المناوبة الليلية ←
  NightShiftSimulatorScreen، مختبر القيم المخبرية ← LabValuesLabScreen،
  الحاسبات السريرية الموسعة ← ClinicalCalculatorsExpandedScreen.
- **التحقق الذاتي (parse للملف لا كلام العامل):** قائمة اللوحة 28 بندًا؛
  حالات `when` الكلية 35 = 26 بند لوحة + 9 سلاسل غير لوحة من
  callbacks أخرى؛ **تساقط 0** — المريض الافتراضي يذهب لتبويب CASES
  عبر `onClick`، وتسجيل الخروج يوقّع الخروج عبر `onClick`، وكل شاشة
  من الـ6 موجودة فعلًا بتوقيع `onBack` فقط. فائدة جانبية: زر
  الحاسبات من الرئيسية كان يضبط نفس سلسلة «الحاسبات الموسعة» فصار
  يعمل هو الآخر.
- **دروس تشغيلية للمهام التالية:** (1) `--dangerously-skip-permissions`
  مرفوض عند التشغيل كـroot — استخدم `-p --allowedTools
  Read,Edit,Grep,Glob,Bash` بدلًا منه. (2) إعادة الاستبدال بنفس
  الكود تنجح وتُرجع المفتاح نفسه بلا مضاعفة رصيد — فشل جولة لا يحرق
  الكود، لكن الساعة تجري من أول تفعيل ناجح.
- **لم يُدَّعَ تجميع ولا تشغيل على جهاز:** البناء المحلي ممنوع
  بالتصميم، ولم يُدفع شيء بعد — بناء Actions + جسّ dex + فحص الجهاز
  ما زالت بانتظار قرار وجهة الدفع.

## المهمة 2 — تعريب مدرب الأصوات: منجزة بالكود ومتحقق منها (26 أكتوبر ~15:23)

- **3 ملفات فقط تغيّرت** (متحقق بالبصمات والتواريخ، وMainActivity
  ما زالت على بصمة المهمة 1): `AuscultationModels.kt` (أنواع بيانات
  الظرف العربي)، `WataniRepository.kt` (تحميل `auscultation_ar.json`
  وتخزينه المؤقت مع التحقق من العدد)،
  `AuscultationTrainerScreen.kt` (عرض العنوان والوصف العربي مع
  الرجوع للإنجليزية عند غيابه).
- **48/48 متحقق منها حيًّا:** ملف العربي 48 مقطعًا (قلب 28 / رئة 20)،
  ومجموعة الـIDs مطابقة تمامًا لمجموعة الملف الحي بلا نقص ولا زيادة،
  وكلها بعنوان ووصف عربي غير فارغين.
- **القلب بلا أسماء أمراض مخترعة:** فحص أوصاف الـ28 عن مصطلحات
  مرضية أعطى صفر إصابة — صفات نفخات + نتيجة مسجلة فقط.
- **الرئة بتنبيه مزدوج متحقق:** أوصاف الـ20 كلها تحمل عبارة أن
  التشخيص هو تشخيص المريض المسجّل وليس مستنتجًا من الصوت، وفوقها
  سطر تنبيه منفصل بالشاشة (سطر 221) يظهر فقط للرئة عند توفر العربي.
- **الصوت لم يُمس:** لا ملفات JSON ولا صوت أُضيفت تحت `app/src`
  (العدد صفر)، وآلية التشغيل كما هي.
- **⚠️ النشر معلّق:** الملف العربي الحي يرد **404** حتى الآن — لم
  ينشره أحد. الكود جاهز ويعرض العربية تلقائيًا لحظة نشر الملف بلا
  تعديل كود، وحتى ذلك الحين يرجع للإنجليزية السابقة بلا عطل.
- **ملاحظتان صغيرتان من العامل (ليستا فشلًا):** (أ) أول فتح قد ينتظر
  محاولة العربي قبل عرض الإنجليزية على الشبكة البطيئة (اليوم تفشل
  سريعًا بـ404)؛ (ب) عناوين رئة مكررة قد تقلّص خيارات الاختبار عن 4
  بعد إزالة التكرار، مع بقاء المقارنة صحيحة.



## يوميات الإصدارات 1.2.19–1.2.57 (نُقلت من app/build.gradle.kts — 1.2.70 C10)

النص أدناه كان يعيش تعليقاتٍ فوق versionCode في ملف البناء حتى 1.2.69؛ نُقل حرفيًا إلى هنا لأن ملف البناء يصف الحاضر فقط وسجل التغييرات مكانه مستنداته.

```
    // 1.2.19 (Nov 2026): everything in 1.2.18 (Android 7 crash fix via
    // core library desugaring + firebase-ai removal) PLUS the in-app
    // Privacy Policy / Terms / Medical Disclaimer screen (approved
    // POLICY_TEXT.md bundled as an asset; consent links under the
    // sign-in button open it at their section; permanent drawer item).
    // Ascending versionCode so it installs as an update over 1.2.22.
    // 1.2.23 (Nov 2026): real phone notifications (explicit permission,
    // daily study reminder + mistakes-due alert, boot-resilient),
    // home-screen widget (exam countdown + daily goal + focus minutes),
    // smart daily goal card, and the upgraded immersive focus timer
    // (modes, subject tagging, light stats).
    // 1.2.24 (Nov 2026): widget family redesign (doctor's ruling after
    // testing 1.2.23 on his phone) — three sizes (countdown-only /
    // day / large resizable), live per-second countdown via a
    // self-ticking Chronometer, and student-set daily goals only:
    // his own question target plus free-text day goals edited in the
    // «أهدافي اليوم» home card and mirrored to the widgets instantly;
    // the auto goal survives only as an optional dialog suggestion.
    // 1.2.25 (Nov 2026): widget v3 built exactly on the doctor's
    // approved visual mockups — Syrian-landmark photo backgrounds
    // (30 landmarks, deterministic daily rotation or the student's
    // fixed pick, blended under the approved burgundy gradient),
    // unit-labeled chronometer (ساعة/دقيقة/ثانية), genuinely
    // different content per size, a rich in-app widget-settings
    // screen, and quick-action buttons that each open their OWN
    // intended screen in the app (focus / mistakes bank / questions
    // tab / library) via per-button routed PendingIntents.
    // 1.2.26 (Nov 2026): «دورة كاملة» — a third path at the top of
    // بنك الوطني (beside the per-subject paths, whose own
    // «حسب المواضيع | حسب السنوات» toggle is untouched): one named
    // dawra assembled at runtime from every downloaded subject
    // shard, in the official 27-subject order with in-session
    // subject separators, explicit coverage (missing subjects are
    // listed with the same download action, never hidden), and the
    // sitting runs on the existing quiz engine — same card,
    // explanation/الزبدة, mistakes bank and vault recording — with
    // an end card showing the total plus the per-subject split.
    // 1.2.30 (Nov 2026): the five lock-screen features the doctor
    // approved from the prepared mocks — (1) a permanent silent
    // countdown card (exam countdown + daily-goal progress) on the
    // lock screen, (2) the question of the day as a morning
    // lock-screen notification whose tap opens the daily-challenge
    // screen (wired into navigation at last), (3) a live focus
    // session bar (foreground service + countdown chronometer +
    // pause/finish actions) so a pomodoro survives app closure,
    // (4) the mistakes-due alert on its own independent time with
    // a «ابدأ المراجعة» action that opens the review session
    // directly, and (5) a strong full-screen study alarm page over
    // the lock screen with start/snooze, falling back to the plain
    // reminder when the full-screen permission is absent. All five
    // are opt-in and OFF by default, managed from the existing
    // «الإشعارات والتذكير» screen; sign-in/consent (1.2.29) and
    // every other existing behavior are untouched.
    // 1.2.57 (Nov 2026): Davidson sample rebuilt on the doctor's
    // approved mockups (branch feature/davidson-course, sample
    // only — NOT a public release, minVersion untouched, the
    // section stays HIDDEN/owner-only): the track home becomes
    // the chapter hero with a progress ring, a truthful
    // «أكمل من حيث توقفت» resume pill and the patient's-journey
    // rows in Davidson's own order; the unit player becomes the
    // deep reader (segmented block progress, gold-framed book
    // boxes, comparison tables, examination maps, tappable
    // glossary terms, bottom bar into cards/case/exit test);
    // and the immersive emergency mode drills the chapter's
    // emergency boxes under a session timer with self-assessed
    // answers. The five phase-0 display defects are fixed in
    // code: layer and section titles follow the track language
    // (layer titles read from the layer files themselves), the
    // unit card carries its full title and contents, the
    // booklet URL includes the language track (was a 404), and
    // the index is silently revalidated on section open instead
    // of sticking forever. Journey progress (seen layer items,
    // drill assessments, reading position, case answers) is
    // recorded per language track in the Davidson store.
```

## سطور إغلاق 1.2.70 (تُستكمل بندًا بندًا وتُنقل إلى سجل الإصدار عند التسليم)

- **Z5 — anki.json (2.0MB) يبقى مدمجًا:** حكم التدقيق نفسه (A5): الإبقاء مقبول لأنه ثابت، ونقله خادميًا يُنظر فيه عند أول تعديل كبير لقسم البطاقات. العطل الحقيقي المرتبط به — احتجاز تحميل البطاقات خلف جلب شبكي حتى 3×60ث — ليس عطل حجم بل عطل ترتيب تحميل، ويُصلَح بـO2 (المحلي الجاهز أولًا والجلب تحديث خلفي). لا تغيير كود في هذا البند.
- **O4 — ذرّية الشروحات مع القسم مغطاة عمليًا بلا تغيير كود:** طبقة الشروحات ليست جزءًا ذرّيًا من تنزيل القسم بنيويًا، لكن الآلية القائمة تغطيها: (1) قاعدة الحزمة في `MainViewModel.downloadSection` — القسم لا يُعلن مكتملًا حتى تنجح `prefetchExplanations`، وفشلها يضبط `explanationFailedPath` فيظهر شريط «شروحاتها لم تكتمل» مع زر «إعادة محاولة الشروحات» الذي يعيد جلب الشروحات وحدها دون إعادة تنزيل الأسئلة (تحقق بالكود في جولة 1.2.70)؛ (2) وبـO1 صارت قراءة الشروحات كاش-أولًا فالمحلي يُسلَّم فورًا والتحديث خلفي. الراية والزر سليمان فعلًا، فلا تغيير كود في هذا البند.
- **C4 (تكملة) — MedicalReferenceSuite يبقى دينًا موثّقًا:** ملف `ui/reference/MedicalReferenceSuite.kt` (1,509 أسطر) نمط مجاور لكنه بناء برمجي (استدعاءات بناء بيانات) لا قوائم حرفية كالموجات، فلم يُحوَّل في هذا البناء بقرار الخطة نفسها؛ يبقى دينًا معماريًا موثّقًا هنا حتى جولة تحويل خاصة به.
- C2/C3/C5 (1.2.70): الخطوة الأولى من التفكيك المرحلي منجزة — مجال First Aid استُخرج من WataniRepository إلى FirstAidRepository.kt جديد (436 سطرًا؛ المحرك والكتيّبات والوسائط وحالة الكاش/التحديث الخاصة بالمجال)، وWataniRepository نزل من 3,395 إلى 3,071 سطرًا ويحتفظ بكل الأسماء العامة كمفوّضات من سطر واحد فلم يتغير أي مستدعٍ. الخطة المرحلية المتبقية دينٌ موثّق لا يُدّعى إتمامه: بقية مجالات WataniRepository (قلب التنزيل/البنوك، المكتبة/HLS، الحالات والحزم) تُستخرج عند اللمس التالي لكل مجال، وPdfViewerScreen ‏(2,659 سطرًا) وMainActivity ‏(2,580 سطرًا) يُفككان عند لمسهما — لا إعادة كتابة شاملة بأي بناء قادم بلا قرار منفصل.
