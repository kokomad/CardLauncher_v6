# إنشاء APK لمشروع Royal Cards

## عبر GitHub (بدون تثبيت Android Studio)
1. ارفع محتويات هذا المشروع إلى مستودع GitHub جديد.
2. افتح تبويب **Actions** في المستودع.
3. انتظر اكتمال مهمة **Build Android APK** (أو شغّلها من Run workflow).
4. افتح نتيجة التشغيل الناجحة، ثم نزّل ملف **Royal-Cards-debug-apk** من قسم Artifacts.
5. فك ضغط الملف لتحصل على `app-debug.apk` وثبّته على هاتف Android.

## عبر Android Studio
افتح مجلد المشروع `CardLauncher` ثم نفّذ:
`Build > Build Bundle(s) / APK(s) > Build APK(s)`

المسار الناتج:
`app/build/outputs/apk/debug/app-debug.apk`

ملاحظة: هذه نسخة Debug للتجربة والتثبيت اليدوي، وليست نسخة Release موقعة للنشر على Google Play.
