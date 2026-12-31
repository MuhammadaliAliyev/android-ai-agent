# PhoneAgent AI v5.7

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **`/` Slash-Buyruqlar Menyu, 🔊 Interaktiv TTS Mini-Pleyer (1-bosishda tezlik va to‘xtatish) & Ixcham Aqlli Boshqaruv Chizig‘i**, **🎙 Tezkor Ovozli Eslatma ("Voice Note → Xulosa + Vazifalar") va 🔁 Aqlli Oflayn Qayta Urinish Navbati**, **💵 Taxminiy API Narxi ($) & Token Byudjet Ogohlantirishi, 🎭 Har bir Chat uchun Alohida Rol/Persona va 📌 Muhim Chatlarni Yuqoriga Qadash**, **📊 Markdown Jadvallar & Bosiladigan Havolalar, ✨ 0-Tokenli Aqlli Keyingi Harakat Tugmalari va 💾 Har bir Chat uchun Qoralama Avto-Saqlash**, **⚡ 0-ms Tezkor Oflayn Buyruqlar, 🧮 Oflayn Kalkulyator/Birliklar va ⏱ Javob Tezligi Belgisi**, **📊 Har bir Chat uchun Token Statistikasi, 🩺 1-Bosishda Tizim Tekshiruvi va 🚀 Tezkor Boshlash Ustasi**, **⭐ Saqlangan Javoblar, 🎭 5 xil SI Javob Uslubi va 🔤 Shrift O'lchami**, **Gapma-gap Tezkor Ovoz (Streaming Sentence TTS), Aqlli Kontekst Siqish va Yumshoq Tebranish**, **ACTION_PROCESS_TEXT, 📷 Kamera Tahlili, Launcher Yorliqlari & Vidjet 2.0**, **Hands-Free Ovozli Suhbat & `☀️ Kunlik Xulosa`**, **1-Bosishli Lokal SLM `.task` Yuklovchi**, **Jonli Internet Qidiruv**, **Rasm/PDF/Hujjat biriktirish**, **Biometrik Tasdiq**, **To‘liq Zaxira**, **AES-256 Shaxsiy Xotira**, va **Vision Set-of-Mark**.

## Yangi imkoniyatlar (v5.7)

1. **`/` Slash-Buyruqlar Menyu (`SlashCommandCatalog`):**
   - Yozish maydoniga `/` kiritilishi bilan klaviatura tepasida tezkor menyu chiqadi: `/eslatma`, `/kunlik`, `/xabarlar`, `/ekran`, `/tarjima`, `/xulosa`, `/kod`, `/hisob`, `/tozala` (inglizcha taxalluslar ham ishlaydi).
   - Parametrli buyruqlarni to‘g‘ridan-to‘g‘ri yuborish mumkin (masalan, `/tarjima Good morning` yoki `/hisob 15% of 240000`).
2. **🔊 Interaktiv TTS Mini-Pleyer Paneli:**
   - SI javobni ovozda o‘qiyotganda composer tepasida ixcham boshqaruv paneli chiqadi: 1 bosishda tezlikni almashtirish (`1.0x → 1.25x → 1.5x → 0.85x`) va `⏹ To‘xtatish` tugmasi.
3. **🧹 Ixcham Aqlli Boshqaruv Chizig‘i (Compact Smart Strip):**
   - `Local / Cloud / Hybrid` alohida 3 ta keng tugma o‘rniga 1 bosishda almashuvchi ixcham `ai_mode_chip` ga birlashtirilib, `🎙 Eslatma`, `☀️ Kunlik`, `🔔 Xabarlar` kabi eng ko‘p ishlatiladigan amallar darhol ko‘rinadigan holatga keltirildi.

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```