/*
 * The assistant's answer cards as A2UI: each card is a surface of one component, the
 * `confetti/chat-item@1` contract's, which Livery draws with the conference catalog's design. The
 * app writes the A2UI messages from its own data, never the model, so a card can't show a session
 * that doesn't exist. Loaded with the first card (see A2uiCards.kt).
 */
import '@a2ui/lit/v0_9';
import { MessageProcessor } from '@a2ui/web_core/v0_9';
import { LiverySession, RcCanvasPlayer, liveryCatalog } from '@yschimke/livery-a2ui';
// Named here so webpack bundles it: the package itself loads it by URL, which leaves its imports out.
import * as liveryWeb from '@yschimke/livery-a2ui/livery-web/livery-livery-web.mjs';

const VERSION = 'v0.9';
const CATALOG_ID = 'https://confetti-app.dev/a2ui/catalog/v1';
const COMPONENT = 'ConfettiChatItem';
const SURFACE = 'card';

const THEME_ROLES = ['primary', 'on-primary', 'secondary', 'tertiary', 'surface', 'on-surface', 'on-surface-variant'];

/** Livery's player, with two things its 0.42.0 leaves out on the web. */
class CardPlayer extends RcCanvasPlayer {
  constructor(box, onAction) {
    super(box, onAction);
    this.box = box;
  }

