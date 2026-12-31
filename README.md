# PhoneAgent AI v5.2

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **📊 Har bir Chat uchun Token va Sarf Statistikasi, 🩺 1-Bosishda Tizim Tekshiruvi va 🚀 1 Daqiqalik Tezkor Boshlash Ustasi**, **⭐ Saqlangan Javoblar (Avto-tozalashdan himoyalangan), 🎭 5 xil SI Javob Uslubi va 🔤 Chat Shrift O'lchami**, **Gapma-gap Tezkor Ovoz (Streaming Sentence TTS), Aqlli Kontekst Siqish (Tezroq TTFT) va Yumshoq Tebranish**, **Har qanday ilovadan matnni belgilab so'rash (`ACTION_PROCESS_TEXT`), 📷 Kameradan 1-bosishda rasmga olib tahlil qilish, Launcher Yorliqlari & Vidjet 2.0**, **Tushunarli Xatolar + 1-Bosishda Yechim, `FileProvider` APK Yangilash**, **Hands-Free Ovozli Suhbat & `☀️ Kunlik Xulosa`**, **1-Bosishli Lokal SLM `.task` Yuklovchi**, **Tezkor Matn Shablonlari, `🔔 Xabarlar` Xulosasi, `💾 Xotiraga saqlash`**, **Tezkor Chat Amallari, Qidiruv va Markdown Eksport**, **Jonli Internet Qidiruv**, **Rasm/PDF/Hujjat biriktirish**, **Biometrik Tasdiq**, **To‘liq Zaxira**, **Ovoz 3.0**, **Ko‘p Suhbatli Chatlar**, **AES-256 Shaxsiy Xotira**, va **Vision Set-of-Mark**.

## Yangi imkoniyatlar (v5.2)

1. **📊 Har bir chat uchun token va foydalanish statistikasi (`threadUsageStats`):**
   - Umumiy statistikadan tashqari har bir suhbat (thread) bo'yicha so'rovlar soni, kirish/chiqish/jami tokenlar, Vision va Cloud TTS chaqiruvlari hamda zaxira qutqaruvlar alohida hisoblanadi (`SettingsRepository` + SSE streaming token taxminlash zaxirasi).
   - Chat panelidagi **`📊 Sarf / tok`** tugmasi, **Suhbatlar ro'yxati (`ThreadsAndMemorySheet`)** va **Sozlamalar → Xotira** bo'limidan har bir chat sarfini ko'rish va 1 bosishda 0 ga tushirish mumkin (o'chirilgan suhbatlar statistikasi avtomatik tozalanadi).
2. **🩺 1-bosishda Tizim tekshiruvi (`SystemHealthChecker`):**
   - **Sozlash** bo'limida AI dvigateli, Accessibility, Mikrofon, Suzuvchi tugma, Bildirishnomalar va Kesh gigiyenasini foizli baho (`0–100%`) va 1-bosishli tuzatish tugmalari bilan tekshiradi.
3. **🚀 1 daqiqalik Tezkor Boshlash Ustasi (`QuickSetupWizardDialog`):**
   - Yangi foydalanuvchilar uchun 3 qadamli (Til va uslub → API kalit / Lokal rejim → Tayyor) qulay boshlang'ich usta (mavjud sozlangan ilovalarni bezovta qilmaydi, istalgan payt **Sozlash → 🚀 Usta** orqali qayta ochish mumkin).

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```