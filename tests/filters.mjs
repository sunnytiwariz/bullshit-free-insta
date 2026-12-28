// Synthetic documents only. Run with "node tests/filters.mjs" after installing
// linkedom locally, or set LINKEDOM_MODULE to an absolute path to worker.mjs.
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { runInNewContext } from 'node:vm';
import { pathToFileURL } from 'node:url';

const { parseHTML } = await import(process.env.LINKEDOM_MODULE ?
  pathToFileURL(process.env.LINKEDOM_MODULE).href : 'linkedom');
const source = readFileSync(new URL('../app/src/main/assets/focus.js', import.meta.url), 'utf8');
const origin = 'https://www.instagram.com';
const following = '/?variant=following';
let passed = 0;

// Each case has independent history and timers. No requests to live Instagram.
async function page(route, body, width = 390, permittedClip = '') {
  const { document, window: dom } = parseHTML(
    '<!DOCTYPE html><html lang="en"><head></head><body>' + body + '</body></html>');
  const location = new URL(route, origin);
  // LinkeDOM implements nodes but not playback. Record explicit pause requests.
  Object.getPrototypeOf(document.createElement('video')).pause = function () { this.wasPaused = true; };
  location.replace = location.assign = path => { location.href = new URL(path, location).href; };
  Object.defineProperty(document, 'location', { value: location });
  const history = {
    pushState(state, title, path) { if (path) location.assign(path); },
    replaceState(state, title, path) { if (path) location.replace(path); }
  };
  const timers = new Map();
  let next = 0;
  function schedule(fn) { timers.set(++next, fn); return next; }
  const cancel = id => timers.delete(id);
  async function settle() {
    for (let count = 0; count < 8; count++) {
      await new Promise(resolve => setImmediate(resolve));
      const current = [...timers.values()];
      timers.clear();
      current.forEach(fn => fn());
    }
  }
  const context = {
    document, location, history, URL, URLSearchParams, console, performance,
    __stillReel: permittedClip,
    innerWidth: width, innerHeight: width > 600 ? 820 : 844,
    MutationObserver: dom.MutationObserver, Event: dom.Event,
    Element: dom.Element, HTMLElement: dom.HTMLElement, Node: dom.Node,
    HTMLAnchorElement: dom.HTMLAnchorElement, CustomEvent: dom.CustomEvent,
    addEventListener: dom.addEventListener, removeEventListener: dom.removeEventListener,
    dispatchEvent: dom.dispatchEvent, requestAnimationFrame: schedule,
    cancelAnimationFrame: cancel, setTimeout: schedule, clearTimeout: cancel,
    setInterval: schedule, clearInterval: cancel,
    getComputedStyle: el => el.style,
  };
  context.self = context.top = context.window = context;
  runInNewContext(source, context, { timeout: 2000, filename: 'focus.js' });
  await settle();
  function expect(id, visible) {
    const el = document.getElementById(id);
    const hidden = !el || el.closest('[data-still-hide],[hidden]') || el.style.display === 'none';
    assert.equal(!hidden, visible, route + ' / #' + id + ' expected ' + (visible ? 'shown' : 'hidden'));
    passed++;
  }
  return { document, history, location, expect, settle, dom };
}

const ordinary = '<article id="photo"><header><a href="/friend/">friend</a></header>' +
  '<a href="/p/Photo123/"><img alt="Beach"></a></article>';
const suggested = '<article id="suggested"><header><a href="/newaccount/">newaccount</a>' +
  '<button>Follow</button></header><a href="/p/Photo456/">Post</a></article>';
const reel = '<article id="clip"><a href="/reel/ClipA/"><video></video></a></article>';
const profile = '<main><a id="grid" href="/friend/">Posts</a>' +
  '<a id="reelsTab" href="/friend/reels/">Reels</a>' +
  '<a id="photoLink" href="/p/Photo123/">Photo</a>' +
  '<a id="clipLink" href="/friend/reel/ClipA/">Video</a></main>';

