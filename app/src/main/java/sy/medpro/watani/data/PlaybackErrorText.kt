package sy.medpro.watani.data

import androidx.media3.common.PlaybackException

private const val DECODER_ERROR_FAMILY_MIN = 3000
private const val DECODER_ERROR_FAMILY_MAX = 3999

/**
 * نص خطأ تشغيل الفيديو الودّي (بناء 1.2.31).
 *
 * قبل هذا كان المشغّل يعرض `PlaybackException.message` الخام —
 * نص تقني إنجليزي لا يعني الطالب بشيء، وبلا أي فعل ممكن. الآن
 * تُترجم شيفرة الخطأ (media3 `PlaybackException.errorCode` —
 * القيم أعداد ثابتة موثقة) إلى جملة عربية تصف السبب بفئته:
 * - 2001–2004: شبكة/HTTP (NETWORK_CONNECTION_FAILED/TIMEOUT,
 *   INVALID_HTTP_CONTENT_TYPE, BAD_HTTP_STATUS)
 * - 2005–2008: وصول لملف (FILE_NOT_FOUND, NO_PERMISSION,
 *   CLEARTEXT_NOT_PERMITTED, READ_POSITION_OUT_OF_RANGE)
 * - 3000–3999: فكّ تشفير/محرّك (decoder + audio-track families)
 * - غيرها: جملة عامة.
 *
 * دالة نقية على عدد صحيح — قابلة للاختبار خارج الجهاز.
 */
fun playbackErrorMessage(errorCode: Int): String = when (errorCode) {
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
    PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
        "تعذّر الاتصال بخادم الفيديو — تحقق من الإنترنت ثم أعد المحاولة."
    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
    PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
    PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED,
    PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ->
        "تعذّر الوصول إلى ملف الفيديو على هذا الجهاز."
    in DECODER_ERROR_FAMILY_MIN..DECODER_ERROR_FAMILY_MAX ->
        "حدثت مشكلة أثناء فكّ تشفير الفيديو على هذا الجهاز."
    else ->
        "حدث خطأ أثناء تشغيل الفيديو."
}
