# PhoneAgent AI v5.0

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **Gapma-gap Tezkor Ovoz (Streaming Sentence TTS), Aqlli Kontekst Siqish (Tezroq TTFT) va Yumshoq Tebranish (Haptic Feedback)**, **Har qanday ilovadan matnni belgilab so'rash (`ACTION_PROCESS_TEXT`), 📷 Kameradan 1-bosishda rasmga olib tahlil qilish, Launcher Yorliqlari & Vidjet 2.0**, **Tushunarli Xatolar + 1-Bosishda Yechim, `FileProvider` APK Yangilash**, **Hands-Free Ovozli Suhbat & `☀️ Kunlik Xulosa`**, **1-Bosishli Lokal SLM `.task` Yuklovchi**, **Tezkor Matn Shablonlari, `🔔 Xabarlar` Xulosasi, `💾 Xotiraga saqlash`**, **Tezkor Chat Amallari, Qidiruv va Markdown Eksport**, **Jonli Internet Qidiruv**, **Rasm/PDF/Hujjat biriktirish**, **Biometrik Tasdiq**, **To‘liq Zaxira**, **Ovoz 3.0**, **Ko‘p Suhbatli Chatlar**, **AES-256 Shaxsiy Xotira**, va **Vision Set-of-Mark**.

## Yangi imkoniyatlar (v5.0)

1. **⚡ Gapma-gap tezkor ovoz (Streaming Sentence TTS):**
   - SSE oqimli javoblar yozilayotgan paytda to'liq matn tugashini kutmasdan birinchi tugallangan jumladan darhol ovoz chiqarib o'qishni boshlaydi (`StreamingSentenceExtractor` + `VoiceManager` navbati).
   - Android TTS va Cloud AI TTS (Gemini/OpenAI) ikkalasi bilan ishlaydi, Markdown/URL/kod bloklarini tozalaydi va Live rejimda oxirgi jumla tugagach avtomatik tinglashni davom ettiradi.
2. **🧠 Aqlli kontekst siqish (`SmartContextCompressor`):**
   - Uzoq suhbatlarda oxirgi 4 xabarni to'liqroq, oldingi xabarlarni esa ixcham 1 qatorli shaklda umumiy byudjet ichida yuboradi — ortiqcha token sarfini kamaytiradi va birinchi javob tezligini (TTFT) oshiradi.
3. **📳 Yumshoq tebranish (`HapticFeedbackHelper`):**
   - Xabar yuborish, mikrofon/Live rejimni yoqish va xavfsizlik tasdig'ida qo'shimcha ruxsatlarsiz yumshoq sezgir tebranish beradi; Sozlamalar va Tezkor sozlash oynasidan istalgan payt o'chirib-yoqish mumkin.

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```