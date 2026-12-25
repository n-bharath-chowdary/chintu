# Chintu

A personal assistant for one Android phone (built with an Infinix on XOS in mind; no root).

- Drafts replies to WhatsApp and SMS messages for you to approve; can auto-reply to contacts you pick.
- Opens apps and plays music from typed or push-to-talk commands, and speaks the answer.
- Can be chosen as the phone's default digital assistant.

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

Then paste a free API key from [Groq](https://console.groq.com/keys) (recommended) or
[Google AI Studio](https://aistudio.google.com/apikey), press **Save** and **Test**. The key is encrypted
with the Android Keystore and stays on the phone. If a model is retired, type a new model name in the app.

## What is sent to the language model provider

| When | What is sent |
| --- | --- |
| A WhatsApp or SMS message arrives and drafting (or auto-reply for that contact) is on | The text of up to the last **6 messages** shown in that chat notification, **including your own**, marked "Me"/"Them" (each cut at 500 characters), plus fixed instructions |
| You give a command the built-in rules do not understand | The words of the command |
| You press **Test** | The word "Hello" |

- Contact names and numbers are not added, but anything written inside a message is sent.
- A message that looks like it has a one-time code, PIN, password, card, account or Aadhaar number is not
  sent. This is a pattern match, not a guarantee.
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

## Commands

`open <app>` · `play music` · `play <song or artist>` · `play <song> on spotify` / `youtube music` / `youtube` ·
`pause` · `resume` · `next` · `previous`. Anything else goes to the model.

## Not in this version

- **Wake word ("Hey Chintu").** Possible with an on-device detector in a microphone foreground service.
  Android shows the mic indicator the whole time, it costs battery, and XOS may stop it.
- **Call screening and answering.** Android lets an app chosen as the call-screening app see the number and
  silence or reject a call, and an app with permission can pick up a ringing call. A normal app **cannot
  hear the other person or speak into the call**, so Chintu cannot hold a phone conversation on this phone
  without root. The realistic route is forwarding calls to a paid cloud telephony number that runs the voice agent.
- **Tapping inside other apps** with an accessibility service (for example pressing play or send).
  Possible, but it is a very powerful permission with the same install blocks as above.
- Group chat replies, images and voice notes, and sending a new message (it only replies).

## Build

GitHub Actions builds on every push (Markdown-only changes are skipped) and publishes a release. A build
takes a few minutes of the free allowance. Locally: `./gradlew testDebugUnitTest assembleDebug`
(needs JDK 17 or newer and Android SDK 35).

## Not yet tested on a real phone

Everything that needs a device: how WhatsApp and the SMS app build their notifications on XOS, sending
through the reply button, the XOS menu names and whether XOS keeps the service alive, speech
recognition and text-to-speech, launching music apps, the default-assistant picker and gesture, the
encrypted key storage, and installing past Play Protect. The **Activity** list at the bottom of the app
records what happened, without message text; send it back if something does not work.

Google has announced that from 2027 sideloaded apps in more countries will need a registered developer;
check that before relying on this in 2027.
