# PhoneAgent AI v6.3

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **⏰ Vazifa Eslatmalari (1 soatdan keyin / bugun 20:00 / ertaga 09:00) + bildirishnomadagi "✅ Bajarildi" tugmasi**, **🗓 Sana Ajratkichlari ("Bugun" / "Kecha"), 🔍 Chat-Ichida Tezkor Qidiruv (`▲/▼` + `/qidir`) va ⚡ 0-Tokenli Aqlli Harakat Chiplari (📞 Tel / ✉️ Email / 🗓 Taqvim / 🔗 Havola)**, **🔒 Biometrik Ilova Qulfi (App Lock), 💾 To‘liq Zaxira 2.0 (Vazifalar + Barcha Sozlamalar)**, **🖼 Ko‘p Fayl Biriktirish (3 tagacha rasm/PDF/hujjat), 💻 Kod & Jadval CSV Nusxalash 2.0 va ⚡ 0-ms Aqlli Javob Keshi**, **✅ Bosiladigan Markdown Vazifalar + "Vazifalarim" Ro‘yxati (`☀️ Kunlik xulosa` bilan sinxron), ↩️ Xabardan Iqtibos ("Quote & Ask") va 📋 Maxfiylikka Mos Aqlli Bufer Taklifi**, **`/` Slash-Buyruqlar Menyu, 🔊 Interaktiv TTS Mini-Pleyer & Ixcham Aqlli Boshqaruv Chizig‘i**, **🎙 Tezkor Ovozli Eslatma ("Voice Note → Xulosa + Vazifalar") va 🔁 Aqlli Oflayn Qayta Urinish Navbati**, **💵 Taxminiy API Narxi ($) & Token Byudjet Ogohlantirishi, 🎭 Har bir Chat uchun Alohida Rol/Persona va 📌 Muhim Chatlarni Yuqoriga Qadash**, **📊 Markdown Jadvallar & Bosiladigan Havolalar, ✨ 0-Tokenli Aqlli Keyingi Harakat Tugmalari va 💾 Har bir Chat uchun Qoralama Avto-Saqlash**, **⚡ 0-ms Tezkor Oflayn Buyruqlar, 🧮 Oflayn Kalkulyator/Birliklar va ⏱ Javob Tezligi Belgisi**, **📊 Har bir Chat uchun Token Statistikasi, 🩺 1-Bosishda Tizim Tekshiruvi va 🚀 Tezkor Boshlash Ustasi**, **⭐ Saqlangan Javoblar, 🎭 5 xil SI Javob Uslubi va 🔤 Shrift O'lchami**, **Gapma-gap Tezkor Ovoz (Streaming Sentence TTS), Aqlli Kontekst Siqish va Yumshoq Tebranish**, **ACTION_PROCESS_TEXT, 📷 Kamera Tahlili, Launcher Yorliqlari & Vidjet 2.0**, **Hands-Free Ovozli Suhbat & `☀️ Kunlik Xulosa`**, **1-Bosishli Lokal SLM `.task` Yuklovchi**, **Jonli Internet Qidiruv**, **Biometrik Tasdiq**, **AES-256 Shaxsiy Xotira**, va **Vision Set-of-Mark**.

## Yangi imkoniyatlar (v6.3)

1. **🔒 Xavfsizlik tuzatishi (fail-closed biometrika):** biometrik oyna kutilmagan xato bersa, endi kirishga ruxsat berilmaydi (avval ruxsat berilardi) — App Lock va xavfli amal tasdig‘i aylanib o‘tilmaydi.
2. **💾 Shifrlangan Zaxira 3.0:** Sozlamalarda ixtiyoriy parol (6+ belgi) kiritilsa, zaxira AES-256-GCM + PBKDF2 bilan shifrlanadi (`PABAK1:` formati). Parolsiz eski JSON zaxiralar ham tiklanadi.
3. **⏰ Eslatmalar 2.0:** bildirishnomada **+15 daq (Snooze)** tugmasi va Vazifalarim oynasida **📅 Sana va vaqtni tanlash**.

## Oldingi imkoniyatlar (v6.2)

1. **⏰ Vazifa Eslatmalari (`TaskReminderScheduler` + WorkManager):**
   - **Vazifalarim** oynasida har bir vazifadagi 🔔 tugmasi orqali tezkor vaqt tanlanadi: *1 soatdan keyin*, *bugun 20:00*, *ertaga 09:00*. Vaqti kelganda bildirishnoma chiqadi, unda **✅ Bajarildi** tugmasi ilovani ochmasdan vazifani yopadi. Muddati o‘tgan vazifalar qizil belgilanadi.
   - Batareyaga yengil (aniq alarm ruxsati talab qilinmaydi), qo‘shimcha kutubxonalarsiz; zaxira (Backup) faylida eslatma vaqti ham saqlanadi.

## Oldingi imkoniyatlar (v6.1)

1. **🗓 Sana Ajratkichlari ("Bugun", "Kecha", "31 Dekabr"):**
   - Uzoq suhbatlarda har bir yangi kun boshlanganda ixcham sana ajratkichi avtomatik ko‘rsatiladi (`ChatEnhancementsHelper` + `DateDividerPill`), shuning uchun eski xabarlar qaysi kunga tegishli ekani darhol ko‘rinadi.
2. **🔍 Chat-Ichida Tezkor Qidiruv (`▲ / ▼` o‘tish + Match Highlight + `/qidir`):**
   - Yuqoridagi 🔍 tugmasi (yoki `/qidir` slash-buyrug‘i) faol suhbat ichida tezkor qidiruv panelini ochadi: mos kelgan xabarlar soni (`2/3`), `▲ / ▼` tugmalari orqali sakrab o‘tish, faol topilmani ajratib ko‘rsatish va 1 bosishda **Barchasi** (barcha chatlardan qidirish) oynasiga o‘tish mavjud.
3. **⚡ 0-Tokenli Aqlli Harakat Chiplari (📞 Tel / ✉️ Email / 🗓 Taqvim / 🔗 Havola):**
   - SI javoblarida telefon raqami, email, uchrashuv/eslatma vaqti yoki veb-havola bo‘lsa, 0 token sarflab xabar ostida tayyor amaliy chiplar paydo bo‘ladi — 1 bosishda qo‘ng‘iroq oynasi, email, Google/tizim taqvimi yoki brauzer ochiladi (kod bloklari va 16 xonali karta raqamlari avtomatik chetlab o‘tiladi).

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease   # ~12 MB, to'g'ridan-to'g'ri o'rnatish uchun tayyor APK
```