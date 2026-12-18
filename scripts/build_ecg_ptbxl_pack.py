#!/usr/bin/env python3
"""Build the PTB-XL real-strip training pack for the ECG course.

Source: PTB-XL v1.0.3 on PhysioNet (CC BY 4.0), records100 (100 Hz,
12 leads, 10 s). Selection is strict and documented in the pack's
own metadata: human-validated records only, no noise flags, no
pacemaker, and exactly ONE clear training diagnosis per strip:

  * diagnostic SCP codes: the target at likelihood 100 and no other
    diagnostic statement above 0;
  * rhythm targets (AFIB/AFLT/SBRAD/STACH): the rhythm statement is
    the only rhythm present and the only diagnostic statement (if
    any) is NORM (PTB-XL codes NORM for "no diagnostic abnormality"
    alongside a rhythm statement);
  * PVC (a form statement): NORM is the only diagnostic statement
    and SR the only rhythm.

Ambiguous/non-specific statements (NDT, NST_, ISC_, IVCD, ...) are
never used as training answers. Diagnoses are copied from the
dataset, never invented; the Arabic explanation per diagnosis is
generic teaching text about where to look, not a per-strip claim.

Samples are stored per lead as base64 of zigzag-varint deltas of
microvolt values (100 Hz kept; the app renderer draws 25 mm/s,
10 mm/mV exactly like the existing ecg.json strips).

Usage: python3 scripts/build_ecg_ptbxl_pack.py [--out PATH]
       [--cache DIR] [--per-diagnosis N]
Downloads ptbxl_database.csv + the selected .dat files from
PhysioNet into the cache dir (default /tmp/ptbxl-cache).
"""

import argparse
import concurrent.futures
import ast
import base64
import csv
import gzip
import hashlib
import io
import json
import os
import statistics
import struct
import sys
import time
import urllib.request

BASE = "https://physionet.org/files/ptb-xl/1.0.3"
LEADS = ["I", "II", "III", "aVR", "aVL", "aVF",
         "V1", "V2", "V3", "V4", "V5", "V6"]