for (const width of [390, 1024]) {
  const home = await page(following, '<main>' + ordinary + suggested + reel + '</main>', width);
  home.expect('photo', true);
  home.expect('suggested', false);
  home.expect('clip', false);
  // A later page of results is inserted without another document load.
  const section = home.document.createElement('section');
  section.innerHTML = ordinary.replace('id="photo"', 'id="fresh"') + reel.replace('id="clip"', 'id="more"');
  home.document.querySelector('main').appendChild(section);
  await home.settle();
  home.expect('fresh', true);
  home.expect('more', false);

  const account = await page('/friend/', profile, width);
  account.expect('photoLink', true);
  account.expect('reelsTab', true);
  account.expect('clipLink', true);
  for (const grid of ['reposts', 'tagged', 'reels']) {
    const tab = await page('/friend/' + grid + '/', profile, width);
    tab.expect('photoLink', true);
    tab.expect('clipLink', true);
    tab.expect('reelsTab', true);
    assert.equal(tab.location.pathname, '/friend/' + grid + '/');
  }

  const chat = await page('/direct/t/123/', '<main><a id="share" href="/reel/ClipA/?igsh=123">Shared Reel</a>' +
    '<p id="messages">Messages</p></main>', width);
  chat.expect('share', true);
  chat.expect('messages', true);

  const explore = await page('/explore/', '<main><input id="find" type="search">' +
    '<a id="explorePost" href="/p/random/"><img></a>' +
    '<a id="exploreReel" href="/reel/random/"><video></video></a>' +
    '<a id="match" href="/friend/">friend</a>' +
    '<a id="hashtag" href="/explore/tags/random/">#random</a></main>', width);
  explore.expect('find', true);
  explore.expect('match', true);
  explore.expect('explorePost', false);
  explore.expect('exploreReel', false);
  explore.expect('hashtag', false);

  const mixed = await page('/', '<main>' + ordinary + suggested + '</main>', width);
  mixed.expect('photo', false);
  mixed.expect('suggested', false);
  mixed.history.pushState(null, '', following);
  mixed.dom.dispatchEvent(new mixed.dom.Event('popstate'));
  await mixed.settle();
  mixed.expect('photo', true);
  mixed.expect('suggested', false);

  const login = await page('/accounts/login/', '<main><input type="password" id="password"></main>', width);
  login.expect('password', true);
  assert.equal(login.document.head.querySelector('style'), null, 'authentication document stays unchanged');
  passed++;

  const blocked = await page('/reel/ClipA/', '<main><video></video></main>', width);
  assert.equal(blocked.location.href, origin + following, 'an ungranted Reel returns to Following');
  passed++;

  // The app sets an explicit clip grant for a shared Reel in a new document.
  const single = await page('/reel/ClipA/', '<main><video id="one"></video>' +
    '<button id="next" aria-label="Next reel">Next</button><video id="two"></video></main>', width, 'ClipA');
  single.expect('one', true);
  single.expect('next', false);
  assert(single.document.documentElement.hasAttribute('data-still-lock'));
  const sendPlay = id => single.document.getElementById(id)
    .dispatchEvent(new single.dom.Event('play', { bubbles: true }));
  sendPlay('one');
  sendPlay('two');
  single.expect('two', false);
  assert.equal(single.document.getElementById('two').wasPaused, true);
  for (const event of ['touchmove','wheel','keydown']) {
    const e = new single.dom.Event(event,{bubbles:true,cancelable:true});
    if(event==='keydown')e.key='PageDown';
    single.document.dispatchEvent(e);
    assert.equal(e.defaultPrevented,true,event+' should not scroll to the next Reel');
    passed++;
  }
  const modal = await page('/direct/t/123/', '<div role="dialog"><video id="v"></video><button aria-label="Next" id="next"></button></div>', width);
  modal.expect('next',false);
  assert(modal.document.documentElement.hasAttribute('data-still-lock'));
  modal.document.querySelector('[role=dialog]').remove();
  await modal.settle();
  assert(!modal.document.documentElement.hasAttribute('data-still-lock'));
  passed+=2;
  const reuse = await page('/reel/ClipA/', '<video id="shared" src="https://media.example/a"></video>', width, 'ClipA');
  const item = reuse.document.querySelector('video');
  item.dispatchEvent(new reuse.dom.Event('play', { bubbles: true }));
  item.setAttribute('src','https://media.example/b');
  item.dispatchEvent(new reuse.dom.Event('play', { bubbles: true }));
  assert.equal(item.wasPaused, true, 'a recycled player must not auto-advance');
  passed++;
  single.history.pushState(null, '', '/reel/ClipB/');
  single.dom.dispatchEvent(new single.dom.Event('popstate'));
  await single.settle();
  assert.equal(single.location.pathname, '/direct/inbox/', 'new Reel is outside the grant');
  passed += 3;
}
console.log('Passed ' + passed + ' DOM checks across phone and tablet widths.');
