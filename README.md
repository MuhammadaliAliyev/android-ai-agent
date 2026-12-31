# PhoneAgent AI v5.9

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **🖼 Ko‘p Fayl Biriktirish (3 tagacha rasm/PDF/hujjat), 💻 Kod & Jadval CSV Nusxalash 2.0 va ⚡ 0-ms Aqlli Javob Keshi (`PromptResponseCache`)**, **✅ Bosiladigan Markdown Vazifalar + "Vazifalarim" Ro‘yxati (`☀️ Kunlik xulosa` bilan sinxron), ↩️ Xabardan Iqtibos ("Quote & Ask") va 📋 Maxfiylikka Mos Aqlli Bufer Taklifi**, **`/` Slash-Buyruqlar Menyu, 🔊 Interaktiv TTS Mini-Pleyer & Ixcham Aqlli Boshqaruv Chizig‘i**, **🎙 Tezkor Ovozli Eslatma ("Voice Note → Xulosa + Vazifalar") va 🔁 Aqlli Oflayn Qayta Urinish Navbati**, **💵 Taxminiy API Narxi ($) & Token Byudjet Ogohlantirishi, 🎭 Har bir Chat uchun Alohida Rol/Persona va 📌 Muhim Chatlarni Yuqoriga Qadash**, **📊 Markdown Jadvallar & Bosiladigan Havolalar, ✨ 0-Tokenli Aqlli Keyingi Harakat Tugmalari va 💾 Har bir Chat uchun Qoralama Avto-Saqlash**, **⚡ 0-ms Tezkor Oflayn Buyruqlar, 🧮 Oflayn Kalkulyator/Birliklar va ⏱ Javob Tezligi Belgisi**, **📊 Har bir Chat uchun Token Statistikasi, 🩺 1-Bosishda Tizim Tekshiruvi va 🚀 Tezkor Boshlash Ustasi**, **⭐ Saqlangan Javoblar, 🎭 5 xil SI Javob Uslubi va 🔤 Shrift O'lchami**, **Gapma-gap Tezkor Ovoz (Streaming Sentence TTS), Aqlli Kontekst Siqish va Yumshoq Tebranish**, **ACTION_PROCESS_TEXT, 📷 Kamera Tahlili, Launcher Yorliqlari & Vidjet 2.0**, **Hands-Free Ovozli Suhbat & `☀️ Kunlik Xulosa`**, **1-Bosishli Lokal SLM `.task` Yuklovchi**, **Jonli Internet Qidiruv**, **Rasm/PDF/Hujjat biriktirish**, **Biometrik Tasdiq**, **To‘liq Zaxira**, **AES-256 Shaxsiy Xotira**, va **Vision Set-of-Mark**.

## Yangi imkoniyatlar (v5.9)

1. **🖼 Ko‘p Fayl Biriktirish (3 tagacha rasm / PDF / hujjat):**
   - Galereyadan bir yo‘la **3 tagacha** rasm, skrinshot, PDF yoki matn faylini tanlash (`OpenMultipleDocuments`) va har birini alohida chip sifatida boshqarish mumkin.
   - 2–3 ta rasm tanlanganda `AttachmentProcessor.combineAttachments` ularni `#1`, `#2`, `#3` sarlavhalari bilan bitta tiniq kompozit rasmga birlashtiradi — *"Ikkala rasmni solishtir"* yoki *"Cheklarni qo‘shib hisobla"* kabi so‘rovlar bir urinishda ishlaydi.
2. **💻 Kod va Jadval Kartalari 2.0 (`MarkdownText.kt`):**
   - Har bir Markdown jadvalida **`📊 Qator×Ustun`** va 1 bosishli **`📋 CSV`** nusxalash tugmasi (`MarkdownParser.tableToCsv`, RFC 4180 formatida — Excel/Google Sheets'ga to‘g‘ridan-to‘g‘ri joylash uchun).
   - Kod bloklarida til belgisi pilli (`KOTLIN`, `PYTHON`, `JSON`) va aniq **`Copy` / `✓`** tugmasi.
3. **⚡ 0-ms / 0-token Aqlli Javob Keshi (`PromptResponseCache`):**
   - Qaytariladigan oddiy savollar va tarjimalar 24 soatlik LRU keshdan bir zumda (0 token sarflab) javob beradi (`🔄 Qayta yaratish` bosilganda kesh chetlab o‘tilib, yangi javob olinadi; jonli vaqt/kurs/ob-havo/qurilma buyruqlari avtomatik keshlanmaydi).

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```