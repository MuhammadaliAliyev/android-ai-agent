# PhoneAgent AI v4.2

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **Production Edition**: **Biometrik Tasdiq**, **To‘liq Zaxira (Backup & Restore)**, **Ilova ichidan GitHub Releases Yangilanish Tekshiruvi**, **Ovoz 3.0**, **Ilova Xotirasi Nazorati (Auto-Clean)**, **4-Bo‘limli Sozlamalar**, **Deep Automation 2.0**, **Ko‘p Suhbatli Chatlar**, **AES-256 Shaxsiy Xotira**, **"👁 Ekranga qara"**, **SSE Streaming Chat**, **Multi-API Auto-Fallback**, **Cloud AI TTS API**, **Local SLM 2.0**, **Vision Set-of-Mark**, va **Gemini Live Voice**.

## Yangi imkoniyatlar (v4.2)

1. **🔐 Biometrik Tasdiq (`BiometricAuthHelper`):**
   - **🛡 Xavfsizlik** bo‘limidan yoqilganda, muhim amallarni (to‘lov, o‘chirish, yakuniy xabar yuborish) tasdiqlash oldidan tizim barmoq izi, FaceID yoki ekran PIN kodini so‘raydi.
2. **💾 To‘liq Zaxira (`FullBackupCodec`):**
   - **🧹 Xotira** bo‘limidan barcha sozlamalar, shaxsiy xotira va makroslarni bitta JSON faylga eksport qilish va boshqa qurilmada tiklash (API kalitlar xavfsizlik uchun eksport qilinmaydi).
3. **🔄 Ilova ichidan Yangilanish Tekshiruvi (`AppUpdateChecker`):**
   - GitHub Releases API orqali yangi versiya mavjudligini tekshirish va 1 bosishda yuklab olish.

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```