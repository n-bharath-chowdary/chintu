# Chintu: the plan

This replaces the "Jarvis" name and widens the v1 brief. Build session: follow this file.

## What it is
An open-source Android personal assistant. Anyone installs the APK from GitHub Releases. Rename Jarvis to Chintu everywhere.

## Features, in order
1. WhatsApp and SMS: read, draft, reply. Open apps, play music.
2. Gmail: read, draft, reply over IMAP/SMTP with a Google **app password** (needs 2-step verification). Encrypted on the phone, never logged or committed.
3. Calendar and meetings. An app password does not cover calendar: use the phone's own calendar provider.
4. Calls: dial people by name ("call mom"). Answering and screening were tried and removed at the owner's request (2026-12-25).

Replies are drafted for approval. Automatic sending is opt-in, per contact.

## Model
- A small LLM, tuned to our tasks: start with a tight system prompt, a few examples and a hard output token limit; fine-tune later only if that is not enough (no paid training without asking).
- **By default the model runs on the phone** (Gemma 4 E2B, downloaded once, 2.5 GB). Owner's decision, accepting the cost in storage, RAM and battery.
- Hosted providers (Groq, Gemini) stay as options, each with the user's own free API key. Keep the provider swappable.
- Never fall back from the phone to a hosted model on its own.
- With a hosted model chosen: if it hits a limit or does not answer, try the other hosted one (only with its own key saved), then the phone. Owner's decision.

## Style
Every reply and explanation is short, crisp and to the point. Fewer tokens.

## Stay light
The phone must not kill the app or drain: event-driven, no polling, small APK. The microphone stays off unless the owner turns on "Hey Chintu" (owner asked for it, 2026-12-25).

## Privacy
Data stays on the phone. Only if the user chooses a hosted provider is text sent to it. The README says exactly what is sent.

## Public
The owner asked to make it public (2026-12-25).
