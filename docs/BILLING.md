# Premium و Google Play Billing: البنية المطلوبة

> الحالة: **صفحة Premium موجودة في الواجهة، والدفع الحقيقي مش متنفّذ.** مفيش plugin دفع، ومفيش منتجات في Play Console،
> فمفيش أي حاجة تتشترى أو تتفتح. الملف ده هو العقد اللي الـ plugin لازم يلتزم بيه لما يتعمل.

## ليه مش متنفّذ دلوقتي
- Google Play Billing ما ينفعش يتجرب غير بتطبيق متسجّل في Play Console، ومنتجات متعرّفة، ورفعة على مسار اختبار (Internal testing)، وحسابات License testers.
- لو اتكتب الكود من غير اختبار حقيقي، ممكن ناس تدفع وما يتفعّلش عندها حاجة.

## المنتجات المقترحة (في Play Console)
| المعرّف | النوع | الخطط |
|---|---|---|
| `nazem_premium` | Subscription | Base plan `monthly` (P1M)، Base plan `yearly` (P1Y). ممكن عرض تجربة مجانية 7 أيام على السنوي |
| `nazem_premium_lifetime` | One-time product (non-consumable) | دفعة واحدة |

## العقد بين الواجهة والـ plugin (اسم الـ plugin: `NazemBilling`)
الواجهة (`src/app.html`، قسم Premium) بتتعامل مع الـ plugin بس لو `Capacitor.isPluginAvailable('NazemBilling')` بترجع true.

| الدالة | بترجع |
|---|---|
| `isReady()` | `{ ready: boolean }`، الاتصال بـ BillingClient نجح |
| `getProducts()` | `{ products: [{ id, plan: 'monthly'\|'yearly'\|'lifetime', price, offerToken?, trial?, save? }] }`. السعر `price` هو `formattedPrice` من Play زي ما هو |
| `getEntitlement()` | `{ active, state, plan, product, autoRenew?, expiresAt? }` |
| `purchase({ id, plan, offerToken })` | `{ result: 'ok'\|'canceled'\|'pending'\|'owned', entitlement? }` |
| `restore()` | نفس شكل `getEntitlement()` بعد `queryPurchasesAsync` |
| `openManage({ id })` | يفتح `https://play.google.com/store/account/subscriptions?sku=<id>&package=com.nazemyomak.app` |
| حدث `entitlementChanged` | نفس شكل `getEntitlement()` |

`state` واحدة من: `none`، `active`، `canceled` (التجديد اتلغى والمدة لسه شغالة)، `grace`، `hold`، `paused`، `pending`.
الأخطاء ترجع `reject` بـ `code` من: `BILLING_UNAVAILABLE`، `SERVICE_UNAVAILABLE`، `NETWORK_ERROR`، `SERVICE_DISCONNECTED`، `ITEM_UNAVAILABLE`، `DEVELOPER_ERROR`، `ERROR`
(نفس أسماء `BillingResponseCode`). والواجهة عندها رسالة عربي لكل واحد.

## تنفيذ الـ plugin (Kotlin) لما يتعمل
1. الاعتمادية: `com.android.billingclient:billing-ktx` (أحدث إصدار مدعوم وقت التنفيذ).
2. `BillingClient` مع `enablePendingPurchases(PendingPurchasesParams...)` و`enableAutoServiceReconnection()`.
3. `queryProductDetailsAsync` للمنتجين. الأسعار والعروض تتعرض زي ما Play بيرجّعها.
4. `launchBillingFlow` بالـ `offerToken` بتاع الخطة.
5. **لازم `acknowledgePurchase`** لكل شراء حالته `PURCHASED` خلال 3 أيام، وإلا Google بيرجّع الفلوس ويلغي الشراء.
6. `PENDING` → `state: 'pending'` ومن غير تفعيل لحد ما يبقى `PURCHASED`.
7. مع كل فتح للتطبيق (`onResume`) نادي `queryPurchasesAsync` لـ SUBS و INAPP وابعت `entitlementChanged`.
8. **ما تحفظش** `purchaseToken` ولا أي بيانات دفع في التخزين المحلي. الواجهة بتحفظ الحالة بس (`yb_prem`: active/state/plan/product/checkedAt)، والمفتاح ده مش بيتصدّر في النسخة الاحتياطية، ومش بيتقري في المتصفح.

## حدود النسخة من غير سيرفر
- من غير سيرفر، التطبيق بيعرف بس الاشتراكات اللي `queryPurchasesAsync` بترجعها. ده بيغطي الاشتراك الشغال وفترة السماح (`grace`) على إنها `active`.
- مش هيقدر يميّز بدقة حالة `hold` و`paused`، ولا يعرف ميعاد الانتهاء.
- التحقق الكامل ومنع التلاعب على الأجهزة اللي عليها root محتاجين سيرفر صغير بيستقبل Real-time developer notifications (Pub/Sub) ويتحقق من الشراء بـ Google Play Developer API. ده اختياري، وليه تكلفة وصيانة.
- الكاش المحلي بيتصدق بيه 3 أيام بس من غير نت، وبعدها لازم يتأكد من Play تاني.

## خطوات الإطلاق
1. حساب Play Console + Merchant account (Payments profile) مربوط بحساب بنكي.
2. إنشاء المنتجات فوق، وتسعيرها لكل بلد.
3. تنفيذ الـ plugin + `registerPlugin(NazemBillingPlugin.class)` في `MainActivity`.
4. رفع AAB على Internal testing، وإضافة License testers، وتجربة: شراء، إلغاء، دفع معلّق، فشل الدفع، استرجاع، تجديد، Grace، Account hold، استرداد.
5. تحديث Data Safety وسياسة الخصوصية (سجل المشتريات بيتعامل معاه Google Play).
6. بعدها بس تتبني أول ميزة Premium وتتقفل بـ `isPremium()`.
