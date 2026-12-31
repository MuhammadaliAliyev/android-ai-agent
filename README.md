# PhoneAgent AI v5.4

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **📊 Markdown Jadvallar & Bosiladigan Havolalar (`MarkdownText` 2.0), ✨ 0-Tokenli Aqlli Keyingi Harakat Tugmalari va 💾 Har bir Chat uchun Qoralama Avto-Saqlash**, **⚡ 0-ms Tezkor Oflayn Buyruqlar (`InstantCommandRouter`), 🧮 Oflayn Kalkulyator/Birliklar va ⏱ Javob Tezligi Belgisi**, **📊 Har bir Chat uchun Token va Sarf Statistikasi, 🩺 1-Bosishda Tizim Tekshiruvi va 🚀 1 Daqiqalik Tezkor Boshlash Ustasi**, **⭐ Saqlangan Javoblar, 🎭 5 xil SI Javob Uslubi va 🔤 Chat Shrift O'lchami**, **Gapma-gap Tezkor Ovoz (Streaming Sentence TTS), Aqlli Kontekst Siqish va Yumshoq Tebranish**, **ACTION_PROCESS_TEXT, 📷 Kamera Tahlili, Launcher Yorliqlari & Vidjet 2.0**, **Hands-Free Ovozli Suhbat & `☀️ Kunlik Xulosa`**, **1-Bosishli Lokal SLM `.task` Yuklovchi**, **Jonli Internet Qidiruv**, **Rasm/PDF/Hujjat biriktirish**, **Biometrik Tasdiq**, **To‘liq Zaxira**, **AES-256 Shaxsiy Xotira**, va **Vision Set-of-Mark**.

## Yangi imkoniyatlar (v5.4)

1. **📊 Markdown Jadvallar va Bosiladigan Havolalar (`MarkdownText` 2.0):**
   - SI javoblaridagi GitHub-uslubidagi jadvallar (`| Ustun | Qiymat |`) gorizontal aylanadigan, sarlavhali va qatorlari ajratilgan chiroyli jadval ko'rinishida chiqadi.
   - `[Nom](https://...)` va `### 🌐 Manbalar` dagi oddiy `https://...` havolalar Compose `LinkAnnotation.Url` orqali 1 bosishda brauzerda ochiladi.
2. **✨ 0-Tokenli Aqlli Keyingi Harakat Tugmalari (`SmartFollowUpGenerator`):**
   - Oxirgi SI javobi ostida uning turiga qarab (kod, jadval, manbali qidiruv, uzun matn yoki oddiy javob) 3 ta kontekstli 1-bosish tugma chiqadi — qo'shimcha API so'rovisiz va qayta yozib o'tirmasdan davom ettirish mumkin.
3. **💾 Har bir Chat uchun Qoralama (Draft) Avto-Saqlash:**
   - Yozib tugatilmagan xabarlar har bir suhbat uchun alohida avtomatik saqlanadi; boshqa chatga o'tganda yoki ilovani qayta ochganda qoralama o'z joyida tiklanadi (yuborilganda yoki chat o'chirilganda avtomatik tozalanadi).

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```