# Chintu

A small personal assistant for Android (built with an Infinix on XOS in mind; no root). It thinks on
the phone: your messages and mail are not sent to any online model unless you choose one.

- WhatsApp and SMS: shows new messages; reads them and sends your reply only when you say so. Never replies by itself.
- Gmail: reads unread mail, drafts a reply, sends it after you confirm.
- Calendar: says what is on today or tomorrow, and your next meeting; opens a new meeting filled in.
- Calls: calls people by name ("call mom"), says who is calling, blocks numbers, silences unknown callers, rejects with a text.
- Opens apps and chats, plays music in the app you choose, takes notes, answers a ringing call, and
  remembers what you tell it to. By typing, push-to-talk or "Hey Chintu". Can be your default assistant.

## What the phone needs

- Android 10 or newer on an arm64 processor.
- **About 6 GB of RAM or more.** The model used about 1.5 GB of memory in testing on a PC. On less, the
  app warns you; a hosted model (below) is the alternative.
- 3 GB of free storage, and one 2.5 GB download (Wi-Fi recommended). The APK itself is about 54 MB.

## Install

### 1. Add the signing key (once)

Android installs an update only if it is signed with the same key as the installed app. The key is
kept as a repository secret and never committed.

On GitHub: **Settings → Secrets and variables → Actions → New repository secret**

- Name: `SIGNING_KEYSTORE_BASE64`
- Value: the whole keystore file, base64 encoded

If you do not have a keystore yet, you can make one on the phone in Termux:

```bash
pkg install openjdk-17
```

```bash
keytool -genkeypair -keystore chintu.p12 -storetype PKCS12 -alias jarvis -keyalg RSA -keysize 2048 -validity 10000 -storepass jarvis-debug -keypass jarvis-debug -dname "CN=Chintu"
```

```bash
base64 -w0 chintu.p12
```

The alias and password above are what the build expects. Keep a copy of the keystore: without it you
must uninstall the app (losing its settings) before installing a newer build.

Then run a build: **Actions →** latest **Build APK** run **→ Re-run all jobs**.

### 2. Download and install

1. On the phone, sign in to GitHub in the browser, open this repository's **Releases** and download `chintu.apk`.
2. Open it and allow your browser to install unknown apps.
3. **If Play Protect blocks it** ("App blocked to protect your device"): Google blocks downloaded apps
   that read notifications in some countries, India reportedly among them. To install: Play Store →
   your picture → Play Protect → ⚙ → switch off **Scan apps with Play Protect**, install, then switch it
   **back on**. Scanning is off for all apps while the switch is off, so do not install anything else then.

### 3. Set up

Open Chintu and work down the **Setup** list. The two that are easy to miss:

- **Restricted settings:** App info → ⋮ → *Allow restricted settings*, or notification access stays greyed out.
- **XOS:** turn autostart on, set battery to unrestricted, and lock Chintu in recent apps.

Then tap **Download** on the home screen. It fetches [Gemma 4 E2B](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm)
(Google, Apache 2.0) from Hugging Face; no account is needed. It carries on if you close the app. Open
Chintu once afterwards so it can check the file, then use **Setup → Test it**.

