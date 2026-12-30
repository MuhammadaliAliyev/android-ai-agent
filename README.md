# PhoneAgent AI v4.5

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **Tezkor Chat Amallari (Regenerate, Edit & Resend, Share), Suhbatlardan Qidiruv, Avtomatik Chat Sarlavhasi va Markdown Eksport**, **Jonli Internet Qidiruv (Gemini Google Search Grounding + Built-in Web Tools)**, **Rasm/PDF/Hujjat biriktirish**, **"Share to PhoneAgent"**, **Markdown Chat**, **Biometrik Tasdiq**, **To‘liq Zaxira**, **GitHub Releases Update Checker**, **Ovoz 3.0**, **Ilova Xotirasi Nazorati**, **4-Bo‘limli Sozlamalar**, **Deep Automation 2.0**, **Ko‘p Suhbatli Chatlar**, **AES-256 Shaxsiy Xotira**, **"👁 Ekranga qara"**, **SSE Streaming Chat**, **Multi-API Auto-Fallback**, **Cloud AI TTS API**, **Local SLM 2.0**, **Vision Set-of-Mark**, va **Gemini Live Voice**.

## Yangi imkoniyatlar (v4.5)

1. **⚡ Xabar ustida tezkor amallar (`ChatMessageBubble` + `AgentOrchestrator`):**
   - SI javoblarida 1 bosishda **Nusxalash**, **Ovozda o'qitish**, **Ulashish (Share)** va **Qayta javob olish (Regenerate)**.
   - Foydalanuvchi xabarlarida **Tahrirlab qayta yuborish (Edit & Resend)** dialogi.
   - Tozalash (`clearConversation`) endi faqat faol suhbatni tozalaydi, boshqa suhbatlarga tegmaydi.
2. **🔍 Barcha suhbatlardan tezkor qidiruv (`ChatSearchSheetContent` + `ChatUtilities`):**
   - Kalit so'z bilan barcha chatlar va xabarlar orasidan kontekstli parcha (snippet) bilan bir zumda topish va o'sha suhbatga o'tish.
3. **✨ Avtomatik chat sarlavhasi va qo'lda nomlash (`SettingsRepository` + `ThreadsAndMemorySheet`):**
   - Yangi suhbatlarga salomlashish va ortiqcha belgilarsiz tushunarli qisqa nom avtomatik qo'yiladi; suhbatlar ro'yxatidan istalgan payt nomini o'zgartirish mumkin.
4. **📤 Suhbatni Markdown eksport qilish (`ChatUtilities.exportConversationAsMarkdown`):**
   - Faol chatni 1 bosishda toza Markdown ko'rinishida nusxalash yoki Telegram/Notes'ga ulashish.

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```