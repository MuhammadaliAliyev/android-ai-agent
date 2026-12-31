# PhoneAgent AI v4.9

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **Har qanday ilovadan matnni belgilab so'rash (`ACTION_PROCESS_TEXT`), 📷 Kameradan 1-bosishda rasmga olib tahlil qilish, Launcher Yorliqlari & Vidjet 2.0**, **Tushunarli Xatolar + 1-Bosishda Yechim, `FileProvider` APK Yangilash**, **Hands-Free Ovozli Suhbat & `☀️ Kunlik Xulosa`**, **1-Bosishli Lokal SLM `.task` Yuklovchi**, **Tezkor Matn Shablonlari, `🔔 Xabarlar` Xulosasi, `💾 Xotiraga saqlash`**, **Tezkor Chat Amallari, Qidiruv va Markdown Eksport**, **Jonli Internet Qidiruv**, **Rasm/PDF/Hujjat biriktirish**, **Biometrik Tasdiq**, **To‘liq Zaxira**, **Ovoz 3.0**, **Ko‘p Suhbatli Chatlar**, **AES-256 Shaxsiy Xotira**, va **Vision Set-of-Mark**.

## Yangi imkoniyatlar (v4.9)

1. **✦ Matnni belgilab 1 bosishda so'rash (`ACTION_PROCESS_TEXT`):**
   - Telegram, Chrome, PDF yoki boshqa istalgan ilovada matnni belgilaganingizda *Nusxalash / Ulashish* yonida **`✦ PhoneAgent AI`** chiqadi — 1 bosishda chatga tushadi va darhol **🌐 Tarjima / ✨ Chiroyli yoz / 📝 Xulosa / ✅ Tekshir** bilan ishlanadi.
2. **📷 Kameradan rasmga olib tahlil qilish (`TakePicture` + `FileProvider`):**
   - Chat'dagi `📎` tugmasi orqali chek, hujjat, dori yo'riqnomasi yoki savolni to'g'ridan-to'g'ri kameradan rasmga olib so'rash mumkin; vaqtinchalik kesh fayllari `StorageHygieneManager` tomonidan avtomatik tozalanadi.
3. **⚡ Launcher Yorliqlari va Bosh Ekran Vidjeti 2.0 (`shortcuts.xml` + `PhoneAgentWidgetProvider`):**
   - Ilova belgisini bosib turganda (yoki bosh ekran vidjetidan) 1 bosishda **🎙 Ovozli suhbat**, **☀️ Kunlik xulosa**, **🔔 Xabarlar** va **👁 Ekranga qara** ga to'g'ridan-to'g'ri kirish.

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```