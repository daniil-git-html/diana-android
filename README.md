# D.I.A.N.A.

**Persistent Android overlay companion** — a screen character that lives on top of every app, reacts to what's happening on your phone in real time, and speaks contextual phrases based on mood, time of day, battery state, notifications, app usage, and more.

Built entirely on-device — no desktop, no Android Studio. Just a phone, [AIDE](https://play.google.com/store/apps/details?id=com.aide.ui), Termux, and Gemini CLI.

## What is this, really?

At its core, DIANA is an Android **foreground service + overlay window** framework: a persistent character rendered above every other app, with a full event pipeline (screen on/off, battery, notifications, sensors, app-switch detection, network state) feeding into a mood/state engine that decides what to say and how to animate.

That architecture is the actual value here — the "cute companion" part is just one possible skin on top of it.

## What you could build from this

This project is a reasonable starting point for:

- **A JARVIS-style personal assistant overlay** — swap the mood/phrase engine for actual voice command handling, hook the existing notification/app-usage pipeline into a real assistant backend, and you have persistent on-screen presence + system awareness already wired up.
- **A system status HUD** — the battery/RAM/temperature/network monitoring code (`checkSystemState()` in `MainService.java`) is already there; strip the personality layer and you get a lightweight always-on system monitor.
- **A habit/usage-tracking companion** — `MemoryManager.java` already logs app usage, screen time, and behavioral patterns locally; this could become a digital wellbeing tool with a different presentation layer.
- **A different character entirely** — the sprite system, animation state machine, and bubble/speech system are decoupled enough from the "DIANA" personality that reskinning is mostly an asset-swap exercise.

The Groq API integration (`GeminiClient.java`) is used here for lightweight behavioral parameter inference (mood, response frequency) rather than full conversational AI — swapping in a proper LLM-driven assistant loop is a natural next step if you want actual JARVIS-like capability.

## Stack

- **Java only** — no Kotlin, no lambdas (anonymous classes throughout, for AIDE compatibility)
- minSdk 24, targetSdk 33
- WebView-based JARVIS-style UI (`assets/index.html`) for the main app screen
- Groq API (`llama-3.1-8b-instant`) for runtime behavioral inference
- No external dependencies beyond standard Android/Java/org.json

## Architecture

| File | Responsibility |
|---|---|
| `MainService.java` | Foreground service, overlay rendering, touch handling, event system, mood engine |
| `MainActivity.java` | WebView host + JS bridge for the main UI |
| `DianaResponseManager.java` / `PhraseManager.java` | Phrase selection logic and dynamic phrase storage |
| `MemoryManager.java` | Local behavioral logging, habit detection, daily profile building |
| `GeminiClient.java` | Groq API client for mood/behavior analysis |
| `EventType.java` | Enum of all system events the character can react to |

## ⚠️ Project status: unfinished, use as a reference

This is a personal hobby project, developed entirely on a rooted-free Android phone. It is **not a polished consumer app** and has known rough edges:

- Touch-drag detection has edge cases on certain swipe directions
- Screen-time statistics accuracy needs improvement
- Some fallback phrases still read as robotic rather than natural
- The settings screen visual style doesn't fully match the main UI yet
- App-reaction coverage is limited to a handful of package categories

None of this is fundamental — it's the kind of polish that comes from someone actually building on top of it. **Pull requests, forks, and "I turned this into something else" stories are all welcome.**

## License

MIT — see [LICENSE](LICENSE). Do whatever you want with it.
