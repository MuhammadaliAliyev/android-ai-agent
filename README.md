# PhoneAgent AI v6.0

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **🔒 Biometrik Ilova Qulfi (App Lock), 💾 To‘liq Zaxira 2.0 (Vazifalar + Barcha Sozlamalar) va 150+ Unit-Testli Yakuniy Audit**, **🖼 Ko‘p Fayl Biriktirish (3 tagacha rasm/PDF/hujjat), 💻 Kod & Jadval CSV Nusxalash 2.0 va ⚡ 0-ms Aqlli Javob Keshi**, **✅ Bosiladigan Markdown Vazifalar + "Vazifalarim" Ro‘yxati (`☀️ Kunlik xulosa` bilan sinxron), ↩️ Xabardan Iqtibos ("Quote & Ask") va 📋 Maxfiylikka Mos Aqlli Bufer Taklifi**, **`/` Slash-Buyruqlar Menyu, 🔊 Interaktiv TTS Mini-Pleyer & Ixcham Aqlli Boshqaruv Chizig‘i**, **🎙 Tezkor Ovozli Eslatma ("Voice Note → Xulosa + Vazifalar") va 🔁 Aqlli Oflayn Qayta Urinish Navbati**, **💵 Taxminiy API Narxi ($) & Token Byudjet Ogohlantirishi, 🎭 Har bir Chat uchun Alohida Rol/Persona va 📌 Muhim Chatlarni Yuqoriga Qadash**, **📊 Markdown Jadvallar & Bosiladigan Havolalar, ✨ 0-Tokenli Aqlli Keyingi Harakat Tugmalari va 💾 Har bir Chat uchun Qoralama Avto-Saqlash**, **⚡ 0-ms Tezkor Oflayn Buyruqlar, 🧮 Oflayn Kalkulyator/Birliklar va ⏱ Javob Tezligi Belgisi**, **📊 Har bir Chat uchun Token Statistikasi, 🩺 1-Bosishda Tizim Tekshiruvi va 🚀 Tezkor Boshlash Ustasi**, **⭐ Saqlangan Javoblar, 🎭 5 xil SI Javob Uslubi va 🔤 Shrift O'lchami**, **Gapma-gap Tezkor Ovoz (Streaming Sentence TTS), Aqlli Kontekst Siqish va Yumshoq Tebranish**, **ACTION_PROCESS_TEXT, 📷 Kamera Tahlili, Launcher Yorliqlari & Vidjet 2.0**, **Hands-Free Ovozli Suhbat & `☀️ Kunlik Xulosa`**, **1-Bosishli Lokal SLM `.task` Yuklovchi**, **Jonli Internet Qidiruv**, **Biometrik Tasdiq**, **AES-256 Shaxsiy Xotira**, va **Vision Set-of-Mark**.

## Yangi imkoniyatlar (v6.0)

1. **🔒 Biometrik Ilova Qulfi (App Lock — `AppLockGateOverlay` + `AppLockPolicy`):**
   - **Sozlamalar → Maxfiylik** bo‘limidan **🔒 Biometrik ilova qulfi**ni yoqing — ilova ochilganda va fonda 15 soniyadan ortiq qolib qaytganda barmoq izi / FaceID / PIN so‘raladi.
   - Shaxsiy chatlar, vazifalar va AES-256 shaxsiy xotira to‘liq himoyalanadi (qo‘shimcha kutubxonalarsiz, native `BiometricPrompt` asosida; qurilmada ekran qulfi bo‘lmasa foydalanuvchini bloklab qo‘ymaydi).
2. **💾 To‘liq Zaxira 2.0 (`FullBackupCodec` schema v2):**
   - Endi eksport/import JSON zaxirasi **✅ Vazifalarim (`smartTasks`)** hamda barcha yangi sozlamalarni (`appLockEnabled`, `smartClipboardEnabled`, `responseCacheEnabled`, `tokenBudgetLimit`, uslub, shrift) to‘liq o‘z ichiga oladi (eski v1 zaxira fayllari bilan 100% mos, API kalitlari hech qachon zaxiraga yozilmaydi).
3. **🛡️ Yakuniy Audit va 150+ Unit-Test:**
   - Barcha modullar (36 ta test to‘plami, 153 ta unit + Compose UI testi), `lintDebug` va ~12 MB R8 Release APK barqarorligi to‘liq tasdiqlandi.

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```