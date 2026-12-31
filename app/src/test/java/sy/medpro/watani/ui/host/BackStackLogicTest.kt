package sy.medpro.watani.ui.host

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 1.2.115 — منطق مكدّس الرجوع الموحّد: دفع بلا تكرار للقمة،
 * سقف حجم، وسحب آمن عند الفراغ. هذا المنطق يحمل رجوع
 * شاشات اللوحة والتبويبات وأقسام البنك وتصنيفات المادة
 * وتبويبات المجموعات، فأي كسر فيه يعيد قفز الرجوع
 * للرئيسية الذي اشتكى منه المالك.
 */
class BackStackLogicTest {

    @Test
    fun pushAppendsPreviousScreen() {
        assertEquals(listOf("أ"), backStackPush(emptyList(), "أ"))
        assertEquals(listOf("أ", "ب"), backStackPush(listOf("أ"), "ب"))
    }

    @Test
    fun pushSameTopDoesNotDuplicate() {
        val stack = listOf("أ", "ب")
        assertEquals(stack, backStackPush(stack, "ب"))
    }

    @Test
    fun pushSameValueBelowTopStillPushes() {
        // العودة لقسم زاره الطالب قبل خطوتين زيارة جديدة
        // تستحق خطوة رجوع خاصة بها.
        assertEquals(
            listOf("أ", "ب", "أ"),
            backStackPush(listOf("أ", "ب"), "أ")
        )
    }

    @Test
    fun pushRespectsCapKeepingNewest() {
        var stack = emptyList<Int>()
        repeat(BACK_STACK_MAX + 10) { stack = backStackPush(stack, it) }
        assertEquals(BACK_STACK_MAX, stack.size)
        assertEquals(BACK_STACK_MAX + 9, stack.last())
        assertEquals(10, stack.first())
    }

    @Test
    fun popReturnsTopAndRest() {
        val (top, rest) = backStackPop(listOf("أ", "ب", "ج"))
        assertEquals("ج", top)
        assertEquals(listOf("أ", "ب"), rest)
    }

    @Test
    fun popEmptyIsSafe() {
        val (top, rest) = backStackPop(emptyList<String>())
        assertNull(top)
        assertEquals(emptyList<String>(), rest)
    }

    @Test
    fun deepChainPopsOneStepAtATimeToStart() {
        var stack = emptyList<String>()
        val visits = listOf("رئيسية", "وطني", "مادة", "دمشق هامة", "اختبار")
        visits.dropLast(1).forEach { stack = backStackPush(stack, it) }
        val walked = mutableListOf<String>()
        while (true) {
            val (top, rest) = backStackPop(stack)
            if (top == null) break
            walked += top
            stack = rest
        }
        assertEquals(visits.dropLast(1).reversed(), walked)
    }
}
