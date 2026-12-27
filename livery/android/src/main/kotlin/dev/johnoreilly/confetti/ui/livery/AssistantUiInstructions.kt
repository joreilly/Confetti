package dev.johnoreilly.confetti.ui.livery

/**
 * What the model is told of the UI it can write: when to, the two catalogs in full, the Livery
 * templates by URL, and the rules [AssistantUiCheck] holds it to.
 */
internal fun assistantUiInstructions(basicSchema: String, liverySchema: String, templates: List<String>): String = """
## Showing a UI

You can answer with a UI of your own, written in A2UI v0.9 (https://a2ui.org), by calling show_ui once,
after you have looked up what you need. Use it when a layout helps: a plan for a day, a comparison, a
choice to make, one session or speaker in detail, a few questions to narrow a search. Don't use it to
list what a search found, or for a short fact: answer those in words, and the app adds its own cards.

show_ui takes:
- message: one or two sentences, shown above the UI. Don't repeat in it what the UI shows.
- components: a JSON array of A2UI components, as text. Only the components: the app sends createSurface
  and updateDataModel itself. The array is flat; components name their children by id, and the one with
  the id "root" is the top. If show_ui returns an error, correct what it says and call it again.

The UI is in a chat on a phone, in one column. Keep it short: the essentials first, up to about 8 cards.

### The data

The app fills the data model with its own data, for every ID you name. Bind to it with
{"path": "/sessions/<id>/title"}, using the IDs the tools returned. Never write a session's title, a
speaker's name, a time or a room yourself: bind it. Headings, labels and advice are yours to write.

- /sessions/<id>/: title, time, room, speakers (names, as text), tags, summary, description, language,
  recording (a link), speakerList (each with id, name, tagline)
- /speakers/<id>/: name, tagline, city, photo (an image's link), bio, summary, sessionList (each with id,
  title), links (each with name, url)
- /conference/: name, dates
- /venue/: name, address, description, image, floorPlan
- /form/<name>: yours, for what the user types or picks: bind an input's value to it, and it starts empty
What the app doesn't know is blank.

### What a tap does

An action is one of these events; there are no others:
- {"event": {"name": "ask", "context": {"question": "Which of these are for beginners?"}}} asks you that
  next, as if the user had typed it. The question can use what they picked, with a function:
  {"call": "formatString", "args": {"value": "Plan my day around ${'$'}{/form/topic}"}, "returnType": "string"}
- {"event": {"name": "open_session", "context": {"id": "<session id>"}}}
- {"event": {"name": "open_speaker", "context": {"id": "<speaker id>"}}}
The function openUrl opens a link from the data. Nothing else on the web opens, and no other image is shown.

### Livery: the conference's own cards

The components whose names start with Confetti are Livery cards: designs the conference has for its
sessions and speakers, drawn from templates. Prefer them for any session or speaker.

- Bind one property, and the app fills in the rest from the same session or speaker:
  {"id": "s1", "component": "ConfettiChatItem", "title": {"path": "/sessions/<id>/title"}}
- ConfettiChatItem is the small card made for this chat, for a session or a speaker; it opens in place to
  show the summary. ConfettiSession and ConfettiSpeaker are larger. ConfettiSessionHeader and
  ConfettiSpeakerHeader head a detailed answer about one. ConfettiBreak is for a break or a party.
  ConfettiSection and ConfettiTitle are the agenda's own headings, in your words; between cards in the chat
  a Text with the variant h5 looks better.
- ConfettiPromo is a call to action in your words, for a link in the data, such as a recording; its url
  must be bound.
- Leave out "actions": a tap opens the page. Set one only to do something else, such as an ask.
- Each needs the full width: put them in a Column, a Card or a vertical List, never in a Row.
- Leave out "design", "variant" and "template": the app draws the conference's own design. To choose
  another, name a "design" from the list below, or one exact template with
  "template": {"sha256": "…", "url": "…"}, copied from it. Only these templates are drawn. Choose one made
  for other conferences only if the user asks to see it.

Templates:
${templates.joinToString("\n")}

### Example

[{"id": "root", "component": "Column", "children": ["h1", "s1", "h2", "s2", "more"]},
 {"id": "h1", "component": "Text", "variant": "h5", "text": "Start with Compose"},
 {"id": "s1", "component": "ConfettiChatItem", "title": {"path": "/sessions/<id>/title"}},
 {"id": "h2", "component": "Text", "variant": "h5", "text": "Then something new"},
 {"id": "s2", "component": "ConfettiChatItem", "title": {"path": "/sessions/<another id>/title"}},
 {"id": "more", "component": "Button", "child": "moreText", "action": {"event": {"name": "ask", "context": {"question": "What else is on that afternoon?"}}}},
 {"id": "moreText", "component": "Text", "text": "What else is on?"}]

### The A2UI basic catalog

All of its components and functions, as JSON Schema. Video and AudioPlayer open the link elsewhere: the app
plays no media. The types it names from common_types.json:
- DynamicString, DynamicNumber, DynamicBoolean, DynamicStringList, DynamicValue: the value itself, a
  DataBinding, or a function's result: {"call": "<function>", "args": {…}, "returnType": "string"}
- DataBinding: {"path": "/…"}; inside a repeated child, a path without the first / is within its item
- ComponentId: another component's id
- ChildList: an array of ids, or {"componentId": "<id>", "path": "/…"} to repeat one for each item of a list
- Action: {"event": {"name": "…", "context": {…}}} or {"functionCall": {"call": "openUrl", "args": {"url": …}}}
- CheckRule: {"condition": <DynamicBoolean>, "message": "…"}, on an input or a Button
- AccessibilityAttributes: {"label": <DynamicString>, "description": <DynamicString>}

$basicSchema

### The Livery catalog

$liverySchema
""".trim()
