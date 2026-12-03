package sy.medpro.watani.ui.features

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

// ---------------------------------------------------------------------------
// Emergency Room (غرفة الطوارئ) — FROZEN DESIGN, single-player, offline.
// No AI, no network, no images, no heavy animation, no per-second simulation.
// One case is loaded at a time. Vitals change ONLY when a decision moves the
// case to the next predetermined node. Every case, every action, every
// outcome and every feedback text below is written and reviewed in advance:
// nothing is generated at runtime. Bank: 189 cases, grouped by specialty.
// ---------------------------------------------------------------------------

data class ErVitals(
    val hr: Int? = null,
    val sbp: Int? = null,
    val dbp: Int? = null,
    val rr: Int? = null,
    val spo2: Int? = null,
    val gcs: Int? = null
)

data class ErAction(
    val label: String,
    val points: Int,
    val feedback: String,
    /** Next node id, or null when this action ends the case. */
    val nextNodeId: String? = null,
    /** Shown when the case ends on this action. */
    val endOutcome: String? = null
)

data class ErNode(
    val id: String,
    val text: String,
    val vitals: ErVitals,
    val actions: List<ErAction>
)

data class ErCase(
    val id: String,
    val title: String,
    val presentation: String,
    val guidelineRef: String,
    val startNodeId: String,
    val nodes: List<ErNode>,
    val endSummary: String
) {
    fun node(id: String): ErNode = nodes.first { it.id == id }
}

