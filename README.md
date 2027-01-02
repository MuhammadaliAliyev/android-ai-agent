# PhoneAgent AI v7.0

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) — **🧠 AI Engine 7.0 (Gemini Strict JSON `responseSchema`, Multimodal SSE Streaming, Local SLM tokenma-token streaming + Qwen 2.5 3B)**, **🧩 Arxitektura Refaktoringi (`AgentPromptBuilder` + `DeviceActionExecutor`), Edge-to-Edge UI (`enableEdgeToEdge`) va Gradle Version Catalog (`libs.versions.toml`)**, **🗄 Room DB v7 (SQL indekslar + FTS4 tezkor qidiruv + `exportSchema = true` + strukturalangan jadvallar) va 🔐 Android Keystore AES-256-GCM API kalit shifrlashi**, **🔒 Fail-Closed Biometrika, Shifrlangan Zaxira 3.0 va ⏰ Eslatmalar 2.0 (+15 daq Snooze + Sana/vaqt tanlash)**, **🗓 Sana Ajratkichlari ("Bugun" / "Kecha"), 🔍 Chat-Ichida Tezkor Qidiruv (`▲/▼` + `/qidir`) va ⚡ 0-Tokenli Aqlli Harakat Chiplari (📞 Tel / ✉️ Email / 🗓 Taqvim / 🔗 Havola)**, **🔒 Biometrik Ilova Qulfi (App Lock), 💾 To‘liq Zaxira 2.0 (Vazifalar + Barcha Sozlamalar)**, **🖼 Ko‘p Fayl Biriktirish (3 tagacha rasm/PDF/hujjat), 💻 Kod & Jadval CSV Nusxalash 2.0 va ⚡ 0-ms Aqlli Javob Keshi**, **✅ Bosiladigan Markdown Vazifalar + "Vazifalarim" Ro‘yxati (`☀️ Kunlik xulosa` bilan sinxron), ↩️ Xabardan Iqtibos ("Quote & Ask") va 📋 Maxfiylikka Mos Aqlli Bufer Taklifi**, **`/` Slash-Buyruqlar Menyu, 🔊 Interaktiv TTS Mini-Pleyer & Ixcham Aqlli Boshqaruv Chizig‘i**, **🎙 Tezkor Ovozli Eslatma ("Voice Note → Xulosa + Vazifalar") va 🔁 Aqlli Oflayn Qayta Urinish Navbati**, **💵 Taxminiy API Narxi ($) & Token Byudjet Ogohlantirishi, 🎭 Har bir Chat uchun Alohida Rol/Persona va 📌 Muhim Chatlarni Yuqoriga Qadash**, **📊 Markdown Jadvallar & Bosiladigan Havolalar, ✨ 0-Tokenli Aqlli Keyingi Harakat Tugmalari va 💾 Har bir Chat uchun Qoralama Avto-Saqlash**, **⚡ 0-ms Tezkor Oflayn Buyruqlar, 🧮 Oflayn Kalkulyator/Birliklar va ⏱ Javob Tezligi Belgisi**, **📊 Har bir Chat uchun Token Statistikasi, 🩺 1-Bosishda Tizim Tekshiruvi va 🚀 Tezkor Boshlash Ustasi**, **⭐ Saqlangan Javoblar, 🎭 5 xil SI Javob Uslubi va 🔤 Shrift O'lchami**, **Gapma-gap Tezkor Ovoz (Streaming Sentence TTS), Aqlli Kontekst Siqish va Yumshoq Tebranish**, **ACTION_PROCESS_TEXT, 📷 Kamera Tahlili, Launcher Yorliqlari & Vidjet 2.0**, **Hands-Free Ovozli Suhbat & `☀️ Kunlik Xulosa`**, **1-Bosishli Lokal SLM `.task` Yuklovchi**, **Jonli Internet Qidiruv**, **Biometrik Tasdiq**, **AES-256 Shaxsiy Xotira**, va **Vision Set-of-Mark**.

## Yangi imkoniyatlar (v7.0)

1. **🧠 Gemini Strict JSON `responseSchema`:** Agent qadamlarida (`CloudApiProvider.buildGeminiAgentBodyJson`) rasmiy JSON schema majburiy qo‘llanadi (noto‘g‘ri JSON xatolarini keskin kamaytiradi, eski/preview modellar uchun avtomatik HTTP 400 fallback bilan).
2. **🖼 Multimodal SSE Streaming:** `streamMultimodalChatReply` orqali rasm biriktirilgan so‘rovlar ham Gemini (`inlineData`) va OpenAI-compatible (`image_url`) da tokenma-token oqimli chiqadi.
3. **📱 Local SLM Token-by-Token Streaming + Qwen 2.5 3B:** `LocalSlmProvider.streamChatReply` (`LlmInference.generateResponseAsync`) orqali oflayn lokal modellar ham jonli oqimli javob + Streaming Sentence TTS bilan ishlaydi; 8+ GB RAM telefonlar uchun `Qwen 2.5 3B Instruct (.task)` katalogga qo‘shildi.

## Oldingi imkoniyatlar (v6.5)

1. **🧩 Modulli Agent Arxitekturasi:** `AgentOrchestrator` ichidan `AgentPromptBuilder` (tizim prompti, xotira/uslub konteksti, intent klassifikatori) va `DeviceActionExecutor` (26 ta qurilma/tizim harakatlari dispetcheri) alohida mustaqil modullarga ajratildi.
2. **📦 Gradle Version Catalog (`gradle/libs.versions.toml`):** Barcha plagin va kutubxona versiyalari yagona markazlashtirilgan katalogga o‘tkazildi.
3. **📱 Edge-to-Edge UI:** `MainActivity` da Android 15+ standartiga mos `enableEdgeToEdge()` yoqildi.

## Oldingi imkoniyatlar (v6.4)

1. **🗄 Room DB v7 (`MIGRATION_6_7` + `exportSchema = true`):**
   - `chat_messages` (`threadId+id`, `isBookmarked`, `timestamp`) va `action_logs` (`timestamp`) jadvallariga SQL indekslar qo‘shildi.
   - `chat_messages_fts` (SQLite **FTS4** + avtomatik sync triggerlar) va `AppDataDao` orqali tezkor to‘liq matnli qidiruv va thread bo‘yicha indekslangan so‘rovlar qo‘shildi (`FtsQueryBuilder`).
   - `chat_threads`, `smart_tasks`, `user_memories`, `pending_offline_prompts` jadvallari Room v7 ga qo‘shildi va `RoomDataMigrator` orqali avtomatik ko‘chiriladi/sinxronlanadi.
2. **🔐 Android Keystore AES-256-GCM (`KeystoreSecretCipher`):**
   - Oddiy sozlamalar tezkor `phone_agent_prefs_v2` ga o‘tkazildi (eski `EncryptedSharedPreferences` dan bir martalik avtomatik migratsiya bilan), `api_key` va `fallback_api_key` esa alohida Android Keystore AES-256-GCM (`KS1:`) bilan shifrlanadi.

## Oldingi imkoniyatlar (v6.3)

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