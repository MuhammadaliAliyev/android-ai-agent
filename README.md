# PhoneAgent AI v4.3

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **Rasm/PDF/Hujjat biriktirish**, **"Share to PhoneAgent" (`ACTION_SEND`)**, **Markdown Chat (Copyable Code Blocks)**, **Biometrik Tasdiq**, **To‘liq Zaxira**, **GitHub Releases Update Checker**, **Ovoz 3.0**, **Ilova Xotirasi Nazorati**, **4-Bo‘limli Sozlamalar**, **Deep Automation 2.0**, **Ko‘p Suhbatli Chatlar**, **AES-256 Shaxsiy Xotira**, **"👁 Ekranga qara"**, **SSE Streaming Chat**, **Multi-API Auto-Fallback**, **Cloud AI TTS API**, **Local SLM 2.0**, **Vision Set-of-Mark**, va **Gemini Live Voice**.

## Yangi imkoniyatlar (v4.3)

1. **📎 Rasm, PDF va Hujjat Biriktirish (`AttachmentProcessor`):**
   - Chatdan to‘g‘ridan-to‘g‘ri rasm, PDF (Android native `PdfRenderer` — qo‘shimcha kutubxonasiz, APK hajmi o‘smaydi) va matn/JSON/CSV/Markdown fayllarni yuborib tahlil va tarjima qildirish.
   - Matn hujjatlarda parol, karta va OTP kodlar avtomatik niqoblanadi.
2. **↗️ "PhoneAgent’ga ulashish" (`ACTION_SEND`):**
   - Telegram, Chrome yoki galereyadagi istalgan matn, havola, rasm yoki PDF faylni *Ulashish → PhoneAgent AI* orqali 1 bosishda tahlil qildirish.
3. **✨ Chiroyli Markdown Chat (`MarkdownChatText`):**
   - Sarlavhalar, ro‘yxatlar, **qalin**, *kursiv*, `inline kod` va 1-bosishda **Nusxalash (Copy)** tugmali qorong‘i kod bloklari.

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```