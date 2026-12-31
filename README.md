# PhoneAgent AI v5.1

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **⭐ Saqlangan Javoblar (Avto-tozalashdan himoyalangan), 🎭 5 xil SI Javob Uslubi va 🔤 Chat Shrift O'lchami**, **Gapma-gap Tezkor Ovoz (Streaming Sentence TTS), Aqlli Kontekst Siqish (Tezroq TTFT) va Yumshoq Tebranish**, **Har qanday ilovadan matnni belgilab so'rash (`ACTION_PROCESS_TEXT`), 📷 Kameradan 1-bosishda rasmga olib tahlil qilish, Launcher Yorliqlari & Vidjet 2.0**, **Tushunarli Xatolar + 1-Bosishda Yechim, `FileProvider` APK Yangilash**, **Hands-Free Ovozli Suhbat & `☀️ Kunlik Xulosa`**, **1-Bosishli Lokal SLM `.task` Yuklovchi**, **Tezkor Matn Shablonlari, `🔔 Xabarlar` Xulosasi, `💾 Xotiraga saqlash`**, **Tezkor Chat Amallari, Qidiruv va Markdown Eksport**, **Jonli Internet Qidiruv**, **Rasm/PDF/Hujjat biriktirish**, **Biometrik Tasdiq**, **To‘liq Zaxira**, **Ovoz 3.0**, **Ko‘p Suhbatli Chatlar**, **AES-256 Shaxsiy Xotira**, va **Vision Set-of-Mark**.

## Yangi imkoniyatlar (v5.1)

1. **⭐ Saqlangan javoblar (`BookmarkedMessagesSheet` + Room v5 `MIGRATION_4_5`):**
   - Har qanday muhim chat xabarini 1 bosishda `⭐` bilan belgilab qo'yish mumkin — saqlangan xabarlar `StorageHygieneManager` 300-xabarlik avtomatik tozalashidan to'liq himoyalangan.
   - Chat panelidagi **`⭐ Saqlangan`** tugmasi orqali barcha saqlangan javoblarni qidirish, nusxalash, ulashish yoki asl suhbatiga o'tish mumkin.
2. **🎭 5 xil SI javob uslubi (`AssistantTone`):**
   - **⚖️ Oddiy**, **⚡ Juda qisqa**, **🎓 Batafsil**, **💼 Rasmiy**, **💻 Dasturchi** uslublarini chat ichidagi **Tezkor sozlash** oynasidan yoki **Sozlamalar**dan 1 bosishda almashtirish mumkin (`FullBackupCodec` zaxirasida ham saqlanadi).
3. **🔤 Chat shrift o'lchami (`ChatFontScale`):**
   - **Kichik (0.9x)**, **O'rta (1.0x)** va **Katta (1.16x)** o'lchamlari barcha foydalanuvchi va Markdown/kodli SI javoblariga darhol qo'llanadi.

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```