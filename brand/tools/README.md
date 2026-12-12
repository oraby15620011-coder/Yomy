# أدوات توليد أصول الهوية
سكربتات Playwright (اتشغلت جوه بيئة Claude؛ المسارات فيها مكتوبة كاملة، عدّلها لو هتشغلها عندك):
- `render.js`: من `brand/icon-master.svg` بيطلع أيقونة المتجر 512، وأيقونات الـ PWA، وأيقونات mipmap القديمة، و`icon-preview.png`.
- `shots.js`: بيصوّر ٨ شاشات من التطبيق الحقيقي (نسخة الويب نفسها) ببيانات تجريبية واضحة، مقاس 1080×2160، في `brand/store-raw/`.
- `frame.js`: بيحط عنوان عربي فوق كل صورة، ويعمل الـ Feature Graphic، في `fastlane/metadata/android/ar/images/`.
