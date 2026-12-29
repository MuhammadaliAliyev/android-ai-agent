# PhoneAgent AI v4.0

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **Deep Automation 2.0 (Plan-and-Verify + To‘g‘ridan-to‘g‘ri Android Asboblari + Parametrli Makroslar)**, **Ko‘p Suhbatli Chatlar (Room v4)**, **AES-256 Shaxsiy Xotira**, **"👁 Ekranga qara" (Screen Q&A)**, **Jonli API Model Picker**, **SSE Streaming Chat**, **Multi-API Auto-Fallback**, **Cloud AI TTS API**, **~12 MB Release APK**, **Local SLM 2.0**, **Vision Set-of-Mark**, va **Gemini Live Voice**.

## Yangi imkoniyatlar (v4.0)

1. **⚡ To‘g‘ridan-to‘g‘ri Android Asboblari (`SystemActionHandler`):**
   - `set_timer` (taymer), `add_calendar_event` (kalendar tadbiri), `open_url` (xavfsiz HTTP/HTTPS havola), `share_text` (ulashish oynasi), `get_clipboard` (PII niqoblangan holda clipboard o‘qish) va `search_contacts` (kontakt qidirish) — 0 skrinshot, 100% aniqlik.
2. **🔁 Plan-and-Verify O‘zini Tekshirish Sikli (`AgentOrchestrator`):**
   - Harakat ekranni o‘zgartirmasa, agentga aniq `SELF-VERIFY WARNING` beriladi — xuddi o‘sha bosishni takrorlamasdan muqobil usul (scroll, boshqa badge/koordinata, BACK yoki to‘g‘ridan-to‘g‘ri tizim vositasi) tanlaydi.
3. **🏷 Parametrli Makroslar (`WorkflowCodec` + `WorkflowsScreen`):**
   - Makros matnida `{ism}`, `{xabar}`, `{soat}` kabi o‘zgaruvchilardan foydalanish mumkin; ishga tushirishda qiymatlarni kiritish oynasi avtomatik ochiladi.

## Avvalgi bosqichlar (v2.1 → v3.9)

- **v3.9:** Room v4 Ko‘p suhbatli chatlar, AES-256 Shaxsiy Xotira, "👁 Ekranga qara" (Screen Q&A).
- **v3.8:** Jonli API Model Picker, SSE Streaming Chat, Multi-API Auto-Fallback, API Token/Usage statistikasi.
- **v3.7:** API orqali Cloud AI TTS model/ovoz tanlash (`CloudTtsProvider`), vazifa tugagach suzuvchi tugmani avtomatik yashirish (`START_NOT_STICKY`).
- **v3.6 / v3.5 / v3.0:** Imzolangan ~12 MB Release APK, Overlay Makroslar, NotificationListener, Tile/Widget/Default Assistant, Local SLM 2.0.

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```