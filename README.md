# PhoneAgent AI v5.5

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **💵 Taxminiy API Narxi ($) & Token Byudjet Ogohlantirishi, 🎭 Har bir Chat uchun Alohida Rol/Persona va 📌 Muhim Chatlarni Yuqoriga Qadash**, **📊 Markdown Jadvallar & Bosiladigan Havolalar, ✨ 0-Tokenli Aqlli Keyingi Harakat Tugmalari va 💾 Har bir Chat uchun Qoralama Avto-Saqlash**, **⚡ 0-ms Tezkor Oflayn Buyruqlar, 🧮 Oflayn Kalkulyator/Birliklar va ⏱ Javob Tezligi Belgisi**, **📊 Har bir Chat uchun Token Statistikasi, 🩺 1-Bosishda Tizim Tekshiruvi va 🚀 Tezkor Boshlash Ustasi**, **⭐ Saqlangan Javoblar, 🎭 5 xil SI Javob Uslubi va 🔤 Shrift O'lchami**, **Gapma-gap Tezkor Ovoz (Streaming Sentence TTS), Aqlli Kontekst Siqish va Yumshoq Tebranish**, **ACTION_PROCESS_TEXT, 📷 Kamera Tahlili, Launcher Yorliqlari & Vidjet 2.0**, **Hands-Free Ovozli Suhbat & `☀️ Kunlik Xulosa`**, **1-Bosishli Lokal SLM `.task` Yuklovchi**, **Jonli Internet Qidiruv**, **Rasm/PDF/Hujjat biriktirish**, **Biometrik Tasdiq**, **To‘liq Zaxira**, **AES-256 Shaxsiy Xotira**, va **Vision Set-of-Mark**.

## Yangi imkoniyatlar (v5.5)

1. **💵 Taxminiy API Narxi (`$`) va Token Byudjet Ogohlantirishi (`UsageCostEstimator`):**
   - Umumiy va har bir chat token sarfi yonida faol model tarifiga qarab taxminiy xarajat (`~$0.0014`, Lokal rejimda `$0.00`) ko'rinadi.
   - **Sozlamalar → Xotira** bo'limidan token byudjet limitini (`O'chiq`, `100K`, `500K`, `1M`, `5M`) tanlash mumkin — 80% ga yetganda yoki oshganda chat tepasida yumshoq ogohlantirish chiqadi (`FullBackupCodec` zaxirasida ham saqlanadi).
2. **🎭 Har bir Chat uchun Alohida Rol / Persona (`ChatThread.customPersona`):**
   - Har bir suhbatga alohida rol biriktirish mumkin (**🇬🇧 Ingliz tili ustozi**, **💻 Senior Dasturchi**, **✍️ Tarjimon/Muharrir**, **📊 Biznes tahlilchi** yoki o'zingiz yozgan maxsus yo'riqnoma) — `AgentOrchestrator` faol chatning rolini avtomatik qo'llaydi.
3. **📌 Muhim Chatlarni Yuqoriga Qadash (`ChatThread.isPinned`):**
   - Suhbatlar ro'yxatida `📌` tugmasi bilan muhim chatlarni doim yuqorida ushlab turish mumkin.

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```