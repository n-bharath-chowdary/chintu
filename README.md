<h1 align="center">Chintu</h1>

<p align="center"><b>An open-source Android assistant that thinks on your phone.</b><br>
It reads your messages and mail, drafts replies, and sends nothing until you say so.</p>

<p align="center"><a href="https://github.com/n-bharath-chowdary/chintu/releases/latest/download/chintu.apk"><b>Download the APK</b></a>
· <a href="#install">Install</a> · <a href="#what-is-sent-and-to-whom">Privacy</a> · <a href="#build-it-yourself">Build</a></p>

<p align="center">
<img src="docs/screenshots/home.png" width="200" alt="Home screen">
<img src="docs/screenshots/message-with-replies.png" width="200" alt="A message read out with reply buttons">
<img src="docs/screenshots/reply-waits-for-send.png" width="200" alt="A dictated reply waiting for send">
<img src="docs/screenshots/mail-draft.png" width="200" alt="A mail with a drafted reply">
</p>
<p align="center">
<img src="docs/screenshots/who-do-you-mean.png" width="200" alt="Chintu asking who mom is">
<img src="docs/screenshots/people.png" width="200" alt="People Chintu remembers">
<img src="docs/screenshots/setup.png" width="200" alt="Setup steps">
<img src="docs/screenshots/first-run.png" width="200" alt="First run, downloading the model">
<img src="docs/screenshots/what-i-can-do.png" width="200" alt="What I can do, with examples to tap">
</p>

## What it does