private val erCasesPilot: List<ErCase> = listOf(
    ErCase(
        id = "stemi",
        title = "ألم صدري حاد — احتشاء بارتفاع ST",
        presentation =
            "رجل 58 سنة، ألم صدري ضاغط خلف القص منذ ساعتين ينتشر للذراع اليسرى، مع تعرق وغثيان. لا قصة نزف حديث ولا " +
                "جراحة. ضغطه 150/90، ولا علامات قصور قلب.",
        guidelineRef = "ESC 2023 ACS Guidelines: ECG خلال 10 دقائق، أسبرين، وإعادة تروية فورية (PCI أولي إن أمكن خلال 120 دقيقة).",
        startNodeId = "s1",
        nodes = listOf(
            ErNode(
                id = "s1",
                text = "وصل المريض للطوارئ قبل 5 دقائق. ما أول ما تفعله؟",
                vitals = ErVitals(hr = 98, sbp = 150, dbp = 90, rr = 18, spo2 = 97, gcs = 15),
                actions = listOf(
                    ErAction(
                        label = "تخطيط قلب 12 مسرى فورًا + أسبرين 300 ملغ + مراقبة قلبية",
                        points = 10,
                        feedback = "صحيح. تخطيط القلب خلال 10 دقائق هو ما يثبت STEMI ويفتح باب إعادة التروية، والأسبرين يقلل الوفيات.",
                        nextNodeId = "s2"
                    ),
                    ErAction(
                        label = "إعطاء حالّ للخثرة فورًا قبل التخطيط",
                        points = -5,
                        feedback = "خطأ. إعادة التروية لا تُعطى قبل إثبات STEMI بالتخطيط؛ التشخيص الخاطئ قد يعرّض المريض لنزف بلا فائدة.",
                        nextNodeId = "s2"
                    ),
                    ErAction(
                        label = "صورة صدر أولًا ثم انتظار التروبونين",
                        points = -5,
                        feedback = "خطأ. الصورة والتروبونين يؤخران إعادة التروية؛ في STEMI القرار بالتخطيط لا بانتظار الواسمات.",
                        nextNodeId = "s2"
                    ),
                    ErAction(
                        label = "تخريج المريض بمضاد حموضة لاشتباه حرقة",
                        points = -10,
                        feedback = "خطير. ألم صدري ضاغط مع تعرق عند رجل 58 سنة لا يُفسَّر بالحرقة قبل نفي الاحتشاء.",
                        nextNodeId = null,
                        endOutcome = "انتهت الحالة مبكرًا: المريض خُرّج بلا تقييم وتدهور لاحقًا. راجع التغذية الراجعة وأعد الحالة."
                    )
                )
            ),
            ErNode(
                id = "s2",
                text = "التخطيط: ارتفاع ST في V2-V4 مع أمواج T شاهقة — STEMI أمامي حاد. مركز القثطرة متاح خلال 60 دقيقة. ما تدبيرك؟",
                vitals = ErVitals(hr = 104, sbp = 145, dbp = 88, rr = 20, spo2 = 96, gcs = 15),
                actions = listOf(
                    ErAction(
                        label = "تحويل فوري لقثطرة أولية (Primary PCI)",
                        points = 10,
                        feedback = "صحيح. PCI الأولي هو الخيار الأول عندما يكون متاحًا خلال 120 دقيقة من التشخيص.",
                        nextNodeId = "s3"
                    ),
                    ErAction(
                        label = "حالّ للخثرة رغم توفر القثطرة خلال ساعة",
                        points = -5,
                        feedback = "غير مثالي. الحالّ خيار عندما تتأخر القثطرة أكثر من 120 دقيقة، أما هنا فـPCI متفوق.",
                        nextNodeId = "s3"
                    ),
                    ErAction(
                        label = "انتظار نتيجة التروبونين قبل أي إعادة تروية",
                        points = -5,
                        feedback = "خطأ. في STEMI لا ننتظر الواسمات؛ كل دقيقة تأخير تموت فيها عضلة قلبية.",
                        nextNodeId = "s3"
                    )
                )
            ),
            ErNode(
                id = "s3",
                text = "تمت القثطرة بنجاح وفتح الشريان. المريض مستقر الآن. ما الخطة بعد إعادة التروية؟",
                vitals = ErVitals(hr = 82, sbp = 128, dbp = 78, rr = 16, spo2 = 98, gcs = 15),
                actions = listOf(
                    ErAction(
                        label = "مضادا صفيحات (أسبرين + مثبط P2Y12) + ستاتين عالي الشدة + مراقبة",
                        points = 10,
                        feedback = "صحيح. العلاج المضاد للصفيحات المزدوج والستاتين عالي الشدة هما أساس ما بعد PCI.",
                        nextNodeId = null,
                        endOutcome = "أُنجزت الحالة: إعادة تروية ناجحة وخطة ثانوية صحيحة."
                    ),
                    ErAction(
                        label = "إيقاف الأسبرين لتجنب النزف",
                        points = -10,
                        feedback = "خطأ خطير. إيقاف مضاد الصفيحات بعد الدعامة يرفع خطر خثار الدعامة والاحتشاء المتكرر.",
                        nextNodeId = null,
                        endOutcome = "انتهت الحالة بخطأ علاجي: لا يُوقف مضاد الصفيحات بعد الدعامة."
                    ),
                    ErAction(
                        label = "تخريج فوري بلا مراقبة ولا أدوية",
                        points = -5,
                        feedback = "خطأ. مريض ما بعد STEMI يحتاج مراقبة وعلاجًا ثانويًا وقائيًا قبل التخريج.",
                        nextNodeId = null,
                        endOutcome = "انتهت الحالة بخطة ناقصة: المراقبة والوقاية الثانوية إلزاميتان."
                    )
                )
            )
        ),
        endSummary = "الدرس: في STEMI، التخطيط خلال 10 دقائق، ثم إعادة تروية فورية، ثم وقاية ثانوية — بلا انتظار للواسمات."
    ),
    ErCase(
        id = "anaphylaxis",
        title = "صدمة تأقية بعد لسعة نحل",
        presentation = "امرأة 34 سنة، بعد لسعة نحل بدقائق: شرى منتشر، تورم شفاه، صرير، ضيق نفس، ودوخة. لا قصة ربو شديد سابق.",
        guidelineRef = "Resuscitation Council / NICE: أدرينالين عضلي 0.5 ملغ فورًا هو العلاج الأول والمنقذ للحياة في التأق.",
        startNodeId = "a1",
        nodes = listOf(
            ErNode(
                id = "a1",
                text = "المريضة تتدهور: صرير يزداد وضغطها يهبط. ما الإجراء الأول؟",
                vitals = ErVitals(hr = 122, sbp = 82, dbp = 50, rr = 28, spo2 = 90, gcs = 14),
                actions = listOf(
                    ErAction(
                        label = "أدرينالين 0.5 ملغ عضلي في منتصف الفخذ الخارجي فورًا",
                        points = 10,
                        feedback = "صحيح ومنقذ للحياة. الأدرينالين العضلي هو العلاج الأول في التأق ولا يُؤجَّل لأي دواء آخر.",
                        nextNodeId = "a2"
                    ),
                    ErAction(
                        label = "مضاد هستامين وريدي فقط ومراقبة",
                        points = -10,
                        feedback = "خطأ خطير. مضاد الهستامين لا يعالج انسداد الطريق الهوائي ولا الصدمة، وتأخير الأدرينالين قاتل.",
                        nextNodeId = "a2"
                    ),
                    ErAction(
                        label = "ستيرويد فموي وانتظار التحسن",
                        points = -10,
                        feedback = "خطأ. الستيرويد بطيء ولا يوقف التأق الحاد؛ لا مكان له كعلاج أول.",
                        nextNodeId = "a2"
                    ),
                    ErAction(
                        label = "أدرينالين وريدي جرعة كبيرة فورًا",
                        points = -5,
                        feedback = "غير صحيح كخطوة أولى خارج العناية: الجرعة الوريدية الكبيرة تسبب اضطراب نظم؛ الطريق العضلي هو الآمن والموصى به.",
                        nextNodeId = "a2"
                    )
                )
            ),
            ErNode(
                id = "a2",
                text = "تحسنت المريضة جزئيًا بعد الأدرينالين: الصرير خفّ والضغط 105/65. ما الخطوة التالية؟",
                vitals = ErVitals(hr = 108, sbp = 105, dbp = 65, rr = 22, spo2 = 94, gcs = 15),
                actions = listOf(
                    ErAction(
                        label = "أكسجين + سوائل وريدية + مراقبة 6-12 ساعة مع جرعة أدرينالين ثانية عند الحاجة",
                        points = 10,
                        feedback = "صحيح. التأق قد يعود بطور ثانٍ (biphasic)؛ المراقبة لساعات والاستعداد لجرعة ثانية إلزاميان.",
                        nextNodeId = null,
                        endOutcome = "أُنجزت الحالة: تأق عولج بالأدرينالين الفوري ثم مراقبة كاملة."
                    ),
                    ErAction(
                        label = "تخريج فوري لأنها تحسنت",
                        points = -10,
                        feedback = "خطأ خطير. الطور الثاني للتأق قد يعود بعد ساعات؛ التخريج الفوري يعرضها لخطر الوفاة خارج المستشفى.",
                        nextNodeId = null,
                        endOutcome = "انتهت الحالة بخطأ: التخريج المبكر بعد التأق مرفوض."
                    ),
                    ErAction(
                        label = "إعطاء مهدئ للنوم ومراقبة خفيفة",
                        points = -5,
                        feedback = "خطأ. التهدئة تخفي تدهور الطريق الهوائي؛ المطلوب مراقبة يقظة وأكسجين وسوائل.",
                        nextNodeId = null,
                        endOutcome = "انتهت الحالة بخطة ناقصة: التهدئة ليست علاجًا للتأق."
                    )
                )
            )
        ),
        endSummary = "الدرس: في التأق، الأدرينالين العضلي فورًا، ثم أكسجين وسوائل ومراقبة طويلة — مضاد الهستامين والستيرويد ليسا علاجًا أولًا."
    ),
    ErCase(
        id = "sepsis",
        title = "صدمة إنتانية عند مسنّ",
        presentation = "رجل 76 سنة، حرارة 39.2، ارتباك جديد، ضغط 88/55، بول قليل، ولاكتات 4.2 mmol/L. مصدر محتمل: التهاب بول.",
        guidelineRef = "Surviving Sepsis Campaign: مزارع + صادات واسعة خلال ساعة، و30 مل/كغ بلوريات، ونورأدرينالين عند MAP أقل من 65 بعد السوائل.",
        startNodeId = "p1",
        nodes = listOf(
            ErNode(
                id = "p1",
                text = "المريض بعلامات صدمة إنتانية. ما حزمة الساعة الأولى؟",
                vitals = ErVitals(hr = 118, sbp = 88, dbp = 55, rr = 24, spo2 = 93, gcs = 13),
                actions = listOf(
                    ErAction(
                        label = "مزارع دم وبول + صادات واسعة خلال ساعة + 30 مل/كغ سوائل بلورية",
                        points = 10,
                        feedback = "صحيح. حزمة الساعة الأولى: لا تؤخر الصادات بانتظار المزارع، ولا تؤخر السوائل.",
                        nextNodeId = "p2"
                    ),
                    ErAction(
                        label = "انتظار نتائج المزارع قبل إعطاء الصادات",
                        points = -10,
                        feedback = "خطأ. كل ساعة تأخير بالصادات في الصدمة الإنتانية ترفع الوفيات؛ المزارع تُؤخذ أولًا لكن لا تُنتظر.",
                        nextNodeId = "p2"
                    ),
                    ErAction(
                        label = "سوائل فقط بلا صادات",
                        points = -5,
                        feedback = "ناقص. السوائل وحدها لا تعالج مصدر الإنتان؛ الصادات المبكرة ركن أساسي.",
                        nextNodeId = "p2"
                    ),
                    ErAction(
                        label = "خافض حرارة فقط ومراقبة",
                        points = -10,
                        feedback = "خطأ. خافض الحرارة لا يعالج الصدمة الإنتانية ولا يغني عن الصادات والسوائل.",
                        nextNodeId = "p2"
                    )
                )
            ),
            ErNode(
                id = "p2",
                text = "بعد 30 مل/كغ سوائل، الضغط ما زال 88/52 (MAP ≈ 64) والبول ما زال قليلًا. ما التالي؟",
                vitals = ErVitals(hr = 112, sbp = 88, dbp = 52, rr = 22, spo2 = 94, gcs = 13),
                actions = listOf(
                    ErAction(
                        label = "نورأدرينالين وريدي لرفع MAP إلى 65 فأعلى + قبول عناية",
                        points = 10,
                        feedback = "صحيح. النورأدرينالين هو مقبض الأوعية الأول عندما يبقى MAP أقل من 65 بعد السوائل.",
                        nextNodeId = null,
                        endOutcome = "أُنجزت الحالة: حزمة إنتان كاملة ثم مقبض أوعية عند الحاجة."
                    ),
                    ErAction(
                        label = "دوبامين كخيار أول",
                        points = -5,
                        feedback = "غير مفضل. الدوبامين يسبب اضطراب نظم أكثر من النورأدرينالين ولا يُستخدم أولًا في الصدمة الإنتانية.",
                        nextNodeId = null,
                        endOutcome = "انتهت الحالة بخيار غير مفضل: النورأدرينالين أولًا."
                    ),
                    ErAction(
                        label = "المزيد من السوائل بلا نهاية وبلا مقبض أوعية",
                        points = -5,
                        feedback = "خطأ. الإفراط بالسوائل بعد عدم الاستجابة يسبب وذمة رئوية؛ عندها يُضاف مقبض الأوعية.",
                        nextNodeId = null,
                        endOutcome = "انتهت الحالة بإفراط سوائل: المقبض الوعائي مطلوب عند MAP المنخفض المستمر."
                    )
                )
            )
        ),
        endSummary = "الدرس: في الإنتان، مزارع ثم صادات خلال ساعة وسوائل كافية، ثم نورأدرينالين عند استمرار انخفاض MAP."
    ),
    ErCase(
        id = "asthma",
        title = "ربو حاد شديد عند شاب",
        presentation = "شاب 22 سنة، ربو معروف، نوبة منذ 6 ساعات: لا يستطيع إكمال جملة، صدر صامت نسبيًا، إعياء واضح، SpO2 ‏88% على الهواء.",
        guidelineRef = "GINA: أكسجين بهدف 94-98%، SABA + إبراتروبيوم بالرذاذ، ستيرويد جهازي، وكبريتات المغنيسيوم الوريدية عند الشدة غير المستجيبة.",
        startNodeId = "h1",
        nodes = listOf(
            ErNode(
                id = "h1",
                text = "المريض بضائقة تنفسية شديدة وصدر شبه صامت. ما العلاج الفوري؟",
                vitals = ErVitals(hr = 128, sbp = 132, dbp = 80, rr = 32, spo2 = 88, gcs = 15),
                actions = listOf(
                    ErAction(
                        label = "أكسجين (هدف 94-98%) + سالبوتامول وإبراتروبيوم بالرذاذ + ستيرويد جهازي",
                        points = 10,
                        feedback = "صحيح. هذه الثلاثية هي أساس علاج الربو الحاد الشديد، مع مراقبة مستمرة.",
                        nextNodeId = "h2"
                    ),
                    ErAction(
                        label = "صادات وريدية فقط",
                        points = -5,
                        feedback = "خطأ. الصادات لا تعالج التشنج القصبي؛ الربو الحاد علاجه موسعات وستيرويد.",
                        nextNodeId = "h2"
                    ),
                    ErAction(
                        label = "تهدئة قوية ليرتاح المريض",
                        points = -10,
                        feedback = "خطير. التهدئة في ضائقة تنفسية شديدة تخفي التدهور وتسرّع توقف التنفس.",
                        nextNodeId = "h2"
                    ),
                    ErAction(
                        label = "تنبيب فوري قبل أي علاج دوائي",
                        points = -5,
                        feedback = "غير صحيح كخطوة أولى. التنبيب يُحفظ للإعياء أو توقف التنفس أو فشل العلاج الطبي، وهو نفسه محفوف بالخطر في الربو.",
                        nextNodeId = "h2"
                    )
                )
            ),
            ErNode(
                id = "h2",
                text = "بعد الرذاذ والستيرويد، التحسن جزئي: SpO2 ‏91% وما زال بضائقة. ما الإضافة التالية؟",
                vitals = ErVitals(hr = 120, sbp = 128, dbp = 78, rr = 28, spo2 = 91, gcs = 15),
                actions = listOf(
                    ErAction(
                        label = "كبريتات المغنيسيوم وريدي + استمرار الرذاذ ومراقبة لصيقة",
                        points = 10,
                        feedback = "صحيح. المغنيسيوم الوريدي مفيد في الربو الشديد غير المستجيب، مع استمرار العلاج الأساسي.",
                        nextNodeId = null,
                        endOutcome = "أُنجزت الحالة: علاج ربو حاد متدرج حتى الاستجابة."
                    ),
                    ErAction(
                        label = "تخريج المريض لأن التحسن جزئي موجود",
                        points = -10,
                        feedback = "خطأ. التحسن الجزئي مع SpO2 منخفض وضائقة مستمرة ليس معيار تخريج آمن.",
                        nextNodeId = null,
                        endOutcome = "انتهت الحالة بتخريج غير آمن."
                    ),
                    ErAction(
                        label = "إيقاف كل العلاج والانتظار",
                        points = -10,
                        feedback = "خطأ. إيقاف العلاج في ربو شديد يعيد التدهور سريعًا.",
                        nextNodeId = null,
                        endOutcome = "انتهت الحالة بإيقاف علاج ضروري."
                    )
                )
            )
        ),
        endSummary = "الدرس: في الربو الحاد، أكسجين وموسعات وستيرويد فورًا، ثم مغنيسيوم عند عدم الاستجابة — ولا تهدئة ولا تخريج مبكر."
    ),
    ErCase(
        id = "hypo",
        title = "نقص سكر مع غياب وعي جزئي",
        presentation = "رجل 64 سنة، سكري على أنسولين، وُجد مرتبكًا ومتعرقًا، لا يستطيع البلع بأمان. سكر الدم الشعري 38 ملغ/دل. لا علامات إنتان ولا سكتة واضحة.",
        guidelineRef = "ADA Standards of Care: المريض فاقد الوعي أو غير القادر على البلع لا يُعطى شيئًا بالفم (خطر الشفط) — دكستروز وريدي أو غلوكاغون عضلي.",
        startNodeId = "g1",
        nodes = listOf(
            ErNode(
                id = "g1",
                text = "سكر الدم 38 والمريض لا يبلع بأمان. ما الإجراء الفوري؟",
                vitals = ErVitals(hr = 104, sbp = 138, dbp = 82, rr = 18, spo2 = 97, gcs = 11),
                actions = listOf(
                    ErAction(
                        label = "دكستروز وريدي (أو غلوكاغون عضلي إن تعذر الوريد) ولا شيء بالفم",
                        points = 10,
                        feedback = "صحيح. في نقص الوعي أو عدم القدرة على البلع، الفم ممنوع (شفط) والعلاج وريدي أو غلوكاغون.",
                        nextNodeId = "g2"
                    ),
                    ErAction(
                        label = "عصير أو سكر بالفم رغم عدم القدرة على البلع",
                        points = -10,
                        feedback = "خطير. إعطاء سوائل بالفم لمريض لا يبلع بأمان يسبب شفطًا والتهاب رئة شفطي.",
                        nextNodeId = "g2"
                    ),
                    ErAction(
                        label = "جرعة أنسولين لتصحيح السكر",
                        points = -10,
                        feedback = "خطأ قاتل. الأنسولين يعمّق نقص السكر؛ المريض يحتاج غلوكوز لا أنسولين.",
                        nextNodeId = "g2"
                    ),
                    ErAction(
                        label = "انتظار استيقاظه من تلقاء نفسه",
                        points = -10,
                        feedback = "خطأ. نقص السكر الشديد المطوّل يسبب أذية دماغية؛ العلاج فوري.",
                        nextNodeId = "g2"
                    )
                )
            ),
            ErNode(
                id = "g2",
                text = "استعاد المريض وعيه والسكر الآن 112 ملغ/دل. ما الخطوة التالية قبل التخريج؟",
                vitals = ErVitals(hr = 88, sbp = 126, dbp = 76, rr = 16, spo2 = 98, gcs = 15),
                actions = listOf(
                    ErAction(
                        label = "كربوهيدرات طويلة المفعول + مراجعة سبب النقص (جرعة أنسولين، طعام، كحول) وتثقيف",
                        points = 10,
                        feedback = "صحيح. بعد رفع السكر سريعًا، الكربوهيدرات الطويلة تمنع النكس، ومراجعة السبب تمنع التكرار.",
                        nextNodeId = null,
                        endOutcome = "أُنجزت الحالة: إنقاذ من نقص سكر ثم وقاية من النكس."
                    ),
                    ErAction(
                        label = "تخريج فوري بلا طعام ولا مراجعة سبب",
                        points = -5,
                        feedback = "ناقص. نقص السكر قد ينكس، خاصة مع الأنسولين طويل المفعول؛ لا تخريج بلا وقاية ومراجعة.",
                        nextNodeId = null,
                        endOutcome = "انتهت الحالة بتخريج ناقص: الوقاية من النكس إلزامية."
                    )
                )
            )
        ),
        endSummary = "الدرس: نقص السكر مع عدم القدرة على البلع = لا شيء بالفم، دكستروز أو غلوكاغون، ثم كربوهيدرات طويلة ومراجعة السبب."
    )
)

