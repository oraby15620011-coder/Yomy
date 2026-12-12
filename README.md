# نظم يومك: نسخة Android

التطبيق نفسه (الواجهة كلها) موجود في `web/` وهو نفس نسخة الـ PWA. Capacitor بيلفّه في تطبيق Android،
وفيه Plugin بلغة Kotlin لقراءة بيانات الاستخدام.

## شكل المشروع
| المسار | إيه هو |
|---|---|
| `web/` | نسخة الويب (index.html + الأيقونات + الخلفيات). بتتنسخ من `day-planner/pwa/` |
| `scripts/prepare-web.mjs` | بيجهز `www/`: ينسخ `web/`، يضيف `capacitor.js`، ويشيل `sw.js` (الـ Service Worker مش لازم جوه التطبيق) |
| `capacitor.config.json` | اسم التطبيق `com.nazemyomak.app` وإعدادات الإشعارات |
| `android/app/src/main/java/com/nazemyomak/app/wellbeing/` | الـ Plugin بتاع Kotlin: `NazemWellbeingPlugin.kt` و`UsageReader.kt` |
| `android/app/src/main/AndroidManifest.xml` | الصلاحيات (شرحها تحت) |
| `.github/workflows/android.yml` | بيبني APK وAAB على GitHub مع كل push |
| `PRIVACY.md` | مسودة سياسة الخصوصية |

## الأسهل: تنزّل الـ APK من GitHub
1. افتح تبويب **Actions** في المستودع، واختار آخر تشغيل أخضر لـ «Android build».
2. تحت **Artifacts** نزّل `nazem-yomak-debug-apk` (ملف zip فيه `app-debug.apk`).
3. ابعته للموبايل وثبّته (هيطلب منك تسمح بالتثبيت من مصدر غير معروف).

## البناء على جهازك (Android Studio)
المطلوب: Node 24 أو أحدث، و Android Studio (أحدث نسخة)، و JDK 21 (بيجي مع Android Studio).
```bash
npm ci
npm run sync          # يجهز www/ وينسخها جوه android/
npx cap open android  # يفتح المشروع في Android Studio
```
في Android Studio: استنى الـ Gradle sync يخلص، وصّل الموبايل (USB debugging) ودوس Run.
أو من الترمينال:
```bash
cd android
./gradlew assembleDebug    # الناتج: app/build/outputs/apk/debug/app-debug.apk
./gradlew bundleRelease    # الناتج: app/build/outputs/bundle/release/app-release.aab
```
**كل ما تعدّل في `web/` لازم تعمل `npm run sync` تاني.**

## التوقيع (Release) من غير ما المفاتيح تدخل المستودع
1. اعمل مفتاح مرة واحدة واحفظه في مكان آمن بره المستودع (لو ضاع مش هتقدر تحدّث التطبيق إلا عن طريق Play App Signing):
   ```bash
   keytool -genkeypair -v -keystore nazem-release.jks -alias nazem -keyalg RSA -keysize 4096 -validity 10000
   ```
2. **على جهازك:** اعمل `android/keystore.properties` (متجاهل في git):
   ```
   storeFile=/المسار/الكامل/nazem-release.jks
   storePassword=...
   keyAlias=nazem
   keyPassword=...
   ```
3. **على GitHub:** Settings ← Secrets and variables ← Actions، وضيف:
   - `NAZEM_KEYSTORE_B64` = ناتج `base64 -w0 nazem-release.jks`
   - `NAZEM_KEYSTORE_PASSWORD` و `NAZEM_KEY_ALIAS` و `NAZEM_KEY_PASSWORD`

   من غير الأسرار دي الـ workflow بيطلع AAB **مش موقّع** (مينفعش يترفع على Play).

## رقم النسخة
في `android/app/build.gradle`: `versionCode` (رقم صحيح، لازم يزيد 1 على الأقل مع كل رفع على Play)
و `versionName` (اللي المستخدم بيشوفه، زي 1.0.1). وغيّر cache في `web/sw.js` لنسخة الويب.

