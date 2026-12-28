/* Only alters the visible Instagram document. No API calls, cookies, credentials,
   injected login forms, native JS bridge, telemetry or remote scripts. */
(function () {
  'use strict';
  if (!/^https:\/\/(www\.)?instagram\.com$/.test(location.origin)) return;
  if (window.top && window.top !== window) return;
  const path = () => location.pathname;
  const auth = p => /^\/(accounts|challenge|auth|oauth|consent|checkpoint|login|two_factor|privacy)\//i.test(p);
  if (auth(path())) return;
  if (window.__stillFocus) { window.__stillFocus.refresh(); return; }

  const home = '/?variant=following';
  const direct = p => /^\/direct\//.test(p);
  const reel = p => /^\/(?:[a-z0-9_.]+\/)?reels?(?:\/|$)/i.test(p);
  const code = p => (p.match(/^\/(?:[a-z0-9_.]+\/)?reels?\/([a-z0-9_-]+)\/?$/i)||[])[1];
  const explore = p => /^\/explore(?:\/|$)/.test(p);
  const profile = p => /^\/[a-zA-Z0-9_.]{1,30}\/?$/.test(p) &&
    !/^\/(p|tv|stories|explore|direct|about|reels?|accounts|tags|api|shop|legal|share|web|audio|music|locations)\/?$/i.test(p);
  const profileGrid = p => {
    const m = p.match(/^\/([\w.]+)\/(?:tagged|reposts|saved|reels)\/?$/i);
    return profile(p) || !!(m && profile('/'+m[1]+'/'));
  };
  const local = a => {
    try {
      const url = new URL(a.getAttribute('href'), location.href);
      return /^https:\/\/(www\.)?instagram\.com$/.test(url.origin) ? url.pathname : '';
    } catch (_) { return ''; }
  };
  const all = (s, root=document) => Array.from(root.querySelectorAll(s));
  const attr = 'data-still-hide';
  const display = new WeakMap();
  function hide(el) {
    if (!el) return;
    if (el.hasAttribute(attr)) {
      if (el.style.display !== 'none') el.style.setProperty('display','none','important');
      return;
    }
    display.set(el, el.style.display || '');
    el.setAttribute(attr,'');
    // Keep enforcing the filter even when the page blocks inline stylesheets.
    el.style.setProperty('display','none','important');
  }
  function unhide(el) {
    if (!el.hasAttribute(attr)) return;
    el.removeAttribute(attr);
    const old = display.get(el);
    if (old) el.style.display=old;
    else el.style.removeProperty('display');
    display.delete(el);
  }
  const css = document.createElement('style');
  css.textContent = [
    '[data-still-hide] {display:none!important}',
    'html[data-still-lock],html[data-still-lock] body {overflow:hidden!important;overscroll-behavior:none!important;touch-action:none!important}',
    'html[data-still-lock] video {max-height:100dvh!important;object-fit:contain!important}',
    'html[data-still-people] main a[href*="/explore/tags/"],html[data-still-people] main a[href*="/explore/locations/"],html[data-still-people] main a[href*="/p/"] {display:none!important}',
    'html[data-still-page="feed"] main {min-width:0!important;width:100%!important;max-width:100%!important;margin-inline:auto!important}',
    'html[data-still-page="feed"] main article {width:100%!important;max-width:min(100%,690px)!important;margin-inline:auto!important}',
    'html[data-still-page="feed"] main aside {display:none!important}',
    'html[data-still-page="chat"] main {max-width:100%!important;margin-inline:0!important}',
    'html[data-still-page="feed"] main article video {display:none!important}',
    'html[data-still-page="feed"] main article img {max-width:100%}',
    '[data-still-note] {box-sizing:border-box;margin:24px auto;max-width:490px;padding:20px;border:1px solid #6f938866;border-radius:16px;font:500 15px/1.55 system-ui}'
  ].join('\n');
  (document.head || document.documentElement).appendChild(css);

  let previous = '', grant = '', backTo = '/direct/inbox/', queued = false;
  let playing = null, originalSource = '', modal = null, finding = false, searchWasVisible = false;
  const dismissSearch = () => {
    if (!finding) return;
    finding = false; searchWasVisible = false;
    reset(); refresh();
  };
  const single = () => html.hasAttribute('data-still-lock');
  function guardViewer(root) {
    html.setAttribute('data-still-lock','');
    all('[aria-label="Next"],[aria-label="Next reel" i],[aria-label="Previous reel" i],[aria-label="Previous"],[aria-label="More reels" i]', root)
        .forEach(el=>hide(el.closest('button,[role="button"]')||el));
    all('video',root).forEach(v => {
      if (playing && v !== playing) { v.pause(); hide(v); }
      else if (playing === v || !v.paused) guardVideo(v);
    });
  }
  function guardVideo(v) {
    // A single <video> can be recycled for a new clip without a new URL.
    // Inspect both HTML source forms even before the media engine updates.
    const child = v.querySelector('source[src]');
    const url = v.getAttribute('src') || (child && child.getAttribute('src')) || v.currentSrc || v.src || '';
    if (!playing) { playing = v; originalSource = url; }
    if (v !== playing || (originalSource && url && url !== originalSource)) {
      v.pause();hide(v);
    } else if (!originalSource) originalSource = url;
  }
  const html = document.documentElement;
  const marker = s => (s.getAttribute('aria-label') || s.getAttribute('title') || s.textContent || '').trim();
  const isFollow = /^(follow|follow back|follow now|suggested for you|suggested posts|sponsored|promoted|फ़ॉलो करें|प्रायोजित)$/i;
  const navigation = 'nav,[role="navigation"]';
  function reset() {
    all('['+attr+']').forEach(unhide);
    all('[data-still-note]').forEach(el => el.remove());
    html.removeAttribute('data-still-lock');
    html.removeAttribute('data-still-people');
    html.removeAttribute('data-still-page');
    playing = null; originalSource = ''; modal = null;
  }
  function note(message) {
    const root = document.querySelector('main,[role="main"]');
    if (!root || root.querySelector('[data-still-note]')) return;
    const text = document.createElement('div');
    text.setAttribute('data-still-note','');
    text.textContent = message;
    root.prepend(text);
  }
  function enforce() {
    queued = false;
    const p = path(), key = p + location.search;
    if (previous !== key) {
      reset();
      if (!direct(p) && !reel(p)) grant = '';
      if (!explore(p)) finding = false;
      previous = key;
    }
    // Never touch a sign-in, verification, consent or security prompt.
    if (auth(p) || document.querySelector('input[type="password"],input[autocomplete="one-time-code"]')) return;
    if (finding && !document.querySelector('input[type="search"],input[placeholder*="search" i],input[aria-label*="search" i]') && searchWasVisible) {
      searchWasVisible=false;
      dismissSearch();return;
    }
    if (finding && document.querySelector('input[type="search"],input[placeholder*="search" i],input[aria-label*="search" i]')) searchWasVisible=true;
    const dm = direct(p), shared = code(p), feed = p === '/';
    const people = explore(p) || finding;
    const valid = shared && (shared === grant || shared === window.__stillReel);
    if (reel(p) && !profileGrid(p) && !valid) {
      hide(document.querySelector('main,[role="main"]'));
      location.replace(grant ? backTo : home);
      return;
    }
    html.setAttribute('data-still-page', dm ? 'chat' : feed ? 'feed' : 'other');
    if (valid) {
      grant = shared;
      guardViewer(document);
    } else if (dm) {
      // Some versions open shared media inside a modal without navigating.
      const video = document.querySelector('[role="dialog"] video,dialog[open] video');
      if (video) {
        modal = video.closest('[role="dialog"],dialog');
        guardViewer(modal);
      } else if (modal) { reset(); }
    }
    if (people) html.setAttribute('data-still-people','');
    else html.removeAttribute('data-still-people');

    // Suppress duplicate site tab bars, but leave the thread header and composer alone.
    all(navigation).forEach(n => {
      if (n.querySelector('a[href="/reels/"],a[href="/explore/"]') && n.querySelector('a[href="/"],a[href*="/direct/"]')) hide(n);
    });
    // Some small-screen builds render tabs in generic divs rather than nav.
    all('a[href="/reels/"],a[href="/explore/"]').forEach(a => {
      if (!a.closest('main,[role="main"],[role="dialog"],article')) hide(a);
    });
    if (dm && !finding) return; // Never inspect message text.
    // The native shell replaces top-level discovery shortcuts. Keep the
    // actual profile grid, tagged posts, tabs and repost thumbnails intact.
    if (profileGrid(p) && !people) return;
    if (people) {
      // Only actual account result links survive in discovery/search overlays.
      all('[role="dialog"] a[href],main a[href],[role="main"] a[href]').forEach(a=>{
        if (!profile(local(a))) hide(a);
      });
    }

    if (feed && !finding) {
      const following = new URL(location.href).searchParams.get('variant') === 'following';
      const posts = all('article');
      for (const post of posts) {
        if (post.closest('[role=dialog]')) continue;
        if (!following || post.querySelector('video,[aria-label="Reel"],[aria-label="Reels"]') ||
            all('a[href]',post).some(a => reel(local(a))) ||
            all('button,[role="button"],span',post).some(el => el.childElementCount < 2 && isFollow.test(marker(el)))) {
          hide(post);
          all('video',post).forEach(v=>v.pause());
        } else unhide(post);
      }
      if (!following && posts.length) note('Following is unavailable. Tap Home to try again. Suggested posts stay hidden.');
      if (following && posts.length && posts.every(el=>el.hasAttribute(attr))) {
        note('No photo posts here yet. You can still check your chats or look up a profile.');
      } else if (following) all('[data-still-note]').forEach(el=>el.remove());
    }
    for (const a of all('a[href]')) {
      const link = local(a);
      if (!link || a.closest('['+attr+']')) continue;
      if (reel(link) || explore(link) && !people) { hide(a); continue; }
      if (people && !profile(link)) { hide(a); continue; }
      // Some profile grids use /p/ for both clips and pictures.
      if (/^\/(?:[\w.]+\/)?p\//.test(link) && a.querySelector('video,[aria-label="Reels"],[aria-label="Reel"]')) hide(a);
    }
    all('[aria-label="Reels"],[aria-label="Reel"],[aria-label="Explore"]').forEach(el => {
      const control=el.closest('a,button,[role="button"],[role="tab"]');
      if (control) hide(control);
    });
    if (people) {
      all('main video,main article,main [role="grid"],main canvas').forEach(hide);
      all('main img').forEach(im => {
        const a = im.closest('a[href]');
        if (!a || !profile(local(a))) hide(im);
      });
      all('[role="option"],[role="listitem"]').forEach(row => {
        if (row.querySelector('input')) return;
        if (!all('a[href]',row).some(a=>profile(local(a)))) hide(row);
      });
    }
  }
  function refresh() {
    if (queued) return;
    queued = true;
    if (typeof requestAnimationFrame === 'function') requestAnimationFrame(enforce);
    else setTimeout(enforce,0);
  }
  function stop(e) { e.preventDefault(); e.stopImmediatePropagation(); }
  document.addEventListener('click', e => {
    if (auth(path())) return;
    if (finding && e.target.closest && e.target.closest('[aria-label="Close"],[aria-label="Cancel"]')) dismissSearch();
    const a = e.target.closest && e.target.closest('a[href]');
    if (!a) return;
    const p = local(a);
    if (direct(path()) && code(p) && e.isTrusted) {
      grant = code(p);
      backTo = location.pathname;
      a.removeAttribute('target');
      return;
    }
    if (profileGrid(p)) { if (finding) dismissSearch(); return; }
    if (finding && e.target.closest('[role="dialog"],[role="listbox"],[role="option"]')) { stop(e);return; }
    if (reel(p) || explore(p) || (explore(path()) && !profile(p))) { stop(e); return; }
    if (p === '/' && !direct(path())) { stop(e); location.assign(home); }
  }, true);
  function onMedia(e) {
    const video = e.target;
    if (video.tagName !== 'VIDEO' || auth(path())) return;
    if (code(path()) && (code(path()) === grant || code(path()) === window.__stillReel)) {
      guardVideo(video);
    } else if (direct(path()) && video.closest('[role="dialog"],dialog')) {
      guardVideo(video);refresh();
    } else if (reel(path()) || path()==='/' || explore(path()) || video.closest('['+attr+']')) video.pause();
  }
  ['play','playing'].forEach(t=>document.addEventListener(t,onMedia,true));
  function lock(e) {
    if (e.key==='Escape') dismissSearch();
    if (single() && (e.type!=='keydown'||['ArrowUp','ArrowDown','ArrowRight','ArrowLeft','PageUp','PageDown',' '].includes(e.key))) stop(e);
  }
  ['wheel','touchmove','keydown'].forEach(t=>document.addEventListener(t,lock,{capture:true,passive:false}));
  window.addEventListener('popstate',refresh);
  window.addEventListener('pageshow',refresh);
  new MutationObserver(refresh).observe(html,{childList:true,subtree:true,attributes:true,attributeFilter:['href','aria-label','src']});
  window.__stillFocus = {
    refresh, dismissSearch,
    profile() {
      const named = document.querySelector('a[aria-label="Profile"],a[href] [aria-label="Profile"],nav img[alt*="profile picture" i],[role="navigation"] img[alt*="profile picture" i]');
      const a = named && named.closest('a[href]');
      if (a && profile(local(a))) return local(a);
      for (const link of all('a[href]')) {
        if (!profile(local(link)) || link.closest('article,main,[role="main"],[role="dialog"]')) continue;
        if (link.querySelector('img[alt*="profile picture" i],img[alt="Profile"],[aria-label="Profile"]')) return local(link);
      }
      return '';
    },
    search() {
      const el=document.querySelector('[aria-label="Search"],[aria-label="Search and explore"]');
      const action=el && el.closest('button,[role="button"]');
      if (!action || action.closest('a[href]')) return false;
      finding = true;
      action.click(); refresh();
      setTimeout(()=>{
        if (finding && !document.querySelector('input[type="search"],input[placeholder*="search" i],input[aria-label*="search" i]')) dismissSearch();
      },1200);
      return true;
    }
  };
  enforce();
}());