Prefer a hosted model? In **Setup**, choose Groq or Gemini and paste a free API key from
[Groq](https://console.groq.com/keys) or [Google AI Studio](https://aistudio.google.com/apikey). The key is
encrypted with the Android Keystore and stays on the phone. If a model is retired, type a new name.

### Gmail, calendar and calls

- **Gmail:** open **Mail**, enter your address and an **app password** (turn on 2-Step Verification,
  then create one at [myaccount.google.com/apppasswords](https://myaccount.google.com/apppasswords)).
  It is encrypted on the phone and never logged. Chintu connects only when you ask; it does not poll.
- **Why not "Sign in with Google"?** Reading mail that way needs a
  [restricted permission](https://developers.google.com/identity/protocols/oauth2/production-readiness/restricted-scope-verification):
  your own Google Cloud project, and either Google's review with a security assessment, or test mode,
  where [sign-ins expire after 7 days](https://support.google.com/cloud/answer/15549945).
  An app password needs none of that.
- **Calendar:** tap **Allow calendar**. It reads the calendars already synced to the phone (the app
  password is not used for this).
- **Calls:** open **Calls**, choose Chintu as the call screening app and allow the permissions. Only one
  app can hold that role, so it replaces the current spam or caller ID screener.

### "Hey Chintu"

Turn on **Setup → Wake on "Hey Chintu"** and allow **display over other apps** so it can open by itself
(without it you get a notification to tap). The detector
([sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx)) runs on the phone; the sound is never saved or sent.

- On 120 computer-generated voices it heard the phrase 60% of the time and never woke on 300 other
  phrases. **It has not been tried with a real voice or in a noisy room.** Expect to repeat yourself.
- The microphone stays open: more battery, and Android shows the mic dot.
- After a restart, open Chintu once. Android does not let an app start the microphone from the background.

Chintu's voice, speed and pitch, and the language you speak to it, are under **Setup → Voice and microphone**.

### Calling

"Call mom" dials the contact saved as mom. If there is none, Chintu asks who you mean: say the name, or
tap **Pick contact** (the way to choose a contact saved only with emoji). It remembers the answer.
It never guesses between two contacts. Allow **Phone calls** in Setup, or it only fills in the dialer.

### Chintu's call screen

Open **Calls → Make Chintu my phone app**. Every call then shows on Chintu's screen, also when the
phone is locked, with **Answer with Chintu**, which picks up on speaker and records. You do the talking, and
the screen then shows only Hang up; **Show controls** brings back the rest.
To go back, change the phone app under your phone's **Default apps**. Recents and contacts stay in your
old phone app. If Android refuses, use App info → ⋮ → *Allow restricted settings* and try again.

**Recording** needs **Calls → Turn on call recording** (accessibility access, used only for the
microphone). Files are in `Music/Chintu calls`. Some phones give silence during calls; Chintu then says
so and keeps no file. Tell the other person, and check the law where you are.

**Written transcript** is off until you turn on **Write the call down with Gemini**. It sends the whole
recording, both voices, to Google with your Gemini key, and saves the text in `Documents/Chintu calls`.
The notification can put it in your notes app.

Chintu cannot speak to the caller: a greeting played on the speaker reaches you, not them.

Without the phone app role, a floating **Answer with Chintu** button and a notification button remain.
None of this has been tried on a real phone.

## What is sent, and to whom

**On the phone (the default): nothing is sent to a model.** The only connections are the one-time model
download from Hugging Face, Gmail when you open Mail, and whatever your phone's speech service does.

**If you choose Groq or Gemini**, this goes to that provider:

| When | What is sent |
| --- | --- |
| A WhatsApp or SMS message arrives and **Also suggest a reply** is on (off by default) | The text of up to the last **6 messages** shown in that chat notification, **including your own**, marked "Me"/"Them" (each cut at 500 characters), plus fixed instructions |
| A message is read to you and your model is **Groq or Gemini**, with **Also suggest a reply** on | That one message (cut at 500 characters), plus fixed instructions, to make the reply buttons. With the on-phone model nothing is sent |
| You tap **Draft a reply** on a mail | The sender's name, the subject and the text (quoted history and signature removed, at most 2000 characters) |
| You give a command the built-in rules do not understand | The words of the command and the current date and time |
| You press **Test** | The word "Hello" |

**With "Write the call down with Gemini" on** (off by default, whichever model you chose), each call
recording goes to Google whole, including the other person's voice, plus fixed instructions.

Nothing else is sent to it. Calendar entries, contacts, call numbers and your keys are
never sent to it. Your mail goes only between the phone and Gmail, and texts go through your SIM.

- Contact names and numbers are not added to chat drafts, but anything written inside a message is sent.
- The next two rules apply to the on-phone model too: it is never given these.
- A message or mail that looks like it has a one-time code, PIN, password, card, account or Aadhaar
  number is not sent. This is a pattern match, not a guarantee.
- Group chats are ignored.
- **Groq** says it does not retain request data by default, though it may log it for up to 30 days to fix
  faults or investigate abuse ([policy](https://console.groq.com/docs/your-data)).
- **Gemini free tier:** Google may use what you send to improve its products, and people may review it
  ([terms](https://ai.google.dev/gemini-api/terms)). Prefer Groq for real messages.
- Voice is turned into text by the phone's speech service (usually Google), which has its own policy.

## Messages

Chintu never sends a chat message by itself. A new message appears as a notification with **Read it**,
**Reply** and **Type**. By voice (after "Hey Chintu" or your assistant button):

- "read it", "read my messages", "what did Ravi say"
- "reply", then say the message; or "reply I'm on my way"; or "reply to Ravi saying ok"

Chintu reads your words back and sends only when you say **send**. **Also suggest a reply** (off by
default) adds a suggestion to the alert itself. When a message is read, reply buttons appear under it and
**a tap sends at once**. A message that arrives while the phone is locked shows only who wrote.

## People

Chintu keeps a page on each person: what you tell it about them, messages that arrive from them while
it is running, your replies, and call transcripts if those are on. It cannot read older chats. Codes,
passwords and account numbers are not kept. Pages stay in the app and are not sent to any model.

- "note about mom: she likes jasmine", or "remember Ravi owes me 500"
- "what do you know about mom", "what did Ravi say", "forget mom"

Your notes come back on the message notification, when a message is read, when you open the chat and on
the call screen. **People** lists the pages, can forget one, and can copy them to
`Documents/Chintu people` as Markdown for Obsidian. Copies there can be read by other apps with file
access, and forgetting someone in Chintu does not delete them. Notes stay off the call screen while the
phone is locked.

## Chintu talks to your caller

No ordinary Android app may put sound into a phone call. Chintu does it through
[Shizuku](https://shizuku.rikka.app/), which lets a small helper run with the access a computer on a USB
cable would have. The helper's whole interface is in `ICallBridge.aidl`: check the phone, start and stop
call sound. **Shizuku access is powerful**: allow only apps you trust.

Needs Android 14 or newer, a phone whose sound system allows it (the Calls screen tells you), and Chintu
as the phone app. Install Shizuku, pair and start it (again after every restart), then tap **Allow and
check this phone** on the Calls screen.

On **Answer with Chintu** your microphone is muted, Chintu greets the caller, listens and replies, then
ends the call. **I'll talk** hands the call to you. Without **Reply to what they say**, nothing leaves the
phone: Chintu takes the message. With it, each thing the caller says goes to Google Gemini. Both voices
are saved in `Music/Chintu calls`. If Chintu can't talk, the speaker comes on and it says why.

## Commands

`open <app>` · `play music` · `play <song or artist>` · `play <song> on spotify` / `youtube music` / `youtube` ·
`pause` · `resume` · `next` · `previous` · `check my mail` · `what's on my calendar` ·
`meetings tomorrow` · `next meeting` · `open WhatsApp and Ravi's chat` · `answer` ·
`take a note <words>` · `remember llama is my music app` · `call <name or number>` · `Lakshmi is my mom` ·
`this is my mom` ·
`what do you remember` · `forget <words>` · `forget everything`. Anything else goes to the model, including
"add lunch with Asha tomorrow at 1".

## What Android does not allow, and what is not built

- **Chintu cannot talk to a caller.** Without root, Android gives no app a way to put its voice into a
  phone call. It can answer (on your word), screen, silence, reject, text and announce. A voice agent
  that talks to callers would need calls forwarded to a paid cloud telephony number.
- **Tapping inside other apps** with an accessibility service. Not built.
- Automatic email replies, mail notifications, attachments, "reply all", images and voice
  notes, and writing a new message for you (it opens the chat; you type it).
- Fine-tuning. The model gets a short prompt and a hard output limit.

## Build

GitHub Actions builds on every push (Markdown-only changes are skipped) and publishes a release. A build
takes a few minutes of the free allowance. Locally: `./gradlew testDebugUnitTest assembleDebug`
(needs JDK 17 or newer and Android SDK 35).

## Not yet tested on a real phone

Everything that needs a device: how WhatsApp and the SMS app build their notifications on XOS, sending
through the reply button, the XOS menu names and whether XOS keeps the service alive, speech
recognition and text-to-speech, "Hey Chintu" and its battery use, answering by voice while the phone rings,
opening a chat, saving a note to a notes app, launching music apps, the default-assistant picker and gesture, the
calendar, the real Gmail login, call screening, the announcement while ringing, ending a call and sending
the SMS, the shrunk release build, encrypted key storage, and installing past Play Protect. The **Activity** list at the bottom of Setup
records what happened, without message text; send it back if something does not work.

Google has announced that from 2027 sideloaded apps in more countries will need a registered developer;
check that before relying on this in 2027.

## Credits

Model: Gemma 4 E2B by Google (Apache 2.0), run with [LiteRT-LM](https://github.com/google-ai-edge/LiteRT-LM)
(Apache 2.0). Wake word: [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) and its GigaSpeech
keyword model (Apache 2.0). Typeface: Outfit (SIL Open Font License, copy in `app/src/main/assets/`).
