# PhoneAgent AI v4.8

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **Tushunarli Xatolar + 1-Bosishda Yechim, `FileProvider` Orqali Ilova Ichida APK Yangilash, Avtomatik Updates Kesh Gigiyenasi**, **Hands-Free Ovozli Suhbat Oynasi, `☀️ Kunlik Xulosa`**, **1-Bosishli Lokal SLM `.task` Yuklovchi**, **Tezkor Matn Shablonlari, `🔔 Xabarlar` Bildirishnomalar Xulosasi, `💾 Xotiraga saqlash`**, **Tezkor Chat Amallari, Suhbatlardan Qidiruv va Markdown Eksport**, **Jonli Internet Qidiruv**, **Rasm/PDF/Hujjat biriktirish**, **Biometrik Tasdiq**, **To‘liq Zaxira**, **Ovoz 3.0**, **Ko‘p Suhbatli Chatlar**, **AES-256 Shaxsiy Xotira**, **"👁 Ekranga qara"**, va **Vision Set-of-Mark**.

## Yangi imkoniyatlar (v4.8)

1. **💡 Tushunarli xato xabarlari + 1-bosishda yechim (`ErrorRecoveryHelper` + `ChatMessageBubble`):**
   - Texnik xato kodlari (`401`, `429`, `timeout`, `Accessibility`, `MediaPipe`) o'rniga aniq o'zbekcha tushuntirish va bevosita xato xabari ostida 1 bosishli yechim tugmalari (**🔄 Zaxira provayderga o'tish**, **⚙️ API sozlamalari**, **🛡 Ruxsatni yoqish**, **🔁 Qayta urinish**).
2. **📦 Ilova ichida APK yangilash (`InAppApkInstaller` + `FileProvider`):**
   - GitHub Releases'dan `.apk` faylini jonli progress bilan yuklab to'g'ridan-to'g'ri tizim o'rnatuvchisini ochish hamda **Sozlamalar → Tizim → APK'dan o'rnatish** orqali telefonga yuklangan APK'ni 1 bosishda o'rnatish.
3. **🧹 Yangilanish kesh gigiyenasi (`StorageHygieneManager`):**
   - Yuklangan vaqtinchalik APK fayllari (`cacheDir/updates/`) 24 soatdan so'ng yoki "Keshni tozalash" bosilganda avtomatik o'chiriladi — telefon xotirasi hech qachon to'lib ketmaydi.

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```