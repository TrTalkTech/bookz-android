(function () {
  var state = {
    paginated: true,
    page: 0,
    pageCount: 1,
    pageW: 0,
    pageH: 0,
    isCover: false,
    ready: false,
    touchX: 0,
    touchY: 0,
    touchT: 0,
    /** Timestamp of last footnote/internal link handled on touchend (ghost-click guard). */
    lastLinkHandledAt: 0,
    lastScrollMode: false,
    /** Android px from Compose chrome overlays; converted via devicePixelRatio. */
    chromeTopPx: 0,
    chromeBottomPx: 0,
    /** Last settled page count — dampens one-frame measure spikes. */
    settledPageCount: 1,
    /** Current spine chapter index (host keeps in sync for selection locators). */
    spineIndex: 0,
    /** Debounce handle for selectionchange → host highlight sheet. */
    selNotifyTimer: 0,
    lastSelJson: "",
    /** Last auto page-turn while dragging a selection handle to an edge. */
    selEdgeLastAt: 0,
    /**
     * While > 0, ignore selection-cleared host notifies (edge-turn cooldown +
     * rAF extend window). Prevents the Compose bubble from dismissing mid-turn.
     */
    selEdgeHoldUntil: 0,
    lastReadingPage: 0,
    pageRestoreGen: 0,
    /** touchend timestamp — ghost click suppression must use this, not touchstart. */
    touchEndT: 0,
    /** True when the gesture that just ended was a stationary long-press. */
    touchWasLongPress: false,
    /**
     * Deferred navigation until columns are measured. Early goPage(N) while
     * pageCount===1 clamps to 0 and permanently forgets N (★ / reopen jumps).
     */
    wantedPage: null,
    wantedHighlightId: null,
    wantedFragment: null,
    wantedBookmark: null,
    bookmarkAlign: null,
    /** True after image remasure (or no-image timeout) — safe to clamp wantedPage. */
    layoutSettled: false,
    /** measurePages walks columns by changing scrollLeft; do not snap during that. */
    allowViewportScroll: false,
  };

  /** Force selectable text; many EPUBs ship user-select:none. */
  var SELECT_CSS =
    "html,body,#books-page-viewport,#books-page-inner{-webkit-user-select:text!important;user-select:text!important;-webkit-touch-callout:default!important;}" +
    "#books-page-inner *{-webkit-user-select:text!important;user-select:text!important;-webkit-touch-callout:default!important;}" +
    "img,svg,video{-webkit-user-select:none!important;user-select:none!important;}";

  /**
   * Highlight colors for <mark class="hl-*">. EPUB chapters do not go through
   * HtmlSanitize.wrapDocument, so these must be injected with chrome CSS —
   * otherwise every color chip saves to DB but renders as the browser default
   * yellow <mark>.
   */
  /**
   * Highlight fills — Oppo CDP proved class+computed background-color were set
   * (e.g. hl-yellow rgba(255,214,10,.78)) but the wash did NOT paint on screen,
   * while text-decoration underline did. CSS multi-column + contain:paint often
   * drops inline background-color; paint via background-image gradient +
   * box-decoration-break:clone + slight padding (underline kept as mode).
   */
  var HL_CSS =
    "mark[data-hl],mark[class*=\"hl-\"]{" +
    "color:inherit!important;-webkit-text-fill-color:inherit!important;" +
    "forced-color-adjust:none;-webkit-forced-color-adjust:none;" +
    "border-radius:.15em;padding:.05em .08em;margin:0 -.08em;" +
    "-webkit-box-decoration-break:clone;box-decoration-break:clone;}" +
    "mark.hl-yellow{" +
    "background-color:rgba(255,214,10,.78)!important;" +
    "background-image:linear-gradient(rgba(255,214,10,.78),rgba(255,214,10,.78))!important;}" +
    "mark.hl-green{" +
    "background-color:rgba(72,220,120,.72)!important;" +
    "background-image:linear-gradient(rgba(72,220,120,.72),rgba(72,220,120,.72))!important;}" +
    "mark.hl-blue{" +
    "background-color:rgba(100,180,255,.75)!important;" +
    "background-image:linear-gradient(rgba(100,180,255,.75),rgba(100,180,255,.75))!important;}" +
    "mark.hl-pink{" +
    "background-color:rgba(255,130,190,.72)!important;" +
    "background-image:linear-gradient(rgba(255,130,190,.72),rgba(255,130,190,.72))!important;}" +
    "mark.hl-purple{" +
    "background-color:rgba(190,140,255,.75)!important;" +
    "background-image:linear-gradient(rgba(190,140,255,.75),rgba(190,140,255,.75))!important;}" +
    /* Underline-only: no wash; thick currentColor underline (visible on night). */
    "mark.hl-underline{background-color:transparent!important;background-image:none!important;" +
    "text-decoration-line:underline!important;text-decoration-style:solid!important;" +
    "text-decoration-color:currentColor!important;text-underline-offset:.18em!important;" +
    "text-decoration-thickness:.14em!important;padding:0;margin:0;}" +
    /* Native ::selection paints crooked full-width slabs in CSS columns after a
     * handle drag (scrollLeft pages). Keep OEM handles; paint words ourselves. */
    "::selection{background-color:transparent!important;color:inherit!important;" +
    "-webkit-text-fill-color:inherit!important;}" +
    "::-moz-selection{background-color:transparent!important;color:inherit!important;}" +
    "#books-sel-paint{position:fixed;left:0;top:0;right:0;bottom:0;pointer-events:none;" +
    "z-index:4;overflow:hidden;}" +
    "#books-sel-paint .books-sel-rect{position:fixed;pointer-events:none;" +
    "background-color:rgba(80,160,220,.35);border-radius:2px;}" +
    /* iBooks-style sticky cue when a note is attached to the highlight (≥24dp tap). */
    ".hl-note-bubble{display:inline-block;min-width:24px;min-height:24px;width:1.35em;height:1.35em;" +
    "margin-left:.18em;vertical-align:super;background:linear-gradient(145deg,#fff9c4 55%,#f5e27a);" +
    "border:1px solid rgba(0,0,0,.2);border-radius:2px 7px 2px 2px;" +
    "box-shadow:1px 1px 0 rgba(0,0,0,.08);cursor:pointer;-webkit-user-select:none;user-select:none;" +
    "touch-action:manipulation;}";

  /** CSS class(es) for a painted mark — one of yellow|green|blue|pink|purple, or underline. */
  function highlightClassName(color, underline) {
    if (underline) return "hl-underline";
    var c = String(color || "yellow").toLowerCase().trim();
    if (
      c !== "yellow" &&
      c !== "green" &&
      c !== "blue" &&
      c !== "pink" &&
      c !== "purple"
    ) {
      c = "yellow";
    }
    return "hl-" + c;
  }

  /** Resolve highlight id from mark or note-bubble under a hit target. */
  function closestHighlightId(el) {
    while (el && el !== document.documentElement) {
      if (el.nodeType === 1) {
        if (el.getAttribute) {
          if (el.classList && el.classList.contains("hl-note-bubble")) {
            return el.getAttribute("data-hl-note");
          }
          if (el.hasAttribute("data-hl")) return el.getAttribute("data-hl");
        }
        if (el.closest) {
          var bubble = el.closest(".hl-note-bubble");
          if (bubble) return bubble.getAttribute("data-hl-note");
          var mark = el.closest("mark[data-hl]");
          if (mark) return mark.getAttribute("data-hl");
        }
      }
      el = el.parentNode;
    }
    return null;
  }

  function notifyHighlightTap(id) {
    if (!id || !window.BooksHost || !window.BooksHost.onHighlightTap) return false;
    window.BooksHost.onHighlightTap(String(id));
    return true;
  }

  function hasActiveSelection() {
    var sel = window.getSelection();
    return !!(sel && !sel.isCollapsed && sel.rangeCount && String(sel).replace(/\s+/g, "").length);
  }

  /**
   * Long-press should stick at word granularity. Some OEM WebViews expand to a
   * sentence; snap back to the word under the finger (user can drag handles later).
   */
  function snapSelectionToWordAtPoint(clientX, clientY) {
    var sel = window.getSelection();
    if (!sel || sel.isCollapsed || !sel.rangeCount) return false;
    var raw = String(sel);
    if (!raw || !/\s/.test(raw.trim())) return false;
    var caret = null;
    try {
      if (document.caretRangeFromPoint) {
        caret = document.caretRangeFromPoint(clientX, clientY);
      } else if (document.caretPositionFromPoint) {
        var pos = document.caretPositionFromPoint(clientX, clientY);
        if (pos && pos.offsetNode) {
          caret = document.createRange();
          caret.setStart(pos.offsetNode, pos.offset);
          caret.collapse(true);
        }
      }
    } catch (e1) {
      caret = null;
    }
    if (!caret || !caret.startContainer || caret.startContainer.nodeType !== 3) {
      return false;
    }
    var node = caret.startContainer;
    var text = node.nodeValue || "";
    if (!text) return false;
    var offset = caret.startOffset | 0;
    var isWord = function (ch) {
      return !!ch && /[^\s\u200b.,;:!?…—–\-«»„""()\[\]{}]/.test(ch);
    };
    var start = offset;
    var end = offset;
    while (start > 0 && isWord(text.charAt(start - 1))) start--;
    while (end < text.length && isWord(text.charAt(end))) end++;
    if (end <= start) return false;
    try {
      var word = document.createRange();
      word.setStart(node, start);
      word.setEnd(node, end);
      sel.removeAllRanges();
      sel.addRange(word);
      return true;
    } catch (e2) {
      return false;
    }
  }

  function shouldSuppressGhostClick() {
    var now = Date.now();
    // Prefer touchend — long-press touchstart is too old for a 500ms window.
    if (state.touchEndT && now - state.touchEndT < 600) return true;
    if (state.touchWasLongPress && state.touchEndT && now - state.touchEndT < 1000) {
      return true;
    }
    if (hasActiveSelection()) return true;
    return false;
  }

  function ensureSelectionPaintHost() {
    var host = document.getElementById("books-sel-paint");
    if (host) return host;
    host = document.createElement("div");
    host.id = "books-sel-paint";
    host.setAttribute("aria-hidden", "true");
    (document.body || document.documentElement).appendChild(host);
    return host;
  }

  function clearLiveSelectionPaint() {
    var host = document.getElementById("books-sel-paint");
    if (host) host.innerHTML = "";
  }

  /**
   * Draw the live selection from Range.getClientRects(). Those boxes follow the
   * words; Chromium's column ::selection wash does not, once the viewport is
   * scrolled to a later page.
   */
  /**
   * ColorOS WebView scrolls #books-page-viewport during a selection-handle drag
   * even though overflow is hidden. pageIndex stays put, scrollLeft drifts, and
   * getClientRects() then describe the wrong column. Snap back before painting.
   */
  function snapViewportToPage() {
    if (state.allowViewportScroll) return;
    if (!state.paginated || state.isCover) return;
    var viewport = document.getElementById("books-page-viewport");
    if (!viewport) return;
    var stride = columnStride();
    if (stride <= 0) return;
    var target = Math.round((state.page | 0) * stride);
    if (Math.abs(viewport.scrollLeft - target) > 0.5) {
      viewport.scrollLeft = target;
    }
  }

  function paintLiveSelection() {
    snapViewportToPage();
    var host = ensureSelectionPaintHost();
    host.innerHTML = "";
    if (!hasActiveSelection()) return;
    var sel = window.getSelection();
    if (!sel || !sel.rangeCount) return;
    var range = sel.getRangeAt(0);
    var rects;
    try {
      rects = range.getClientRects();
    } catch (e) {
      return;
    }
    if (!rects || !rects.length) return;
    var vw = window.innerWidth || 0;
    var vh = window.innerHeight || 0;
    for (var i = 0; i < rects.length; i++) {
      var r = rects[i];
      if (!r || r.width < 1 || r.height < 1) continue;
      // Drop boxes that belong to off-screen columns.
      if (r.right <= 1 || r.left >= vw - 1) continue;
      if (r.bottom <= 1 || r.top >= vh - 1) continue;
      var left = Math.max(0, r.left);
      var top = Math.max(0, r.top);
      var right = Math.min(vw, r.right);
      var bottom = Math.min(vh, r.bottom);
      if (right - left < 1 || bottom - top < 1) continue;
      var box = document.createElement("div");
      box.className = "books-sel-rect";
      box.style.left = left + "px";
      box.style.top = top + "px";
      box.style.width = right - left + "px";
      box.style.height = bottom - top + "px";
      host.appendChild(box);
    }
  }

  /** Union of client rects for the active range — host parks the bubble here. */
  function selectionClientRect(range) {
    try {
      var rects = range.getClientRects();
      if (rects && rects.length) {
        var top = rects[0].top;
        var left = rects[0].left;
        var bottom = rects[0].bottom;
        var right = rects[0].right;
        for (var i = 1; i < rects.length; i++) {
          top = Math.min(top, rects[i].top);
          left = Math.min(left, rects[i].left);
          bottom = Math.max(bottom, rects[i].bottom);
          right = Math.max(right, rects[i].right);
        }
        return { top: top, left: left, bottom: bottom, right: right };
      }
      var r = range.getBoundingClientRect();
      return { top: r.top, left: r.left, bottom: r.bottom, right: r.right };
    } catch (e) {
      return null;
    }
  }

  function notifySelectionClearedToHost() {
    if (!window.BooksHost || !window.BooksHost.onTextSelection) return;
    // Pause dismiss while edge-turn cooldown / rAF extend is in flight.
    if (state.selEdgeHoldUntil && Date.now() < state.selEdgeHoldUntil) return;
    // Empty payload → host dismisses floating bubble immediately.
    if (state.lastSelJson === "") return;
    state.lastSelJson = "";
    window.BooksHost.onTextSelection("");
  }

  function notifySelectionToHost() {
    if (!window.BooksHost || !window.BooksHost.onTextSelection) return;
    var loc = window.BooksReader && window.BooksReader.getSelectionLocator
      ? window.BooksReader.getSelectionLocator(state.spineIndex)
      : null;
    if (!loc) {
      notifySelectionClearedToHost();
      return;
    }
    if (loc === state.lastSelJson) return;
    state.lastSelJson = loc;
    window.BooksHost.onTextSelection(loc);
  }

  /**
   * After an edge page-turn, keep the untouched end of the selection and move
   * the dragged end to the caret under the finger (best-effort multi-page span).
   */
  function restoreSelectionFromOffsets(off) {
    if (!off || off.start < 0 || off.end < 0) return false;
    var sel = window.getSelection();
    if (!sel) return false;
    var restored = rangeFromOffsets(off.start, off.end);
    if (!restored || restored.collapsed) return false;
    try {
      sel.removeAllRanges();
      sel.addRange(restored);
      return true;
    } catch (e) {
      return false;
    }
  }

  /**
   * After an edge page-turn, keep the untouched end of the selection and move
   * the dragged end to the caret under the finger. On failure, restore the
   * previous offsets so the host does not clear the bubble.
   * @returns {boolean} true when the extended (or restored) range is active.
   */
  function extendSelectionAfterEdgeTurn(off, draggingEnd, x, y) {
    var sel = window.getSelection();
    if (!sel || !off) return false;
    var caret = null;
    try {
      if (document.caretRangeFromPoint) {
        caret = document.caretRangeFromPoint(x, y);
      }
    } catch (e) {}
    if (!caret) {
      return restoreSelectionFromOffsets(off);
    }
    var fixed = draggingEnd
      ? rangeFromOffsets(off.start, off.start)
      : rangeFromOffsets(off.end, off.end);
    if (!fixed) {
      return restoreSelectionFromOffsets(off);
    }
    var aC = draggingEnd ? fixed.startContainer : caret.startContainer;
    var aO = draggingEnd ? fixed.startOffset : caret.startOffset;
    var bC = draggingEnd ? caret.startContainer : fixed.startContainer;
    var bO = draggingEnd ? caret.startOffset : fixed.startOffset;
    try {
      var left = document.createRange();
      left.setStart(aC, aO);
      left.collapse(true);
      var right = document.createRange();
      right.setStart(bC, bO);
      right.collapse(true);
      var next = document.createRange();
      if (left.compareBoundaryPoints(Range.START_TO_START, right) <= 0) {
        next.setStart(aC, aO);
        next.setEnd(bC, bO);
      } else {
        next.setStart(bC, bO);
        next.setEnd(aC, aO);
      }
      if (next.collapsed) {
        return restoreSelectionFromOffsets(off);
      }
      sel.removeAllRanges();
      sel.addRange(next);
      return true;
    } catch (e2) {
      return restoreSelectionFromOffsets(off);
    }
  }

  /** Apple-like: drag selection handle into the top/bottom edge → turn page + extend. */
  function maybeEdgeTurnWhileSelecting(x, y) {
    if (!hasActiveSelection()) return;
    if (!state.paginated || state.isCover) return;
    var edge = 56;
    var h = window.innerHeight || 0;
    if (h <= 0) return;
    var next = null;
    if (y >= h - edge) next = true;
    else if (y <= edge) next = false;
    if (next === null) return;
    var now = Date.now();
    if (now - (state.selEdgeLastAt || 0) < 420) return;
    var sel = window.getSelection();
    if (!sel || !sel.rangeCount) return;
    var range = sel.getRangeAt(0);
    var off = plainOffsets(range);
    if (off.start < 0 || off.end < 0) return;
    var startR = range.cloneRange();
    startR.collapse(true);
    var endR = range.cloneRange();
    endR.collapse(false);
    var sr = startR.getBoundingClientRect();
    var er = endR.getBoundingClientRect();
    var dStart = (x - sr.left) * (x - sr.left) + (y - sr.top) * (y - sr.top);
    var dEnd = (x - er.left) * (x - er.left) + (y - er.bottom) * (y - er.bottom);
    var draggingEnd = dEnd <= dStart;
    var before = state.page;
    // Hold BEFORE turn — goPage may synchronously notify clear when column snap
    // drops the native selection; hold must already be active.
    state.selEdgeLastAt = now;
    state.selEdgeHoldUntil = now + 420 + 80;
    turn(next);
    if (state.page === before) return;
    requestAnimationFrame(function () {
      var ok = extendSelectionAfterEdgeTurn(off, draggingEnd, x, y);
      paintLiveSelection();
      if (ok) {
        state.lastSelJson = "";
        notifySelectionToHost();
      }
      // Keep hold until cooldown ends so transient empty selectionchange is ignored.
      state.selEdgeHoldUntil = Math.max(state.selEdgeHoldUntil || 0, Date.now() + 80);
    });
  }

  /** Concatenate text-node values — must match plainOffsets / rangeFromOffsets. */
  function plainText() {
    var root = document.body;
    if (!root) return "";
    var walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, null);
    var parts = [];
    var n;
    while ((n = walker.nextNode())) parts.push(n.nodeValue || "");
    return parts.join("");
  }

  function plainOffsets(range) {
    var root = document.body;
    var walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, null);
    var start = -1, end = -1, pos = 0, n;
    while ((n = walker.nextNode())) {
      var len = n.nodeValue.length;
      if (start < 0 && n === range.startContainer) start = pos + range.startOffset;
      if (n === range.endContainer) {
        end = pos + range.endOffset;
        break;
      }
      pos += len;
    }
    return { start: start, end: end };
  }

  /** Collapse whitespace so rendered Selection.toString() matches raw textContent. */
  function normWs(s) {
    return String(s || "").replace(/\s+/g, "");
  }

  /**
   * Resolve raw [start,end) for a highlight. Offsets are authoritative when the
   * whitespace-stripped slice matches the stored quote; otherwise search with
   * a token regex that tolerates source newlines / indentation.
   */
  function resolveQuoteOffsets(text, quote, start, end, prefix, suffix) {
    var q = String(quote || "");
    var s = start | 0;
    var e = end | 0;
    if (s >= 0 && e > s && e <= text.length && normWs(text.substring(s, e)) === normWs(q)) {
      return { start: s, end: e };
    }
    var tokens = q.trim().split(/\s+/).filter(Boolean);
    if (!tokens.length) return null;
    var escaped = tokens.map(function (t) {
      return t.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
    });
    var re;
    try {
      re = new RegExp(escaped.join("\\s*"), "g");
    } catch (err) {
      return null;
    }
    var preferred = s >= 0 ? s : 0;
    var best = null;
    var bestDist = Infinity;
    var m;
    while ((m = re.exec(text)) !== null) {
      var ms = m.index;
      var me = ms + m[0].length;
      var dist = Math.abs(ms - preferred);
      var prefixOk =
        !prefix ||
        normWs(text.substring(Math.max(0, ms - (prefix.length + 8)), ms)).indexOf(
          normWs(prefix),
        ) >= 0;
      var suffixOk =
        !suffix ||
        normWs(text.substring(me, Math.min(text.length, me + suffix.length + 8))).indexOf(
          normWs(suffix),
        ) >= 0;
      if (prefix && suffix) {
        if (!(prefixOk && suffixOk)) {
          if (re.lastIndex === m.index) re.lastIndex++;
          continue;
        }
      } else if (prefix && !prefixOk) {
        if (re.lastIndex === m.index) re.lastIndex++;
        continue;
      } else if (suffix && !suffixOk) {
        if (re.lastIndex === m.index) re.lastIndex++;
        continue;
      }
      if (dist < bestDist) {
        bestDist = dist;
        best = { start: ms, end: me };
        if (dist === 0) break;
      }
      if (re.lastIndex === m.index) re.lastIndex++;
    }
    return best;
  }

  /** Prefix/suffix from raw offsets — suffix must start at end, not start+quote.length. */
  function context(start, end) {
    var text = plainText();
    var s = start | 0;
    var e = typeof end === "number" ? end | 0 : s;
    var prefix = text.substring(Math.max(0, s - 24), s);
    var suffix = text.substring(e, Math.min(text.length, e + 24));
    return { prefix: prefix, suffix: suffix, full: text };
  }

  function rangeFromOffsets(start, end) {
    var root = document.body;
    var walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, null);
    var pos = 0, n, startNode = null, startOff = 0, endNode = null, endOff = 0;
    while ((n = walker.nextNode())) {
      var len = n.nodeValue.length;
      if (!startNode && pos + len >= start) {
        startNode = n;
        startOff = start - pos;
      }
      if (pos + len >= end) {
        endNode = n;
        endOff = end - pos;
        break;
      }
      pos += len;
    }
    if (!startNode || !endNode) return null;
    var r = document.createRange();
    r.setStart(startNode, startOff);
    r.setEnd(endNode, endOff);
    return r;
  }

  /**
   * Text-node segments intersecting [range]. Cross-paragraph selections must
   * never put block <p> inside an inline <mark> (extractContents did that →
   * empty pink bars + broken layout, regression F1/S7b).
   */
  function collectTextSegmentsInRange(range) {
    var segments = [];
    if (!range) return segments;
    var root = range.commonAncestorContainer;
    if (root && root.nodeType === 3) {
      var a = range.startOffset | 0;
      var b = range.endOffset | 0;
      if (b > a) segments.push({ node: root, start: a, end: b });
      return segments;
    }
    if (!root || root.nodeType !== 1) {
      if (root && root.parentNode) root = root.parentNode;
      else return segments;
    }
    var walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, null);
    var n;
    while ((n = walker.nextNode())) {
      if (!range.intersectsNode(n)) continue;
      var start = 0;
      var end = (n.nodeValue || "").length;
      if (n === range.startContainer) start = range.startOffset | 0;
      if (n === range.endContainer) end = range.endOffset | 0;
      if (end <= start) continue;
      // Skip whitespace-only fragments between block boundaries (avoid empty bars).
      var slice = (n.nodeValue || "").slice(start, end);
      if (!/\S/.test(slice)) continue;
      segments.push({ node: n, start: start, end: end });
    }
    return segments;
  }

  /**
   * Wrap each text segment in its own <mark> (clone of [mark] template).
   * Safe across block boundaries; fill paints on every fragment.
   */
  function wrapRangeWithMark(range, mark) {
    var segments = collectTextSegmentsInRange(range);
    if (!segments.length) return false;
    // End→start so splitText offsets stay valid.
    for (var i = segments.length - 1; i >= 0; i--) {
      var seg = segments[i];
      var node = seg.node;
      var text = node.nodeValue || "";
      if (seg.end < text.length) node.splitText(seg.end);
      var mid = seg.start > 0 ? node.splitText(seg.start) : node;
      var m = mark.cloneNode(false);
      mid.parentNode.insertBefore(m, mid);
      m.appendChild(mid);
    }
    return true;
  }

  /** Promote every `_pending` segment to [id] (cross-paragraph creates many). */
  function promoteAllPending(id, color, underline, hasNote) {
    var pending = document.querySelectorAll('mark[data-hl="_pending"]');
    if (!pending.length) return false;
    var last = null;
    for (var i = 0; i < pending.length; i++) {
      var mark = pending[i];
      mark.setAttribute("data-hl", String(id));
      mark.className = highlightClassName(color, underline);
      if (hasNote) mark.setAttribute("data-has-note", "1");
      else mark.removeAttribute("data-has-note");
      last = mark;
    }
    document.querySelectorAll('.hl-note-bubble[data-hl-note="_pending"]').forEach(function (el) {
      el.remove();
    });
    // Drop stale bubbles that followed a pending segment.
    document.querySelectorAll(".hl-note-bubble").forEach(function (el) {
      if (el.getAttribute("data-hl-note") === String(id)) el.remove();
    });
    if (hasNote && last) {
      var bubble = document.createElement("span");
      bubble.className = "hl-note-bubble";
      bubble.setAttribute("data-hl-note", String(id));
      bubble.setAttribute("aria-label", "Заметка");
      bubble.setAttribute("role", "button");
      last.insertAdjacentElement("afterend", bubble);
    }
    return true;
  }

  function detectCover() {
    return !!(
      document.querySelector('.wrap img[alt="Обложка"]') ||
      document.querySelector("body > .wrap > img") ||
      document.querySelector("#books-page-inner > .wrap > img")
    );
  }

  function ensureViewport() {
    var meta = document.querySelector('meta[name="viewport"]');
    if (!meta) {
      meta = document.createElement("meta");
      meta.setAttribute("name", "viewport");
      meta.setAttribute(
        "content",
        "width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no"
      );
      (document.head || document.documentElement).appendChild(meta);
    } else {
      meta.setAttribute(
        "content",
        "width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no"
      );
    }
  }

  function removeStyle(id) {
    var el = document.getElementById(id);
    if (el) el.remove();
  }

  /** Unwrap previous pager so re-layout can rebuild cleanly. */
  function unwrapPager() {
    var viewport = document.getElementById("books-page-viewport");
    if (!viewport) return;
    var inner = document.getElementById("books-page-inner");
    var host = document.body;
    if (inner) {
      while (inner.firstChild) host.insertBefore(inner.firstChild, viewport);
    }
    viewport.remove();
  }

  /**
   * FB2→EPUB exports wrap a whole chapter in one <span id="…"> that still
   * contains block <p>/<div> children. The span stays display:inline, so
   * column layout measures a huge unwrapped strip, paragraphs ignore the
   * reader side padding, and lines overflow with words colliding.
   */
  function unwrapBlockSpans(root) {
    if (!root) return;
    var spans = Array.prototype.slice.call(root.children || []);
    for (var i = 0; i < spans.length; i++) {
      var span = spans[i];
      if (!span || span.tagName !== "SPAN") continue;
      var hasBlock = false;
      for (var j = 0; j < span.children.length; j++) {
        var tag = span.children[j].tagName;
        if (
          tag === "DIV" ||
          tag === "P" ||
          tag === "UL" ||
          tag === "OL" ||
          tag === "TABLE" ||
          tag === "BLOCKQUOTE" ||
          tag === "SECTION" ||
          tag === "ARTICLE" ||
          /^H[1-6]$/.test(tag)
        ) {
          hasBlock = true;
          break;
        }
      }
      if (!hasBlock) continue;
      while (span.firstChild) root.insertBefore(span.firstChild, span);
      root.removeChild(span);
    }
  }

  /**
   * Structure:
   * body
   *   #books-page-viewport  (overflow hidden, 100vw x 100vh)
   *     #books-page-inner   (CSS columns; translated horizontally)
   */
  function ensurePager() {
    if (document.getElementById("books-page-viewport")) return;
    var viewport = document.createElement("div");
    viewport.id = "books-page-viewport";
    var inner = document.createElement("div");
    inner.id = "books-page-inner";
    while (document.body.firstChild) {
      inner.appendChild(document.body.firstChild);
    }
    viewport.appendChild(inner);
    document.body.appendChild(viewport);
    viewport.addEventListener(
      "scroll",
      function () {
        snapViewportToPage();
      },
      { passive: true }
    );
  }

  /** Each h1 chapter starts a fresh page; keep the following title with it. */
  var CHAPTER_BREAK_CSS =
    "#books-page-inner h1{break-before:column!important;" +
    "-webkit-column-break-before:always!important;" +
    "break-after:avoid;break-inside:avoid;}" +
    "#books-page-inner h1+h2{break-before:avoid;break-after:avoid;break-inside:avoid;}" +
    "#books-page-inner h2{break-inside:avoid;}";

  function chromeInsetsCss() {
    var dpr = window.devicePixelRatio || 1;
    // Host always passes fixed gutters (stable across chrome show/hide).
    // Top stays short so the glass bar covers the first page lines.
    // Small CSS slack keeps subpixel / font metrics from peeking under overlays.
    var slack = 6;
    var top =
      state.chromeTopPx > 0
        ? Math.max(8, Math.round(state.chromeTopPx / dpr) + slack)
        : 22;
    var bottom =
      state.chromeBottomPx > 0
        ? Math.max(52, Math.round(state.chromeBottomPx / dpr) + slack)
        : 56;
    return { top: top, bottom: bottom };
  }

  function injectChromeCss(scrollMode) {
    removeStyle("books-reader-chrome");
    var side = 22;
    var insets = chromeInsetsCss();
    var top = insets.top;
    var bottom = insets.bottom;
    var w = state.pageW;
    var h = state.pageH;
    var css;
    if (state.isCover) {
      css =
        "html,body{margin:0!important;padding:0!important;height:100%!important;width:100%!important;overflow:hidden!important;}" +
        "#books-page-viewport,#books-page-inner{display:contents;}" +
        ".wrap{min-height:100%;height:100%;display:flex;align-items:center;justify-content:center;padding:12px;box-sizing:border-box;}" +
        "img{max-width:100%!important;max-height:100%!important;height:auto!important;width:auto!important;object-fit:contain!important;}" +
        SELECT_CSS +
        HL_CSS;
    } else if (scrollMode) {
      css =
        "html,body{margin:0!important;padding:0!important;}" +
        "#books-page-viewport{display:block;width:100%;min-height:100%;}" +
        "#books-page-inner{display:block;padding:" +
        top +
        "px " +
        side +
        "px " +
        bottom +
        "px " +
        side +
        "px;box-sizing:border-box;max-width:100%;" +
        "word-wrap:break-word;overflow-wrap:anywhere;}" +
        "img,svg,video,table{max-width:100%!important;height:auto!important;}" +
        "pre,code{white-space:pre-wrap!important;word-break:break-word!important;}" +
        CHAPTER_BREAK_CSS +
        /* Fixed-layout neutralization (Apple Pages) */
        "#books-page-inner div,#books-page-inner p,#books-page-inner span{" +
        "position:static!important;left:auto!important;top:auto!important;" +
        "width:auto!important;max-width:100%!important;height:auto!important;white-space:normal!important;}" +
        SELECT_CSS +
        HL_CSS;
    } else {
      // Page stride MUST equal viewport width. Do not put horizontal padding on the
      // multicol container itself (that shrinks columns and causes adjacent-page bleed).
      // Top margin + explicit content height leave a bottom gutter for chrome/cue
      // without relying on border-box padding (which some EPUB CSS fights).
      var contentH = Math.max(1, h - top - bottom);
      css =
        "html,body{margin:0!important;padding:0!important;width:" +
        w +
        "px!important;height:" +
        h +
        "px!important;overflow:hidden!important;}" +
        /* No contain:paint — it drops <mark> background paints in CSS columns on
         * Oppo/Chromium even when getComputedStyle reports the color. */
        "#books-page-viewport{position:relative;width:" +
        w +
        "px;height:" +
        h +
        "px;overflow:hidden!important;" +
        "clip-path:inset(0);-webkit-clip-path:inset(0);box-sizing:border-box;padding:0;}" +
        "#books-page-inner{display:block;width:" +
        w +
        "px;height:" +
        contentH +
        "px;max-height:" +
        contentH +
        "px;margin:" +
        top +
        "px 0 0 0;padding:0;box-sizing:border-box;" +
        "column-width:" +
        w +
        "px;-webkit-column-width:" +
        w +
        "px;column-gap:0;-webkit-column-gap:0;column-fill:auto;-webkit-column-fill:auto;" +
        "max-width:none;" +
        "word-wrap:break-word;overflow-wrap:anywhere;}" +
        "#books-page-inner > *{padding-left:" +
        side +
        "px!important;padding-right:" +
        side +
        "px!important;box-sizing:border-box;max-width:100%!important;}" +
        "#books-page-inner > span{display:block!important;width:100%!important;}" +
        "img,svg,video,table{max-width:100%!important;height:auto!important;}" +
        "pre,code{white-space:pre-wrap!important;word-break:break-word!important;}" +
        CHAPTER_BREAK_CSS +
        ".epigraph{margin-left:12%!important;width:76%!important;max-width:100%!important;}" +
        "#books-page-inner [style*='position:absolute'],#books-page-inner [style*='position: absolute']{" +
        "position:static!important;left:auto!important;top:auto!important;" +
        "width:auto!important;max-width:100%!important;height:auto!important;white-space:normal!important;}" +
        SELECT_CSS +
        HL_CSS;
    }
    var style = document.createElement("style");
    style.id = "books-reader-chrome";
    style.textContent = css;
    (document.head || document.documentElement).appendChild(style);
  }

  /** True if the current scrollLeft page has readable text / media in-view. */
  function pageLooksBlank() {
    var viewport = document.getElementById("books-page-viewport");
    var inner = document.getElementById("books-page-inner");
    if (!viewport) return true;
    // Probe the content box (inner), not the padded viewport gutters.
    var rect = (inner || viewport).getBoundingClientRect();
    if (rect.width < 2 || rect.height < 2) return true;
    var probes = [
      [0.2, 0.25],
      [0.5, 0.4],
      [0.8, 0.55],
      [0.35, 0.7],
      [0.65, 0.85],
    ];
    for (var i = 0; i < probes.length; i++) {
      var x = rect.left + rect.width * probes[i][0];
      var y = rect.top + rect.height * probes[i][1];
      var el =
        document.elementFromPoint(x, y) ||
        (document.caretRangeFromPoint &&
          (function () {
            var r = document.caretRangeFromPoint(x, y);
            return r && r.startContainer
              ? r.startContainer.nodeType === 3
                ? r.startContainer.parentElement
                : r.startContainer
              : null;
          })());
      if (!el) continue;
      if (el === viewport || el.id === "books-page-inner" || el === document.body) {
        continue;
      }
      var tag = (el.tagName || "").toLowerCase();
      if (tag === "img" || tag === "svg" || tag === "video" || tag === "canvas") {
        return false;
      }
      var text = (el.innerText || el.textContent || "").replace(/\s+/g, "");
      if (text.length > 0) return false;
    }
    return true;
  }

  /** Soft ceiling from plain text so wild scrollWidth spikes cannot ship as N/74. */
  function pageCountCapFromText() {
    var root = document.getElementById("books-page-inner") || document.body;
    var text = (root.innerText || root.textContent || "").replace(/\s+/g, " ").trim();
    var chars = text.length;
    if (chars <= 0) return 4;
    // Tall-phone column ≈ 900–1400 chars/page with reading gutters. A single-file
    // book on a dense phone can land nearer 500 chars/page, so keep 2× slack.
    // est+16 clipped that layout (938 vs 1576) and hid chapter headings.
    // 2× still rejects scrollWidth spikes such as 6 → 74.
    var est = Math.max(1, Math.ceil(chars / 900));
    return Math.max(6, est * 2 + 4);
  }

  function settlePageCount(count) {
    var next = Math.max(1, count | 0);
    var prev = state.settledPageCount | 0;
    if (prev <= 1) {
      state.settledPageCount = next;
      return next;
    }
    // Accept small drift; require confirmation-scale jump before replacing settled value.
    if (next <= prev + 2 || next * 2 <= prev * 3) {
      state.settledPageCount = next;
      return next;
    }
    // Sudden inflation (e.g. 14 → 74): keep settled until a later remasure agrees.
    if (next > prev * 2 && next > prev + 6) {
      return prev;
    }
    state.settledPageCount = next;
    return next;
  }

  /**
   * Apply deferred goPage / jumpToHighlight / jumpToFragment after columns exist.
   * Non-zero wantedPage waits until pageCount > 1 or layoutSettled (true 1-page chapter).
   */
  function tryApplyWantedNav() {
    if (!state.ready && state.paginated && !state.isCover) return false;

    if (state.wantedHighlightId) {
      var hlId = state.wantedHighlightId;
      var hlEl = null;
      try {
        hlEl = document.querySelector('mark[data-hl="' + hlId + '"]');
      } catch (e0) {
        hlEl = null;
      }
      if (hlEl) {
        state.wantedHighlightId = null;
        state.wantedPage = null;
        state.wantedFragment = null;
        forgetBookmarkAlign();
        jumpToElement(hlEl);
        return true;
      }
      // Marks may still be painting — keep wantedHighlightId for a later call.
    }

    if (state.wantedFragment) {
      var frag = state.wantedFragment;
      if (findFragmentTarget(frag)) {
        state.wantedFragment = null;
        state.wantedPage = null;
        state.wantedBookmark = null;
        forgetBookmarkAlign();
        jumpToFragment(frag);
        return true;
      }
    }

    if (state.wantedBookmark) {
      var bm = state.wantedBookmark;
      if (
        (bm.page | 0) > 0 &&
        state.paginated &&
        !state.isCover &&
        state.pageCount <= 1 &&
        !state.layoutSettled
      ) {
        return false;
      }
      state.wantedBookmark = null;
      state.wantedPage = null;
      applyBookmarkJump(bm);
      return true;
    }

    if (state.wantedPage != null && state.wantedPage !== undefined) {
      var req = state.wantedPage | 0;
      if (
        req > 0 &&
        state.paginated &&
        !state.isCover &&
        state.pageCount <= 1 &&
        !state.layoutSettled
      ) {
        return false;
      }
      state.wantedPage = null;
      var next = Math.max(0, Math.min(state.pageCount - 1, req));
      state.pageRestoreGen = (state.pageRestoreGen | 0) + 1;
      forgetBookmarkAlign();
      state.page = next;
      if (next > 0) state.lastReadingPage = next;
      applyPageTransform();
      notifyHost();
      return true;
    }
    return false;
  }

  function measurePages() {
    if (state.isCover || !state.paginated) {
      state.pageCount = 1;
      state.settledPageCount = 1;
      state.page = 0;
      tryApplyWantedNav();
      return;
    }
    var viewport = document.getElementById("books-page-viewport");
    var inner = document.getElementById("books-page-inner");
    if (!viewport || !inner) {
      state.pageCount = 1;
      return;
    }
    var keepPage = state.page | 0;
    if (state.wantedPage != null && state.wantedPage !== undefined) {
      keepPage = state.wantedPage | 0;
    }
    var stride = columnStride();
    if (stride <= 0) {
      state.pageCount = Math.max(1, state.settledPageCount | 0);
      return;
    }
    state.allowViewportScroll = true;
    viewport.scrollLeft = 0;
    void inner.offsetWidth;
    // Prefer viewport scrollWidth (column stride container). inner.scrollWidth alone
    // can explode when column layout has not settled yet.
    var sw = Math.max(viewport.scrollWidth, stride);
    var innerSw = inner.scrollWidth || 0;
    if (innerSw > 0 && innerSw <= sw * 1.15) {
      sw = Math.max(sw, innerSw);
    }
    // Prefer floor+epsilon so a fractional trailing column (subpixel / empty) is not kept.
    var raw = sw / stride;
    var count = Math.max(1, Math.floor(raw + 0.02));
    if (raw - count > 0.55) count += 1;
    // Drop trailing blank columns (common with tall images / column-fill:auto).
    var trimmed = 0;
    while (count > 1 && trimmed < 24) {
      viewport.scrollLeft = Math.round((count - 1) * stride);
      void viewport.offsetWidth;
      if (!pageLooksBlank()) break;
      count -= 1;
      trimmed += 1;
    }
    var cap = pageCountCapFromText();
    if (count > cap) count = cap;
    count = settlePageCount(count);
    state.pageCount = Math.max(1, count);
    // Prefer deferred wantedPage over the transient keep while measuring.
    if (state.wantedPage != null && state.wantedPage !== undefined) {
      keepPage = state.wantedPage | 0;
    }
    state.page = Math.max(0, Math.min(state.pageCount - 1, keepPage));
    state.allowViewportScroll = false;
    applyPageTransform();
    tryApplyWantedNav();
  }


  function withPreservedPage(mutate) {
    var keepPage = state.page | 0;
    if (keepPage === 0 && (state.lastReadingPage | 0) > 0) {
      keepPage = state.lastReadingPage | 0;
    }
    var gen = (state.pageRestoreGen = (state.pageRestoreGen | 0) + 1);
    var vp0 = document.getElementById("books-page-viewport");
    var slBefore = vp0 ? vp0.scrollLeft : -1;
    try {
      mutate();
    } finally {
      if (!state.paginated || state.isCover) return;
      function restore() {
        if (gen !== state.pageRestoreGen) return false;
        var max = Math.max(1, state.pageCount | 0) - 1;
        state.page = Math.max(0, Math.min(max, keepPage));
        applyPageTransform();
        // Keep Compose page label in sync after mark wrap (save path).
        notifyHost();
        return true;
      }
      restore();
      var vp1 = document.getElementById("books-page-viewport");
      var slAfter = vp1 ? vp1.scrollLeft : -1;
      if (window.BooksHost && window.BooksHost.onPageDebug) {
        window.BooksHost.onPageDebug(
          "preserve keep=" +
            keepPage +
            " page=" +
            state.page +
            " last=" +
            state.lastReadingPage +
            " gen=" +
            gen +
            " sl=" +
            slBefore +
            "->" +
            slAfter,
        );
      }
      requestAnimationFrame(function () {
        restore();
        requestAnimationFrame(restore);
      });
    }
  }

  function columnStride() {
    var viewport = document.getElementById("books-page-viewport");
    var inner = document.getElementById("books-page-inner");
    var fromVp = viewport ? viewport.clientWidth : 0;
    var fromInner = 0;
    if (inner) {
      var cs = window.getComputedStyle(inner);
      fromInner = parseFloat(cs.columnWidth || cs.webkitColumnWidth) || 0;
    }
    var w = Math.round(fromVp || fromInner || state.pageW || 0);
    if (w > 0) state.pageW = w;
    return state.pageW;
  }

  function setBookmarkClip(on) {
    var viewport = document.getElementById("books-page-viewport");
    if (!viewport) return;
    if (!on) {
      viewport.style.clipPath = "";
      viewport.style.webkitClipPath = "";
      return;
    }
    var insets = chromeInsetsCss();
    var clip =
      "inset(" +
      Math.max(0, insets.top - 2) +
      "px 0 " +
      Math.max(0, insets.bottom - 2) +
      "px 0)";
    viewport.style.clipPath = clip;
    viewport.style.webkitClipPath = clip;
  }

  function clearBookmarkAlign() {
    var inner = document.getElementById("books-page-inner");
    if (inner) inner.style.transform = "";
    setBookmarkClip(false);
  }

  function forgetBookmarkAlign() {
    state.bookmarkAlign = null;
    clearBookmarkAlign();
  }

  function rangeLeadRect(range) {
    if (!range) return null;
    var rects = range.getClientRects();
    if (rects && rects.length) return rects[0];
    var rect = range.getBoundingClientRect();
    if (rect && (rect.width || rect.height)) return rect;
    if (range.startContainer && range.startContainer.parentElement) {
      return range.startContainer.parentElement.getBoundingClientRect();
    }
    return rect;
  }

  /** Paginated jump to the page that actually contains this range, not the parent block. */
  function jumpToRange(range) {
    if (!range) return false;
    if (state.paginated && !state.isCover) {
      var viewport = document.getElementById("books-page-viewport");
      var stride = columnStride();
      var rect = rangeLeadRect(range);
      if (!viewport || stride <= 0 || !rect) return false;
      var vr = viewport.getBoundingClientRect();
      var left = rect.left - vr.left + viewport.scrollLeft;
      var page = Math.max(
        0,
        Math.min(state.pageCount - 1, Math.floor((left + 1) / stride))
      );
      state.pageRestoreGen = (state.pageRestoreGen | 0) + 1;
      state.page = page;
      if (page > 0) state.lastReadingPage = page;
      applyPageTransform();
      notifyHost();
      return true;
    }
    try {
      var el = range.startContainer && range.startContainer.parentElement;
      if (el) el.scrollIntoView({ block: "start", inline: "nearest" });
    } catch (e) {}
    return true;
  }

  function applyBookmarkAlign() {
    var align = state.bookmarkAlign;
    if (!align) return;
    var range = rangeFromOffsets(align.start | 0, (align.start | 0) + 1);
    if (!range) return;
    var rect = rangeLeadRect(range);
    if (!rect) return;
    if (state.paginated && !state.isCover) {
      var inner = document.getElementById("books-page-inner");
      if (!inner) return;
      // Measure against the unshifted column box. A live translateY moves both
      // the sentence and inner, so a second pass would otherwise double the shift.
      inner.style.transform = "";
      range = rangeFromOffsets(align.start | 0, (align.start | 0) + 1);
      rect = rangeLeadRect(range);
      if (!rect) return;
      var delta = rect.top - inner.getBoundingClientRect().top;
      if (Math.abs(delta) >= 2) {
        inner.style.transform = "translateY(" + (-delta) + "px)";
      }
      // Keep the shifted lines out of the reserved chrome gutters.
      setBookmarkClip(true);
      return;
    }
    try {
      var el = range.startContainer.parentElement;
      if (el) el.scrollIntoView({ block: "start", inline: "nearest" });
    } catch (e) {}
  }

  function applyBookmarkJump(bm) {
    forgetBookmarkAlign();
    var page = bm && bm.page != null ? bm.page | 0 : 0;
    var quote = (bm && bm.quote) || "";
    var start = bm && bm.start != null ? bm.start | 0 : 0;
    var end = bm && bm.end != null ? bm.end | 0 : 0;
    var text = plainText();
    var resolved = null;
    var legacyPageOffsets = start === end;
    if (!legacyPageOffsets && end > start) {
      resolved = resolveQuoteOffsets(text, quote, start, end, "", "");
    }
    if (!resolved && quote) {
      var preferred = start;
      if (legacyPageOffsets && state.pageCount > 1) {
        preferred = Math.floor((page / state.pageCount) * text.length);
      }
      resolved = resolveQuoteOffsets(text, quote, preferred, preferred, "", "");
    }
    if (!resolved) {
      goPage(page);
      return false;
    }
    var range = rangeFromOffsets(resolved.start, resolved.start + 1);
    if (!jumpToRange(range)) goPage(page);
    state.bookmarkAlign = { start: resolved.start, end: resolved.end };
    applyBookmarkAlign();
    notifyHost();
    return true;
  }

  function visiblePageAnchor(maxChars) {
    var limit = Math.max(40, maxChars | 0 || 160);
    var viewport = document.getElementById("books-page-viewport");
    var inner = document.getElementById("books-page-inner") || document.body;
    if (!state.paginated || state.isCover || !viewport) {
      var fallback = ((inner.innerText || inner.textContent || "") + "")
        .replace(/\s+/g, " ")
        .trim()
        .slice(0, limit);
      return { text: fallback, start: 0, end: Math.min(fallback.length, plainText().length) };
    }
    var vr = viewport.getBoundingClientRect();
    var insets = chromeInsetsCss();
    var visTop = vr.top + insets.top - 2;
    var visBottom = vr.bottom - insets.bottom + 2;
    var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, null);
    var n;
    var pos = 0;
    var start = -1;
    while ((n = walker.nextNode())) {
      var raw = n.nodeValue || "";
      var len = raw.length;
      if (!len) continue;
      if (start < 0 && raw.replace(/\s+/g, "").length) {
        for (var ci = 0; ci < raw.length; ci++) {
          if (!raw.charAt(ci).replace(/\s+/g, "").length) continue;
          var chRange = document.createRange();
          chRange.setStart(n, ci);
          chRange.setEnd(n, Math.min(raw.length, ci + 1));
          var r = chRange.getBoundingClientRect();
          if (
            r &&
            (r.width || r.height) &&
            r.bottom > visTop &&
            r.top < visBottom &&
            r.right > vr.left + 2 &&
            r.left < vr.right - 2
          ) {
            start = pos + ci;
            break;
          }
        }
      }
      if (start >= 0) break;
      pos += len;
    }
    if (start < 0) start = 0;
    var text = plainText();
    var slice = text.substring(start, Math.min(text.length, start + limit)).replace(/\s+/g, " ").trim();
    var end = Math.min(text.length, start + Math.max(1, slice.length));
    return { text: slice, start: start, end: end };
  }

  function applyPageTransform() {
    var viewport = document.getElementById("books-page-viewport");
    if (!viewport || state.isCover || !state.paginated) {
      if (viewport) viewport.scrollLeft = 0;
      return;
    }
    var stride = columnStride();
    var target = Math.round(state.page * stride);
    viewport.scrollLeft = target;
    // Chromium sometimes leaves a subpixel residual → adjacent-column bleed / right shift.
    if (Math.abs(viewport.scrollLeft - target) > 0.5) {
      viewport.scrollLeft = target;
    }
    state.lastReadingPage = state.page;
    paintLiveSelection();
  }

  function notifyHost() {
    if (!window.BooksHost || !window.BooksHost.onPageInfo) return;
    var pct =
      state.pageCount <= 1 ? 0 : (state.page / (state.pageCount - 1)) * 100;
    window.BooksHost.onPageInfo(state.page, state.pageCount, pct);
  }

  /**
   * WebView window box. documentElement.clientHeight grows with a long chapter
   * before html/body are constrained, and using that value makes one giant
   * column so the reader stays on the cover.
   */
  function windowBox() {
    var vv = window.visualViewport;
    var w =
      (vv && vv.width) ||
      window.innerWidth ||
      document.documentElement.clientWidth ||
      360;
    var h =
      (vv && vv.height) ||
      window.innerHeight ||
      document.documentElement.clientHeight ||
      640;
    return { w: Math.max(1, Math.round(w)), h: Math.max(1, Math.round(h)) };
  }

  function layout(scrollMode) {
    ensureViewport();
    state.lastScrollMode = !!scrollMode;
    state.layoutSettled = false;
    // Always size to the WebView window box (not a previously inset child).
    var box = windowBox();
    state.pageW = box.w;
    state.pageH = box.h;
    state.isCover = detectCover();
    // Detect cover before wrapping; also after wrap
    if (!state.isCover) {
      unwrapPager();
      unwrapBlockSpans(document.body);
      // re-detect after unwrap
      state.isCover = detectCover();
    }
    state.paginated = !scrollMode && !state.isCover;

    if (state.isCover) {
      unwrapPager();
      injectChromeCss(false);
      state.pageCount = 1;
      state.page = 0;
      state.ready = true;
      state.layoutSettled = true;
      notifyHost();
      tryApplyWantedNav();
      return;
    }

    ensurePager();
    // Cover might have been only .wrap — recheck inside inner
    state.isCover = detectCover();
    if (state.isCover) {
      unwrapPager();
      injectChromeCss(false);
      state.paginated = false;
      state.pageCount = 1;
      state.page = 0;
      state.ready = true;
      state.layoutSettled = true;
      notifyHost();
      tryApplyWantedNav();
      return;
    }

    // Relayout must keep the sentence offsets; only the visual shift is recomputed.
    clearBookmarkAlign();
    state.paginated = !scrollMode;
    // Keep pageW/H as the window box; injectChromeCss sizes viewport to match.
    var boxAfterWrap = windowBox();
    state.pageW = boxAfterWrap.w;
    state.pageH = boxAfterWrap.h;
    injectChromeCss(!!scrollMode);

    if (state.paginated) {
      requestAnimationFrame(function () {
        requestAnimationFrame(function () {
          measurePages();
          applyPageTransform();
          applyBookmarkAlign();
          state.ready = true;
          notifyHost();
          tryApplyWantedNav();
          // Images/fonts can expand columns after first paint — remasure once.
          var imgs = document.images;
          var pending = 0;
          for (var i = 0; i < imgs.length; i++) {
            if (!imgs[i].complete) pending++;
          }
          function remasure() {
            if (!state.paginated) return;
            state.layoutSettled = true;
            measurePages();
            applyPageTransform();
            applyBookmarkAlign();
            notifyHost();
            tryApplyWantedNav();
          }
          if (pending > 0) {
            var left = pending;
            for (var j = 0; j < imgs.length; j++) {
              if (imgs[j].complete) continue;
              imgs[j].addEventListener(
                "load",
                function () {
                  left--;
                  if (left <= 0) remasure();
                },
                { once: true },
              );
              imgs[j].addEventListener(
                "error",
                function () {
                  left--;
                  if (left <= 0) remasure();
                },
                { once: true },
              );
            }
          } else {
            setTimeout(remasure, 120);
          }
        });
      });
    } else {
      var viewport = document.getElementById("books-page-viewport");
      if (viewport) viewport.scrollLeft = 0;
      state.pageCount = 1;
      state.page = 0;
      state.ready = true;
      state.layoutSettled = true;
      notifyHost();
      tryApplyWantedNav();
    }
  }

  function goPage(index) {
    if (!state.paginated) return false;
    var requested = index | 0;
    // Remember intent so a premature clamp cannot forget page N forever.
    state.wantedPage = requested;
    // While columns are still pageCount===1, do not clamp a non-zero request to 0.
    if (
      requested > 0 &&
      state.pageCount <= 1 &&
      !state.isCover &&
      !state.layoutSettled
    ) {
      if (window.BooksHost && window.BooksHost.onPageDebug) {
        window.BooksHost.onPageDebug(
          "goPage defer wanted=" +
            requested +
            " ready=" +
            state.ready +
            " count=" +
            state.pageCount +
            " settled=" +
            state.layoutSettled,
        );
      }
      return false;
    }
    state.wantedPage = null;
    var next = Math.max(0, Math.min(state.pageCount - 1, requested));
    state.pageRestoreGen = (state.pageRestoreGen | 0) + 1;
    forgetBookmarkAlign();
    if (next === state.page) {
      applyPageTransform();
      return false;
    }
    state.page = next;
    if (next > 0) state.lastReadingPage = next;
    applyPageTransform();
    notifyHost();
    // Column snap often drops the native selection without a useful selectionchange.
    if (!hasActiveSelection() && !(state.selEdgeHoldUntil && Date.now() < state.selEdgeHoldUntil)) {
      notifySelectionClearedToHost();
    }
    return true;
  }

  function closestAnchor(el) {
    var node = el;
    while (node && node !== document && node !== document.documentElement) {
      if (node.nodeType === 1) {
        var tag = (node.tagName || "").toLowerCase();
        if (tag === "a" && node.getAttribute && node.getAttribute("href")) {
          return node;
        }
      }
      node = node.parentNode || node.parentElement;
    }
    return null;
  }

  function findFragmentTarget(fragment) {
    if (!fragment) return null;
    var el = null;
    try {
      el = document.getElementById(fragment);
    } catch (e) {}
    if (el) return el;
    var named = document.getElementsByName(fragment);
    if (named && named.length) return named[0];
    try {
      el = document.querySelector('[id="' + fragment.replace(/"/g, '\\"') + '"]');
    } catch (e2) {}
    return el || null;
  }

  /** Jump to an element in paginated (column) or scroll mode. */
  function jumpToElement(el) {
    if (!el) return false;
    if (state.paginated && !state.isCover) {
      var viewport = document.getElementById("books-page-viewport");
      var stride = columnStride();
      if (!viewport || stride <= 0) return false;
      var er = el.getBoundingClientRect();
      var vr = viewport.getBoundingClientRect();
      var left = er.left - vr.left + viewport.scrollLeft;
      var page = Math.max(
        0,
        Math.min(state.pageCount - 1, Math.floor((left + 1) / stride))
      );
      // Invalidate withPreservedPage rAF restores (applyHighlights) so they cannot
      // undo this jump back to the pre-mutation keepPage (often 0 after remount).
      state.pageRestoreGen = (state.pageRestoreGen | 0) + 1;
      state.page = page;
      if (page > 0) state.lastReadingPage = page;
      applyPageTransform();
      notifyHost();
      return true;
    }
    try {
      el.scrollIntoView({ block: "center", inline: "nearest" });
    } catch (e) {
      try {
        el.scrollIntoView(true);
      } catch (e2) {}
    }
    return true;
  }

  function jumpToFragment(fragment) {
    var el = findFragmentTarget(fragment);
    return jumpToElement(el);
  }

  /** 0-based CSS page of a fragment, or -1 when the heading is not in this spine. */
  function pageForFragment(fragment) {
    var el = findFragmentTarget(fragment);
    if (!el) return -1;
    if (!state.paginated || state.isCover) return 0;
    var viewport = document.getElementById("books-page-viewport");
    var stride = columnStride();
    if (!viewport || stride <= 0) return -1;
    var er = el.getBoundingClientRect();
    var vr = viewport.getBoundingClientRect();
    var left = er.left - vr.left + viewport.scrollLeft;
    var page = Math.floor((left + 1) / stride);
    var max = Math.max(0, (state.pageCount | 0) - 1);
    if (page < 0) page = 0;
    if (page > max) page = max;
    return page;
  }

  function pagesForFragments(json) {
    var ids = [];
    try {
      ids = JSON.parse(json || "[]") || [];
    } catch (e) {
      ids = [];
    }
    var out = [];
    for (var i = 0; i < ids.length; i++) {
      out.push(pageForFragment(ids[i]));
    }
    return out;
  }

  /**
   * Handle an in-book <a href>. Returns true if the tap should NOT toggle chrome.
   * Intra-doc fragments are jumped locally; cross-spine / file links go to the host.
   */
  function handleLinkHref(href) {
    if (!href) return false;
    var trimmed = String(href).trim();
    if (!trimmed || trimmed === "#") return true;
    var lower = trimmed.toLowerCase();
    if (
      lower.indexOf("javascript:") === 0 ||
      lower.indexOf("mailto:") === 0 ||
      lower.indexOf("tel:") === 0
    ) {
      return true;
    }
    if (lower.indexOf("http://") === 0 || lower.indexOf("https://") === 0) {
      if (window.BooksHost && window.BooksHost.onExternalLink) {
        window.BooksHost.onExternalLink(trimmed);
      }
      return true;
    }
    var hashIdx = trimmed.indexOf("#");
    var path = hashIdx >= 0 ? trimmed.substring(0, hashIdx) : trimmed;
    var fragment = hashIdx >= 0 ? trimmed.substring(hashIdx + 1) : "";
    var pathOnly = path.split("?")[0];
    var leaf = pathOnly.split("/").pop() || "";
    var currentLeaf = "";
    try {
      currentLeaf = (window.location.pathname || "").split("/").pop() || "";
    } catch (e) {}
    var sameDoc =
      !pathOnly ||
      pathOnly === "#" ||
      leaf === currentLeaf ||
      leaf === decodeURIComponent(currentLeaf);

    if (sameDoc) {
      if (fragment) jumpToFragment(fragment);
      return true;
    }

    if (window.BooksHost && window.BooksHost.onInternalLink) {
      window.BooksHost.onInternalLink(trimmed);
      return true;
    }
    return false;
  }

  function turn(next) {
    if (state.isCover) {
      if (window.BooksHost && window.BooksHost.onChapterTurn) {
        window.BooksHost.onChapterTurn(!!next);
      }
      return;
    }
    if (!state.paginated) {
      if (window.BooksHost && window.BooksHost.onChapterTurn) {
        window.BooksHost.onChapterTurn(!!next);
      }
      return;
    }
    if (next) {
      if (state.page < state.pageCount - 1) {
        goPage(state.page + 1);
      } else if (window.BooksHost && window.BooksHost.onChapterTurn) {
        window.BooksHost.onChapterTurn(true);
      }
    } else {
      if (state.page > 0) {
        goPage(state.page - 1);
      } else if (window.BooksHost && window.BooksHost.onChapterTurn) {
        window.BooksHost.onChapterTurn(false);
      }
    }
  }

  window.BooksReader = {
    setSpineIndex: function (index) {
      state.spineIndex = index | 0;
    },
    getSelectionLocator: function (spineIndex) {
      var sel = window.getSelection();
      if (!sel || sel.isCollapsed || !sel.rangeCount) return null;
      var quote = sel.toString();
      if (!quote || !quote.trim()) return null;
      var range = sel.getRangeAt(0);
      var off = plainOffsets(range);
      if (off.start < 0 || off.end < 0) return null;
      var ctx = context(off.start, off.end);
      var idx = typeof spineIndex === "number" ? spineIndex : state.spineIndex;
      var payload = {
        spineIndex: idx | 0,
        startOffset: off.start,
        endOffset: off.end,
        textQuote: quote,
        textPrefix: ctx.prefix,
        textSuffix: ctx.suffix,
        pageIndex: state.page | 0,
      };
      var rect = selectionClientRect(range);
      if (rect) {
        // Convert CSS px → Android view px so Compose can offset without guessing density.
        var dpr = window.devicePixelRatio || 1;
        payload.rectTop = rect.top * dpr;
        payload.rectLeft = rect.left * dpr;
        payload.rectBottom = rect.bottom * dpr;
        payload.rectRight = rect.right * dpr;
      }
      return JSON.stringify(payload);
    },
    clearSelection: function () {
      var s = window.getSelection();
      if (s) s.removeAllRanges();
      clearLiveSelectionPaint();
      notifySelectionClearedToHost();
    },
    /**
     * Paint the live selection as a colored mark immediately (before Room
     * round-trip). Returns the locator JSON or null.
     */
    commitSelectionHighlight: function (color, underline) {
      var sel = window.getSelection();
      if (!sel || sel.isCollapsed || !sel.rangeCount) return null;
      var loc = this.getSelectionLocator(state.spineIndex);
      if (!loc) return null;
      var range = sel.getRangeAt(0).cloneRange();
      sel.removeAllRanges();
      clearLiveSelectionPaint();
      // Do not notify host clear here — Compose may keep the color bubble open
      // for recolor (P0-3). selectionchange still fires; host can ignore briefly.
      state.lastSelJson = "";
      withPreservedPage(function () {
        var mark = document.createElement("mark");
        mark.setAttribute("data-hl", "_pending");
        mark.className = highlightClassName(color, underline);
        wrapRangeWithMark(range, mark);
      });
      return loc;
    },
    /**
     * Map painted `_pending` mark → real Room id without a full rebuild flash.
     */
    promotePendingHighlight: function (id, color, underline, hasNote) {
      if (!id) return false;
      var ok = false;
      withPreservedPage(function () {
        ok = promoteAllPending(id, color, underline, hasNote);
      });
      return ok;
    },
    applyHighlights: function (itemsJson) {
      var items = JSON.parse(itemsJson || "[]");
      withPreservedPage(function () {
      // Promote all `_pending` segments when Room id arrives — avoids unwrap flash.
      var pendingList = document.querySelectorAll('mark[data-hl="_pending"]');
      var promotedId = null;
      if (pendingList.length) {
        var pText = "";
        for (var pj = 0; pj < pendingList.length; pj++) {
          pText += pendingList[pj].textContent || "";
        }
        for (var pi = 0; pi < items.length; pi++) {
          var pit = items[pi];
          if (!pit || pit.orphan) continue;
          // textQuote is rendered (collapsed ws); mark textContent is raw.
          if (normWs(pit.textQuote || "") === normWs(pText)) {
            promoteAllPending(pit.id, pit.color, pit.underline, !!pit.hasNote);
            promotedId = pit.id;
            break;
          }
        }
      }
      document.querySelectorAll(".hl-note-bubble").forEach(function (el) {
        if (promotedId && el.getAttribute("data-hl-note") === promotedId) return;
        el.remove();
      });
      document.querySelectorAll("mark[data-hl]").forEach(function (el) {
        if (promotedId && el.getAttribute("data-hl") === promotedId) return;
        // Move children out — do not flatten italics / links via textContent.
        while (el.firstChild) el.parentNode.insertBefore(el.firstChild, el);
        el.remove();
      });
      document.body.normalize();
      items.forEach(function (item) {
        if (item.orphan) return;
        if (promotedId && item.id === promotedId) {
          return;
        }
        // Use tree-walker plain text — same space as getSelectionLocator offsets.
        // document.body.innerText inserts block newlines and breaks offsets.
        var text = plainText();
        var quote = item.textQuote || "";
        var resolved = resolveQuoteOffsets(
          text,
          quote,
          item.startOffset | 0,
          item.endOffset | 0,
          item.textPrefix || "",
          item.textSuffix || "",
        );
        if (!resolved) return;
        var range = rangeFromOffsets(resolved.start, resolved.end);
        if (!range) return;
        var mark = document.createElement("mark");
        mark.setAttribute("data-hl", item.id);
        mark.className = highlightClassName(item.color, item.underline);
        if (item.hasNote) mark.setAttribute("data-has-note", "1");
        wrapRangeWithMark(range, mark);
        if (item.hasNote) {
          var segs = document.querySelectorAll('mark[data-hl="' + item.id + '"]');
          var last = segs.length ? segs[segs.length - 1] : null;
          if (last) {
            var bubble = document.createElement("span");
            bubble.className = "hl-note-bubble";
            bubble.setAttribute("data-hl-note", item.id);
            bubble.setAttribute("aria-label", "Заметка");
            bubble.setAttribute("role", "button");
            last.insertAdjacentElement("afterend", bubble);
          }
        }
      });
      });
      // ★-list jump may have been queued before marks existed / columns settled.
      tryApplyWantedNav();
    },
    scrollPercent: function () {
      if (state.paginated && !state.isCover) {
        if (state.pageCount <= 1) return 0;
        return (state.page / (state.pageCount - 1)) * 100;
      }
      var se = document.scrollingElement || document.documentElement;
      var max = se.scrollHeight - se.clientHeight;
      if (max <= 0) return 0;
      return (se.scrollTop / max) * 100;
    },
    jumpToHighlight: function (id) {
      if (!id) return false;
      state.wantedHighlightId = String(id);
      return tryApplyWantedNav();
    },
    jumpToFragment: function (fragment) {
      var frag = fragment || "";
      if (!frag) return false;
      state.wantedFragment = frag;
      return tryApplyWantedNav();
    },
    pageForFragment: function (fragment) {
      return pageForFragment(fragment || "");
    },
    pagesForFragments: function (json) {
      return pagesForFragments(json);
    },
    jumpToBookmark: function (page, quote, start, end) {
      state.wantedBookmark = {
        page: page | 0,
        quote: quote || "",
        start: start | 0,
        end: end | 0,
      };
      return tryApplyWantedNav();
    },
    layout: function (scrollMode) {
      layout(!!scrollMode);
    },
    /**
     * Compose overlays (top/bottom chrome) heights in Android pixels.
     * Relayouts and keeps relative page position.
     */
    setChromeInsets: function (topPx, bottomPx, relayout) {
      var t = topPx | 0;
      var b = bottomPx | 0;
      var changed = t !== state.chromeTopPx || b !== state.chromeBottomPx;
      state.chromeTopPx = t;
      state.chromeBottomPx = b;
      if (!changed || relayout === false || !state.ready) return;
      var keepPct = state.pageCount > 1 ? state.page / (state.pageCount - 1) : 0;
      var keepAlign = state.bookmarkAlign;
      layout(state.lastScrollMode);
      if (keepAlign) {
        state.bookmarkAlign = keepAlign;
        applyBookmarkAlign();
      } else if (state.paginated && state.pageCount > 1) {
        goPage(Math.round(keepPct * (state.pageCount - 1)));
      }
    },
    pageCount: function () {
      return state.pageCount;
    },
    layoutSettled: function () {
      return !!state.layoutSettled;
    },
    pageIndex: function () {
      return state.page;
    },
    goPage: function (index) {
      return goPage(index);
    },
    /**
     * Approximate text near the current page for chrome text bookmarks.
     * Paginated: slice chapter text by page fraction. Scroll/cover: head of chapter.
     */
    visiblePageText: function (maxChars) {
      var limit = Math.max(40, maxChars | 0 || 160);
      var root = document.getElementById("books-page-inner") || document.body;
      var text = (root.innerText || root.textContent || "")
        .replace(/\s+/g, " ")
        .trim();
      if (!text) return "";
      if (!state.paginated || state.isCover || state.pageCount <= 1) {
        return text.slice(0, limit);
      }
      var start = Math.floor((state.page / state.pageCount) * text.length);
      var slice = text.slice(start, start + limit).trim();
      if (!slice) slice = text.slice(0, limit);
      return slice;
    },
    visiblePageAnchor: function (maxChars) {
      return visiblePageAnchor(maxChars);
    },
    nextPage: function () {
      turn(true);
    },
    prevPage: function () {
      turn(false);
    },
    isCover: function () {
      return !!state.isCover;
    },
  };

  document.addEventListener(
    "touchstart",
    function (ev) {
      if (!ev.touches || !ev.touches.length) return;
      state.touchX = ev.touches[0].clientX;
      state.touchY = ev.touches[0].clientY;
      state.touchT = Date.now();
    },
    { passive: true }
  );

  document.addEventListener(
    "touchmove",
    function (ev) {
      if (!ev.touches || !ev.touches.length) return;
      maybeEdgeTurnWhileSelecting(ev.touches[0].clientX, ev.touches[0].clientY);
      if (hasActiveSelection()) {
        snapViewportToPage();
        paintLiveSelection();
      }
    },
    { passive: true }
  );

  document.addEventListener(
    "touchend",
    function (ev) {
      if (!ev.changedTouches || !ev.changedTouches.length) return;
      var x = ev.changedTouches[0].clientX;
      var y = ev.changedTouches[0].clientY;
      var dx = x - state.touchX;
      var dy = y - state.touchY;
      var dt = Date.now() - state.touchT;
      state.touchEndT = Date.now();
      var stationary = Math.abs(dx) < 24 && Math.abs(dy) < 24;
      state.touchWasLongPress = dt >= 350 && stationary;
      // Smart selection is disabled via TextClassifier.NO_OP on the host WebView.
      // Keep snapSelectionToWordAtPoint() available for diagnostics; do not call it
      // here — it races the classifier and can collapse intentional multi-word ranges.
      // Active text selection / handle drag — never swipe page-turn or chrome-toggle.
      // Edge turns while selecting are handled on touchmove instead.
      if (hasActiveSelection()) {
        snapViewportToPage();
        paintLiveSelection();
        return;
      }
      if (dt > 600) return;
      // Long-press (≥350ms, mostly stationary): WebView is starting selection /
      // ActionMode. Do not treat lift as chrome tap (was flashing chrome).
      // Thresholds mirrored in ReaderSelectionGesture (unit-tested).
      if (state.touchWasLongPress) return;
      if (Math.abs(dx) > 48 && Math.abs(dx) > Math.abs(dy) * 1.4) {
        turn(dx < 0);
        return;
      }
      if (Math.abs(dx) < 18 && Math.abs(dy) < 18) {
        var hit =
          document.elementFromPoint(x, y) ||
          (ev.target && ev.target.nodeType === 1 ? ev.target : null);
        var anchor = closestAnchor(hit);
        if (anchor) {
          state.lastLinkHandledAt = Date.now();
          handleLinkHref(anchor.getAttribute("href"));
          return;
        }
        var hlId = closestHighlightId(hit);
        if (hlId && notifyHighlightTap(hlId)) {
          state.lastLinkHandledAt = Date.now();
          return;
        }
        if (window.BooksHost && window.BooksHost.onTap) {
          window.BooksHost.onTap(x, y, window.innerWidth, window.innerHeight);
        }
      }
    },
    { passive: true }
  );

  document.addEventListener("selectionchange", function () {
    if (state.selNotifyTimer) clearTimeout(state.selNotifyTimer);
    // Collapse → dismiss floating bubble quickly. Short delay so a transient
    // empty selection during handle-drag / edge-turn does not flicker the panel.
    if (!hasActiveSelection()) {
      if (state.selEdgeHoldUntil && Date.now() < state.selEdgeHoldUntil) return;
      clearLiveSelectionPaint();
      state.selNotifyTimer = setTimeout(notifySelectionClearedToHost, 80);
      return;
    }
    snapViewportToPage();
    paintLiveSelection();
    state.selNotifyTimer = setTimeout(notifySelectionToHost, 320);
  });

  document.addEventListener("click", function (ev) {
    var anchor = closestAnchor(ev.target);
    // Always stop WebView default navigation for in-book links — host/JS owns them.
    if (anchor) {
      ev.preventDefault();
      if (typeof ev.stopPropagation === "function") ev.stopPropagation();
      // Ghost click after touchend that already handled the same link.
      if (
        (state.lastLinkHandledAt && Date.now() - state.lastLinkHandledAt < 500) ||
        shouldSuppressGhostClick()
      ) {
        return;
      }
      handleLinkHref(anchor.getAttribute("href"));
      return;
    }
    var hlId = closestHighlightId(ev.target);
    if (hlId) {
      ev.preventDefault();
      if (typeof ev.stopPropagation === "function") ev.stopPropagation();
      if (
        (state.lastLinkHandledAt && Date.now() - state.lastLinkHandledAt < 500) ||
        shouldSuppressGhostClick()
      ) {
        return;
      }
      notifyHighlightTap(hlId);
      return;
    }
    // Ghost-click suppression: long-press lift synthesizes a click long after
    // touchstart, so the old touchT<500 guard failed and onTap cleared selection.
    if (shouldSuppressGhostClick()) {
      return;
    }
    if (window.BooksHost && window.BooksHost.onTap) {
      window.BooksHost.onTap(ev.clientX, ev.clientY, window.innerWidth, window.innerHeight);
    }
  });

  window.addEventListener("resize", function () {
    if (!state.ready) return;
    // adjustResize / IME hide must not unwrapPager while a selection is live —
    // that kills the Range and often jumps the reading page.
    if (hasActiveSelection()) return;
    var keepPage = state.page | 0;
    var keepAlign = state.bookmarkAlign;
    if (!keepAlign && keepPage > 0) state.wantedPage = keepPage;
    layout(state.lastScrollMode);
    if (keepAlign) {
      state.bookmarkAlign = keepAlign;
      applyBookmarkAlign();
    }
  });
})();