## نقل البيانات من الـ PWA للتطبيق
بيانات الـ PWA محفوظة في المتصفح، والتطبيق ليه تخزين منفصل، فمش بتتنقل لوحدها. الطريقة:
1. في الـ PWA: الإعدادات ← النسخة الاحتياطية ← «إنشاء نسخة احتياطية» (ملف JSON).
2. ابعت الملف للموبايل.
3. في التطبيق: أول شاشة ترحيب فيها «عندي نسخة احتياطية من بياناتي»، أو الإعدادات ← النسخة الاحتياطية ← «استعادة نسخة احتياطية».

نفس مفاتيح `yb_` ونفس صيغة الملف، فمفيش أي تحويل. الاسترجاع بيحفظ نسخة من الموجود قبل ما يستبدله.

## الصلاحيات ولزمتها
| الصلاحية | ليه |
|---|---|
| `POST_NOTIFICATIONS` | إشعارات نهاية الفترات والأنشطة. بتتطلب لما تفعّل المنبه بس |
| `SCHEDULE_EXACT_ALARM` | عشان المنبه يرن في ميعاده بالظبط. في Android 14+ مقفولة افتراضيًا والمستخدم بيفتحها من زرار في الإعدادات. لو مقفولة المنبه ممكن يتأخر دقايق |
| `RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK` | من plugin الإشعارات: يرجّع المنبهات بعد إعادة تشغيل الموبايل |
| `VIBRATE` | الاهتزاز |
| `PACKAGE_USAGE_STATS` | قراءة وقت الشاشة. مش بتتطلب بـ popup؛ المستخدم بيفتحها بنفسه من الإعدادات بعد شاشة شرح |
| `INTERNET` | افتراضي في Capacitor (الخطوط من Google Fonts). البيانات مش بتتبعت لأي مكان |

مش مستخدَم: `QUERY_ALL_PACKAGES` (بدالها `<queries>`)، AccessibilityService، Device Admin، VPN، Overlay، Foreground Service.

## قبل الرفع على Google Play
- [ ] اختبار حقيقي على موبايل Android (شوف «اختبارات لازم تتعمل على موبايل» تحت)
- [ ] AAB موقّع، و`targetSdk` = 37 (أعلى من الحد الأدنى المطلوب من Play)
- [ ] حساب Google Play Developer، وتفعيل Play App Signing
- [ ] سياسة الخصوصية منشورة على رابط عام (من `PRIVACY.md`)
- [ ] **Data Safety:** مفيش بيانات بتتجمع أو بتتشارك (كل حاجة على الجهاز). Play بيعتبر البيانات اللي ما بتسيبش الجهاز «مش متجمعة»
- [ ] **نموذج Usage Access:** Play بيسأل عن `PACKAGE_USAGE_STATS`؛ السبب: عرض وقت الشاشة للمستخدم نفسه بس
- [ ] **Exact alarm:** التطبيق منبه/منظم وقت، فده استخدام مسموح، بس بنطلب `SCHEDULE_EXACT_ALARM` (مش `USE_EXACT_ALARM`)
- [ ] الأيقونة 512×512، صورة Feature Graphic مقاس 1024×500، ومن 2 لـ 8 صور شاشة من الموبايل
- [ ] وصف المتجر (قصير ≤ 80 حرف، وطويل) وتصنيف المحتوى (Content rating)
- [ ] الحسابات الشخصية الجديدة لازم تعمل Closed testing مع 12 مختبِر لمدة 14 يوم قبل النشر للكل

## اختبارات لازم تتعمل على موبايل (لسه ما اتعملتش)
1. التثبيت والفتح، والشكل من اليمين للشمال، والكيبورد ما يغطيش الخانات، والـ notch والـ navigation bar.
2. زرار الرجوع: يقفل الشيت، يرجع من الصفحة لـ «النهارده»، ومن «النهارده» يصغّر التطبيق.
3. فعّل المنبه، اقفل التطبيق خالص، واستنى نهاية فترة: لازم الإشعار يوصل. جرّبه والموبايل مقفول الشاشة، وبعد إعادة تشغيل.
4. اقفل «المنبهات الدقيقة» وشوف التأخير.
5. ابدأ جلسة تركيز واقفل التطبيق: لازم إشعار نهاية الجلسة يوصل، ولما تفتح الجلسة تتسجل.
6. افتح إذن الاستخدام وقارن الأرقام بـ Digital Wellbeing.
7. وضع الطيران: التطبيق كله يشتغل (الخط بيرجع لخط النظام).
8. صدّر نسخة احتياطية من الـ PWA واسترجعها في التطبيق.
