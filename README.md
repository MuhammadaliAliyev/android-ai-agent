# PhoneAgent AI v2.5

Autonomous Multimodal Android AI Assistant (`com.phoneagent.app`) with **Vision Set-of-Mark Screen Understanding**, **Natural Chat + Full-Device Control**, **Gemini Live Continuous Voice Mode**, **Cloud AI Audio STT 2.0**, **Privacy & Banking Shield**, and **Floating Mini-Assistant Bubble**.

## Yangi imkoniyatlar (v2.5)

1. **👁 Vision Ko'zlar — Nativ Skrinshot + Set-of-Mark (SoM):**
   - Android 11+ (`AccessibilityService.takeScreenshot`) orqali hech qanday ortiqcha ruxsat oynasisiz ekranni ko'radi.
   - [`SetOfMarkAnnotator`](app/src/main/java/com/phoneagent/app/control/SetOfMarkAnnotator.kt) interaktiv tugma va maydonlar ustiga rangli ramkalar va `[1]`, `[2]`, `[3]` raqamli nishonlarni chizib, siqilgan JPEG sifatida multimodal modelga (Gemini 2.5 Flash/Pro yoki OpenAI Vision) yuboradi.
   - **Maxfiylik himoyasi:** Parol maydonlari (`password == true`) skrinshot ustida avtomatik qora to'rtburchak bilan yopiladi!
   - **3 xil rejim:** `O'chiq (Matn)`, `Aqlli Avto` (WebView, ikonkali ekran yoki qotib qolishda avtomatik Vision yoqiladi) va `Har doim Vision`.

2. **Yana ham Qulaylashtirilgan UI / UX:**
   - **1 bosishda Mavzu (Kun / Tun / Avto):** Yuqori paneldan yoki sozlamalardan yorug' va tungi rejimni darhol almashtirish.
   - **Chat ichida Tezkor Sozlash oynasi (`Quick Tuning Sheet`):** Suhbatdan chiqmasdan `Max Steps`, `Vision Mode`, `Cloud AI Audio STT` va `TTS` ni boshqarish.
   - **Kategoriyalangan Tezkor Shablonlar (`⚡`):** `💬 Suhbat`, `📱 Tizim`, `👁 Vision & Ilovalar` va `⭐ Saqlanganlar` — suhbat davomida ham `⚡` tugmasi orqali ochiladi.
   - **Boyitilgan xabar kartalari:** Har bir xabarda **📋 Nusxalash**, **✎ Tahrirlash**, **↻ Qayta yuborish**, **🔊 O'qish**, vaqt belgisi, pastga tushish tugmasi (`↓`) va tozalashni tasdiqlash oynasi.
   - **Ixcham Sozlamalar va Filtrlangan Tarix:** Keraksiz uzun ro'yxatlar yig'iluvchi (collapsible) bo'limlarga joylandi; Tarix bo'limiga `Chat`, `Amallar`, `Vision`, `Xatolar` filtrlari qo'shildi.

## Yig'ish va Testlash (Build & Test)

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
```

Tayyor APK manzili: `app/build/outputs/apk/debug/app-debug.apk`