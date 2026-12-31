package sy.medpro.watani.ui.host

/**
 * منطق مكدّس الرجوع الموحّد (1.2.115): كل طبقة تنقّل بالمطبيق
 * (شاشات اللوحة الجانبية، التبويبات، أقسام البنك، تصنيفات
 * المادة، تبويبات المجموعات) تدفع الشاشة السابقة قبل الانتقال،
 * والرجوع يسحب خطوة واحدة فقط — لا قفز للرئيسية إلا إن كانت
 * هي السابقة فعلاً. دوال نقية مختبَرة بالوحدات.
 */
internal const val BACK_STACK_MAX = 50

/** دفع [item] إن لم يكن هو القمة الحالية، مع سقف للحجم. */
internal fun <T> backStackPush(
    stack: List<T>,
    item: T,
    max: Int = BACK_STACK_MAX
): List<T> =
    if (stack.lastOrNull() == item) stack else (stack + item).takeLast(max)

/** سحب القمة: العنصر المسحوب والمكدّس الباقي (فارغ بأمان). */
internal fun <T> backStackPop(stack: List<T>): Pair<T?, List<T>> =
    stack.lastOrNull() to stack.dropLast(1)
