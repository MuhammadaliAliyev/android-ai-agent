# PhoneAgent AI v5.8

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **✅ Bosiladigan Markdown Vazifalar + "Vazifalarim" Ro‘yxati (`☀️ Kunlik xulosa` bilan sinxron), ↩️ Xabardan Iqtibos ("Quote & Ask") va 📋 Maxfiylikka Mos Aqlli Bufer Taklifi**, **`/` Slash-Buyruqlar Menyu, 🔊 Interaktiv TTS Mini-Pleyer & Ixcham Aqlli Boshqaruv Chizig‘i**, **🎙 Tezkor Ovozli Eslatma ("Voice Note → Xulosa + Vazifalar") va 🔁 Aqlli Oflayn Qayta Urinish Navbati**, **💵 Taxminiy API Narxi ($) & Token Byudjet Ogohlantirishi, 🎭 Har bir Chat uchun Alohida Rol/Persona va 📌 Muhim Chatlarni Yuqoriga Qadash**, **📊 Markdown Jadvallar & Bosiladigan Havolalar, ✨ 0-Tokenli Aqlli Keyingi Harakat Tugmalari va 💾 Har bir Chat uchun Qoralama Avto-Saqlash**, **⚡ 0-ms Tezkor Oflayn Buyruqlar, 🧮 Oflayn Kalkulyator/Birliklar va ⏱ Javob Tezligi Belgisi**, **📊 Har bir Chat uchun Token Statistikasi, 🩺 1-Bosishda Tizim Tekshiruvi va 🚀 Tezkor Boshlash Ustasi**, **⭐ Saqlangan Javoblar, 🎭 5 xil SI Javob Uslubi va 🔤 Shrift O'lchami**, **Gapma-gap Tezkor Ovoz (Streaming Sentence TTS), Aqlli Kontekst Siqish va Yumshoq Tebranish**, **ACTION_PROCESS_TEXT, 📷 Kamera Tahlili, Launcher Yorliqlari & Vidjet 2.0**, **Hands-Free Ovozli Suhbat & `☀️ Kunlik Xulosa`**, **1-Bosishli Lokal SLM `.task` Yuklovchi**, **Jonli Internet Qidiruv**, **Rasm/PDF/Hujjat biriktirish**, **Biometrik Tasdiq**, **To‘liq Zaxira**, **AES-256 Shaxsiy Xotira**, va **Vision Set-of-Mark**.

## Yangi imkoniyatlar (v5.8)

1. **✅ Bosiladigan Vazifalar va "Vazifalarim" Ro‘yxati (`SmartTasksHelper` + `SmartTasksSheetContent`):**
   - SI yoki `🎙 Eslatma` yaratgan `- [ ]` / `- [x]` vazifalarni **to‘g‘ridan-to‘g‘ri chat ichida bosib belgilash** mumkin (Room bazasida saqlanadi).
   - 1 bosishda javobdagi vazifalarni **✅ Vazifalarim** oynasiga (`✅ Vazifa` chipi yoki `/vazifa`) qo‘shish mumkin — ochiq vazifalar **`☀️ Kunlik xulosa`** ichida ham avtomatik eslatiladi.
2. **↩️ Xabardan Iqtibos ("Quote & Ask"):**
   - Istalgan xabar ustidagi `↩️` tugmasini bosib, composer tepasida iqtibos oching va aynan o‘sha qism bo‘yicha aniq savol bering.
3. **📋 Maxfiylikka Mos Aqlli Bufer Taklifi (`smartClipboardEnabled`):**
   - Boshqa ilovadan matn, kod yoki havola nusxalab qaytganingizda (agar Sozlamalar → Maxfiylikda yoqilgan bo‘lsa), pastda 1 bosishli **🌐 Tarjima / 📝 Xulosa / 💡 Tushuntir** taklifi chiqadi (parol, OTP, API kalit va bank kartalari avtomatik filtrlanadi).

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```