# Recall: your phone's memory, with a chatbot

**The problem:** you've got 4,000 screenshots and 200 notifications a day. The thing you need (a WiFi password, a PNR, the one message that actually mattered) is buried.

**What Recall does:** a chatbot that has *read your phone*.
- 🔍 **Ask My Phone:** text inside your screenshots is read on-device (Google ML Kit). Ask "find my WiFi password" and you get the answer *plus the screenshot*.
- 🔔 **Notification Butler:** every notification is saved locally. Ask "what did I miss in the last 3 hours?" or "who's waiting on a reply?" and you get a sorted digest.

**Why ChatGPT can't do this:** ChatGPT can't see your gallery or your notifications. Recall searches your own data first, then sends only the relevant scraps to the AI.

## How it works
```
Notifications ──► NotifListener ──┐
                                  ├──► Room database (on phone)
Screenshots ──► ML Kit OCR ───────┘            │
                                               ▼
You ask a question ──► Brain finds matching scraps ──► Gemini ──► answer + screenshot thumbnails
```

## Build & run
1. Install **Android Studio** (latest).
2. **File → Open** → pick this `Recall` folder. Let Gradle sync (first time takes a while, it downloads stuff).
   - If Studio offers to upgrade the Android Gradle Plugin, say yes.
3. Plug in your phone with **USB debugging** on (Settings → About → tap Build number 7× → Developer options → USB debugging).
4. Hit the green ▶ Run button.
5. In the app: allow notification access + photos, paste a free Gemini key from https://aistudio.google.com/apikey, done.

To get an APK to share: **Build → Build App Bundle(s)/APK(s) → Build APK(s)**.

## Demo script for sir
1. Take a screenshot of some WiFi details or a ticket beforehand.
2. Have a friend send you 3–4 WhatsApp messages + let some promo junk roll in.
3. Ask: "What did I miss?" → sorted digest. "Who's waiting on a reply?" → names.
4. Ask: "Find my WiFi password" → answer + the screenshot pops up.
5. Then type the same into ChatGPT. It has no idea. Mic drop.

## Files
- `NotifListener.kt`: saves notifications
- `data/ScanWorker.kt`: reads text from screenshots in the background (hourly + on app open)
- `data/Db.kt`: local database
- `ai/Brain.kt`: finds relevant data, builds the prompt, calls Gemini
- `ui/`: chat screen + setup screen
