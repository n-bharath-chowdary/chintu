# Chintu: the plan

This replaces the "Jarvis" name and widens the v1 brief. Build session: follow this file.

## What it is
An open-source Android personal assistant. Anyone installs the APK from GitHub Releases. Rename Jarvis to Chintu everywhere.

## Features, in order
1. WhatsApp and SMS: read, draft, reply. Open apps, play music.
2. Gmail: read, draft, reply over IMAP/SMTP with a Google **app password** (needs 2-step verification). Encrypted on the phone, never logged or committed.
3. Calendar and meetings. An app password does not cover calendar: use the phone's own calendar provider.
4. Calls: screen, reject with a text, announce the caller. Before promising spoken answering, check what Android allows without root and say so.

Replies are drafted for approval. Automatic sending is opt-in, per contact.

## Model
- A small LLM, tuned to our tasks: start with a tight system prompt, a few examples and a hard output token limit; fine-tune later only if that is not enough (no paid training without asking).
- Each user brings their own free API key. Keep the provider swappable.
- A hosted model by default: running one on the phone costs RAM and battery.

## Style
Every reply and explanation is short, crisp and to the point. Fewer tokens.

## Stay light
The phone must not kill the app or drain: event-driven, no polling, no always-on microphone, small APK.

## Privacy
Data stays on the phone except the text sent to the chosen LLM provider. The README says exactly what is sent.

## Not yet
The repository stays private until the owner says to make it public.
