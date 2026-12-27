/*
 * The assistant's cards as A2UI: an answer is one surface. How its cards are laid out is what
 * the model wrote, once the app has checked it, or the app's own (AnswerLayout.kt); the cards it names,
 * and the data they show, are added here from the app's own data, so a card can't show a session that
 * doesn't exist.
 *
 * Two catalogs are advertised: Confetti's, which has A2UI's basic catalog and a component for each
 * Livery contract, and the basic catalog alone. A session is drawn with the conference catalog's
 * design for `confetti/chat-item@1` where Livery can draw it, and with basic components elsewhere, as
 * speakers always are. Loaded with the first question (see A2uiCards.kt).
 */
import { basicCatalog } from '@a2ui/lit/v0_9';
import { MessageProcessor } from '@a2ui/web_core/v0_9';
import { setMarkdownRenderer } from '@a2ui/web_core/v0_9/basic_catalog';
import { LiverySession, RcCanvasPlayer, liveryCatalog } from '@yschimke/livery-a2ui';
import MarkdownIt from 'markdown-it';
// Named here so webpack bundles it: the package itself loads it by URL, which leaves its imports out.
import * as liveryWeb from '@yschimke/livery-a2ui/livery-web/livery-livery-web.mjs';

const VERSION = 'v0.9';
const COMPONENT = 'ConfettiChatItem';
const SURFACE = 'answer';

const THEME_ROLES = ['primary', 'on-primary', 'secondary', 'tertiary', 'surface', 'on-surface', 'on-surface-variant'];

/** Livery's player, with two things its 0.42.0 leaves out on the web. */
class CardPlayer extends RcCanvasPlayer {
  constructor(box, onAction) {
    super(box, onAction);
    this.box = box;
  }

  /** Tells the surface when a draw starts and ends: in between, the card's height is provisional. */
  async show(...args) {
    this.box.dispatchEvent(new CustomEvent('card-draw', { bubbles: true, composed: true, detail: 'start' }));
    let shown = false;
    try {
      return (shown = await this.draw(...args));
    } finally {
      this.box.dispatchEvent(new CustomEvent('card-draw', { bubbles: true, composed: true, detail: shown ? 'drawn' : 'dropped' }));
    }
  }

