# Jarvis (Fabric 1.21.11, client-side)

Hold the push-to-talk key (default: the Ñ key), talk, release. Your voice goes to Google's Gemini API and the answer
appears in chat (and is read out loud on Windows).

## Setup
1. Put `jarvis-1.0.0.jar` in `.minecraft/mods` and launch the game once, then close it.
2. Open `.minecraft/config/jarvis.json` in Notepad and replace `PASTE_YOUR_KEY_HERE` with your Gemini API key. Save.
3. Launch again, join a world, hold Ñ and talk.

Needs Fabric Loader for 1.21.11. Does not need Fabric API.

## Config (config/jarvis.json)
- `geminiApiKey`: your key. Never share this file or upload it anywhere.
- `model`: Gemini model name. If you get a "not found" error, set a current one from Google AI Studio.
- `pushToTalkKey`: GLFW key code. 59 = Ñ on a Spanish keyboard. Other examples: 86 = V, 71 = G, 82 = R.
- `speakAnswers`: read answers out loud (Windows only).
- `sendGameContext`: also send your position, health, held item and time of day with each question.
- `maxRecordSeconds`: cap on one recording.

Audio is only recorded while you hold the key, and only sent to Gemini when you release it.