# code -> (arabic, english, level, category, focus leads, explanation)
DIAGNOSES = {
    "NORM": ("تخطيط طبيعي", "Normal ECG", 1, "الأساسيات",
             ["II", "V5"],
             "نظم جيبي منتظم: موجة P قبل كل مركّب QRS، وفواصل PR وQRS وQT "
             "ضمن الطبيعي، ولا تغيّرات مرضية في مقطع ST أو موجة T. "
             "ابدأ دائمًا بإثبات الطبيعي قبل البحث عن المرض."),
    "SBRAD": ("بطء جيبي", "Sinus bradycardia", 1, "النظم والسرعة",
              ["II"],
              "المعدّل أقل من 60 بالدقيقة مع نظم جيبي: موجة P طبيعية قبل "
              "كل QRS وفاصل RR طويل منتظم. قارن المسافة بين قمّتين "
              "متتاليتين بمربعات الورق الكبيرة."),
    "STACH": ("تسرّع جيبي", "Sinus tachycardia", 1, "النظم والسرعة",
              ["II"],
              "المعدّل فوق 100 بالدقيقة مع نظم جيبي: موجة P قبل كل QRS "
              "وفاصل RR قصير منتظم. التسرّع الجيبي عرضٌ يبحث عن سبب "
              "(ألم، حمى، نقص حجم…) لا تشخيص نهائي."),
    "AFIB": ("رجفان أذيني", "Atrial fibrillation", 1, "النظم والسرعة",
             ["II", "V1"],
             "لا موجات P واضحة، وخط الأساس متموّج، وفواصل RR غير منتظمة "
             "بلا أي نمط متكرر — هذا اللاانتظام العشوائي هو العلامة "
             "الأقوى. قارن فواصل RR المتتالية على شريط النظم."),
    "PVC": ("ضربة بطينية مبكرة", "Ventricular premature complex", 1,
            "النظم والسرعة", ["II", "V5"],
            "ضربة مبكرة بمركّب QRS واسع وشاذ الشكل بلا موجة P قبلها، "
            "يتبعها غالبًا وقفة تعويضية. اتساع المركّب وغرابة شكله "
            "يعنيان أن النبضة وُلدت في البطين لا عبر جهاز التوصيل."),
    "AFLT": ("رفرفة أذينية", "Atrial flutter", 2, "النظم والسرعة",
             ["II", "III", "aVF", "V1"],
             "موجات رفرفة بشكل أسنان المنشار، أوضح ما تكون في II وIII "
             "وaVF، بمعدّل أذيني قرب 300 بالدقيقة واستجابة بطينية "
             "غالبًا كل موجتين أو أربع موجات."),
    "1AVB": ("حصار أذيني بطيني من الدرجة الأولى",
             "First-degree AV block", 2, "التوصيل", ["II"],
             "فاصل PR أطول من 200 مللي ثانية (أكثر من مربع كبير واحد) "
             "مع بقاء كل موجة P موصلة إلى QRS. قِس من بدء P إلى بدء QRS "
             "بالفرجار."),
    "CLBBB": ("حصار الغصن الأيسر الكامل",
              "Complete left bundle branch block", 2, "التوصيل",
              ["V1", "V6", "I"],
              "QRS بعرض 120 مللي ثانية أو أكثر، مركّب غالب السلبيّة "
              "الواسع في V1، وقمّة عريضة مشقوقة بلا موجة q في I وV6، "
              "مع تغيّرات ST-T معاكسة لاتجاه المركّب."),
    "CRBBB": ("حصار الغصن الأيمن الكامل",
              "Complete right bundle branch block", 2, "التوصيل",
              ["V1", "I", "V6"],
              "QRS بعرض 120 مللي ثانية أو أكثر مع شكل rsR′ (أذنا أرنب) "
              "في V1 وموجة S عريضة منزلقة في I وV6: البطين الأيمن "
              "يتأخر فيُكتب آخرًا."),
    "LVH": ("تضخّم البطين الأيسر", "Left ventricular hypertrophy", 2,
            "التضخّم", ["V1", "V5", "V6"],
            "فولتاج QRS عالٍ: موجة S عميقة في V1 مع موجة R طويلة في "
            "V5 أو V6، وقد ترافقها تغيّرات إعادة استقطاب (انخفاض ST "
            "وانقلاب T) في الاتجاهات الجانبية."),
    "IMI": ("احتشاء سفلي", "Inferior myocardial infarction", 2,
            "الاحتشاء والإقفار", ["II", "III", "aVF"],
            "علامات احتشاء في الاتجاهات السفلية II وIII وaVF: موجات Q "
            "مرضية و/أو تغيّرات ST-T هناك. الجدار السفلي يغذّيه غالبًا "
            "الشريان التاجي الأيمن."),
    "IRBBB": ("حصار الغصن الأيمن غير الكامل",
              "Incomplete right bundle branch block", 3, "التوصيل",
              ["V1", "V6"],
              "شكل حصار الغصن الأيمن نفسه (rsR′ في V1) لكن عرض QRS أقل "
              "من 120 مللي ثانية — الفرق عن الكامل هو العرض فقط، فقِسه "
              "بدقة قبل أن تحكم."),
    "LAFB": ("حصار الحزمة الأمامية اليسرى",
             "Left anterior fascicular block", 3, "التوصيل",
             ["I", "aVL", "II", "III", "aVF"],
             "انحراف محور واضح نحو اليسار: مركّب qR في aVL وrS في II "
             "وIII وaVF مع QRS ضيّق نسبيًا. المحور هنا هو مفتاح "
             "التشخيص، لا شكل مركّب واحد."),
    "WPW": ("متلازمة وولف–باركنسون–وايت",
            "Wolff-Parkinson-White syndrome", 3, "التوصيل",
            ["II", "V4", "V5"],
            "فاصل PR قصير مع موجة دلتا: انزلاق بطيء في بدء QRS يجعله "
            "واسعًا، لأن النبضة تصل البطين مبكرًا عبر مسار إضافي. "
            "ابحث عن الدلتا في عدة اتجاهات فهي تختلف وضوحًا."),
    "ASMI": ("احتشاء أمامي حاجزي",
             "Anteroseptal myocardial infarction", 3,
             "الاحتشاء والإقفار", ["V1", "V2", "V3", "V4"],
             "علامات احتشاء في الاتجاهات الأمامية الحاجزية V1–V4: "
             "موجات Q مرضية و/أو فقدان تقدّم موجة R وتغيّرات ST-T. "
             "هذا جدار الشريان النازل الأمامي الأيسر."),
    "ISCAL": ("إقفار أمامي جانبي", "Anterolateral ischemia", 3,
              "الاحتشاء والإقفار", ["I", "aVL", "V3", "V4", "V5", "V6"],
              "تغيّرات إقفارية في مقطع ST وموجة T بالاتجاهات الأمامية "
              "الجانبية I وaVL وV3–V6 دون موجات Q احتشائية: نقص "
              "تروية يظهر في إعادة الاستقطاب قبل أن يموت العضل."),
}

