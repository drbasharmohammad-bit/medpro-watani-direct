package sy.medpro.watani.data

import kotlin.math.hypot
import kotlin.math.max

/** قرب نقرة الطالب من منطقة الإصابة المثبّتة. */
enum class RadiologyProximity { HIT, VERY_CLOSE, CLOSE, FAR, UNPINNED }

/**
 * حكم نقرة الأشعة (1.2.114). الإحداثيات نسبية 0..1، و`r`
 * كسر من عرض الصورة. المسافة تُصحَّح بنسبة العرض: فرق `y`
 * النسبي يُضرب في (الارتفاع/العرض) قبل مقارنته بـ`r`، فالدائرة
 * دائرة حقيقية على الشاشة في الصور العريضة والطويلة معاً.
 * نصف القطر الفعّال لا ينزل عن 20dp على الشاشة مهما صغرت
 * الدائرة المحفوظة، حتى تبقى النقرة ممكنة بإصبع.
 */
object RadiologyHitMath {
    const val MIN_RADIUS_DP = 20.0
    private const val TOLERANCE = 1.08
    private const val VERY_CLOSE_FACTOR = 1.6
    private const val CLOSE_FACTOR = 2.4

    data class Verdict(
        val proximity: RadiologyProximity,
        val distance: Double,
        val effectiveRadius: Double
    ) {
        val hit: Boolean get() = proximity == RadiologyProximity.HIT
    }

    @Suppress("LongParameterList") // 1.2.114 tap/target/aspect/width inputs
    fun judge(
        tapX: Double,
        tapY: Double,
        targetX: Double?,
        targetY: Double?,
        targetR: Double?,
        imageAspect: Double,
        displayedWidthDp: Double
    ): Verdict {
        val unpinned = targetX == null || targetY == null ||
            targetR == null || targetR <= 0.0
        if (unpinned) {
            return Verdict(RadiologyProximity.UNPINNED, Double.NaN, 0.0)
        }
        val aspect = if (imageAspect > 0.0) imageAspect else 1.0
        val dx = tapX - targetX
        val dy = (tapY - targetY) / aspect
        val distance = hypot(dx, dy)
        val minRadius = if (displayedWidthDp > 0.0) {
            MIN_RADIUS_DP / displayedWidthDp
        } else {
            0.0
        }
        val radius = max(targetR * TOLERANCE, minRadius)
        val proximity = when {
            distance <= radius -> RadiologyProximity.HIT
            distance <= radius * VERY_CLOSE_FACTOR -> RadiologyProximity.VERY_CLOSE
            distance <= radius * CLOSE_FACTOR -> RadiologyProximity.CLOSE
            else -> RadiologyProximity.FAR
        }
        return Verdict(proximity, distance, radius)
    }

    /** قفل النقر: بعد إصابة أو محاولتين لا نقرات أخرى. */
    fun tapLocked(attempts: Int, hit: Boolean?): Boolean =
        hit == true || attempts >= 2

    /** تقييد انزياح السحب حتى لا تخرج الصورة المكبرة عن حدودها. */
    fun clampPan(offset: Float, containerSize: Float, scale: Float): Float {
        if (scale <= 1f || containerSize <= 0f) return 0f
        val maxOffset = containerSize * (scale - 1f) / 2f
        return offset.coerceIn(-maxOffset, maxOffset)
    }
}
