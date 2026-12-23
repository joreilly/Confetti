# Confetti 🎊

![kotlin-version](https://img.shields.io/badge/kotlin-2.5.0-blue?logo=kotlin)

[<img src="https://upload.wikimedia.org/wikipedia/commons/7/78/Google_Play_Store_badge_EN.svg"
alt="Get it on Google Play Store"
height="80">](https://play.google.com/store/apps/details?id=dev.johnoreilly.confetti)
[<img src="https://developer.apple.com/assets/elements/badges/download-on-the-app-store.svg"
alt="Get it on App Store"
height="80">](https://apps.apple.com/us/app/confetti/id1660211390)

Kotlin/Compose Multiplatform GraphQL project (backend and clients) to allow viewing of conference information for a range of conferences.

Includes:

- Compose Multiplatform (CMP) clients (Android, Desktop and Web)
- Compose for Wear OS client (contributed by https://github.com/yschimke)
- Android Auto and Automotive OS (contributed by https://github.com/cmota)
- Android TV client (`tvApp`): a "now and next" display for a hallway (every room) or a single room, set up once with the remote
- [Apollo GraphQL](https://github.com/apollographql/apollo-kotlin) based Kotlin Multiplatform shared
  code
- GraphQL backend

### Contributors

<a href="https://github.com/joreilly/confetti/graphs/contributors">
  <img src="https://contrib.rocks/image?repo=joreilly/confetti" />
</a>

### Related posts

* [Swift/Kotlin ViewModel alignment in a Kotlin Multiplatform project](https://johnoreilly.dev/posts/swift-kotlin-viewmodel-kmm-comparison/)
* [Using KMM-ViewModel library to share VM between iOS and Android](https://johnoreilly.dev/posts/kmm-viewmodel/)
* [Consuming Compose for iOS in a SwiftUI application](https://johnoreilly.dev/posts/swiftui-compose-ios/)
* [Adding embeddings/RAG support to the Koog-based AI agent in Confetti](https://johnoreilly.dev/posts/confetti-koog-rag/)
* [On-device embeddings with EmbeddingGemma 2 in the Koog-based Confetti AI agent](https://johnoreilly.dev/posts/confetti-embeddinggemma2/)


### Building

Use Android Studio/IntelliJ to build/run the Android client (requires a recent
Android Studio release supporting AGP 9.1).
Requires Xcode 26 or later for the iOS client (Apple silicon only — the Intel
simulator target was removed).
JDK 17+ is required.

### UI tests

There's a [Maestro](https://maestro.mobile.dev/) UI test flow shared by the Android and iOS clients, run by CI on
an emulator and a simulator (e.g. `maestro test -e APP_ID=dev.johnoreilly.confetti maestro/Confetti.flow`).

### Screenshots


<img width="434" alt="Screenshot 2024-11-30 at 18 48 39" src="https://github.com/user-attachments/assets/7d63470b-1965-4d67-940f-0ab1791d52a2">



![Tablet Screenshot of Confetti](https://user-images.githubusercontent.com/6302/227476725-edd577f5-2abd-4660-a777-decef84fbb9b.png)


<img width="500" alt="Wear Screenshots of Confetti screens" src="https://raw.githubusercontent.com/joreilly/Confetti/aaa91c53098754de5c568ec6611b7ab237d23bcb/wearApp/images/wearScreenshots.png">

<img width="1356" alt="Screenshot 2024-03-30 at 19 46 48" src="https://github.com/joreilly/Confetti/assets/6302/0777a9d9-e620-4feb-9e28-a00f01978c1c">

<img src="androidApp/snapshot/walkthroughAndroidAuto.gif" alt="Walkthrough of Confetti running on Android Auto" />

<img src="automotiveApp/snapshot/walkthroughAndroidAutomotive.gif" alt="Walkthrough of Confetti running on Android Automotive" />


### Gemini functionality

Gemini based talk recommendations for particuar conference are included in the mobile clients (if `gemini_api_key` configured in `local.properties`).  Desktop client allows free entry of query.

<img width="1033" alt="Screenshot 2024-02-25 at 09 58 16" src="https://github.com/joreilly/Confetti/assets/6302/ac624a44-4b0b-4a1d-b58b-4ce172b6f3cd">


### Assistant in the web app

The web app (`compose-web`) shows the conference assistant in desktop Chrome, where the browser has a model built in
(the [Prompt API](https://github.com/webmachinelearning/prompt-api)). It is Chrome's model, not Confetti's: Chrome
downloads it once, after asking the visitor, and shares it between every site that uses it. It runs on the visitor's
computer, so there is no key, no cost and no question sent to a server. Other browsers don't
show the assistant. Under an answer, sessions are [A2UI](https://a2ui.org) surfaces drawn with Confetti's Livery
designs (`a2ui-cards.mjs`), over https only: on `http://localhost` the app's own cards show instead.

### Tools for the visitor's own agent (WebMCP)

Where the browser has [WebMCP](https://github.com/webmachinelearning/webmcp), the web app offers the visitor's agent
four tools (`ConferenceTools`): `list_conferences`, `search_sessions`, `search_speakers` and `open_session`, which
shows a session in the app. None of them change bookmarks or an account.

To try them, run `./gradlew :compose-web:wasmJsBrowserDevelopmentRun`, then use one of these with `http://localhost:8080`:

- **Claude Code**, or another MCP client, through
  [Chrome DevTools MCP](https://github.com/ChromeDevTools/chrome-devtools-mcp), which needs Chrome 150 or later:

  ```
  claude mcp add confetti-chrome -- npx chrome-devtools-mcp@latest --isolated --categoryExperimentalWebmcp --chromeArg=--enable-features=WebMCP
  ```

  Then ask: "Open http://localhost:8080 and use the page's WebMCP tools to find a talk on Compose at the latest
  droidcon London, and open it."

  With Chrome from Flatpak, start it yourself with a profile of its own and `--enable-features=WebMCP
  --remote-debugging-port=9333`, and give the server `--browserUrl http://127.0.0.1:9333` in place of `--isolated`
  and `--chromeArg`.
- **ChatGPT's desktop app** (macOS, Windows and Linux): open the page in its built-in browser and ask the same.
- **By hand**: turn on `chrome://flags/#enable-webmcp-testing` in Chrome, and in the page's console run
  `await document.modelContext.getTools()`.

In Chrome, visitors only get the tools with that flag, until the site joins the
[origin trial](https://developer.chrome.com/blog/ai-webmcp-origin-trial).

### API

The API is available at https://confetti-app.dev/graphql ([IDE](https://confetti-app.dev/playground)).
You can query the list of conferences with `conferences.id` and chose what conference to query by
passing a `"conference"` HTTP header 