RHYTHM_TARGETS = {"AFIB", "AFLT", "SBRAD", "STACH"}
FORM_TARGETS = {"PVC"}


def fetch(url, dest):
    if os.path.exists(dest) and os.path.getsize(dest) > 0:
        return dest
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    req = urllib.request.Request(url, headers={"User-Agent": "medpro-ptbxl-pack/1.0"})
    last_error = None
    for attempt in range(5):
        try:
            with urllib.request.urlopen(req, timeout=60) as resp:
                data = resp.read()
            with open(dest, "wb") as fh:
                fh.write(data)
            return dest
        except Exception as error:  # PhysioNet/S3 transient 502s
            last_error = error
            time.sleep(2 * (attempt + 1))
    raise last_error


def load_rows(cache):
    path = fetch(f"{BASE}/ptbxl_database.csv", os.path.join(cache, "ptbxl_database.csv"))
    with open(path, newline="", encoding="utf-8") as fh:
        rows = list(csv.DictReader(fh))
    for row in rows:  # parse once; selection scans per diagnosis
        row["_codes"] = ast.literal_eval(row["scp_codes"])
    return rows


def clean_field(value):
    return value is None or str(value).strip() in ("", "nan")


def diagnostic_codes(codes):
    # Diagnostic statements carry a likelihood; form/rhythm carry 0.
    # The diagnostic set is the one from scp_statements.csv; embedded
    # here so the script stays stdlib-only and self-documenting.
    return {c: v for c, v in codes.items() if c in DIAGNOSTIC_CODES and v > 0}


DIAGNOSTIC_CODES = {
    "NDT", "NST_", "DIG", "LNGQT", "NORM", "IMI", "ASMI", "LVH", "LAFB",
    "ISC_", "IRBBB", "1AVB", "IVCD", "ISCAL", "CRBBB", "CLBBB", "ILMI",
    "LAO/LAE", "AMI", "ALMI", "ISCIN", "INJAS", "LMI", "ISCIL", "LPFB",
    "ISCAS", "INJAL", "ISCLA", "RVH", "ANEUR", "RAO/RAE", "EL", "WPW",
    "ILBBB", "IPLMI", "ISCAN", "IPMI", "SEHYP", "INJIN", "INJLA", "PMI",
    "3AVB", "INJIL", "2AVB",
}
RHYTHM_CODES = {
    "SR", "AFIB", "STACH", "SARRH", "SBRAD", "PACE", "SVARR", "BIGU",
    "AFLT", "SVTAC", "PSVT", "TRIGU",
}


