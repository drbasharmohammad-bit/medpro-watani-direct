# نشر خادم MedArena على Oracle Always Free — خطوات إبراهيم

المجاني فقط، بلا أي إنفاق ولا ترقية لحساب مدفوع.
Always Free الحالي: VM أرم VM.Standard.A1.Flex بسقف 2 OCPU و12GB،
ويحتاج التسجيل بطاقة ائتمان/خصم للتحقق من الهوية (قد يظهر حجز مؤقت
يزول خلال 3-5 أيام، ولا خصم ما دمت داخل حدود المجاني ولا ترقّي الحساب).
البطاقات المسبقة/الافتراضية/أحادية الاستعمال مرفوضة.

## ما تفعله بنفسك (بياناتك وبطاقتك لا تُرسل لأحد)
1. افتح https://www.oracle.com/cloud/free/ واضغط Start for Free.
2. سجّل ببريدك ودولتك، فعّل رابط البريد، أكمل بياناتك ورقم هاتفك.
3. أدخل بطاقتك في صفحة Oracle نفسها فقط للتحقق. لا ترقِّ الحساب
   (لا تضغط Upgrade) حتى لا يبدأ أي دفع.
4. اختر منطقة قريبة (Home Region لا تتغير لاحقاً)، مثل Frankfurt أو
   Zurich أو Milan إن ظهرت، وأنهِ إنشاء الحساب.
5. من لوحة OCI: Compute > Instances > Create Instance.
   - الاسم: medarena
   - الصورة: Canonical Ubuntu 24.04
   - الشكل: VM.Standard.A1.Flex بسقف 2 OCPU و12GB (ضمن Always Free،
     وسيظهر وسم Always Free؛ إن لم يظهر لا تنشئ).
   - أضف مفتاح SSH العام الذي يجهزه Beans، أو نزّل المفتاح الخاص
     واحفظه عندك ولا ترسله بالمحادثة.
   - أنشئ، وانسخ Public IP.
6. افتح المنفذ: Networking > Virtual Cloud Networks > شبكتك >
   Security Lists > القائمة الافتراضية > Add Ingress Rule:
   Source 0.0.0.0/0، TCP، Destination Port 7350.
7. أعطِ Beans: Public IP فقط. هو ينشر Nakama ويفحصه بلاعبين من
   الخارج ويعيد بناء APK بعنوان الخادم.

إن ظهر Out of host capacity لشكل A1: جرّب Availability Domain آخر
أو وقتاً آخر، ولا تختر شكلاً مدفوعاً.
