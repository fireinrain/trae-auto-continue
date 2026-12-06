/**
 * Trae Auto Continue - DevTools fallback script
 *
 * Usage (Trae IDE / VSCode desktop):
 * 1. Open Command Palette -> "Developer: Toggle Developer Tools"
 * 2. Go to Console tab
 * 3. Paste this whole script and press Enter
 * 4. To stop: window.__traeAutoContinueStop && window.__traeAutoContinueStop()
 *
 * This script scans the DOM for "Continue/继续" buttons (including Trae chat
 * webview structures) and clicks them automatically.
 */
(() => {
  const CONFIG = {
    // Button texts to match (case-insensitive, trimmed)
    buttonTexts: ['continue', '继续', 'resume', '继续生成', '继续执行'],
    // Require an exact match (after stripping icons/hotkey hints) to avoid
    // clicking unrelated elements such as "Discontinued" or "Continue with ...".
    exactMatch: true,
    // Poll interval (ms) as a safety net in addition to MutationObserver
    pollIntervalMs: 1000,
    // Minimum time between clicks on the same element (ms)
    clickCooldownMs: 3000,
    // If true, logs actions to console
    debug: true,
    // Extra selectors to prioritize (Trae UI may change over versions)
    preferredSelectors: [
      '.agent-error-wrap .icube-alert-action',
      '.agent-error-wrap button',
      '.icube-alert-action',
      '[class*="continue"] button',
      '[class*="continue"]',
      'button',
      '[role="button"]'
    ],
  };

  const state = window.__traeAutoContinueState || {
    running: false,
    observer: null,
    timer: null,
    clicked: new WeakMap(),
    clickCount: 0,
  };
  window.__traeAutoContinueState = state;

  function detectLang() {
    const lang = (navigator.language || document.documentElement.lang || '').toLowerCase();
    return lang.startsWith('zh') ? 'zh' : 'en';
  }
  const LANG = detectLang();
  const MSG = {
    started: LANG === 'zh' ? '已启动。轮询间隔：' : 'Started. Poll interval:',
    stopped: LANG === 'zh' ? '已停止。总点击次数：' : 'Stopped. Total clicks:',
    already: LANG === 'zh' ? '已在运行中。' : 'Already running.',
    clicked: LANG === 'zh' ? '已点击 Continue 类按钮：' : 'Clicked Continue-like element:',
  };

  function log(...args) {
    if (CONFIG.debug) {
      console.log('[TraeAutoContinue]', ...args);
    }
  }

  function normalizeText(text) {
    return (text || '').replace(/\s+/g, ' ').trim().toLowerCase();
  }

  function coreText(text) {
    let t = normalizeText(text);
    if (!t) return t;
    // Strip trailing hotkey hints like "继续 (⌘+Enter)" / "Continue [Enter]".
    t = t.replace(/\s*(?:\([^)]*\)|（[^）]*）|\[[^\]]*\])$/u, '').trim();
    // Strip leading icon decorations like "▶ Continue".
    t = t.replace(/^[\s▶►▸→»•·\-–—]+/u, '');
    // Strip trailing decorations / ellipsis.
    t = t.replace(/[\s↵⏎⌘⌥⇧⌃….·\-–—]+$/u, '').trim();
    return t;
  }

  function matchesText(el) {
    const text = coreText(el.innerText || el.textContent || el.value || el.getAttribute('aria-label'));
    if (!text) return false;
    return CONFIG.buttonTexts.some((t) => {
      const needle = coreText(t);
      if (!needle) return false;
      return CONFIG.exactMatch ? text === needle : text.includes(needle);
    });
  }

  function isVisible(el) {
    if (!el || !(el instanceof HTMLElement)) return false;
    const style = window.getComputedStyle(el);
    if (!style) return false;
    if (style.display === 'none' || style.visibility === 'hidden' || Number(style.opacity) === 0) return false;
    const rect = el.getBoundingClientRect();
    return rect.width > 0 && rect.height > 0;
  }

  function isClickable(el) {
    if (!el || !(el instanceof HTMLElement)) return false;
    if (el.hasAttribute('disabled')) return false;
    const ariaDisabled = el.getAttribute('aria-disabled');
    if (ariaDisabled === 'true') return false;
    return isVisible(el);
  }

  function shouldClick(el) {
    const now = Date.now();
    const last = state.clicked.get(el) || 0;
    if (now - last < CONFIG.clickCooldownMs) return false;
    return true;
  }

  function markClicked(el) {
    state.clicked.set(el, Date.now());
  }

  function clickEl(el) {
    if (!shouldClick(el)) return false;
    try {
      markClicked(el);
      el.dispatchEvent(new MouseEvent('mouseover', { bubbles: true }));
      el.dispatchEvent(new MouseEvent('mousedown', { bubbles: true }));
      el.dispatchEvent(new MouseEvent('mouseup', { bubbles: true }));
      el.click();
      state.clickCount += 1;
      log(MSG.clicked, {
        text: normalizeText(el.innerText || el.textContent || ''),
        tag: el.tagName.toLowerCase(),
        classes: el.className || '',
        totalClicks: state.clickCount,
      });
      return true;
    } catch (err) {
      console.warn('[TraeAutoContinue] Click failed:', err);
      return false;
    }
  }

  function collectCandidates(root = document) {
    const out = [];
    const seen = new Set();

    // Priority pass: known Trae selectors
    for (const selector of CONFIG.preferredSelectors) {
      let nodes = [];
      try {
        nodes = Array.from(root.querySelectorAll(selector));
      } catch (_) {
        // ignore invalid selector
      }
      for (const node of nodes) {
        if (!(node instanceof HTMLElement)) continue;
        if (seen.has(node)) continue;
        seen.add(node);
        out.push(node);
      }
    }

    return out;
  }

  function scanOnce() {
    const candidates = collectCandidates(document);
    let clickedAny = false;

    // Prefer the most specific Trae selector first.
    // We only click elements whose text matches Continue/继续 etc.
    for (const el of candidates) {
      if (!isClickable(el)) continue;
      if (!matchesText(el)) continue;

      // Avoid clicking large containers that happen to contain the text.
      // Prefer actual buttons / action elements.
      const tag = el.tagName.toLowerCase();
      const isActionLike =
        tag === 'button' ||
        tag === 'a' ||
        el.getAttribute('role') === 'button' ||
        el.classList.contains('icube-alert-action') ||
        el.classList.contains('agent-error-action');

      if (!isActionLike) {
        // If it's a container, try to find a button-like descendant with matching text.
        const inner = Array.from(el.querySelectorAll('button, [role="button"], .icube-alert-action, a'))
          .find((n) => n instanceof HTMLElement && isClickable(n) && matchesText(n));
        if (inner) {
          if (clickEl(inner)) clickedAny = true;
        }
        continue;
      }

      if (clickEl(el)) clickedAny = true;
    }

    return clickedAny;
  }

  function start() {
    if (state.running) {
      log(MSG.already);
      return;
    }
    state.running = true;

    // Initial scan
    scanOnce();

    // DOM observer
    state.observer = new MutationObserver(() => {
      if (!state.running) return;
      scanOnce();
    });
    state.observer.observe(document.documentElement || document.body, {
      childList: true,
      subtree: true,
      attributes: true,
      characterData: true,
    });

    // Polling safety net (some UIs update in ways observers miss)
    state.timer = setInterval(() => {
      if (!state.running) return;
      scanOnce();
    }, CONFIG.pollIntervalMs);

    log(MSG.started, CONFIG.pollIntervalMs, 'ms');
  }

  function stop() {
    state.running = false;
    if (state.observer) {
      state.observer.disconnect();
      state.observer = null;
    }
    if (state.timer) {
      clearInterval(state.timer);
      state.timer = null;
    }
    log(MSG.stopped, state.clickCount);
  }

  // Expose controls
  window.__traeAutoContinueStart = start;
  window.__traeAutoContinueStop = stop;
  window.__traeAutoContinueScanOnce = scanOnce;
  window.__traeAutoContinueConfig = CONFIG;

  // Auto-start
  start();
})();