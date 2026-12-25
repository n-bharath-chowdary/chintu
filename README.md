# Chintu

A small personal assistant for Android (built with an Infinix on XOS in mind; no root). It thinks on
the phone: your messages and mail are not sent to any online model unless you choose one.

- WhatsApp and SMS: drafts replies for you to approve; auto-replies only to contacts you pick.
- Gmail: reads unread mail, drafts a reply, sends it after you confirm.
- Calendar: says what is on today or tomorrow, and your next meeting; opens a new meeting filled in.
- Calls: says who is calling, blocks numbers, silences unknown callers, rejects with a text.
- Opens apps and plays music by typing or push-to-talk. Can be your default digital assistant.

## What the phone needs

- Android 10 or newer on an arm64 processor.
- **About 6 GB of RAM or more.** The model used about 1.5 GB of memory in testing on a PC. On less, the
  app warns you; a hosted model (below) is the alternative.
- 3 GB of free storage, and one 2.5 GB download (Wi-Fi recommended). The APK itself is about 28 MB.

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
- **Calendar:** tap **Allow calendar**. It reads the calendars already synced to the phone (the app
  password is not used for this).
- **Calls:** open **Calls**, choose Chintu as the call screening app and allow the permissions. Only one
  app can hold that role, so it replaces the current spam or caller ID screener.

## What is sent, and to whom

**On the phone (the default): nothing is sent to a model.** The only connections are the one-time model
download from Hugging Face, Gmail when you open Mail, and whatever your phone's speech service does.

**If you choose Groq or Gemini**, this goes to that provider:

| When | What is sent |
| --- | --- |
| A WhatsApp or SMS message arrives and drafting (or auto-reply for that contact) is on | The text of up to the last **6 messages** shown in that chat notification, **including your own**, marked "Me"/"Them" (each cut at 500 characters), plus fixed instructions |
| You tap **Draft a reply** on a mail | The sender's name, the subject and the text (quoted history and signature removed, at most 2000 characters) |
| You give a command the built-in rules do not understand | The words of the command and the current date and time |
| You press **Test** | The word "Hello" |

Nothing else is sent to it. Calendar entries, contacts, call numbers and your keys are
never sent to it. Your mail goes only between the phone and Gmail, and texts go through your SIM.

- Contact names and numbers are not added to chat drafts, but anything written inside a message is sent.
- The next two rules apply to the on-phone model too: it is never given these.
- A message or mail that looks like it has a one-time code, PIN, password, card, account or Aadhaar
  number is not sent. This is a pattern match, not a guarantee.
- Group chats are ignored. "Draft replies" is **on** by default once you grant notification access, so
  drafts are made for any one-to-one chat. Turn it off and only ticked auto-reply contacts are sent.
- **Groq** says it does not retain request data by default, though it may log it for up to 30 days to fix
  faults or investigate abuse ([policy](https://console.groq.com/docs/your-data)).
- **Gemini free tier:** Google may use what you send to improve its products, and people may review it
  ([terms](https://ai.google.dev/gemini-api/terms)). Prefer Groq for real messages.
- Voice is turned into text by the phone's speech service (usually Google), which has its own policy.

## Auto-reply rules

- Off by default, and only for contacts you tick.
- Names must match exactly. Unsaved WhatsApp profile names (`~Name`) never match.
- At most 5 auto-replies per contact per hour, at least 20 seconds apart; beyond that you get a draft.
- You get a notification showing every auto-reply that was sent.

**Before you switch auto-reply on:** the on-phone model is small. In testing it did not confirm money or
receipts, but it sometimes invented small talk ("I'm just finishing something up") and answered Telugu in
English. Use drafts until you have seen how it writes for you.

Emoji are removed from text before the on-phone model sees it: its engine crashes the app on them.

## Commands

`open <app>` · `play music` · `play <song or artist>` · `play <song> on spotify` / `youtube music` / `youtube` ·
`pause` · `resume` · `next` · `previous` · `check my mail` · `what's on my calendar` ·
`meetings tomorrow` · `next meeting`. Anything else goes to the model, including
"add lunch with Asha tomorrow at 1".

## What Android does not allow, and what is not built

- **Chintu cannot talk to a caller.** Without root, an app cannot hear the other side of a phone call or
  speak into it. It can screen, silence, reject, text and announce. A voice agent that answers would need
  calls forwarded to a paid cloud telephony number.
- **Wake word ("Hey Chintu").** Not built: it needs the microphone on all the time, which costs battery.
- **Tapping inside other apps** with an accessibility service. Not built.
- Automatic email replies, mail notifications, attachments, "reply all", group chats, images and voice
  notes, and starting a new message (it only replies).
- Fine-tuning. The model gets a short prompt and a hard output limit.

## Build

GitHub Actions builds on every push (Markdown-only changes are skipped) and publishes a release. A build
takes a few minutes of the free allowance. Locally: `./gradlew testDebugUnitTest assembleDebug`
(needs JDK 17 or newer and Android SDK 35).

## Not yet tested on a real phone

Everything that needs a device: how WhatsApp and the SMS app build their notifications on XOS, sending
through the reply button, the XOS menu names and whether XOS keeps the service alive, speech
recognition and text-to-speech, launching music apps, the default-assistant picker and gesture, the
calendar, the real Gmail login, call screening, the announcement while ringing, ending a call and sending
the SMS, the shrunk release build, encrypted key storage, and installing past Play Protect. The **Activity** list at the bottom of Setup
records what happened, without message text; send it back if something does not work.

Google has announced that from 2027 sideloaded apps in more countries will need a registered developer;
check that before relying on this in 2027.

## Credits

Model: Gemma 4 E2B by Google (Apache 2.0), run with [LiteRT-LM](https://github.com/google-ai-edge/LiteRT-LM)
(Apache 2.0). Typefaces: Baloo 2 and Nunito (SIL Open Font License, copies in `app/src/main/assets/`).
