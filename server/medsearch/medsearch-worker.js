// «بحث طبي عالمي» — وحدة خادم جاهزة للدمج في بوابة watani-api الحالية.
// لا تنشر وحدها: المنسق يدمجها في Worker البوابة وينشرها معه.
//
// الدمج (سطر واحد بعد التحقق من توكن Firebase كما تفعل بقية نقاط /v1):
//   import { handleMedSearch } from "./medsearch-worker.js";
//   const med = await handleMedSearch(request, env, uid);
//   if (med) return med;
// يعيد null لأي مسار ليس /v1/medsearch/* فيكمل البوابة عملها المعتاد.
// uid هو معرف الطالب من التوكن المتحقق منه (لحد الطلبات فقط).
//
// الكاش: KV اختياري باسم MEDSEARCH_CACHE إن ربط، وإلا Cache API.
// المصادر كلها حرة تجارياً مع ذكر المصدر: DailyMed + openFDA (نطاق
// عام)، Europe PMC، Orphadata (CC BY 4.0)، HPO (CC BY).
// العقد الكامل: docs/MEDSEARCH_CONTRACT.md

const UPSTREAM_TIMEOUT_MS = 12000;
const MAX_QUERY_CHARS = 80;
const MIN_QUERY_CHARS = 2;
const MAX_SIGNS = 6;
const DAILY_LIMIT_PER_USER = 300;
const SECTION_MAX_CHARS = 6000;

const TTL_SECONDS = {
  drugs: 7 * 24 * 3600,
  research: 24 * 3600,
  rare: 30 * 24 * 3600,
  signs: 30 * 24 * 3600,
};

function json(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json; charset=utf-8" },
  });
}

function fail(error, status) {
  return json({ ok: false, error }, status);
}

async function fetchJson(url) {
  // محاولة ثانية واحدة عند 502/503 العابرة من المصدر (Europe PMC
  // يعيدها أحياناً) قبل إعلان المصدر غير متاح.
  for (let attempt = 0; attempt < 2; attempt++) {
    const res = await fetch(url, {
      signal: AbortSignal.timeout(UPSTREAM_TIMEOUT_MS),
      headers: { accept: "application/json", "user-agent": "MedProWatani/1.2.85 (medsearch)" },
    });
    if (res.status === 404) return null;
    if (res.ok) return res.json();
    if ((res.status === 502 || res.status === 503) && attempt === 0) {
      await new Promise((resolve) => setTimeout(resolve, 800));
      continue;
    }
    throw new Error(`upstream ${res.status}`);
  }
  throw new Error("upstream unavailable");
}

function trimSection(text) {
  if (!text) return null;
  const clean = String(text).replace(/\s+\n/g, "\n").trim();
  return clean.length > SECTION_MAX_CHARS
    ? clean.slice(0, SECTION_MAX_CHARS).trimEnd() + "…"
    : clean || null;
}

function joinField(value) {
  if (Array.isArray(value)) return trimSection(value.join("\n\n"));
  return trimSection(value);
}

// ---------- الأدوية: openFDA للأقسام + DailyMed لهوية النشرة ----------

