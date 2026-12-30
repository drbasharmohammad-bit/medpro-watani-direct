@file:Suppress("ReturnCount", "MagicNumber") // 1.2.85 new-feature UI/logic bundles; reviewed against detekt report.

package sy.medpro.watani.data

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * PTB-XL real-strip training pack ("ecg_ptbxl.json") — a second,
 * optional pack of the ECG course, loaded through the exact same
 * mechanism as ecg.json: a manifest section file downloaded once
 * into sections_cache (PackDownloadManager), refreshed when the
 * server republishes it, and a bundled assets/ecg_ptbxl.json
 * first batch so the trainer works offline before/without the
 * server copy. Later server batches simply republish this file
 * with more strips; the schema does not change.
 *
 * Content: curated PTB-XL v1.0.3 records (PhysioNet, CC BY 4.0,
 * records100 = 100 Hz, 12 leads, 10 s). Every strip carries its
 * documented dataset diagnosis — human-validated, no noise flags,
 * exactly one clear diagnosis; ambiguous statements are excluded
 * by the builder (scripts/build_ecg_ptbxl_pack.py). The Arabic
 * explanation per diagnosis is generic teaching text (where to
 * look), never a per-strip invented claim. Attribution travels in
 * [PtbxlEnvelope.attribution] and is shown on the trainer's
 * info/start surface, not inside a question.
 *
 * Samples: per lead, base64 of zigzag-varint deltas of microvolt
 * values at [PtbxlEnvelope.fs]. Decoded strips become ordinary
 * [EcgStripDto]s, so the existing 12-lead/rhythm renderers draw
 * them at the standard 25 mm/s, 10 mm/mV with no new geometry.
 */
@JsonClass(generateAdapter = true)
data class PtbxlEnvelope(
    @Json(name = "version") val version: Int?,
    @Json(name = "count") val count: Int?,
    @Json(name = "fs") val fs: Int?,
    @Json(name = "leads") val leads: List<String>?,
    @Json(name = "source") val source: String?,
    @Json(name = "license") val license: String?,
    @Json(name = "attribution") val attribution: String?,
    @Json(name = "diagnoses") val diagnoses: List<PtbxlDiagnosisDto>?,
    @Json(name = "strips") val strips: List<PtbxlStripDto>?
) {
    fun sampleRate(): Int = fs?.takeIf { it > 0 } ?: DEFAULT_PTBXL_FS

    // 1.2.114: فهرس تشخيصات وقائمة شرائط صالحة محفوظان داخل
    // المغلف — الحزمة الكاملة 17.9MB و1000 شريط، وإعادة الفلترة
    // والبحث الخطي مع كل رسم كانت تعلّق الدخول.
    @Transient
    private var diagnosisByCode: Map<String, PtbxlDiagnosisDto>? = null

    @Transient
    private var usableCache: List<PtbxlStripDto>? = null

    fun diagnosis(code: String?): PtbxlDiagnosisDto? {
        if (code == null) return null
        val index = diagnosisByCode ?: (diagnoses ?: emptyList())
            .mapNotNull { dto -> dto.code?.let { it to dto } }
            .toMap()
            .also { diagnosisByCode = it }
        return index[code]
    }

    /** Strips whose diagnosis is described and whose samples decode. */
    fun usableStrips(): List<PtbxlStripDto> =
        usableCache ?: (strips ?: emptyList()).filter { strip ->
            diagnosis(strip.code) != null && strip.samplesB64?.isNotEmpty() == true
        }.also { usableCache = it }

    companion object {
        const val DEFAULT_PTBXL_FS = 100
    }
}

@JsonClass(generateAdapter = true)
data class PtbxlDiagnosisDto(
    @Json(name = "code") val code: String?,
    @Json(name = "ar") val ar: String?,
    @Json(name = "en") val en: String?,
    @Json(name = "level") val level: Int?,
    @Json(name = "category") val category: String?,
    @Json(name = "focusLeads") val focusLeads: List<String>?,
    @Json(name = "explainAr") val explainAr: String?
)

@JsonClass(generateAdapter = true)
data class PtbxlStripDto(
    @Json(name = "id") val id: String?,
    @Json(name = "ecgId") val ecgId: Int?,
    @Json(name = "code") val code: String?,
    @Json(name = "level") val level: Int?,
    @Json(name = "age") val age: Int?,
    @Json(name = "sex") val sex: String?,
    @Json(name = "hr") val hr: Int?,
    @Json(name = "samplesB64") val samplesB64: Map<String, String>?
) {
    /** Decodes every lead into an ordinary course strip for the
     * existing renderers. Null when nothing decodes. */
    fun toEcgStrip(fs: Int): EcgStripDto? {
        val decoded = (samplesB64 ?: emptyMap())
            .mapValues { (_, encoded) -> PtbxlSampleCodec.decodeLead(encoded) }
            .filterValues { it.isNotEmpty() }
        if (decoded.isEmpty()) return null
        return EcgStripDto(
            id = id,
            patternId = code,
            hr = hr,
            axis = null,
            age = age,
            sex = sex,
            fs = fs,
            leads = decoded.keys.toList(),
            samples = decoded,
            guided = null
        )
    }
}

/**
 * Pure decoder for the pack's sample encoding: base64 (standard
 * alphabet, hand-rolled because java.util.Base64 needs API 26 and
 * minSdk is 24) of zigzag-varint deltas of microvolt values.
 * Malformed input decodes to an empty list — a corrupt lead is
 * hidden, never drawn as invented signal.
 */
object PtbxlSampleCodec {

    private const val B64_BITS = 6
    private const val BYTE_BITS = 8
    private const val VARINT_SHIFT = 7
    private const val VARINT_MASK = 0x7F
    private const val VARINT_CONTINUATION = 0x80

    fun decodeLead(encoded: String): List<Int> {
        val bytes = decodeBase64(encoded) ?: return emptyList()
        val samples = ArrayList<Int>(bytes.size)
        var value = 0
        var index = 0
        while (index < bytes.size) {
            var zigzag = 0
            var shift = 0
            var terminated = false
            while (index < bytes.size) {
                val byte = bytes[index].toInt() and 0xFF
                index++
                zigzag = zigzag or ((byte and VARINT_MASK) shl shift)
                if (byte and VARINT_CONTINUATION == 0) {
                    terminated = true
                    break
                }
                shift += VARINT_SHIFT
                if (shift > Int.SIZE_BITS) return emptyList()
            }
            if (!terminated) return emptyList()
            val delta = (zigzag ushr 1) xor -(zigzag and 1)
            value += delta
            samples.add(value)
        }
        return samples
    }

    private fun decodeBase64(encoded: String): ByteArray? {
        val clean = encoded.trim().trimEnd('=')
        if (clean.isEmpty()) return null
        val out = ArrayList<Byte>(clean.length * 3 / 4 + 3)
        var buffer = 0
        var bits = 0
        for (char in clean) {
            val digit = base64Value(char) ?: return null
            buffer = (buffer shl B64_BITS) or digit
            bits += B64_BITS
            if (bits >= BYTE_BITS) {
                bits -= BYTE_BITS
                out.add((buffer ushr bits).toByte())
            }
        }
        return out.toByteArray()
    }

    @Suppress("MagicNumber") // alphabet offsets: A-Z, a-z, 0-9, +, /
    private fun base64Value(char: Char): Int? = when (char) {
        in 'A'..'Z' -> char - 'A'
        in 'a'..'z' -> char - 'a' + 26
        in '0'..'9' -> char - '0' + 52
        '+' -> 62
        '/' -> 63
        else -> null
    }
}