// The original 5 pilot cases + the four merged waves (184 cases) = 189.
// 1.2.70 C4: the waves are no longer Kotlin literals — they live
// in assets/er_wave_a.json … er_wave_d.json (converted 1:1 from
// the old waveA.kt … waveD.kt lists, same ErCase DTO) and load
// through the one bundled-content reader. The pilots stay code
// (they are this file's own seed). The pilots are ordinary cases
// now: grouped by specialty like all others, with no separate
// "pilot" label anywhere in the UI.
private fun erWaveCases(context: android.content.Context): List<ErCase> =
    sy.medpro.watani.data.BundledJsonContent.loadList(context, "er_wave_a.json", ErCase::class.java) +
        sy.medpro.watani.data.BundledJsonContent.loadList(context, "er_wave_b.json", ErCase::class.java) +
        sy.medpro.watani.data.BundledJsonContent.loadList(context, "er_wave_c.json", ErCase::class.java) +
        sy.medpro.watani.data.BundledJsonContent.loadList(context, "er_wave_d.json", ErCase::class.java)

// Specialty of each ER case (classified from its title/presentation).
// Used only for grouping/filtering the case list — never for scoring.
private val erCaseSpecialty: Map<String, String> = mapOf(
    "stemi" to "قلبية",
    "anaphylaxis" to "تحسسية",
    "sepsis" to "إنتانية",
    "asthma" to "تنفسية",
    "hypo" to "غدد وسكري",
    "a_nstemi" to "قلبية",
    "a_svt" to "قلبية",
    "a_af_rvr" to "قلبية",
    "a_flutter_rvr" to "قلبية",
    "a_vt_stable" to "قلبية",
    "a_vf_arrest" to "قلبية",
    "a_pea_arrest" to "قلبية",
    "a_asystole" to "قلبية",
    "a_chb" to "قلبية",
    "a_sinus_brady" to "قلبية",
    "a_ape" to "قلبية",
    "a_adhf" to "قلبية",
    "a_cardiogenic_shock" to "قلبية",
    "a_tamponade" to "قلبية",
    "a_dissection_a" to "قلبية",
    "a_aaa_rupture" to "قلبية",
    "a_htn_emergency" to "قلبية",
    "a_htn_urgency" to "قلبية",
    "a_pe" to "قلبية",
    "a_dvt_phlegmasia" to "دموية",
    "a_limb_ischemia" to "جراحية ورضوض",
    "a_mesenteric" to "هضمية",
    "a_ischemic_stroke" to "عصبية",
    "a_ich" to "قلبية",
    "a_myocarditis" to "قلبية",
    "a_pericarditis" to "قلبية",
    "a_endocarditis_emboli" to "إنتانية",
    "a_valve_thrombosis" to "قلبية",
    "a_pacemaker_failure" to "قلبية",
    "a_pmt" to "قلبية",
    "a_icd_storm" to "جراحية ورضوض",
    "a_digoxin" to "سموم",
    "a_bb_overdose" to "هضمية",
    "a_ccb_overdose" to "هضمية",
    "a_torsades" to "قلبية",
    "a_wpw_af" to "قلبية",
    "a_hyperkalemia" to "كلوية",
    "a_syncope" to "عصبية",
    "a_postarrest" to "عصبية",
    "a_takotsubo" to "قلبية",
    "a_papillary_rupture" to "جراحية ورضوض",
    "a_vsd_rupture" to "قلبية",
    "a_rv_infarct" to "قلبية",
    "a_vasospastic" to "قلبية",
    "a_cocaine_chest" to "قلبية",
    "a_critical_as" to "قلبية",
    "a_hcm_syncope" to "قلبية",
    "a_carotid_dissection" to "عصبية",
    "a_hit_thrombosis" to "جراحية ورضوض",
    "a_brugada" to "قلبية",
    "b_sah" to "جراحية ورضوض",
    "b_status_epilepticus" to "عصبية",
    "b_first_seizure" to "عصبية",
    "b_meningitis_bacterial" to "عصبية",
    "b_encephalitis_herpes" to "عصبية",
    "b_guillain_barre" to "عصبية",
    "b_myasthenic_crisis" to "عصبية",
    "b_spinal_cord_compression" to "عصبية",
    "b_head_injury_severe" to "عصبية",
    "b_tension_pnx" to "قلبية",
    "b_hemothorax_massive" to "جراحية ورضوض",
    "b_flail_chest" to "تنفسية",
    "b_pelvic_fracture" to "جراحية ورضوض",
    "b_splenic_rupture" to "جراحية ورضوض",
    "b_liver_injury" to "هضمية",
    "b_amputation" to "جراحية ورضوض",
    "b_compartment" to "جراحية ورضوض",
    "b_burns_major" to "سموم",
    "b_electrical_injury" to "جراحية ورضوض",
    "b_drowning" to "جراحية ورضوض",
    "b_hypothermia" to "عامة",
    "b_heat_stroke" to "كلوية",
    "b_co_poisoning" to "تنفسية",
    "b_snake_bite" to "سموم",
    "b_tia" to "عصبية",
    "b_cvst" to "عصبية",
    "b_epidural_hematoma" to "عصبية",
    "b_subdural_hematoma" to "عصبية",
    "b_cervical_cord_injury" to "عصبية",
    "b_open_fracture" to "جراحية ورضوض",
    "b_blunt_aortic_injury" to "قلبية",
    "b_cardiac_tamponade" to "قلبية",
    "b_diaphragm_rupture" to "جراحية ورضوض",
    "b_renal_trauma" to "كلوية",
    "b_bladder_rupture" to "جراحية ورضوض",
    "b_inhalation_injury" to "تنفسية",
    "b_crush_syndrome" to "جراحية ورضوض",
    "b_fat_embolism" to "قلبية",
    "b_neurogenic_shock" to "جراحية ورضوض",
    "b_cauda_equina" to "عصبية",
    "b_hydrocephalus_acute" to "عصبية",
    "b_herniation" to "عصبية",
    "b_trauma_pregnancy" to "جراحية ورضوض",
    "b_abdominal_compartment" to "هضمية",
    "b_basilar_skull_fracture" to "عصبية",
    "b_scorpion_sting" to "سموم",
    "b_rabies_exposure" to "إنتانية",
    "c_copd_exacerbation" to "تنفسية",
    "c_severe_pneumonia" to "تنفسية",
    "c_spontaneous_pneumothorax" to "قلبية",
    "c_pleural_effusion" to "تنفسية",
    "c_ards" to "تنفسية",
    "c_foreign_body_aspiration" to "تنفسية",
    "c_epiglottitis" to "تنفسية",
    "c_croup" to "تنفسية",
    "c_bronchiectasis_exacerbation" to "تنفسية",
    "c_ipf_exacerbation" to "تنفسية",
    "c_hereditary_angioedema" to "تحسسية",
    "c_massive_hemoptysis" to "تنفسية",
    "c_dka" to "غدد وسكري",
    "c_hhs" to "سموم",
    "c_hyponatremia_severe" to "كلوية",
    "c_hypernatremia" to "كلوية",
    "c_hypercalcemia" to "كلوية",
    "c_hypocalcemia_tetany" to "كلوية",
    "c_aki" to "كلوية",
    "c_rhabdomyolysis" to "دموية",
    "c_tumor_lysis_syndrome" to "دموية",
    "c_thyroid_storm" to "غدد وسكري",
    "c_myxedema_coma" to "عصبية",
    "c_adrenal_crisis" to "غدد وسكري",
    "c_pheochromocytoma_crisis" to "غدد وسكري",
    "c_alcoholic_ketoacidosis" to "غدد وسكري",
    "c_severe_hypokalemia" to "كلوية",
    "c_salicylate_poisoning" to "سموم",
    "c_paracetamol_poisoning" to "سموم",
    "c_opioid_overdose" to "هضمية",
    "c_alcohol_withdrawal_dt" to "سموم",
    "c_methanol_poisoning" to "سموم",
    "c_organophosphate_poisoning" to "سموم",
    "c_tricyclic_overdose" to "هضمية",
    "c_lithium_toxicity" to "سموم",
    "c_serotonin_syndrome" to "سموم",
    "c_neuroleptic_malignant_syndrome" to "نفسية",
    "c_carbon_monoxide_poisoning" to "تنفسية",
    "c_cyanide_poisoning" to "سموم",
    "c_iron_poisoning" to "سموم",
    "c_benzodiazepine_overdose" to "هضمية",
    "c_cocaine_toxicity" to "سموم",
    "c_ethylene_glycol_poisoning" to "سموم",
    "c_theophylline_toxicity" to "سموم",
    "d_ugib" to "هضمية",
    "d_variceal_bleed" to "هضمية",
    "d_lgib" to "هضمية",
    "d_appendicitis" to "هضمية",
    "d_cholecystitis" to "هضمية",
    "d_cholangitis" to "هضمية",
    "d_pancreatitis" to "هضمية",
    "d_sbo" to "هضمية",
    "d_perforated_ulcer" to "هضمية",
    "d_diverticulitis" to "جراحية ورضوض",
    "d_volvulus" to "هضمية",
    "d_hernia" to "هضمية",
    "d_toxic_megacolon" to "هضمية",
    "d_torsion" to "جراحية ورضوض",
    "d_priapism" to "جراحية ورضوض",
    "d_retention" to "كلوية",
    "d_pyelo" to "كلوية",
    "d_renal_colic" to "كلوية",
    "d_epididymitis" to "جراحية ورضوض",
    "d_paraphimosis" to "جراحية ورضوض",
    "d_prostatitis" to "كلوية",
    "d_ectopic" to "هضمية",
    "d_preeclampsia" to "كلوية",
    "d_eclampsia" to "عصبية",
    "d_pph" to "جراحية ورضوض",
    "d_abruption" to "هضمية",
    "d_praevia" to "جراحية ورضوض",
    "d_uterine_rupture" to "هضمية",
    "d_cord_prolapse" to "نسائية وتوليد",
    "d_febrile_seizure" to "عصبية",
    "d_dehydration" to "هضمية",
    "d_intussusception" to "هضمية",
    "d_bronchiolitis" to "جراحية ورضوض",
    "d_pyloric" to "هضمية",
    "d_kawasaki" to "أطفال",
    "d_ped_meningitis" to "عصبية",
    "d_ped_fba" to "تنفسية",
    "d_hsp" to "هضمية",
    "d_dfu" to "غدد وسكري",
    "d_nec_fasciitis" to "إنتانية",
    "d_glaucoma" to "حواس",
    "d_epistaxis" to "حواس",
    "d_ludwig" to "قلبية",
)

