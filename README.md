# PhoneAgent AI v4.6

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **1-Bosishli Aqlli Yordamchilar (Tezkor Matn Shablonlari, Bildirishnomalar Xulosasi `🔔 Xabarlar`, `💾 Xotiraga saqlash` taklifi)**, **Tezkor Chat Amallari (Regenerate, Edit & Resend, Share), Suhbatlardan Qidiruv, Avtomatik Chat Sarlavhasi va Markdown Eksport**, **Jonli Internet Qidiruv**, **Rasm/PDF/Hujjat biriktirish**, **Markdown Chat**, **Biometrik Tasdiq**, **To‘liq Zaxira**, **Ovoz 3.0**, **Ilova Xotirasi Nazorati**, **Ko‘p Suhbatli Chatlar**, **AES-256 Shaxsiy Xotira**, **"👁 Ekranga qara"**, **Cloud AI TTS API**, **Local SLM 2.0**, va **Vision Set-of-Mark**.

## Yangi imkoniyatlar (v4.6)

1. **✨ Tezkor Matn Shablonlari (`QuickTextTemplate` + `QuickTextTemplatesRow`):**
   - Matn yozganingizda yoki nusxalab tashlaganingizda 1 bosishda **🌐 Tarjima**, **✨ Chiroyli yoz**, **📝 Xulosa** va **✅ Tekshir** tugmalari chiqadi (`⚡` menyusida ham mavjud).
2. **🔔 1-Bosishli Bildirishnomalar Xulosasi (`AgentOrchestrator.startNotificationDigest`):**
   - Orqa fonda batareya sarflamasdan, faqat siz **🔔 Xabarlar** chipini bosganingizda `NotificationStore` dagi o'qilmagan xabarlarni yig'ib, muhimlarini ajratadi va qisqa javob variantlarini taklif qiladi.
3. **💾 1-Bosishda Xotiraga Saqlash (`SmartAssistantHelpers.detectMemoryCandidate`):**
   - O'zingiz haqingizda muhim fakt (ism, kasb, kontakt, odat yoki `"Eslab qol: ..."`) yozsangiz, chat ostida **💾 Xotiraga saqlash?** taklifi chiqadi — 1 bosishda AES-256 shifrlangan xotiraga saqlanadi (parol/OTP/karta ma'lumotlarini hech qachon taklif qilmaydi).

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```