def matches_target(row, target):
    codes = row.get("_codes") or ast.literal_eval(row["scp_codes"])
    diag = diagnostic_codes(codes)
    rhythms = {c for c in codes if c in RHYTHM_CODES}
    if target in RHYTHM_TARGETS:
        return rhythms == {target} and set(diag) <= {"NORM"}
    if target in FORM_TARGETS:
        return (target in codes and set(diag) == {"NORM"}
                and rhythms <= {"SR"})
    return (diag.get(target, 0) >= 100 and set(diag) == {target}
            and rhythms <= {"SR", "SBRAD", "STACH", "SARRH"})


def eligible(row, target):
    if row["validated_by_human"] != "True":
        return False
    for field in ("baseline_drift", "static_noise", "burst_noise",
                  "electrodes_problems", "pacemaker"):
        if not clean_field(row[field]):
            return False
    try:
        age = float(row["age"])
    except (TypeError, ValueError):
        return False
    if not (16 <= age <= 95):
        return False
    return matches_target(row, target)


def select(rows, per_diagnosis):
    """Deterministic, sex/age-diverse selection per diagnosis."""
    chosen = {}
    for target in DIAGNOSES:
        pool = [r for r in rows if eligible(r, target)]
        # Stable pseudo-random order (hash of ecg_id + target), then
        # round-robin over (sex, age-decade) buckets for diversity.
        pool.sort(key=lambda r: hashlib.sha256(
            f"{target}:{r['ecg_id']}".encode()).hexdigest())
        buckets = {}
        for row in pool:
            key = (row["sex"], int(float(row["age"])) // 20)
            buckets.setdefault(key, []).append(row)
        picked, keys = [], sorted(buckets)
        while len(picked) < per_diagnosis and any(buckets[k] for k in keys):
            for key in keys:
                if buckets[key] and len(picked) < per_diagnosis:
                    picked.append(buckets[key].pop(0))
        chosen[target] = picked
        print(f"{target}: pool={len(pool)} picked={len(picked)}")
    return chosen


def read_dat(path):
    """WFDB format 16, gain 1000/mV: int16 LE interleaved = microvolts."""
    raw = open(path, "rb").read()
    values = struct.unpack(f"<{len(raw) // 2}h", raw)
    frames = len(values) // 12
    return {lead: [values[i * 12 + j] for i in range(frames)]
            for j, lead in enumerate(LEADS)}


def signal_ok(leads):
    for samples in leads.values():
        if len(samples) != 1000:
            return False
        if max(samples) - min(samples) < 100:      # flat/dead lead
            return False
        if max(abs(s) for s in samples) > 6000:    # artefact spike
            return False
    return True


def estimate_hr(leads, fs=100):
    """Median RR heart rate from R-peak detection, consensus of
    leads II/V5/I (lead II alone is near-flat in some records)."""
    estimates = [hr for hr in (estimate_hr_lead(leads[lead], fs)
                               for lead in ("II", "V5", "I")) if hr]
    if not estimates:
        return None
    return int(statistics.median(estimates))


def estimate_hr_lead(lead_ii, fs=100):
    positives = sorted(s for s in lead_ii if s > 0)
    if not positives:
        return None
    p95 = positives[int(len(positives) * 0.95)]
    threshold = max(300, int(p95 * 0.55))
    peaks, i = [], 1
    while i < len(lead_ii) - 1:
        if (lead_ii[i] >= threshold and lead_ii[i] >= lead_ii[i - 1]
                and lead_ii[i] >= lead_ii[i + 1]):
            if not peaks or i - peaks[-1] >= 40:
                peaks.append(i)
            elif lead_ii[i] > lead_ii[peaks[-1]]:
                peaks[-1] = i
        i += 1
    if len(peaks) < 3:
        return None
    rr = [b - a for a, b in zip(peaks, peaks[1:])]
    hr = round(60 * fs / statistics.median(rr))
    return hr if 25 <= hr <= 220 else None


def encode_lead(samples):
    out = bytearray()
    prev = 0
    for value in samples:
        delta = value - prev
        prev = value
        zigzag = (delta << 1) ^ (delta >> 63) if delta >= 0 else ((-delta << 1) - 1)
        while True:
            byte = zigzag & 0x7F
            zigzag >>= 7
            if zigzag:
                out.append(byte | 0x80)
            else:
                out.append(byte)
                break
    return base64.b64encode(bytes(out)).decode("ascii")


def build(cache, per_diagnosis):
    rows = load_rows(cache)
    chosen = select(rows, per_diagnosis)
    # Prefetch the selected .dat files in parallel (PhysioNet is
    # slow per-file; the cache makes reruns free).
    jobs = [(f"{BASE}/{row['filename_lr']}.dat",
             os.path.join(cache, row["filename_lr"] + ".dat"))
            for picked in chosen.values() for row in picked]
    with concurrent.futures.ThreadPoolExecutor(max_workers=12) as pool:
        list(pool.map(lambda job: fetch(*job), jobs))
    strips, rejected = [], 0
    for code, picked in chosen.items():
        for row in picked:
            rel = row["filename_lr"]  # records100/xxxxx/yyyyy_lr
            dest = os.path.join(cache, rel + ".dat")
            fetch(f"{BASE}/{rel}.dat", dest)
            leads = read_dat(dest)
            if not signal_ok(leads):
                rejected += 1
                print(f"  rejected ecg_id={row['ecg_id']} ({code}): signal check")
                continue
            strips.append({
                "id": f"ptbxl-{int(row['ecg_id']):05d}",
                "ecgId": int(row["ecg_id"]),
                "code": code,
                "level": DIAGNOSES[code][2],
                "age": int(float(row["age"])),
                "sex": "F" if row["sex"] == "1.0" or row["sex"] == "1" else "M",
                "hr": estimate_hr(leads),
                "samplesB64": {lead: encode_lead(leads[lead]) for lead in LEADS},
            })
    strips.sort(key=lambda s: (s["level"], s["code"], s["ecgId"]))
    pack = {
        "version": 1,
        "count": len(strips),
        "fs": 100,
        "leads": LEADS,
        "source": "PTB-XL v1.0.3 (PhysioNet), records100",
        "license": "CC BY 4.0",
        "attribution": (
            "الشرائط من قاعدة PTB-XL على PhysioNet بترخيص CC BY 4.0 — "
            "Wagner et al., PTB-XL, a large publicly available "
            "electrocardiography dataset, Scientific Data 2020; "
            "Goldberger et al., PhysioBank, PhysioToolkit, and "
            "PhysioNet, Circulation 2000."
        ),
        "selection": (
            "human-validated, no noise flags, no pacemaker, exactly one "
            "clear diagnosis per strip (diagnostic likelihood 100; "
            "rhythm/form targets with NORM only); ambiguous statements "
            "excluded"
        ),
        "diagnoses": [
            {"code": code, "ar": ar, "en": en, "level": level,
             "category": category, "focusLeads": focus,
             "explainAr": explain}
            for code, (ar, en, level, category, focus, explain)
            in DIAGNOSES.items()
        ],
        "strips": strips,
    }
    print(f"strips={len(strips)} rejected={rejected}")
    return pack


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", default="app/src/main/assets/ecg_ptbxl.json")
    parser.add_argument("--cache", default="/tmp/ptbxl-cache")
    parser.add_argument("--per-diagnosis", type=int, default=20)
    args = parser.parse_args()
    pack = build(args.cache, args.per_diagnosis)
    text = json.dumps(pack, ensure_ascii=False, separators=(",", ":"))
    os.makedirs(os.path.dirname(args.out) or ".", exist_ok=True)
    with open(args.out, "w", encoding="utf-8") as fh:
        fh.write(text)
    raw = len(text.encode("utf-8"))
    gz = len(gzip.compress(text.encode("utf-8"), compresslevel=9))
    counts = {}
    for strip in pack["strips"]:
        counts[strip["code"]] = counts.get(strip["code"], 0) + 1
    print(json.dumps(counts, indent=1))
    print(f"out={args.out} raw={raw} bytes gzip={gz} bytes "
          f"({gz / 1024 / 1024:.2f} MiB)")


if __name__ == "__main__":
    sys.exit(main())
