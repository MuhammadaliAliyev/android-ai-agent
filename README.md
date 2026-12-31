# PhoneAgent AI v5.6

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **🎙 Tezkor Ovozli Eslatma ("Voice Note → Xulosa + Vazifalar") va 🔁 Aqlli Oflayn Qayta Urinish Navbati (`PendingOfflinePrompt`)**, **💵 Taxminiy API Narxi ($) & Token Byudjet Ogohlantirishi, 🎭 Har bir Chat uchun Alohida Rol/Persona va 📌 Muhim Chatlarni Yuqoriga Qadash**, **📊 Markdown Jadvallar & Bosiladigan Havolalar, ✨ 0-Tokenli Aqlli Keyingi Harakat Tugmalari va 💾 Har bir Chat uchun Qoralama Avto-Saqlash**, **⚡ 0-ms Tezkor Oflayn Buyruqlar, 🧮 Oflayn Kalkulyator/Birliklar va ⏱ Javob Tezligi Belgisi**, **📊 Har bir Chat uchun Token Statistikasi, 🩺 1-Bosishda Tizim Tekshiruvi va 🚀 Tezkor Boshlash Ustasi**, **⭐ Saqlangan Javoblar, 🎭 5 xil SI Javob Uslubi va 🔤 Shrift O'lchami**, **Gapma-gap Tezkor Ovoz (Streaming Sentence TTS), Aqlli Kontekst Siqish va Yumshoq Tebranish**, **ACTION_PROCESS_TEXT, 📷 Kamera Tahlili, Launcher Yorliqlari & Vidjet 2.0**, **Hands-Free Ovozli Suhbat & `☀️ Kunlik Xulosa`**, **1-Bosishli Lokal SLM `.task` Yuklovchi**, **Jonli Internet Qidiruv**, **Rasm/PDF/Hujjat biriktirish**, **Biometrik Tasdiq**, **To‘liq Zaxira**, **AES-256 Shaxsiy Xotira**, va **Vision Set-of-Mark**.

## Yangi imkoniyatlar (v5.6)

1. **🎙 Tezkor Ovozli Eslatma (`🎙 Eslatma` → Xulosa + Vazifalar):**
   - Chat tepasidagi `🎙 Eslatma` chipini 1 marta bosib, o‘ylaringizni yoki uchrashuv qaydlarini gapiring — AI ularni avtomatik ravishda **📝 Qisqa xulosa**, **✅ Vazifalar ro‘yxati** va **💡 Muhim fikrlar** ko‘rinishida Markdown formatida tartiblab beradi (Streaming javob + Gapma-gap TTS bilan).
2. **🔁 Aqlli Qayta Urinish va Oflayn Navbat (`PendingOfflinePrompt`):**
   - Internet uzilib qolsa yoki tarmoq xatoligi yuz bersa, yozgan so‘rovingiz yo‘qolib ketmaydi — avtomatik ravishda doimiy oflayn navbatga saqlanadi (`offline_prompt_queue`, maks. 15 ta, chat o‘chirilganda avtomatik tozalanadi).
   - `ConnectivityManager` orqali aloqa qaytishi bilan chat pastida **🌐 Aloqa qaytdi • Oflayn navbat** banneri chiqadi va 1 bosishda (`Yuborish`) qayta yuborishingiz mumkin.
3. **🧹 Yakuniy Barqarorlik Auditi va 130+ Unit Test:**
   - Barcha yangi modullar (`VoiceNoteAndQueueHelper`, `SettingsRepository` oflayn navbati, `AgentOrchestrator` tarmoq xatosini navbatga olish va ovozli eslatma oqimi) to‘liq unit-testlar bilan qoplandi.

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```