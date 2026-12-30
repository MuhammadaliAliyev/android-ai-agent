# PhoneAgent AI v4.4

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **Jonli Internet Qidiruv (Gemini Google Search Grounding + Built-in Web Tools)**, **Rasm/PDF/Hujjat biriktirish**, **"Share to PhoneAgent"**, **Markdown Chat**, **Biometrik Tasdiq**, **To‘liq Zaxira**, **GitHub Releases Update Checker**, **Ovoz 3.0**, **Ilova Xotirasi Nazorati**, **4-Bo‘limli Sozlamalar**, **Deep Automation 2.0**, **Ko‘p Suhbatli Chatlar**, **AES-256 Shaxsiy Xotira**, **"👁 Ekranga qara"**, **SSE Streaming Chat**, **Multi-API Auto-Fallback**, **Cloud AI TTS API**, **Local SLM 2.0**, **Vision Set-of-Mark**, va **Gemini Live Voice**.

## Yangi imkoniyatlar (v4.4)

1. **🌐 Gemini Google Search Grounding (`CloudApiProvider`):**
   - Streaming chatda `google_search` vositasi yoqilgan bo‘lsa, Gemini ob-havo, yangiliklar va so‘nggi faktlarni real vaqtda qidirib, javob ostida **🌐 Manbalar** ro‘yxatini chiqaradi (eski modellar qo‘llamasa avtomatik oddiy oqimga o‘tadi).
2. **🔎 Ichki Jonli Veb Vositalari (`LiveWebTools` + `AgentOrchestrator`):**
   - `web_search` (API kalitsiz DuckDuckGo + Wikipedia qidiruv), `fetch_webpage` (SSRF himoyali veb-sahifa o‘quvchi va xulosalovchi, PII niqoblash bilan) hamda `exchange_rate` (jonli valyuta kurslari, masalan `USD → UZS`).
3. **🎛 Tezkor Boshqaruv:**
   - Sozlamalar (**🤖 AI & API**) va Chat’dagi **Tezkor sozlash** oynasida **Jonli Internet Qidiruv** tugmasi.

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```