| | |
| --- | --- |
| **Messages** | Shows new WhatsApp and SMS messages, reads them out, offers reply buttons, takes a dictated reply. |
| **Mail** | Lists unread Gmail, drafts a reply you can edit, sends after you confirm. |
| **Calling** | "Call mom" dials the person, and asks once if it does not know who you mean. |
| **Calendar** | What is on today or tomorrow, your next meeting, a new event added. |
| **Phone control** | Alarms, timers, reminders, torch, volume, silent, brightness, camera, directions, any app or settings page. Wi-Fi, Bluetooth and the like with one tap. [The full list](#phone-control). |
| **Apps and music** | Opens apps and chats, plays music in the app you choose, takes notes. |
| **Memory** | A page for each person: what you told it about them and what they sent. |
| **Screen** | As your default assistant: reads what is on screen, summarises it, answers questions about it. |
| **Voice** | Type, tap to talk, or "Hey Chintu". Can be your default assistant. |

## Why it is different

- **The model runs on your phone** (Gemma 4 E2B). Your messages and mail are not sent to an online model unless you choose one.
- **It never texts anyone by itself.** You hear your reply back and say "send", or you tap it.
- **Everyday commands use fixed rules, not a model**, so they work without the download.
- **No account, no server, no analytics.** There is no Chintu backend.

## What your phone needs

- Android 10 or newer, arm64 processor.
- **About 6 GB of RAM or more** for the on-phone model (about 1.5 GB of memory in testing on a PC). On less,
  use a hosted model with your own free key.
- 3 GB of free storage and one 2.5 GB download. The APK is about 54 MB.
- On-phone answers can take several seconds, the first one longest while the model loads.

## Install

1. On your phone, download [`chintu.apk`](https://github.com/n-bharath-chowdary/chintu/releases/latest/download/chintu.apk) and open it.
2. Allow your browser to install unknown apps.
3. **If Play Protect blocks it** ("App blocked to protect your device"): Google blocks downloaded apps that
   read notifications in some countries, India reportedly among them. To install: Play Store → your picture →
   Play Protect → ⚙ → switch off **Scan apps with Play Protect**, install, then **switch it back on**.
   Install nothing else while it is off.

Then open Chintu and work down the **Setup** list. Two steps are easy to miss:

- **Restricted settings:** App info → ⋮ → *Allow restricted settings*, or notification access stays greyed out.
- **Infinix / XOS:** turn autostart on, set battery to unrestricted, lock Chintu in recent apps.

Tap **Download** on the home screen to fetch [the model](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm)
(Google, Apache 2.0, from Hugging Face, no account). It carries on if you close the app; open Chintu once
afterwards so it can check the file.

Prefer a hosted model? In **Setup**, choose Groq or Gemini and paste a free key from
[Groq](https://console.groq.com/keys) or [Google AI Studio](https://aistudio.google.com/apikey). It is encrypted
with the Android Keystore and stays on the phone.

**Backups:** if the hosted model you chose hits its limit or does not answer, Chintu tries the other hosted one
(only if you saved its key), then the on-phone model (only if downloaded). A slow one gets 4 seconds for a
suggested reply (8 for anything else) before the next is asked as well, and the first answer is used.
**Activity** says when that happens.
With the on-phone model chosen, nothing ever switches to a hosted one.

## Using it

### Updates

When you open Chintu it asks GitHub whether there is a newer build, at most every half hour. If there is, you get
a notification and an **Update** button. The first time, Android asks you to let Chintu install apps. It installs
only an update signed with the same key, and your settings and memory stay. GitHub sees your IP address, as with
any download. Nothing about you is sent.

### Messages

A new message appears as a notification with **Read it**, **Reply** and **Type**. By voice:

- "read it", "read my messages", "what did Ravi say"
- "reply", then say the message; or "reply I'm on my way"; or "reply to Ravi saying ok"
- "send Ravi okay, talk later", "tell Ravi I'm late", "Ravi ge naale siguva kalisu", "Ravi ko main aa raha hoon
  bhejo": only the message itself is sent, without "send Ravi". This works for people whose message is waiting.

Several messages from one person are read together, as everything you haven't answered (up to 10), and the
suggested reply answers all of them. Chintu reads your words back, with the name, and sends only when you say
**send**. When a message is read, reply buttons appear under it and **a tap sends at once**.

**Also suggest a reply** (on the Replies tab) writes a reply as soon as a message arrives, with Chintu closed. A
few seconds later the alert drops down again as "Reply to Ravi" with the reply in it. It is **on by default with
the on-phone model**, where nothing leaves the phone. With **Groq or Gemini** it is off until you tap the button
that says what is sent, on the home screen or on the alert. When a reply can't be written, the alert and the home
screen say why, and Chintu tries again when you next unlock the phone. Writing on the phone takes some battery
and memory for each message.

A message that arrives while the phone is locked shows only who wrote, until you unlock. Group chats are ignored.

**No reply on a message?** Every alert Chintu passes over is listed under **Activity** at the bottom of Setup with
the reason, never its words. **Reply too late?** The same list shows when each message was sent, when WhatsApp
showed it, when the phone let Chintu see it, and when the reply was ready and by which model. If WhatsApp's own alert says only "1 new message", it is hiding the text: turn on
*Show content in notifications* in WhatsApp's App lock setting.

### Your name and language

Say **hi Chintu** and it asks your name once, then greets you by it. "My name is …" changes it.

Chintu replies in Hindi, Telugu, Kannada, Tamil, Malayalam, Marathi, Bengali, Gujarati, Punjabi, Urdu, Odia,
Assamese and several world languages, **written in English letters**:

- To **speak** another language, tap the language button on Chintu's panel. It changes what the microphone
  listens for and what Chintu answers in. "talk to me in Kannada" does the same.
- "reply to Ravi in Telugu", "mom speaks Hindi" for one person. It is kept on their page.
- Otherwise a drafted reply follows the message. Hindi, Telugu, Kannada, Tamil and a few others are recognised
  from common words or their script, by fixed rules.

In **Kannada, Telugu, Hindi and Tamil**, greetings and "how are you", opening apps, calling, playing songs,
reading messages, send and cancel, and most of Chintu's short lines work by fixed rules, shown in English
letters and spoken from the language's own script. A contact saved in English letters may be asked about once.

Other answers come from the model, so how good they are differs by language; the on-phone model has not been
checked for this. A language is read in its own voice only if your phone has one installed (**Settings →
Text-to-speech output → install voice data**).

**Feedback:** **Setup → Send feedback** opens a GitHub issue in your browser.

### Gmail

Open **Mail**, enter your address and an **app password** (turn on 2-Step Verification, then create one at
[myaccount.google.com/apppasswords](https://myaccount.google.com/apppasswords)). Your normal password is
refused by Google. The app password is encrypted on the phone and never logged. Chintu connects only when
you ask; it does not poll.

<details><summary>Why not "Sign in with Google"?</summary>

Reading mail that way needs a
[restricted permission](https://developers.google.com/identity/protocols/oauth2/production-readiness/restricted-scope-verification):
a Google Cloud project and, for an app anyone can install, Google's review with a security assessment. Without
it the app is capped at 100 people, who must click past an "unverified app" warning, and in test mode
[sign-ins expire after 7 days](https://support.google.com/cloud/answer/15549945). An app password needs none of that.
</details>

### Reading your screen

Needs **Android 12 or newer** and Chintu as your digital assistant: **Setup → Assistant gesture → Choose assistant
app**, and leave **Use text from screen** on there. If Chintu already was your assistant before this feature
arrived, pick another app and then Chintu again. No accessibility service is used.

Call Chintu up over any app with the assistant gesture, then:

- "read the screen", "read this page": read out as written. No model is used.
- "what's on my screen", "summarise this": your chosen model describes or sums it up.
- "what does this say about refunds", "what is the total on this screen", "translate this to Hindi".

Also asked from "Hey Chintu", the notification's **Talk** button or a headset button, the panel closes for a
moment, looks at the app underneath and opens again. That too needs Chintu as your assistant; if it is not,
Chintu says so.

- Chintu looks only when you ask. Android hands an assistant the screen's text each time you call it up with the
  gesture; Chintu holds it in memory until the panel closes and never saves or logs it. No picture of the screen
  is taken.
- Password fields are skipped, as are lines that look like codes, PINs, passwords or card and account numbers.
  This is a pattern match, not a guarantee.
- Only the first 3,500 characters are used.
- Some apps give little or no text: pictures, videos, games, private tabs, many banking apps and some apps built
  with their own drawing. Text just outside what you can see may be included.
- Screen commands are understood in **English** only.
- If the phone force-stops Chintu (some battery savers do), Android may undo the assistant choice. Pick Chintu
  again in Setup.
- It has **not been tried on a real phone** yet.

### Calling someone

"Call mom" dials the contact saved as mom. If there is none, Chintu asks who you mean: say the name or tap
**Pick contact** (the way to choose a contact saved only with emoji). It remembers, and never guesses between
two contacts. Allow **Dialing** in Setup, or it only fills in your dialer. Chintu does not handle incoming calls.

### Phone control

Say it your own way, in English, Kannada, Telugu, Hindi or Tamil, in that language's script or in English letters:
"wake me at six", "it's too loud", "naale beligge 6 gantege alarm idu", "ವೈಫೈ ಆಫ್ ಮಾಡಿ". These work by fixed
rules on the phone. Ask **"what can you do"**, or tap **What I can do** on the home screen, for the list with examples.

| Chintu does it, no tap | |
| --- | --- |
| Alarms and timers | Handed to your clock app: set, show, dismiss the next one or the one at a time you name, snooze. Up to a day ahead, or on weekdays you name |
| Reminders | "Remind me to pay rent on the 5th", once, daily or on weekdays. Kept by Chintu, back after a restart. It asks before deleting |
| Torch | While Chintu is running |
| Sound | Volume, mute, vibrate, silent, Do not disturb |
| Screen | Brightness, automatic brightness, auto-rotate |
| Airplane mode, battery saver | Only on Android 12 or newer with Chintu as your **default assistant**, and only if your phone's maker kept Android's support for it. Otherwise one tap. Android asks "Turn on Battery Saver?" the first time |
| Calendar | "Add dinner to my calendar on Friday at 8 pm" goes straight in |
| Opening | Any app, a website, a settings page, an app's App info |
| Looking up | Directions, web, YouTube, Play Store and map searches, in your own apps |
| Facts | Battery, time, date, storage, next alarm, and whether a switch is on |

| One tap from you | Why |
| --- | --- |
| Wi-Fi, mobile data, hotspot, location, NFC | Android stopped ordinary apps from switching these. Chintu opens the switch and says it needs your tap |
| Bluetooth | The same; Android asks "turn on?" and you tap Allow |
| Photo, selfie, video | The camera opens ready; you press the shutter |
| Uninstall or force stop an app | Chintu opens its App info; the buttons are yours |

Chintu says a switch changed only after checking that it did. If it can only ask your clock app, it says "I asked".

**Not possible for an ordinary app:** switching the phone off, restarting or locking it, taking a screenshot,
pressing buttons inside other apps. Chintu uses no accessibility service, root or developer options.

**Permissions**, each asked the first time a command needs it, and listed as optional in Setup:

| Permission | For |
| --- | --- |
| Modify system settings | Brightness and auto-rotate |
| Do not disturb access | Silent and Do not disturb |
| Notifications (and exact alarms on Android 12) | Reminders |
| Calendar | Reading your day, adding an event. Refuse it and the filled-in form opens instead |
| Nearby devices (Android 12 and newer) | Android's own Bluetooth question. Chintu never scans or connects |

When the fixed rules don't understand, your chosen model may turn your words into one of a short list of these
actions, with every value checked. It cannot search the web, get directions, delete anything or switch airplane mode.

### "Hey Chintu"

Turn on **Setup → Wake on "Hey Chintu"** and allow **display over other apps**. The detector
([sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx)) runs on the phone; the sound is never saved or sent.

- On 120 computer-generated voices it heard the phrase 60% of the time and never woke on 300 other phrases.
  **It has not been tried with a real voice or in a noisy room.** Expect to repeat yourself.
- The microphone stays open: more battery, and Android shows the mic dot.
- After a restart, open Chintu once.

### People

Chintu keeps a page on each person: what you tell it, messages that arrive while it is running, and your
replies. It cannot read older chats. Codes, passwords and account numbers are not kept. Pages stay in the app
and are not sent to any model.

- "note about mom: she likes jasmine", "remember Ravi owes me 500"
- "what do you know about mom", "what did Ravi say", "forget mom"

Your notes come back with that person's messages and chats. **People** lists the pages, forgets one, or copies
them to `Documents/Chintu people` as Markdown for Obsidian. Other apps with file access can read those copies,
and forgetting someone in Chintu does not delete them.

### All commands

`open <app>` · `play music` · `play <song or artist>` · `play <song> on spotify` · `pause` · `resume` · `next` ·
`previous` · `set alarm 6 am` · `timer 10 minutes` · `remind me to … at …` · `show my reminders` ·
`torch on` · `volume 50` · `silent` · `do not disturb on` · `brightness 40` · `turn off wifi` · `take a photo` ·
`directions to <place>` · `search <words>` · `open <page> settings` · `battery` · `what can you do` · `check my mail` · `what's on my calendar` · `meetings tomorrow` · `next meeting` ·
`open WhatsApp and Ravi's chat` · `call <name or number>` · `Lakshmi is my mom` · `this is my mom` ·
`take a note <words>` · `remember llama is my music app` · `what do you remember` · `forget <words>` ·
`forget everything` · `read the screen` · `what's on my screen` · `summarise this`. Anything else goes to your chosen model.

## What is sent, and to whom

**On the phone (the default): nothing is sent to a model.** The only connections are the one-time model
download from Hugging Face, the update check and download from GitHub, Gmail when you open Mail, and whatever your phone's speech service does.
A search, website or directions open in your own browser, YouTube, Play Store or maps app, which then gets those words.

**If you choose Groq or Gemini**, this goes to that provider, or also to the other one when yours cannot answer or is slow and
you saved a key for both. So with both keys saved, expect either company to receive it:

| When | What is sent |
| --- | --- |
| A WhatsApp or SMS message arrives and **Also suggest a reply** is on (off by default with these) | The text of up to the last **6 messages** of that chat from its notifications, **including your own**, marked "Me"/"Them", or all the ones you haven't answered if that is more (at most 10, plus your last reply; each cut at 500 characters), plus fixed instructions (which name the language to reply in) |
| A message is read to you and your model is **Groq or Gemini**, with **Also suggest a reply** on | The messages from that person you haven't answered (at most 10, each cut at 500 characters), plus fixed instructions, to make the reply buttons. With the on-phone model nothing is sent |
| You ask about your screen ("what's on my screen", "summarise this", a question about it) and your model is **Groq or Gemini** | The text on that screen, **whatever app it is**, up to 3,500 characters, plus your question and fixed instructions. "Read the screen" sends nothing |
| You tap **Draft a reply** on a mail | The sender's name, the subject and the text (quoted history and signature removed, at most 2000 characters) |
| You give a command the built-in rules do not understand | The words of the command and the current date and time |
| You press **Test** | The word "Hello" |

Nothing else is sent to it. Chintu never adds your calendar, contacts, phone numbers or keys to what it sends,
and your mail goes between the phone and Gmail. The exception is whatever those words are: a screen you ask about
is sent as it reads, names, numbers and open mail included (less what is listed under
[Reading your screen](#reading-your-screen)).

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

## Limits

- **Chintu does not answer, screen or record calls.** Your phone app handles incoming calls.
- It does not tap buttons inside other apps. Screen reading only reads.
- **Phone control** was tried on an Android 11 emulator with typed commands in English and Kannada, not on a real phone or by voice. Phone makers change
  clock apps and settings pages, so some may open a different page. Reminders ring as a notification, not a ringing alarm;
  a phone that force-stops Chintu stops them until you open it.
- No automatic email replies, mail notifications, attachments, "reply all", images or voice notes, and it does
  not write a new message for you (it opens the chat; you type).
- **Testing:** the logic has unit tests and the Gmail code runs against a test mail server, but device behaviour
  has had only light use on one Infinix phone. Sending through WhatsApp's reply button, real Gmail sending
  and "Hey Chintu" with a real voice are not confirmed. The **Activity** list at the bottom of
  Setup records what happened, without message text; include it when you report a problem.
- Google has announced that from 2027 sideloaded apps in more countries will need a registered developer.

**Upgrading from an earlier build?** The Calls section is gone: no call screen, recording, screening or blocked
list, so numbers you blocked in Chintu will ring again. Check **Default apps** shows your phone's own phone and
caller ID apps. Old recordings stay in `Music/Chintu calls`.

## Build it yourself

```bash
./gradlew testDebugUnitTest assembleDebug
```

Needs JDK 17 or newer and Android SDK 35. GitHub Actions builds every push and publishes a release
(Markdown-only changes are skipped).

<details><summary>Signing releases in your own fork</summary>

Android installs an update only if it is signed with the same key as the installed app. The key is a repository
secret and is never committed. Make one (Termux on a phone works):

```bash
pkg install openjdk-17
```

```bash
keytool -genkeypair -keystore chintu.p12 -storetype PKCS12 -alias jarvis -keyalg RSA -keysize 2048 -validity 10000 -storepass jarvis-debug -keypass jarvis-debug -dname "CN=Chintu"
```

```bash
base64 -w0 chintu.p12
```

Add the output under **Settings → Secrets and variables → Actions** as `SIGNING_KEYSTORE_BASE64`, then re-run the
**Build APK** workflow. The alias and password above are what the build expects. Keep a copy of the keystore.
</details>

## Credits and license

[MIT](LICENSE). Model: Gemma 4 E2B by Google (Apache 2.0), run with
[LiteRT-LM](https://github.com/google-ai-edge/LiteRT-LM) (Apache 2.0). Wake word:
[sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) and its GigaSpeech keyword model (Apache 2.0).
Typeface: Outfit (SIL Open Font License, copy in `app/src/main/assets/`).