async function searchDrugs(query) {
  const q = query.replace(/"/g, " ").trim();
  const search = `(openfda.generic_name:"${q}" OR openfda.brand_name:"${q}")`;
  const fdaUrl =
    "https://api.fda.gov/drug/label.json?limit=20&search=" + encodeURIComponent(search);
  const dailyUrl =
    "https://dailymed.nlm.nih.gov/dailymed/services/v2/spls.json?pagesize=5&drug_name=" +
    encodeURIComponent(q);
  const [fda, daily] = await Promise.allSettled([fetchJson(fdaUrl), fetchJson(dailyUrl)]);
  // فشل المصدرين معاً خطأ مصدر (502) لا «لا نتائج»: الفراغ الصامت
  // هنا هو ما أخفى عطل دمج 1.2.85 على تلفون المالك.
  if (fda.status === "rejected" && daily.status === "rejected") {
    throw new Error("drug upstreams unavailable");
  }
  const labels = fda.status === "fulfilled" && fda.value ? fda.value.results || [] : [];
  const spls = daily.status === "fulfilled" && daily.value ? daily.value.data || [] : [];

  if (labels.length > 0) {
    // openFDA يرتب المركبات أولاً أحياناً (ZITUVIMET قبل Metformin
    // وحده): الدواء المطلوب نفسه أولاً، ثم ما يبدأ باسمه.
    const needle = q.toLowerCase();
    const rank = (label) => {
      const o = label.openfda || {};
      const generic = ((o.generic_name || [])[0] || "").toLowerCase();
      const brand = ((o.brand_name || [])[0] || "").toLowerCase();
      if (generic === needle || brand === needle) return 0;
      if (generic.startsWith(needle)) return 1;
      if (brand.startsWith(needle)) return 2;
      return 3;
    };
    const seen = new Set();
    const ranked = labels
      .slice()
      .sort((a, b) => rank(a) - rank(b))
      .filter((label) => {
        const o = label.openfda || {};
        const key =
          ((o.brand_name || [])[0] || "") + "|" + ((o.generic_name || [])[0] || "");
        if (seen.has(key)) return false;
        seen.add(key);
        return true;
      })
      .slice(0, 5);
    return ranked.map((label) => {
      const openfda = label.openfda || {};
      const setId = (openfda.spl_set_id || [])[0] || null;
      const spl = spls.find((s) => s.setid === setId) || null;
      return {
        id: setId || "",
        name:
          (openfda.brand_name || [])[0] ||
          (openfda.generic_name || [])[0] ||
          (spl && spl.title) ||
          q,
        genericName: (openfda.generic_name || [])[0] || null,
        labeler: (openfda.manufacturer_name || [])[0] || null,
        publishedDate: (spl && spl.published_date) || null,
        boxedWarning: joinField(label.boxed_warning),
        sections: {
          indications: joinField(label.indications_and_usage),
          dosage: joinField(label.dosage_and_administration),
          contraindications: joinField(label.contraindications),
          warnings: joinField(label.warnings_and_precautions || label.warnings),
          adverseReactions: joinField(label.adverse_reactions),
          drugInteractions: joinField(label.drug_interactions),
        },
        source: "DailyMed + openFDA (FDA label)",
        sourceUrl: setId
          ? `https://dailymed.nlm.nih.gov/dailymed/drugInfo.cfm?setid=${setId}`
          : null,
      };
    });
  }

  // لا نشرة مفهرسة في openFDA: قائمة DailyMed بهوية النشرة ورابطها.
  return spls.map((spl) => ({
    id: spl.setid || "",
    name: spl.title || q,
    genericName: null,
    labeler: null,
    publishedDate: spl.published_date || null,
    boxedWarning: null,
    sections: {
      indications: null,
      dosage: null,
      contraindications: null,
      warnings: null,
      adverseReactions: null,
      drugInteractions: null,
    },
    source: "DailyMed (FDA label)",
    sourceUrl: spl.setid
      ? `https://dailymed.nlm.nih.gov/dailymed/drugInfo.cfm?setid=${spl.setid}`
      : null,
  }));
}

// ---------- الأبحاث: Europe PMC، وPubMed احتياطاً عند تعطلها ----------

async function searchResearchPubMed(query) {
  // NCBI E-utilities (نطاق عام): بحث ثم ملخصات ببليوغرافية.
  const base = "https://eutils.ncbi.nlm.nih.gov/entrez/eutils";
  const found = await fetchJson(
    `${base}/esearch.fcgi?db=pubmed&retmode=json&retmax=10&sort=relevance&term=` +
      encodeURIComponent(query)
  );
  const ids =
    (found && found.esearchresult && found.esearchresult.idlist) || [];
  if (ids.length === 0) return [];
  const summary = await fetchJson(
    `${base}/esummary.fcgi?db=pubmed&retmode=json&id=` + ids.join(",")
  );
  const result = (summary && summary.result) || {};
  return ids
    .map((id) => {
      const r = result[id] || {};
      const doi = ((r.articleids || []).find((a) => a.idtype === "doi") || {}).value || null;
      const pmc = ((r.articleids || []).find((a) => a.idtype === "pmc") || {}).value || null;
      return {
        id: String(id),
        title: r.title || "",
        authors:
          (r.authors || []).map((a) => a.name).filter(Boolean).join(", ") || null,
        journal: r.fulljournalname || r.source || null,
        year: r.pubdate ? String(r.pubdate).slice(0, 4) : null,
        abstract: null,
        isOpenAccess: Boolean(pmc),
        fullTextUrl: pmc
          ? `https://europepmc.org/article/PMC/${pmc}`
          : doi
            ? `https://doi.org/${doi}`
            : null,
        doi,
        source: "PubMed (NCBI)",
      };
    })
    .filter((r) => r.title);
}

async function searchResearch(query) {
  const url =
    "https://www.ebi.ac.uk/europepmc/webservices/rest/search?format=json" +
    "&resultType=core&pageSize=10&query=" +
    encodeURIComponent(query);
  let data;
  try {
    data = await fetchJson(url);
  } catch (e) {
    // Europe PMC متعطلة (503 شوهدت حياً 2026-12-18): PubMed بدل
    // إظهار خطأ للطالب، والمصدر مكتوب على كل نتيجة كما هو.
    return searchResearchPubMed(query);
  }
  const results = (data && data.resultList && data.resultList.result) || [];
  return results.map((r) => {
    const urls = (r.fullTextUrlList && r.fullTextUrlList.fullTextUrl) || [];
    const open = urls.find((u) => /open access|free/i.test(u.availability || ""));
    return {
      id: r.id || "",
      title: r.title || "",
      authors: r.authorString || null,
      journal:
        (r.journalInfo && r.journalInfo.journal && r.journalInfo.journal.title) ||
        r.journalTitle ||
        null,
      year: r.pubYear ? String(r.pubYear) : null,
      abstract: trimSection(r.abstractText),
      isOpenAccess: r.isOpenAccess === "Y",
      fullTextUrl:
        (open && open.url) ||
        (r.pmcid ? `https://europepmc.org/article/PMC/${r.pmcid}` : null),
      doi: r.doi || null,
      source: "Europe PMC",
    };
  }).filter((r) => r.title);
}

// ---------- الأمراض النادرة: Orphadata + علامات HPO ----------

function orphaResults(data) {
  if (!data) return [];
  const raw =
    (data.data && (data.data.results || data.data)) || data.results || data || [];
  return Array.isArray(raw) ? raw : [raw];
}

function pick(obj, names) {
  for (const name of names) {
    if (obj && obj[name] != null && obj[name] !== "") return obj[name];
  }
  return null;
}

function deepFindText(obj, keyPattern) {
  if (!obj || typeof obj !== "object") return null;
  for (const [key, value] of Object.entries(obj)) {
    if (keyPattern.test(key) && typeof value === "string" && value.trim()) {
      return value.trim();
    }
    // Orphadata يعيد الوراثة وسن البدء مصفوفتي نصوص
    // (TypeOfInheritance: ["Autosomal dominant"]) لا نصاً مفرداً.
    if (keyPattern.test(key) && Array.isArray(value)) {
      const joined = value
        .filter((v) => typeof v === "string" && v.trim())
        .join(", ");
      if (joined) return joined;
    }
    if (value && typeof value === "object") {
      const found = deepFindText(value, keyPattern);
      if (found) return found;
    }
  }
  return null;
}

function mapRare(item, matchedSigns) {
  const code = pick(item, ["ORPHAcode", "orphacode", "OrphaCode", "code"]);
  // أسماء الحقول الحية في Orphadata (تحقق 2026-12-18): الاسم
  // "Preferred term" بمسافة، والمرادفات "Synonym" مصفوفة نصوص.
  const synonymsRaw = pick(item, ["Synonym", "SynonymList", "synonyms", "Synonyms"]) || [];
  const synonyms = (Array.isArray(synonymsRaw) ? synonymsRaw : [synonymsRaw])
    .map((s) => (typeof s === "string" ? s : pick(s, ["Synonym", "name", "label"])))
    .filter(Boolean)
    .slice(0, 6);
  return {
    orphaCode: code != null ? String(code) : "",
    name:
      pick(item, ["Preferred term", "PreferredTerm", "preferredTerm", "name", "label"]) || "",
    synonyms,
    definition: trimSection(
      pick(item, ["Definition", "definition"]) || deepFindText(item, /^definition$/i)
    ),
    prevalence: null,
    inheritance: null,
    ageOfOnset: null,
    matchedSigns: matchedSigns || [],
    source: "Orphadata (Orphanet, CC BY 4.0)",
    sourceUrl: code
      ? `https://www.orpha.net/en/disease/detail/${code}`
      : null,
  };
}

async function enrichRare(disease) {
  if (!disease.orphaCode) return disease;
  const base = "https://api.orphadata.com";
  const [epi, history] = await Promise.allSettled([
    fetchJson(`${base}/rd-epidemiology/orphacodes/${disease.orphaCode}?language=en`),
    fetchJson(`${base}/rd-natural_history/orphacodes/${disease.orphaCode}?language=en`),
  ]);
  if (epi.status === "fulfilled" && epi.value) {
    disease.prevalence =
      deepFindText(epi.value, /prevalence.*(class|type|geographic)|^prevalence$/i) ||
      deepFindText(epi.value, /prevalence/i);
  }
  if (history.status === "fulfilled" && history.value) {
    disease.inheritance = deepFindText(history.value, /inheritance/i);
    disease.ageOfOnset = deepFindText(history.value, /age.*onset|onset/i);
  }
  return disease;
}

async function searchRareByName(query) {
  const url =
    "https://api.orphadata.com/rd-cross-referencing/orphacodes/names/" +
    encodeURIComponent(query) +
    "?language=en";
  const items = orphaResults(await fetchJson(url)).slice(0, 8);
  const diseases = items.map((item) => mapRare(item, [])).filter((d) => d.name);
  return Promise.all(diseases.slice(0, 5).map(enrichRare)).then((top) =>
    top.concat(diseases.slice(5))
  );
}

async function searchRareBySigns(signIds) {
  const url =
    "https://api.orphadata.com/rd-phenotypes/hpoids/" +
    signIds.map(encodeURIComponent).join(",") +
    "?language=en";
  const items = orphaResults(await fetchJson(url));
  // البنية الحية (تحقق 2026-12-18): كل عنصر { Disorder: {
  // ORPHAcode, "Preferred term", HPODisorderAssociation:
  // [{ HPO: { HPOId, HPOTerm } }] } } — المطابقة بعدد علامات
  // الطالب الموجودة فعلاً في ارتباطات المرض.
  const diseases = items
    .map((item) => {
      const disorder = (item && item.Disorder) || item;
      const phenotypes =
        pick(disorder, ["HPODisorderAssociation", "phenotypes", "HPOList"]) || [];
      const matched = (Array.isArray(phenotypes) ? phenotypes : [])
        .map((p) => {
          const hpo = (p && p.HPO) || p;
          const id = hpo && pick(hpo, ["HPOId", "hpoId", "id"]);
          return id && signIds.includes(id)
            ? pick(hpo, ["HPOTerm", "hpoTerm", "name", "label"]) || id
            : null;
        })
        .filter(Boolean);
      return mapRare(disorder, matched.slice(0, MAX_SIGNS));
    })
    .filter((d) => d.name)
    .sort((a, b) => b.matchedSigns.length - a.matchedSigns.length)
    .slice(0, 10);
  return diseases;
}

async function searchSigns(query) {
  const url =
    "https://ontology.jax.org/api/hp/search?page=0&limit=10&q=" +
    encodeURIComponent(query);
  const data = await fetchJson(url);
  const terms = (data && (data.terms || data.results)) || [];
  return terms
    .map((t) => ({
      id: t.id || "",
      name: t.name || "",
      source: "HPO (Human Phenotype Ontology, CC BY)",
    }))
    .filter((t) => /^HP:\d{7}$/.test(t.id) && t.name);
}

// ---------- الكاش وحد الطلبات ----------

async function cacheGet(env, key) {
  if (env && env.MEDSEARCH_CACHE) {
    const hit = await env.MEDSEARCH_CACHE.get(key, "json");
    return hit || null;
  }
  const res = await caches.default.match(new Request(`https://medsearch.cache/${key}`));
  return res ? res.json() : null;
}

async function cachePut(env, key, value, ttlSeconds) {
  if (env && env.MEDSEARCH_CACHE) {
    await env.MEDSEARCH_CACHE.put(key, JSON.stringify(value), {
      expirationTtl: ttlSeconds,
    });
    return;
  }
  await caches.default.put(
    new Request(`https://medsearch.cache/${key}`),
    new Response(JSON.stringify(value), {
      headers: {
        "content-type": "application/json",
        "cache-control": `public, max-age=${ttlSeconds}`,
      },
    })
  );
}

async function overDailyLimit(env, uid) {
  if (!env || !env.MEDSEARCH_CACHE || !uid) return false;
  const day = new Date().toISOString().slice(0, 10);
  const key = `limit:${uid}:${day}`;
  const count = parseInt((await env.MEDSEARCH_CACHE.get(key)) || "0", 10);
  if (count >= DAILY_LIMIT_PER_USER) return true;
  await env.MEDSEARCH_CACHE.put(key, String(count + 1), { expirationTtl: 2 * 24 * 3600 });
  return false;
}

// ---------- المدخل ----------

export async function handleMedSearch(request, env, uid) {
  const url = new URL(request.url);
  const match = url.pathname.match(/^\/v1\/medsearch\/(drugs|research|rare|signs)$/);
  if (!match) return null;
  if (request.method !== "GET") return fail("method_not_allowed", 405);
  const tab = match[1];

  const signsParam = url.searchParams.get("signs");
  const query = (url.searchParams.get("q") || "").trim();
  let signIds = null;
  if (tab === "rare" && signsParam) {
    signIds = signsParam.split(",").map((s) => s.trim()).filter(Boolean);
    if (
      signIds.length === 0 ||
      signIds.length > MAX_SIGNS ||
      !signIds.every((id) => /^HP:\d{7}$/.test(id))
    ) {
      return fail("bad_query", 400);
    }
  } else if (query.length < MIN_QUERY_CHARS || query.length > MAX_QUERY_CHARS) {
    return fail("bad_query", 400);
  }

  // v2: كاش v1 تسمم بنتائج فارغة من عطل دمج 1.2.85 (أدوية
  // Metformin فارغة 7 أيام) فلا يقرأ بعد الإصلاح أبداً.
  const cacheKey =
    "medsearch:v2:" + tab + ":" + (signIds ? signIds.sort().join(",") : query.toLowerCase());
  const cached = await cacheGet(env, cacheKey).catch(() => null);
  if (cached) return json({ ...cached, cached: true });

  if (await overDailyLimit(env, uid).catch(() => false)) {
    return fail("rate_limited", 429);
  }

  let results;
  try {
    if (tab === "drugs") results = await searchDrugs(query);
    else if (tab === "research") results = await searchResearch(query);
    else if (tab === "signs") results = await searchSigns(query);
    else if (signIds) results = await searchRareBySigns(signIds);
    else results = await searchRareByName(query);
  } catch (e) {
    return fail("upstream_unavailable", 502);
  }

  const body = {
    ok: true,
    tab,
    query: signIds ? signIds.join(",") : query,
    cached: false,
    fetchedAt: Date.now(),
    results,
  };
  // الفراغ لا يخزن: نتيجة فارغة قد تكون عطل مصدر عابراً، وتخزينها
  // يجعلها تبدو حقيقة لأيام (هذا ما حدث في 1.2.85).
  if (results.length > 0) {
    await cachePut(env, cacheKey, body, TTL_SECONDS[tab]).catch(() => {});
  }
  return json(body);
}
