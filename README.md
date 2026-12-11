# Telde Days

Android app with a home-screen widget that counts down to the next thing in your calendar you can look forward to: "in 12 days · Concert in Paris".

Privacy-focussed opensource slopware made in the Netherlands.

- Reads your **Nextcloud calendar** (CalDAV, read-only; log in through Nextcloud's own login page)
- Your own **Ollama** AI picks the events that are fun, skips chores, work and dentist visits, and rewrites cryptic titles ("Flight AB123, LHR->CDG / X7Y8Z9" becomes "Flight to Paris")
- Tell the AI what you do and don't look forward to
- Tap an event to mark it fun or not fun yourself
- Widget updates by itself every few hours and at midnight
- English, Dutch or Japanese
- No tracking, no ads; your calendar only goes to your own Nextcloud and your own Ollama server

**Install:** download the APK from Releases (Android 8.0+).
**Build:** `./gradlew assembleDebug`

> ℹ️ The programs I publish are always free and open source. I generate them with AI for no other reason than that I need and use the app myself. I publish them so anyone who wants to can use them too. Because I don't know anything about programming, I probably won't accept merge requests, but feel free to fork the project and make something beautiful out of it.

License: [GPL-3.0](LICENSE)