  async show(key, document, values, ...size) {
    // The colours the page gives (`--livery-<role>`), for the theme roles a design reads. Livery
    // only sends those its contract declares, and Confetti's contracts leave them to the app.
    const style = getComputedStyle(this.box);
    const themed = { ...values };
    for (const role of THEME_ROLES) {
      const color = style.getPropertyValue(`--livery-${role}`).trim();
      const name = role.replace(/-(.)/g, (_, c) => c.toUpperCase());
      if (/^#[0-9a-f]{6}$/i.test(color)) themed[`theme.${name}`] = `#FF${color.slice(1).toUpperCase()}`;
    }
    if (!(await super.show(key, document, themed, ...size))) return false;
    // The height is measured before a value that shows or hides something has been laid out: once
    // it has, showing the same values again measures it.
    await new Promise((laidOut) => requestAnimationFrame(() => requestAnimationFrame(laidOut)));
    const shown = await super.show(key, document, themed, ...size);
    if (shown) this.box.dispatchEvent(new Event('card-drawn', { bubbles: true, composed: true }));
    return shown;
  }
}

/**
 * Roboto, which the app draws its text with, for the cards: Livery's player asks for it by name, and
 * few computers have it. Other scripts, and a font that can't be loaded, use the browser's own.
 */
const FONTS = [
  [new URL('@fontsource-variable/roboto/files/roboto-latin-wght-normal.woff2', import.meta.url),
    'U+0000-00FF,U+0131,U+0152-0153,U+02BB-02BC,U+02C6,U+02DA,U+02DC,U+0304,U+0308,U+0329,U+2000-206F,U+20AC,U+2122,U+2191,U+2193,U+2212,U+2215,U+FEFF,U+FFFD'],
  [new URL('@fontsource-variable/roboto/files/roboto-latin-ext-wght-normal.woff2', import.meta.url),
    'U+0100-02BA,U+02BD-02C5,U+02C7-02CC,U+02CE-02D7,U+02DD-02FF,U+0304,U+0308,U+0329,U+1D00-1DBF,U+1E00-1E9F,U+1EF2-1EFF,U+2020,U+20A0-20AB,U+20AD-20C0,U+2113,U+2C60-2C7F,U+A720-A7FF'],
];

const fontsLoaded = Promise.all(FONTS.map(async ([url, unicodeRange]) => {
  try {
    const font = new FontFace('Roboto', `url(${url}) format('woff2')`, { weight: '100 900', unicodeRange });
    document.fonts.add(await font.load());
  } catch (e) {
    console.warn(`Confetti: the assistant's cards use the browser's font: ${e}`);
  }
}));

let opened;

/** The signed catalog the apps draw their cards from; opened once, again after a failure. */
function openCatalog({ url, keyId, publicKey }) {
  return (opened ??= (async () => {
    const session = await LiverySession.open(
      { catalog: url, keys: [{ keyId, publicKey }], imageHosts: [location.hostname] },
      liveryWeb,
    );
    const { catalog, components } = await liveryCatalog(session, {
      catalogId: CATALOG_ID,
      player: (box, onAction) => new CardPlayer(box, onAction),
      onProblem: (_, message) => failures.forEach((failed) => failed(message)),
    });
    if (!components.some((c) => c.name === COMPONENT)) throw new Error(`the catalog can't draw ${COMPONENT} here`);
    return catalog;
  })().catch((e) => { opened = undefined; throw e; }));
}

// Livery reports a problem by component name, and every card is the same component: all of them
// fall back to the app's own cards.
const failures = new Set();

// Livery 0.42.0 draws nothing for a design whose photo has no value, even where it shows none: a
// session gets a transparent one. Livery only fetches over https, so http://localhost shows the
// app's own cards.
const NO_PHOTO = new URL('images/blank.png', document.baseURI).href;

/** The messages that make a card: `values` are the contract's inputs, all read from the data model. */
export function cardMessages(values) {
  const component = { id: 'root', component: COMPONENT, photo: NO_PHOTO, actions: {} };
  for (const key of Object.keys(values)) component[key] = { path: `/${key}` };
  for (const name of ['open', 'toggle']) component.actions[name] = { event: { name } };
  return [
    { version: VERSION, createSurface: { surfaceId: SURFACE, catalogId: CATALOG_ID } },
    { version: VERSION, updateDataModel: { surfaceId: SURFACE, path: '/', value: values } },
    { version: VERSION, updateComponents: { surfaceId: SURFACE, components: [component] } },
  ];
}

/** The canvas Compose draws the app on: in a shadow root, beside the elements placed over it. */
function appCanvas(host) {
  for (const child of host.closest('compose-component')?.children ?? []) {
    const canvas = child.shadowRoot?.querySelector('canvas');
    if (canvas) return canvas;
  }
}

/**
 * Draws a card in `host`. `onAction` gets the name of the action a tap sends, `onHeight` the card's
 * height in CSS pixels, once it is drawn and whenever it changes, and `onFailed` why it can't be drawn.
 */
export async function showCard(host, catalogConfig, values, onAction, onHeight, onFailed) {
  failures.add(onFailed);
  const card = { values, removed: false, update() {}, remove() { this.removed = true; failures.delete(onFailed); } };
  try {
    // The font first: a card is measured as it is drawn.
    const [catalog] = await Promise.all([openCatalog(catalogConfig), fontsLoaded]);
    if (card.removed) return card;
    const processor = new MessageProcessor([catalog], (action) => onAction(action.name));
    processor.processMessages(cardMessages(values));
    const surface = document.createElement('a2ui-surface');
    surface.surface = processor.model.getSurface(SURFACE);
    // The outline the app's schedule draws round a session, on the design's own corners.
    Object.assign(surface.style, {
      display: 'block', boxSizing: 'border-box', overflow: 'hidden',
      border: '1px solid var(--livery-primary)', borderRadius: '12px',
    });
    host.append(surface);
    // The card lies over the app's canvas, which would otherwise not see the wheel turn above it.
    // Captured, since the player's canvas keeps the event to itself.
    surface.addEventListener('wheel', (e) => {
      e.preventDefault();
      appCanvas(host)?.dispatchEvent(new WheelEvent('wheel', e));
    }, { capture: true, passive: false });
    // Not a ResizeObserver: before a design is drawn and measured, its element has a provisional height.
    surface.addEventListener('card-drawn', () => requestAnimationFrame(() => {
      if (!card.removed && surface.offsetHeight > 0) onHeight(surface.offsetHeight);
    }));
    // One value in the data model per change: the design stays, and draws the new value.
    card.update = (next) => {
      for (const [key, value] of Object.entries(next)) {
        if (card.values[key] === value) continue;
        processor.processMessages([{ version: VERSION, updateDataModel: { surfaceId: SURFACE, path: `/${key}`, value } }]);
      }
      card.values = next;
    };
    card.remove = () => { card.removed = true; failures.delete(onFailed); surface.remove(); };
  } catch (e) {
    onFailed(String(e));
  }
  return card;
}
