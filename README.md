# PhoneAgent AI v4.7

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **Hands-Free Ovozli Suhbat Oynasi, `☀️ Kunlik Xulosa` (30 soniyalik brifing), 1-Bosishli Lokal SLM `.task` Yuklovchi & Format Tekshiruvi**, **Tezkor Matn Shablonlari, `🔔 Xabarlar` Bildirishnomalar Xulosasi, `💾 Xotiraga saqlash`**, **Tezkor Chat Amallari, Suhbatlardan Qidiruv va Markdown Eksport**, **Jonli Internet Qidiruv**, **Rasm/PDF/Hujjat biriktirish**, **Biometrik Tasdiq**, **To‘liq Zaxira**, **Ovoz 3.0**, **Ko‘p Suhbatli Chatlar**, **AES-256 Shaxsiy Xotira**, **"👁 Ekranga qara"**, va **Vision Set-of-Mark**.

## Yangi imkoniyatlar (v4.7)

1. **🎙 Hands-Free Ovozli Suhbat Oynasi (`HandsFreeVoiceOverlay`):**
   - Mashinada yoki qo'lingiz band paytda katta tugmali to'liq ekranli ovozli rejim: jonli ovoz to'lqini, katta shriftli matn, 1 bosishda **Bo'lib gapirish**, **☀️ Xulosa**, **Chatga qaytish** va **Tugatish** (barcha Cloud/Local modellar hamda STT/TTS bilan ishlaydi).
2. **☀️ 1-Bosishli Kunlik Xulosa (`AgentOrchestrator.startDailyBriefing`):**
   - Chat panelidagi **`☀️ Kunlik xulosa`** tugmasi orqali bugungi sana, real vaqtdagi `USD → UZS` valyuta kursi, o'qilmagan muhim bildirishnomalar va shaxsiy xotira asosida 30 soniyalik ovozli/matnli brifing tayyorlaydi.
3. **🧠 Lokal SLM 1-Bosishli Katalog va Format Himoyasi (`LocalModelCatalog` + `LocalModelDownloadManager` + `LocalSlmProvider`):**
   - Loginsiz, 1 bosishda yuklanadigan tayyor **Qwen 2.5 0.5B (`547 MB`)** va **Qwen 2.5 1.5B (`1.6 GB`)** `.task` modellari qo'shildi.
   - Hugging Face `/blob/main/` havolalari avtomatik `/resolve/main/` ga o'giriladi; HTML sahifa, `.litertlm`, `.tflite`, `.gguf` yoki yarim yuklangan fayllar oldindan aniqlanib, aniq o'zbekcha tushuntirish chiqariladi.

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```