  async draw(key, document, values, ...size) {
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
    return super.show(key, document, themed, ...size);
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

// The basic catalog's Icon draws the names of this font; fetched when the first icon shows.
document.fonts.add(new FontFace('Material Icons',
  `url(${new URL('@fontsource/material-icons/files/material-icons-latin-400-normal.woff2', import.meta.url)}) format('woff2')`));

// Text's Markdown, as the spec limits it: no HTML (markdown-it escapes it), images or links.
const markdown = new MarkdownIt().disable(['image', 'link', 'autolink', 'reference']);
setMarkdownRenderer(async (text) => markdown.render(text));

let opened;

/** Livery only fetches a card's image over https, and draws nothing without it (NO_PHOTO). */
const hasLivery = () => location.protocol === 'https:';

/** Confetti's catalog: the basic one, and the signed designs the apps draw. Opened once, again after a failure. */
function openConfetti({ id, url, keyId, publicKey }) {
  return (opened ??= (async () => {
    if (!hasLivery()) throw new Error('Livery needs https');
    const session = await LiverySession.open(
      { catalog: url, keys: [{ keyId, publicKey }], imageHosts: [location.hostname] },
      liveryWeb,
    );
    const { catalog, components } = await liveryCatalog(session, {
      catalogId: id,
      player: (box, onAction) => new CardPlayer(box, onAction),
      onProblem: (_, message) => failures.forEach((failed) => failed(message)),
    });
    if (!components.some((c) => c.name === COMPONENT)) throw new Error(`the catalog can't draw ${COMPONENT} here`);
    return catalog;
  })().catch((e) => { opened = undefined; throw e; }));
}

/** The catalogs an answer can be drawn with, the preferred one first. */
async function openCatalogs(config) {
  try {
    return [await openConfetti(config), basicCatalog];
  } catch (e) {
    // Logged as it is: what Livery's Wasm throws can't always be made a string.
    console.info("Confetti: only A2UI's basic catalog here:", e);
    return [basicCatalog];
  }
}

/**
 * A2UI's `a2uiClientCapabilities`, as JSON: what this page tells an agent it can draw. Not waiting for
 * Livery, whose designs take many seconds to fetch the first time: a layout only uses what the basic
 * catalog has too, so if Livery then can't be opened, that draws it.
 */
export async function clientCapabilities(config) {
  if (hasLivery()) openConfetti(config).catch(() => {}); // Ready sooner; showAnswer says why it isn't.
  const supportedCatalogIds = [...(hasLivery() ? [config.id] : []), basicCatalog.id];
  return JSON.stringify({ [VERSION]: { supportedCatalogIds } });
}

// Livery reports a problem by component name, and every session is the same component: all the
// surfaces that show one fall back to basic components.
const failures = new Set();

// Livery 0.42.0 draws nothing for a design whose photo has no value, even where it shows none: a
// session gets a transparent one.
const NO_PHOTO = new URL('images/blank.png', document.baseURI).href;

const CHEVRON_DOWN = 'M7.41 8.59 12 13.17l4.59-4.58L18 10l-6 6-6-6z';
const CHEVRON_UP = 'M12 8l-6 6 1.41 1.41L12 10.83l4.59 4.58L18 14z';

/** A session as the Confetti catalog's component: every input is read from the data model. */
function liveryCard(item, index) {
  const component = { id: item.id, component: COMPONENT, photo: NO_PHOTO, actions: {} };
  for (const key of ['title', 'time', 'detail', 'person', 'summary', 'expanded']) component[key] = { path: `/cards/${index}/${key}` };
  for (const name of ['open', 'toggle']) component.actions[name] = action(name, item);
  return [component];
}

/** The same card from A2UI's basic catalog. */
function basicCard(item, index) {
  const id = (part) => `${item.id}/${part}`;
  const text = (part, variant) => ({ id: id(part), component: 'Text', text: { path: `/cards/${index}/${part}` }, variant });
  const components = [
    { id: item.id, component: 'Card', child: id('body') },
    { id: id('body'), component: 'Column', children: [id('header'), ...(item.expanded && item.summary ? [id('summary')] : [])] },
    { id: id('header'), component: 'Row', align: 'start', children: [id('open'), ...(item.summary ? [id('toggle')] : [])] },
    { id: id('open'), component: 'Button', variant: 'borderless', weight: 1, child: id('content'), action: action('open', item) },
    { id: id('content'), component: 'Row', align: 'center', children: [...(item.person ? [id('photo')] : []), id('words')] },
  ];
  const time = item.time ? [id('when')] : [];
  const detail = item.detail ? [id('detail')] : [];
  // As the app's own card: a session's time and room over its title, a speaker's job under their name.
  components.push({ id: id('words'), component: 'Column', children: item.time ? [id('when'), id('title')] : [id('title'), ...detail] });
  components.push(text('title', 'h5'));
  if (time.length) {
    components.push({ id: id('when'), component: 'Row', children: [id('time'), ...detail] }, text('time', 'caption'));
  }
  if (detail.length) components.push(text('detail', 'caption'));
  if (item.person) {
    components.push(item.photo
      ? { id: id('photo'), component: 'Image', url: { path: `/cards/${index}/photo` }, variant: 'avatar', fit: 'cover' }
      : { id: id('photo'), component: 'Icon', name: 'accountCircle' });
  }
  if (item.summary) {
    components.push(
      { id: id('toggle'), component: 'Button', variant: 'borderless', child: id('arrow'), action: action('toggle', item),
        accessibility: { label: `${item.expanded ? 'Hide' : 'Show'} the summary of ${item.title}` } },
      { id: id('arrow'), component: 'Icon', name: { svgPath: item.expanded ? CHEVRON_UP : CHEVRON_DOWN } },
    );
    if (item.expanded) components.push(text('summary', 'caption'));
  }
  return components;
}

/** What a tap sends: which card, beside the action's name. */
const action = (name, item) => ({ event: { name, context: { card: item.id } } });

/** The components of an answer: its `layout`, and the cards that names. */
function answerComponents(items, layout, livery) {
  const cards = items.flatMap((item, index) => (livery && !item.person ? liveryCard : basicCard)(item, index));
  return [...layout, ...cards];
}

const message = (body) => ({ version: VERSION, ...body });

/** The messages that draw an answer, from its `createSurface` on. */
export function answerMessages(catalogId, items, layout, livery) {
  return [
    message({ createSurface: { surfaceId: SURFACE, catalogId } }),
    // A copy: the data model keeps the object it is given and writes later changes into it.
    message({ updateDataModel: { surfaceId: SURFACE, path: '/', value: { cards: structuredClone(items) } } }),
    message({ updateComponents: { surfaceId: SURFACE, components: answerComponents(items, layout, livery) } }),
  ];
}

/**
 * The basic catalog in the app's look, from the colours the page gives (`--livery-<role>`): its cards
 * are the schedule's, and a Livery card gets the same outline on its design's own corners.
 */
const STYLES = new CSSStyleSheet();
STYLES.replaceSync(`
  :host {
    display: block; font: 400 14px/20px Roboto, sans-serif; font-synthesis: none; color: var(--livery-on-surface);
    --a2ui-font-size: 16px; --a2ui-font-size-s: 14px; --a2ui-font-size-xs: 12px;
    --a2ui-color-primary: var(--livery-primary); --a2ui-color-on-primary: var(--livery-on-primary);
    --a2ui-color-secondary: var(--livery-secondary); --a2ui-color-on-secondary: var(--livery-on-surface);
    --a2ui-color-surface: var(--livery-surface); --a2ui-color-on-surface: var(--livery-on-surface);
    --a2ui-color-background: var(--livery-background); --a2ui-color-on-background: var(--livery-on-surface);
    --a2ui-color-input: var(--livery-background); --a2ui-color-on-input: var(--livery-on-surface);
    --a2ui-color-border: var(--livery-outline); --a2ui-text-caption-color: var(--livery-on-surface-variant);
    --a2ui-color-primary-hover: color-mix(in srgb, var(--livery-primary) 88%, var(--livery-on-primary));
    --a2ui-color-secondary-hover: color-mix(in srgb, var(--livery-on-surface) 8%, var(--livery-surface));
    --a2ui-column-gap: 6px; --a2ui-border-radius: 12px;
    --a2ui-card-border: 1px solid var(--livery-primary); --a2ui-card-padding: 12px; --a2ui-card-margin: 0;
    --a2ui-card-box-shadow: none; --a2ui-image-avatar-size: 32px; --a2ui-slider-margin: 0;
  }
  a2ui-surface { display: block; }
  .a2ui-card { overflow: hidden; }
  .a2ui-button { font: inherit; }
  .a2ui-text h5 { font-weight: 600; line-height: 20px; }
  .a2ui-text-caption { line-height: 16px; }
  [data-livery-component] { border-radius: 12px; overflow: hidden; outline: 1px solid var(--livery-primary); outline-offset: -1px; }
  /* A card's own parts: the ones that open and expand it fill it, as the app's do. */
  .a2ui-card:has(> a2ui-basic-column > a2ui-basic-row > a2ui-basic-button) { padding: 0; }
  .a2ui-card a2ui-basic-column { --a2ui-column-gap: 0; }
  .a2ui-card a2ui-basic-row { --a2ui-row-gap: 8px; }
  .a2ui-card .a2ui-button-borderless { margin: 0; min-height: 48px; min-width: 48px; text-align: start; }
  .a2ui-card .a2ui-button-borderless:hover { background: color-mix(in srgb, currentColor 8%, transparent); }
  .a2ui-card > a2ui-basic-column > a2ui-basic-text > .a2ui-text { display: block; padding: 0 12px 8px; }
  .a2ui-card a2ui-basic-column a2ui-basic-row > a2ui-basic-text:first-child > .a2ui-text-caption { color: var(--livery-primary); font-weight: 500; }
  .a2ui-card a2ui-basic-button[style*="flex"] .a2ui-button { width: 100%; padding: 6px 0 6px 12px; }
`);

/** The canvas Compose draws the app on: in a shadow root, beside the elements placed over it. */
function appCanvas(host) {
  for (const child of host.closest('compose-component')?.children ?? []) {
    const canvas = child.shadowRoot?.querySelector('canvas');
    if (canvas) return canvas;
  }
}

/**
 * Draws an answer's cards in `host`. `itemsJson` is the cards' data; `layoutJson` the components
 * that lay them out, for a surface of `layoutCatalog`; null leaves the catalog to this page.
 * `onAction` gets the name of the action a tap sends and the card's ID, `onHeight` the surface's
 * height in CSS pixels, once it is drawn and whenever it changes, and `onFailed` why it can't be drawn.
 */
export async function showAnswer(host, config, itemsJson, layoutCatalog, layoutJson, onAction, onHeight, onFailed) {
  let items = JSON.parse(itemsJson);
  const layout = JSON.parse(layoutJson);
  // A2UI's own elements use no shadow root: here, they only see these styles.
  const root = host.shadowRoot ?? host.attachShadow({ mode: 'open' });
  root.adoptedStyleSheets = [STYLES];
  let removed = false;
  let shown;

  const show = (catalogs) => {
    shown?.remove();
    const catalog = catalogs.find((c) => c.id === layoutCatalog) ?? catalogs[0];
    const livery = catalog.components.has(COMPONENT);
    const processor = new MessageProcessor([catalog], ({ name, context }) => onAction(name, context.card));
    processor.processMessages(answerMessages(catalog.id, items, layout, livery));
    const element = document.createElement('a2ui-surface');
    element.surface = processor.model.getSurface(SURFACE);
    root.append(element);
    // The surface lies over the app's canvas, which would otherwise not see the wheel turn above it.
    // Captured, since the player's canvas keeps the event to itself.
    element.addEventListener('wheel', (e) => {
      e.preventDefault();
      appCanvas(host)?.dispatchEvent(new WheelEvent('wheel', e));
    }, { capture: true, passive: false });

    // Its height counts once every design is drawn, and between draws.
    let drawing = 0;
    const undrawn = new Set(livery ? items.filter((item) => !item.person).map((item) => item.id) : []);
    const measure = () => {
      if (!removed && drawing === 0 && undrawn.size === 0 && element.offsetHeight > 0) onHeight(element.offsetHeight);
    };
    element.addEventListener('card-draw', (e) => {
      if (e.detail === 'start') return void drawing++;
      const card = e.composedPath().find((node) => node.dataset?.liveryComponent)?.context?.componentModel.id;
      requestAnimationFrame(() => {
        drawing--;
        if (e.detail === 'drawn') undrawn.delete(card);
        measure();
      });
    });
    const resized = new ResizeObserver(measure);
    resized.observe(element);

    shown = {
      update(next) {
        next.forEach((item, index) => Object.entries(item).forEach(([key, value]) => {
          if (items[index][key] === value) return;
          processor.processMessages([message({ updateDataModel: { surfaceId: SURFACE, path: `/cards/${index}/${key}`, value } })]);
        }));
        // A basic card that opens has other components; a design reads the data model.
        const components = answerComponents(next, layout, livery);
        const before = new Set(answerComponents(items, layout, livery).map((c) => JSON.stringify(c)));
        const changed = components.filter((c) => !before.has(JSON.stringify(c)));
        if (changed.length) processor.processMessages([message({ updateComponents: { surfaceId: SURFACE, components: changed } })]);
        items = next;
      },
      remove() { resized.disconnect(); element.remove(); processor.dispose(); },
    };
    return livery;
  };

  const tryBasic = () => {
    try {
      show([basicCatalog]);
    } catch (e) {
      onFailed(String(e));
    }
  };
  const onLiveryProblem = (problem) => {
    failures.delete(onLiveryProblem);
    console.warn("Confetti: the assistant's sessions are drawn with A2UI's basic catalog:", problem);
    if (!removed) tryBasic();
  };

  // The font first: a card is measured as it is drawn.
  const [catalogs] = await Promise.all([openCatalogs(config), fontsLoaded]);
  if (!removed) {
    try {
      if (show(catalogs)) failures.add(onLiveryProblem);
    } catch (e) {
      onLiveryProblem(e);
    }
  }
  return {
    update: (json) => shown?.update(JSON.parse(json)),
    remove() { removed = true; failures.delete(onLiveryProblem); shown?.remove(); },
  };
}
