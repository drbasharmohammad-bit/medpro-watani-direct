# بحث طبي عالمي — عقد التطبيق والخادم (1.2.85)

شاشة الدخول في التطبيق: `MedSearchScreen(onBack)` في حزمة
`sy.medpro.watani.ui.medsearch` — المنسق يربطها بالتنقل.
الطلبات عبر بوابة `watani-api` الحالية بنفس مصادقة Firebase
ID-token لبقية نقاط `/v1` (`WorkerActivationApi.getFromWorker`)؛
لا اتصال مباشر من التطبيق بالمصادر العالمية.

## نقاط النهاية

كلها `GET` مع `Authorization: Bearer <Firebase ID token>`:

| النقطة | المعنى |
|---|---|
| `/v1/medsearch/drugs?q=<drug name>` | نشرات أدوية: جرعة، موانع، تحذيرات، آثار، تفاعلات |
| `/v1/medsearch/research?q=<topic>` | أبحاث: عنوان، ملخص، سنة، نص كامل مفتوح إن وجد |
| `/v1/medsearch/rare?q=<disease name>` | أمراض نادرة بالاسم |
| `/v1/medsearch/rare?signs=HP:0001250,HP:0001249` | أمراض نادرة بعلامات HPO (1–6) |
| `/v1/medsearch/signs?q=<sign text>` | اقتراحات علامات HPO للاختيار |

## مغلف الرد

نجاح `200`:

```json
{ "ok": true, "tab": "drugs", "query": "metformin",
  "cached": false, "fetchedAt": 1766000000000, "results": [ ... ] }
```

خطأ: `{ "ok": false, "error": "bad_query" }` مع `400`،
و`rate_limited` مع `429`، و`upstream_unavailable` مع `502`.
غياب النقاط على البوابة يعطي `404` فيعرض التطبيق «لم يفعّل بعد».

نتيجة دواء: `id, name, genericName, labeler, publishedDate,
boxedWarning, sections{indications, dosage, contraindications,
warnings, adverseReactions, drugInteractions}, source, sourceUrl`
(أي حقل نصي قد يكون `null`).
نتيجة بحث: `id, title, authors, journal, year, abstract,
isOpenAccess, fullTextUrl, doi, source`.
نتيجة نادرة: `orphaCode, name, synonyms[], definition, prevalence,
inheritance, ageOfOnset, matchedSigns[], source, sourceUrl`.
نتيجة علامة: `id` بصيغة `HP:0001250`, `name, source`.
كل نتيجة تحمل `source` ويعرضه التطبيق بسطر صغير تحتها.

## المصادر والتراخيص

كلها حرة للاستخدام التجاري مع ذكر المصدر — لا مصدر غير تجاري:

- DailyMed + openFDA: نشرات FDA، نطاق عام أمريكي.
- Europe PMC: ملخصات، ونص كامل فقط حيث هو مفتوح. عند تعطلها
  (503) يقع الخادم على PubMed (NCBI E-utilities، نطاق عام)
  ويكتب مصدر كل نتيجة كما هو.
- Orphadata (Orphanet): CC BY 4.0.
- HPO: CC BY.

## جهة الخادم وما ينقص النشر

الملف الجاهز: `server/medsearch/medsearch-worker.js` — وحدة
مستقلة لا تنشر وحدها. على المنسق عند النشر:

1. دمجها في Worker بوابة `watani-api` بعد التحقق من التوكن:
   `const med = await handleMedSearch(request, env, uid); if (med) return med;`
2. اختيارياً ربط KV باسم `MEDSEARCH_CACHE` (كاش + حد يومي
   300 طلب/طالب)؛ بدونه يعمل Cache API بلا حد يومي.
3. نشر البوابة بالطريقة المعتادة (دفعة واحدة).
4. فحص دخان بعد النشر: استعلام واحد لكل تبويب + علامات،
   والتأكد من حقول Orphadata في الرد الحي (المحلل الخادمي
   دفاعي متعدد الصيغ، لكن الرد الحي هو الحكم) وتعديل
   `mapRare` إن اختلفت أسماء الحقول.

تحذير دمج (عطل 1.2.85 الحقيقي، أصلح 2026-12-18): عند لصق
الوحدة في البوابة وإعادة تسمية معرفاتها ببادئة، لا تستبدل
نصياً أعمى — استبدال `json` بـ`med_json` في كل مكان كسر
`res.json()` وعناوين `.json` و`format=json` و`application/json`
فأعطى تبويب الأدوية «لا نتائج» والأبحاث والنادرة 502. التسمية
للمعرفات فقط، وبعدها فحص دخان فعلي بالاستعلامات الثلاثة قبل
اعتبار النشر ناجحاً. حقول Orphadata الحية المؤكدة: الاسم
`Preferred term`، المرادفات `Synonym`، التعريف داخل
`SummaryInformation[].Definition`، وبحث العلامات يلف المرض في
`Disorder.HPODisorderAssociation[].HPO.{HPOId,HPOTerm}`.
الكاش بمفتاح `medsearch:v2:` والنتائج الفارغة لا تخزن أبداً.

الكاش الخادمي: أدوية 7 أيام، أبحاث يوم، نادرة وعلامات 30 يوماً.
وعلى التلفون: آخر رد ناجح لكل بحث محفوظ في
`filesDir/medsearch` ويعرض أوفلاين، مع سجل آخر 20 بحثاً.