private val ErCase.specialty: String get() = erCaseSpecialty[id] ?: "عامة"

// ---------------------------------------------------------------------------
// UI state: one case at a time, one node at a time.
// ---------------------------------------------------------------------------

private data class ErMistake(val caseTitle: String, val actionLabel: String, val feedback: String)

@Composable
fun EmergencyRoomScreen(onBack: () -> Unit, onOpenNightShift: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var caseIndex by remember { mutableIntStateOf(-1) }

    // بوابة الأدوات (1.2.54): بدء كل حالة مناوبة = استخدام واحد
    // لغرفة الطوارئ (caseIndex يبدأ -1 قبل أي حالة).
    LaunchedEffect(caseIndex) {
        if (caseIndex >= 0) {
            sy.medpro.watani.data.ToolUsageStore.recordUse(context, "emergency_room")
        }
    }
    var nodeId by remember { mutableStateOf<String?>(null) }
    var totalScore by remember { mutableIntStateOf(0) }
    var caseScore by remember { mutableIntStateOf(0) }
    var pendingFeedback by remember { mutableStateOf<ErAction?>(null) }
    var pendingNextNode by remember { mutableStateOf<String?>(null) }
    var pendingOutcome by remember { mutableStateOf<String?>(null) }
    var caseEnded by remember { mutableStateOf(false) }
    var shiftDone by remember { mutableStateOf(false) }
    var mistakes by remember { mutableStateOf<List<ErMistake>>(emptyList()) }
    var caseScores by remember { mutableStateOf<List<Pair<String, Int>>>(emptyList()) }
    var selectedSpecialty by remember { mutableStateOf("الكل") }
    // C4: pilots (code) + waves (bundled JSON), composed once.
    val erCases = remember(context) { erCasesPilot + erWaveCases(context) }
    // Specialty grouping: the working list is the selected specialty (or
    // all 189); the shift, numbering and next-case all run inside it.
    val visibleCases = remember(selectedSpecialty) {
        if (selectedSpecialty == "الكل") erCases else erCases.filter { it.specialty == selectedSpecialty }
    }
    val specialtyOrder = remember {
        listOf("الكل") + erCases.groupingBy { it.specialty }.eachCount()
            .entries.sortedByDescending { it.value }.map { it.key }
    }

    fun startCase(index: Int) {
        caseIndex = index
        nodeId = visibleCases[index].startNodeId
        caseScore = 0
        pendingFeedback = null
        pendingNextNode = null
        pendingOutcome = null
        caseEnded = false
    }

    // Back-navigation fix (1.2.22): back steps ONE level — shift
    // report / open case → case list → exit — for both the system
    // button and the scaffold's top-bar back; previously both left
    // the whole section mid-case or mid-report.
    fun goBack() {
        when {
            shiftDone -> {
                shiftDone = false
                caseIndex = -1
                nodeId = null
                caseEnded = false
            }
            caseIndex >= 0 -> {
                caseIndex = -1
                nodeId = null
                pendingFeedback = null
                pendingNextNode = null
                pendingOutcome = null
                caseEnded = false
            }
            else -> onBack()
        }
    }
    BackHandler { goBack() }

    DrawerScreenScaffold(title = "غرفة الطوارئ (مناوبة فردية)", onBack = { goBack() }) { padding ->
        // Lazy composition (1.2.48, performance list item 4 —
        // windowed lists): the case index holds 189 cards and the
        // pre-1.2.48 scrolling Column composed every one of them
        // up front. Each state branch now emits lazy items, so
        // only what is near the viewport is composed.
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when {
                shiftDone -> {
                    item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("تقرير المناوبة", color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text("مجموع نقاط المناوبة: $totalScore", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text("الحالات المنجزة: ${caseScores.size} من ${visibleCases.size}", color = Color.White, fontSize = 13.sp)
                        }
                    }
                    }
                    item { Text("نتائج الحالات:", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk()) }
                    items(caseScores) { (title, score) ->
                        Card(shape = RoundedCornerShape(12.dp)) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(title, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                Text("$score نقطة", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                    if (mistakes.isNotEmpty()) {
                    item { Text("مراجعة الأخطاء:", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk()) }
                    items(mistakes) { m ->
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer
                                )
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(m.caseTitle, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text("اخترت: ${m.actionLabel}", fontSize = 12.sp)
                                    Text(m.feedback, fontSize = 12.sp)
                                }
                            }
                        }
                    } else {
                    item { Text("بلا أخطاء — مناوبة نظيفة تمامًا.", fontSize = 13.sp, color = brandInk(), fontWeight = FontWeight.Bold) }
                    }
                    item {
                    Button(shape = MaterialTheme.shapes.medium,
                        onClick = {
                            caseIndex = -1; totalScore = 0; caseScores = emptyList()
                            mistakes = emptyList(); shiftDone = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("إعادة المناوبة") }
                    }
                }

                caseIndex < 0 -> {
                    item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("غرفة الطوارئ — مناوبة فردية أوفلاين", color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text(
                                "189 حالة طارئة مقسمة حسب الاختصاص. كل حالة: عرض وعلامات حيوية، ثم اختر إجراءً من " +
                                    "3-4 إجراءات. العلامات تتغير فقط مع قرارك، والتغذية الراجعة تشرح لماذا الصح " +
                                    "صحيح ولماذا الخطأ خطأ، مع مرجع إرشادي. بلا اتصال أثناء اللعب.",
                                color = Color.White,
                                fontSize = 13.sp
                            )
                        }
                    }
                    }
                    item {
                    OutlinedButton(
                        onClick = onOpenNightShift,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("محاكاة المناوبة الليلية الإسعافية", fontWeight = FontWeight.Bold) }
                    }
                    item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(specialtyOrder) { spec ->
                            val count = if (spec == "الكل") erCases.size else erCases.count { it.specialty == spec }
                            FilterChip(
                                selected = selectedSpecialty == spec,
                                onClick = { selectedSpecialty = spec },
                                label = { Text("$spec ($count)", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaroonPrimary,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                    }
                    itemsIndexed(visibleCases) { index, c ->
                        Card(shape = RoundedCornerShape(12.dp)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${index + 1}. ${c.title}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
                                Text("الاختصاص: ${c.specialty}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                Text(c.presentation, fontSize = 12.sp)
                                Button(shape = MaterialTheme.shapes.medium,
                                    onClick = { startCase(index) },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
                                ) { Text("ابدأ هذه الحالة") }
                            }
                        }
                    }
                    item {
                    Button(shape = MaterialTheme.shapes.medium,
                        onClick = { startCase(0) },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldAccent),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("ابدأ المناوبة كاملة (${visibleCases.size} حالة)", color = Color.Black, fontWeight = FontWeight.Bold) }
                    }
                }

                else -> {
                    item { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    val c = visibleCases[caseIndex]
                    val node = c.node(nodeId ?: c.startNodeId)
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = brandInk().copy(alpha = 0.1f))
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "الحالة ${caseIndex + 1} من ${visibleCases.size}: ${c.title}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = brandInk()
                            )
                            Text(c.presentation, fontSize = 13.sp)
                            Text("المرجع: ${c.guidelineRef}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                    }
                    VitalsCard(node.vitals)
                    Text("نقاط هذه الحالة: $caseScore | مجموع المناوبة: $totalScore", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = brandInk())

                    if (caseEnded) {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaroonDeep)
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(pendingOutcome ?: c.endSummary, color = Color.White, fontSize = 13.sp)
                                Text(c.endSummary, color = GoldAccent, fontSize = 12.sp)
                                Text("نقاط هذه الحالة: $caseScore", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                        Button(shape = MaterialTheme.shapes.medium,
                            onClick = {
                                caseScores = caseScores + (c.title to caseScore)
                                if (caseIndex + 1 < visibleCases.size) startCase(caseIndex + 1) else shiftDone = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (caseIndex + 1 < visibleCases.size) "الحالة التالية" else "تقرير المناوبة") }
                    } else if (pendingFeedback != null) {
                        val fb = pendingFeedback!!
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (fb.points >= 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
                            )
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    if (fb.points >= 0) "إجراء صحيح (+${fb.points})" else "إجراء خاطئ (${fb.points})",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(fb.feedback, fontSize = 13.sp)
                            }
                        }
                        Button(shape = MaterialTheme.shapes.medium,
                            onClick = {
                                if (pendingNextNode == null) {
                                    caseEnded = true
                                } else {
                                    nodeId = pendingNextNode
                                    pendingFeedback = null
                                    pendingNextNode = null
                                    pendingOutcome = null
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (pendingNextNode == null) "إنهاء الحالة" else "متابعة") }
                    } else {
                        Text(node.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        node.actions.forEach { action ->
                            Button(shape = MaterialTheme.shapes.medium,
                                onClick = {
                                    caseScore += action.points
                                    totalScore += action.points
                                    if (action.points < 0) {
                                        mistakes = mistakes + ErMistake(c.title, action.label, action.feedback)
                                    }
                                    pendingFeedback = action
                                    pendingNextNode = action.nextNodeId
                                    pendingOutcome = action.endOutcome
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(action.label, fontSize = 13.sp) }
                        }
                    }
                    } }
                }
            }
        }
    }
}

@Composable
private fun VitalsCard(v: ErVitals) {
    fun fmt(value: Int?, suffix: String): String = if (value == null) "—" else "$value$suffix"
    Card(shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.MonitorHeart, null, tint = brandInk())
                Text("العلامات الحيوية", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
            }
            Text("النبض: ${fmt(v.hr, "")} /د  •  الضغط: ${fmt(v.sbp, "")}/${fmt(v.dbp, "")}  •  التنفس: ${fmt(v.rr, "")} /د", fontSize = 13.sp)
            Text("الأكسجة SpO2: ${fmt(v.spo2, "%")}  •  غلاسكو GCS: ${fmt(v.gcs, "/15")}", fontSize = 13.sp)
        }
    }
}
