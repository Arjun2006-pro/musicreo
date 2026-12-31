"use strict";
// Android transfers this port to the local document alone. Cross-origin player
// messages cannot issue commands to the Rust engine.
(() => {
  const $ = (id) => document.getElementById(id);
  const paths = {
    home: "M3 10 12 3l9 7v11h-6v-7H9v7H3Z",
    library: "M4 5H2v17h17v-2H4ZM6 2v16h16V2Zm13 5h-3v6a3 3 0 1 1-2-2.83V5h5Z",
    search:
      "M10 2a8 8 0 1 0 4.9 14.3l5.6 5.6 1.4-1.4-5.6-5.6A8 8 0 0 0 10 2Zm0 2a6 6 0 1 1 0 12 6 6 0 1 1 0-12",
    history:
      "M12 3a9 9 0 1 1-8.5 12h2.2A7 7 0 1 0 5 10h3l-4 4-4-4h3a9 9 0 0 1 9-7Zm-1 4h2v5l3.8 2.3-1 1.6-4.8-3Z",
    explore:
      "M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20Zm5 5-3 7-7 3 3-7Zm-5 3.6a1.4 1.4 0 1 0 0 2.8 1.4 1.4 0 0 0 0-2.8",
    back: "m11 4 1.4 1.4L6.8 11H21v2H6.8l5.6 5.6L11 20l-8-8Z",
    right: "m9 5 7 7-7 7-1.5-1.5L13 12 7.5 6.5Z",
    down: "m5 8 7 7 7-7 1.4 1.4L12 18 3.6 9.4Z",
    more: "M12 3a2 2 0 1 0 0 4 2 2 0 0 0 0-4Zm0 7a2 2 0 1 0 0 4 2 2 0 0 0 0-4Zm0 7a2 2 0 1 0 0 4 2 2 0 0 0 0-4",
    plus: "M11 4h2v7h7v2h-7v7h-2v-7H4v-2h7Z",
    close:
      "m5 4 7 7 7-7 1 1.5-6.7 6.7L20 19l-1.5 1.4-6.6-6.8-7 6.8L3.5 19l7-6.8-7-7Z",
    like: "M12 21 3 12C-2 6 6-1 12 6c6-7 14 0 9 6Z",
    heart:
      "M12 21 3 12C-2 6 6-1 12 6c6-7 14 0 9 6Zm0-3 7.4-7.4c3-4-2.4-8-7.4-1.6-5-6.4-10.4-2.4-7.4 1.6Z",
    music: "M12 3v12a4 4 0 1 0 2 3.5V8h6V3Z",
    play: "M7 4v16l13-8Z",
    pause: "M6 4h4v16H6Zm8 0h4v16h-4Z",
    next: "M5 5v14l10-7Zm11 0h3v14h-3Z",
    prev: "M19 5v14L9 12ZM5 5h3v14H5Z",
    queue:
      "M2 5h13v2H2Zm0 5h13v2H2Zm0 5h8v2H2Zm15-5h5v3h-3v5a3.5 3.5 0 1 1-2-3.2Z",
    shuffle:
      "M3 6h4l3 4-1.5 1.5L6 8H3Zm14-3 5 4-5 4V8h-2L7 18H3v-2h3l8-10h3Zm-4 10 2 3h2v-3l5 4-5 4v-3h-3l-2.5-3.4Z",
    repeat:
      "M6 5h10V2l5 4-5 4V7H6v5H4V7q0-2 2-2Zm12 14H8v3l-5-4 5-4v3h10v-5h2v5q0 2-2 2Z",
    share:
      "M18 2a3 3 0 1 0 0 6 3 3 0 0 0 0-6ZM6 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6Zm12 7a3 3 0 1 0 0 6 3 3 0 0 0 0-6ZM7 10l9-5 1 2-9 5Zm0 4 9 5 1-2-9-5Z",
    radio:
      "M12 9a3 3 0 1 1 0 6 3 3 0 0 1 0-6ZM7 7l1.5 1.5a5 5 0 0 0 0 7L7 17a7 7 0 0 1 0-10Zm10 0a7 7 0 0 1 0 10l-1.5-1.5a5 5 0 0 0 0-7ZM4 4l1.5 1.5a9 9 0 0 0 0 13L4 20A11 11 0 0 1 4 4Zm16 0a11 11 0 0 1 0 16l-1.5-1.5a9 9 0 0 0 0-13Z",
    open: "M14 3h7v7h-2V6l-9 9-1.5-1.5L17 5h-3ZM4 5h7v2H5v12h12v-6h2v8H3V5Z",
    folder: "M2 5h8l2 2h10v13H2Z",
    check: "m3 13 1.6-1.6L10 16.5 20 5l1.5 1.5L10 20Z",
  };
  const svg = (k) =>
    '<svg aria-hidden="true" viewBox="0 0 24 24"><path fill-rule="evenodd" d="' +
    paths[k] +
    '"/></svg>';
  const esc = (s) =>
    String(s ?? "").replace(
      /[&<>"']/g,
      (c) =>
        ({
          "&": "&amp;",
          "<": "&lt;",
          ">": "&gt;",
          '"': "&quot;",
          "'": "&#39;",
        })[c],
    );
  let channel,
    counter = 0,
    notifier,
    version = 0,
    root,
    route = {},
    page = {},
    stack = [],
    dial = 0,
    filter = "",
    group,
    seqId = 0;
  let state = {
    liked: [],
    saved: [],
    recent: [],
    lists: {},
    searches: [],
    queue: [],
    current: 0,
  };
  const pending = new Map(),
    listeners = {};
  function rpc(method, arg = {}) {
    return new Promise((resolve, reject) => {
      const seq = ++counter;
      const timer = setTimeout(() => {
        pending.delete(seq);
        reject(Error("timeout"));
      }, 32000);
      pending.set(seq, (data) => {
        clearTimeout(timer);
        if (!data || data.error) reject(Error(data?.error || "network"));
        else resolve(data);
      });
      channel.postMessage(JSON.stringify({ seq, method, arg }));
    });
  }
  function toast(s) {
    clearTimeout(notifier);
    $("notice").textContent = s;
    $("notice").hidden = false;
    notifier = setTimeout(() => ($("notice").hidden = true), 3200);
  }
  async function update(op, args = {}) {
    const patch = await rpc("state", { op, ...args });
    Object.assign(state, patch);
    if (patch.write_failed)
      toast("Storage unavailable. Changes are only in memory.");
    return patch.action;
  }
  const get = (route, refresh = false) => rpc("page", { route, refresh });
  const all = (p) => (p.shelves || []).flatMap((s) => s.items);
  const songs = (items) => items.filter((x) => x.kind === "song");
  const playing = () => state.queue[state.current];
  function mount(id, build) {
    group = id;
    listeners[id] = Object.create(null);
    const html = build();
    $(id).innerHTML = html;
  }
  function bind(fn) {
    const k = ++seqId;
    listeners[group][k] = fn;
    return ' data-key="' + group + ":" + k + '"';
  }
  function invoke(el) {
    const [g, k] = el.dataset.key.split(":");
    const action = listeners[g]?.[k];
    if (action) Promise.resolve().then(action).catch(failure);
  }
  function failure(e) {
    toast(
      e.message === "storage"
        ? "Could not read your saved library."
        : "Could not finish. Please try again.",
    );
  }
  document.addEventListener("click", (ev) => {
    if (ev.target === $("shade")) return dismiss();
    const el = ev.target.closest("button[data-key]");
    if (el) invoke(el);
  });
  document.addEventListener("submit", (e) => {
    e.preventDefault();
    invoke(e.target);
  });
  document.addEventListener(
    "error",
    (e) => {
      if (e.target.tagName === "IMG")
        e.target.outerHTML =
          '<span class="fallback">' + svg("music") + "</span>";
    },
    true,
  );
  const btn = (cls, content, fn, name = "") =>
    '<button type="button" class="' +
    cls +
    '" ' +
    (name ? 'aria-label="' + esc(name) + '"' : "") +
    bind(fn) +
    ">" +
    content +
    "</button>";
  const icon = (k, name, fn, cls = "") => btn("icon " + cls, svg(k), fn, name);
  const menu = (k, name, fn) =>
    btn("menu", svg(k) + '<span class="ell">' + esc(name) + "</span>", fn);
  const chip = (label, fn, on = false) =>
    btn("chip" + (on ? " selected" : ""), esc(label), fn);
  const head = (label, fn) =>
    '<div class="head"><h2>' +
    esc(label) +
    "</h2>" +
    (fn ? icon("right", "Show all " + label, fn, "hot") : "") +
    "</div>";
  const art = (i, high = false) =>
    i.img && /^https:\/\//.test(i.img)
      ? '<img alt="" ' +
        (high ? "" : 'loading="lazy"') +
        ' src="' +
        esc(i.img) +
        '">'
      : '<span class="fallback">' + svg("music") + "</span>";
  const cover = (i) => '<div class="art">' + art(i) + "</div>";
  const desc = (i) =>
    '<div class="fill"><b>' +
    esc(i.title) +
    '</b><span class="sub">' +
    esc(i.sub || i.artist || i.kind) +
    "</span></div>";
  const row = (i, items, queue = false) =>
    '<div class="row ' +
    (i.id === playing()?.id ? "active" : "") +
    '">' +
    btn("result " + i.kind, cover(i) + desc(i), () =>
      queue ? step("jump", { id: i.id }) : open(i, items),
    ) +
    icon("more", "Options for " + i.title, () => options(i)) +
    "</div>";
  const rows = (items, q = false) =>
    items.map((i) => row(i, items, q)).join("");
  const card = (i, items) =>
    btn("card " + i.kind, cover(i) + desc(i), () => open(i, items));
  const empty = (title, sub = "", extra = "") =>
    '<div class="empty"><h2>' +
    esc(title) +
    "</h2><p>" +
    esc(sub) +
    "</p>" +
    extra +
    "</div>";
  const activeHome = () => route.kind === "home" || route.id === "FEmusic_home";
  function external(item) {
    const base = "https://music.youtube.com/";
    const url =
      item.kind === "song"
        ? base + "watch?v=" + item.id
        : item.kind === "search"
          ? base + "search?q=" + encodeURIComponent(item.id)
          : item.id && ["album", "playlist", "artist"].includes(item.kind)
            ? base + "browse/" + encodeURIComponent(item.id)
            : base;
    return rpc("external", { url });
  }
  function dismiss() {
    $("shade").hidden = true;
    listeners.sheet = {};
  }
  function sheet(build) {
    mount("sheet", build);
    $("shade").hidden = false;
    $("sheet").scrollTop = 0;
  }
  function options(i) {
    const song = i.kind === "song",
      liked = state.liked.some((t) => t.id === i.id),
      saved = state.saved.some((t) => t.id === i.id);
    sheet(
      () =>
        "<h2>" +
        esc(i.title) +
        "</h2>" +
        (song
          ? menu(
              liked ? "like" : "heart",
              liked ? "Remove from liked songs" : "Like song",
              () => like(i),
            ) +
            menu("plus", "Add to playlist", () => chooseList(i)) +
            menu("queue", "Play next", async () => {
              dismiss();
              await update("enqueue", { item: i });
              refreshPlayer();
              toast("Added to queue");
            }) +
            menu("radio", "Start radio", () => {
              dismiss();
              return select(i, [i], false, true);
            }) +
            (i.artist_id
              ? menu("music", "View " + i.artist, () =>
                  go({ kind: "artist", id: i.artist_id, title: i.artist }),
                )
              : "") +
            (route.kind === "list"
              ? menu("close", "Remove from playlist", async () => {
                  dismiss();
                  await update("remove", { name: route.title, item: i });
                  render();
                })
              : "") +
            menu("share", "Share", () => {
              dismiss();
              return rpc("share", { id: i.id });
            })
          : menu(
              saved ? "check" : "plus",
              saved ? "Remove from Library" : "Save to Library",
              () => save(i),
            )) +
        menu("open", "Open in YouTube Music", () => {
          dismiss();
          return external(i);
        }),
    );
  }
  async function save(i) {
    dismiss();
    await update("save", { item: i });
    render();
    toast(
      state.saved.some((t) => t.id === i.id)
        ? "Saved to Library"
        : "Removed from Library",
    );
  }
  async function like(i) {
    dismiss();
    await update("like", { item: i });
    refreshPlayer();
    if (route.kind === "liked" || route.kind === "library") render();
    toast(
      state.liked.some((t) => t.id === i.id)
        ? "Added to liked songs"
        : "Removed from liked songs",
    );
  }
  function chooseList(i) {
    sheet(
      () =>
        "<h2>" +
        (i ? "Add to playlist" : "New playlist") +
        "</h2><form " +
        bind(async () => {
          const name = $("name").value.trim();
          if (!name) return;
          if (!i && Object.prototype.hasOwnProperty.call(state.lists, name))
            return toast("That playlist already exists");
          await put(name);
        }) +
        '><input placeholder="Playlist name" id="name" maxlength="70" required><button type="submit" class="icon" aria-label="Create">' +
        svg("plus") +
        "</button></form>" +
        (i
          ? Object.keys(state.lists)
              .map((name) => menu("queue", name, () => put(name)))
              .join("")
          : ""),
    );
    async function put(name) {
      await update(i ? "add" : "create", { name, item: i });
      dismiss();
      toast(i ? "Added to " + name : "Playlist created");
      render();
    }
    if (!i) $("name").focus();
  }
  function confirmAction(title, fn) {
    sheet(
      () =>
        "<h2>" +
        esc(title) +
        '</h2><div class="ctrl">' +
        btn("pill", "Cancel", dismiss) +
        btn("primary", "Confirm", async () => {
          dismiss();
          await fn();
        }) +
        "</div>",
    );
  }
  function nav() {
    mount(
      "nav",
      () =>
        '<div class="bar-group">' +
        btn(
          activeHome() ? "on" : "",
          (activeHome() ? svg("home") : "") + "Home",
          () => go({ kind: "home" }, true),
        ) +
        btn(
          route.kind === "library" ? "on" : "",
          (route.kind === "library" ? svg("library") : "") + "Library",
          () => go({ kind: "library" }, true),
        ) +
        "</div>" +
        icon(
          "search",
          "Search YouTube Music",
          () => go({ kind: "find" }),
          route.kind === "find" || route.kind === "search" ? "on" : "",
        ),
    );
  }
  function header() {
    mount("bar", () => {
      let backBtn = icon("back", "Back", back);
      if (["find", "search"].includes(route.kind))
        return (
          backBtn +
          "<form " +
          bind(() => search($("query").value)) +
          '><input type="search" enterkeyhint="search" id="query" maxlength="180" aria-label="Search YouTube Music" placeholder="Search YouTube Music" value="' +
          esc(route.id) +
          '"><button type="submit" class="icon" aria-label="Submit search">' +
          svg("search") +
          "</button></form>"
        );
      return (
        (!activeHome() && route.kind !== "library" ? backBtn : "") +
        '<h1 class="ell fill">' +
        esc(activeHome() ? "Home" : route.title || "Library") +
        "</h1>" +
        icon("history", "History", () =>
          go({ kind: "recent", title: "History" }),
        ) +
        icon("explore", "Explore", () =>
          go({ kind: "explore", title: "Explore" }),
        ) +
        btn("avatar", "R", settings, "Reo Rust settings")
      );
    });
  }
  function settings() {
    sheet(
      () =>
        '<h2>Reo Rust</h2><p class="sub">YouTube Music · On-device library</p>' +
        menu("folder", "On this device", local) +
        menu("history", "History", () =>
          go({ kind: "recent", title: "History" }),
        ) +
        menu("explore", "Refresh recommendations", () =>
          go({ kind: "home" }, true, true),
        ) +
        menu("open", "Open YouTube Music", () => {
          dismiss();
          return external({});
        }) +
        '<p class="warning">Browsing uses public YouTube Music results. Likes, playlists and history stay on this device. Online playback uses the visible YouTube player.</p>',
    );
  }
  function local() {
    dismiss();
    closePlayer();
    return rpc("local");
  }
  function search(q) {
    q = q.trim();
    if (!q) return;
    // Resolve shared links into catalogue routes, never arbitrary WebView URLs.
    if (q.startsWith("https://")) {
      try {
        const u = new URL(q);
        if (
          [
            "music.youtube.com",
            "www.youtube.com",
            "youtube.com",
            "youtu.be",
          ].includes(u.hostname)
        ) {
          const id =
            u.hostname === "youtu.be"
              ? u.pathname.slice(1)
              : u.searchParams.get("v");
          const list = u.searchParams.get("list");
          if (id && /^[A-Za-z0-9_-]{11}$/.test(id))
            return go({ kind: "radio", id, title: "Song radio" });
          if (list && /^[A-Za-z0-9_-]{1,174}$/.test(list))
            return go({ kind: "playlist", id: "VL" + list, title: "Playlist" });
          const parts = u.pathname.split("/");
          if (
            ["channel", "browse"].includes(parts[1]) &&
            /^[A-Za-z0-9_-]{2,178}$/.test(parts[2] || "")
          ) {
            const code = parts[2];
            const kind = code.startsWith("UC")
              ? "artist"
              : code.startsWith("MPRE")
                ? "album"
                : "browse";
            return go({ kind, id: code, title: "YouTube Music" });
          }
        }
      } catch {}
      toast("Paste a YouTube Music song or playlist link");
      return;
    }
    update("query", { name: q }).catch(failure);
    return go({ kind: "search", id: q, title: q });
  }
  function open(i, items) {
    if (i.kind === "song") return select(i, items);
    return go(i);
  }
  function push() {
    stack.push({ route, page, scroll: scrollY, dial, filter });
    if (stack.length > 12) stack.shift();
  }
  function back() {
    if (!$("shade").hidden) {
      dismiss();
      return true;
    }
    if (!$("deck").hidden && !$("deck").classList.contains("compact")) {
      minimize();
      return true;
    }
    if (stack.length) {
      version++;
      const last = stack.pop();
      route = last.route;
      page = last.page;
      dial = last.dial;
      filter = last.filter;
      render();
      scrollTo(0, last.scroll);
      if (page.busy) load(false);
      return true;
    }
    if (!activeHome()) {
      go({ kind: "home" }, true);
      return true;
    }
    return false;
  }
  window.reoBack = back;
  function go(r, reset = false, force = false) {
    dismiss();
    if (!$("deck").hidden) minimize();
    if (reset) stack = [];
    else push();
    route = r;
    page = {};
    filter = "";
    dial = 0;
    version++;
    scrollTo(0, 0);
    if (
      [
        "home",
        "explore",
        "charts",
        "radio",
        "moods",
        "browse",
        "album",
        "artist",
        "playlist",
        "search",
      ].includes(r.kind)
    ) {
      return load(force);
    }
    render();
    if (r.kind === "find") $("query").focus();
  }
  async function load(force) {
    const id = ++version,
      r = route;
    page = { busy: true };
    render();
    try {
      let data;
      try {
        data = await get(r, force);
        if (r.kind === "home" && !data.shelves.length) throw Error("empty");
      } catch (err) {
        if (r.kind !== "home") throw err;
        data = await get({ kind: "explore" }, force);
      }
      if (id !== version) return;
      page = data;
      render();
    } catch (e) {
      if (id !== version) return;
      page = { failed: true };
      render();
    }
  }
  async function more() {
    const id = version,
      token = page.more;
    if (!token || page.paging) return;
    page.paging = true;
    render();
    try {
      const next = await get({ ...route, more: token });
      if (id !== version) return;
      page.shelves.push(...next.shelves);
      page.more = token === next.more ? "" : next.more;
    } finally {
      if (id === version) {
        page.paging = false;
        render();
      }
    }
  }
  const groupPage = (title, items) => go({ kind: "group", title, items });
  function speed() {
    const unique = new Map();
    for (const t of [
      ...(route.kind === "home" ? state.recent : []),
      ...songs(all(page)),
      ...all(page).filter((i) => i.img),
    ]) {
      if (!unique.has(t.id)) unique.set(t.id, t);
    }
    const items = Array.from(unique.values()).slice(0, 27);
    if (!items.length) return "";
    const steps = Math.ceil(items.length / 9);
    dial = Math.min(steps - 1, dial);
    return (
      head("Speed dial", () => groupPage("Speed dial", items)) +
      '<div class="grid dial" id="dial">' +
      items
        .slice(dial * 9, dial * 9 + 9)
        .map((i) =>
          btn(
            "tile",
            art(i, true) + '<span class="ell">' + esc(i.title) + "</span>",
            () => open(i, items),
          ),
        )
        .join("") +
      "</div>" +
      '<div class="dots">' +
      Array.from({ length: steps }, (_, n) =>
        btn(
          n === dial ? "on" : "",
          "",
          () => {
            dial = n;
            render();
          },
          "Page " + (n + 1),
        ),
      ).join("") +
      "</div>"
    );
  }
  function shelf(s) {
    const items = s.items;
    if (!items.length) return "";
    if (items.every((x) => !x.img && x.kind === "browse"))
      return (
        (s.title ? head(s.title) : "") +
        '<div class="moods">' +
        items.map((i) => btn("menu", esc(i.title), () => go(i))).join("") +
        "</div>"
      );
    if (!s.title && items.every((i) => !i.img)) return "";
    const isList = items.every((i) => i.kind === "song");
    return (
      (s.title ? head(s.title, () => groupPage(s.title, items)) : "") +
      (isList
        ? rows(items.slice(0, 5))
        : '<div class="scroller">' +
          items.map((i) => card(i, items)).join("") +
          "</div>")
    );
  }
  function browse() {
    const r = route,
      items = all(page),
      tracks = songs(items);
    const home = activeHome(),
      explore = r.kind === "explore",
      searching = r.kind === "search";
    let html = "";
    if (home || searching || page.chips.length) {
      html += '<div class="chips">';
      if (searching && r.params)
        html += chip("All", () => go({ kind: "search", id: r.id }));
      if ((home || searching) && r.params)
        html += chip(
          r.title + " ×",
          () => go(home ? { kind: "home" } : { kind: "search", id: r.id }),
          true,
        );
      html += page.chips.map((i) => chip(i.title, () => go(i))).join("");
      if (home)
        html +=
          chip("Charts", () => go({ kind: "charts", title: "Charts" })) +
          chip("Moods & genres", () =>
            go({ kind: "moods", title: "Moods & genres" }),
          ) +
          chip(explore ? "Home" : "Explore", () =>
            go(
              explore
                ? { kind: "home" }
                : { kind: "explore", title: "Explore" },
            ),
          );
      html += "</div>";
    }
    if (home) html += speed();
    if (searching)
      return (
        html +
        (items.length
          ? rows(items)
          : empty("No results", "Try another song, artist or album."))
      );
    if (["album", "artist", "playlist"].includes(r.kind)) {
      const i = {
        ...r,
        img: page.hero?.img || r.img,
        title: page.hero?.title || r.title,
        sub: [page.hero?.artist, page.hero?.sub || r.sub]
          .filter(Boolean)
          .join(" • "),
      };
      const saved = state.saved.some((t) => t.id === r.id);
      html +=
        '<div class="hero ' +
        (i.kind === "artist" ? "person" : "") +
        '">' +
        cover(i) +
        "<h1>" +
        esc(i.title) +
        "</h1><p>" +
        esc(i.sub || i.kind) +
        '</p><div class="ctrl">' +
        btn("pill", saved ? "Saved" : "Save", () => save(i)) +
        (tracks.length
          ? icon("shuffle", "Shuffle play", () =>
              select(tracks[0], tracks, true),
            ) +
            btn("primary", svg("play") + " Play", () =>
              select(tracks[0], tracks),
            )
          : "") +
        icon("more", "More options", () => options(i)) +
        "</div></div>";
    }
    if (!items.length)
      return (
        html +
        empty(
          "No music here yet",
          "Try another section.",
          btn("pill", "Open YouTube Music", () => external(r)),
        )
      );
    const list = [...page.shelves];
    if (home)
      list.sort(
        (a, b) =>
          Number(b.items[0]?.kind === "song") -
          Number(a.items[0]?.kind === "song"),
      );
    return (
      html +
      list
        .map((s) =>
          !s.title && s.items[0]?.kind === "song" ? rows(s.items) : shelf(s),
        )
        .join("")
    );
  }
  const songCount = (n) => (n === 1 ? "1 song" : n + " songs");
  function library() {
    const tile = (style, k, title, sub, fn, img) =>
      btn(
        "card",
        '<div class="art ' +
          style +
          '">' +
          (img ? art(img) : svg(k)) +
          "</div><b>" +
          esc(title) +
          '</b><small class="sub">' +
          esc(sub) +
          "</small>",
        fn,
      );
    let out =
      '<div class="chips">' +
      ["All", "Playlists", "Artists", "Albums", "Songs"]
        .map((s, i) =>
          chip(
            s,
            () => {
              filter = i ? s : "";
              render();
            },
            filter === (i ? s : ""),
          ),
        )
        .join("") +
      '</div><div class="grid library">';
    if (!filter || filter === "Songs")
      out +=
        tile("like", "like", "Liked", songCount(state.liked.length), () =>
          go({ kind: "liked", title: "Liked songs" }),
        ) +
        tile("local", "folder", "On device", "Local files", local) +
        tile("history", "history", "History", "Recently played", () =>
          go({ kind: "recent", title: "History" }),
        ) +
        tile("queue", "queue", "Queue", songCount(state.queue.length), () =>
          go({ kind: "queue", title: "Play queue" }),
        );
    if (!filter || filter === "Playlists") {
      out += tile("new", "plus", "New playlist", "Create", () => chooseList());
      for (const [name, list] of Object.entries(state.lists))
        out += tile(
          "shelf",
          "music",
          name,
          songCount(list.length),
          () => go({ kind: "list", title: name }),
          list[0],
        );
    }
    const saved = state.saved.filter(
      (i) => !filter || i.kind === filter.toLowerCase().slice(0, -1),
    );
    out += saved.map((i) => card(i, saved)).join("") + "</div>";
    if (["Albums", "Artists"].includes(filter) && !saved.length)
      out += empty(
        "No saved " + filter.toLowerCase(),
        "Open an artist or album and tap Save.",
        btn("pill", "Search", () => go({ kind: "find" })),
      );
    return out;
  }
  function content() {
    const r = route;
    if (page.busy) return '<div class="loading">Loading YouTube Music…</div>';
    if (page.failed)
      return (
        empty(
          "Can’t load YouTube Music",
          "Check your connection or try again in a moment.",
          btn("primary", "Try again", () => load(true)),
        ) +
        menu("open", "Open in YouTube Music", () => external(r)) +
        menu("folder", "On this device", local)
      );
    if (r.kind === "library") return library();
    if (r.kind === "find")
      return (
        head("Recent searches") +
        (state.searches
          .map((s) => menu("history", s, () => search(s)))
          .join("") ||
          '<p class="sub">Search for music or paste a YouTube Music link.</p>') +
        (state.searches.length
          ? menu("close", "Clear searches", () =>
              confirmAction("Clear recent searches?", async () => {
                await update("clear_searches");
                render();
              }),
            )
          : "") +
        head("Discover") +
        menu("explore", "Explore", () =>
          go({ kind: "explore", title: "Explore" }),
        ) +
        menu("music", "Charts", () => go({ kind: "charts", title: "Charts" }))
      );
    const list =
      r.kind === "list"
        ? state.lists[r.title]
        : r.kind === "group"
          ? r.items
          : { liked: state.liked, recent: state.recent, queue: state.queue }[
              r.kind
            ];
    if (list) {
      let html = '<div class="chips">';
      const tracks = songs(list);
      if (tracks.length)
        html +=
          btn("primary", svg("play") + " Play", () =>
            select(tracks[0], tracks),
          ) +
          icon("shuffle", "Shuffle play", () =>
            select(tracks[0], tracks, true),
          );
      if (r.kind === "list")
        html += chip("Delete playlist", () =>
          confirmAction("Delete " + r.title + "?", async () => {
            await update("delete", { name: r.title });
            back();
          }),
        );
      if (r.kind === "recent" && list.length)
        html += chip("Clear history", () =>
          confirmAction("Clear listening history?", async () => {
            await update("clear_recent");
            render();
          }),
        );
      return (
        html +
        "</div>" +
        (list.length
          ? rows(list, r.kind === "queue")
          : empty(
              "Nothing here yet",
              r.kind === "list"
                ? "Use the menu beside a song to add it here."
                : "Songs will appear here as you use the player.",
              btn("pill", "Search", () => go({ kind: "find" })),
            ))
      );
    }
    return (
      browse() +
      (page.more
        ? btn("pill", page.paging ? "Loading…" : "Load more", more)
        : "")
    );
  }
  function render() {
    header();
    nav();
    mount("page", content);
    const grid = $("dial");
    if (grid) {
      let start;
      grid.ontouchstart = (e) => (start = e.touches[0].clientX);
      grid.ontouchend = (e) => {
        const dx = e.changedTouches[0].clientX - start;
        if (Math.abs(dx) > 52) {
          dial = Math.max(0, dial + Math.sign(-dx));
          render();
        }
      };
    }
  }
  // One visible official player. No media URL ever enters the library or cache.
  let player,
    apiPromise,
    ready = false,
    running = false,
    problem = "",
    playVersion = 0,
    mediaId = "",
    background = false;
  function youtube() {
    if (window.YT?.Player) return Promise.resolve();
    if (!apiPromise)
      apiPromise = new Promise((resolve, reject) => {
        const tag = document.createElement("script");
        tag.src = "https://www.youtube.com/iframe_api";
        const timer = setTimeout(() => {
          apiPromise = null;
          reject(Error("timeout"));
        }, 18000);
        tag.onerror = () => {
          clearTimeout(timer);
          apiPromise = null;
          reject(Error("network"));
        };
        window.onYouTubeIframeAPIReady = () => {
          clearTimeout(timer);
          resolve();
        };
        document.head.appendChild(tag);
      });
    return apiPromise;
  }
  let sleepHandle, readinessTimer, renderedQueue, renderedIndex;
  function sleepTimer() {
    sheet(
      () =>
        "<h2>Sleep timer</h2>" +
        [15, 30, 45, 60, 0]
          .map((mins) =>
            menu("history", mins ? mins + " minutes" : "Off", () => {
              dismiss();
              clearTimeout(sleepHandle);
              sleepHandle = null;
              if (mins)
                sleepHandle = setTimeout(() => {
                  sleepHandle = null;
                  if (ready && player) player.pauseVideo();
                  refreshPlayer();
                }, mins * 60000);
              toast(
                mins ? "Pausing in " + mins + " minutes" : "Sleep timer off",
              );
              refreshPlayer();
            }),
          )
          .join(""),
    );
  }
  function refreshPlayer() {
    const t = playing();
    if (!t || $("deck").hidden) return;
    const liked = state.liked.some((x) => x.id === t.id);
    mount(
      "deckTop",
      () =>
        icon("down", "Minimize player", minimize) +
        "<span>YouTube Music</span>" +
        icon("close", "Close player", closePlayer),
    );
    mount(
      "info",
      () =>
        '<div class="meta"><div class="fill"><h1 class="ell">' +
        esc(t.title) +
        '</h1><span class="sub">' +
        esc(t.artist || t.sub || "YouTube Music") +
        "</span></div>" +
        icon("share", "Share", () => rpc("share", { id: t.id }), "hideMini") +
        icon(
          liked ? "like" : "heart",
          liked ? "Unlike" : "Like",
          () => like(t),
          "hideMini",
        ) +
        "</div>" +
        (problem
          ? '<div class="warning hideMini">' +
            esc(problem) +
            "<br>" +
            btn("pill", "Open YouTube Music", () => external(t)) +
            "</div>"
          : "") +
        '<div class="ctrl big">' +
        icon("prev", "Previous", () => step("previous")) +
        btn(
          "primary",
          svg(running ? "pause" : "play") +
            "<span>" +
            (running ? "Pause" : "Play") +
            "</span>",
          togglePlayer,
          running ? "Pause" : "Play",
        ) +
        icon("next", "Next", () => step("next")) +
        "</div>" +
        '<div class="miniButtons">' +
        icon("open", "Expand", expand) +
        icon("close", "Close player", closePlayer) +
        "</div>" +
        '<div class="ctrl tools">' +
        icon("queue", "Queue", () =>
          $("next").scrollIntoView({ behavior: "smooth" }),
        ) +
        icon("radio", "Start radio", () => select(t, [t], false, true)) +
        icon(
          "shuffle",
          "Shuffle",
          () => mode("shuffle"),
          state.shuffled ? "on" : "",
        ) +
        icon(
          "repeat",
          "Repeat",
          () => mode("repeat"),
          state.repeat ? "on" : "",
        ) +
        icon("history", "Sleep timer", sleepTimer, sleepHandle ? "on" : "") +
        icon("plus", "Add to playlist", () => chooseList(t)) +
        '<span class="fill"></span>' +
        icon("more", "Options", () => options(t)) +
        "</div>",
    );
    // Buffering and pause events change the controls, not the track list.
    if (renderedQueue === state.queue && renderedIndex === state.current)
      return;
    renderedQueue = state.queue;
    renderedIndex = state.current;
    mount(
      "next",
      () =>
        head("Up next") +
        rows(state.queue, true) +
        menu("open", "Open in YouTube Music", () => external(t)),
    );
  }
  async function mode(op) {
    await update(op);
    refreshPlayer();
    toast(
      op === "repeat"
        ? ["Repeat off", "Repeat all", "Repeat one"][state.repeat]
        : state.shuffled
          ? "Shuffle on"
          : "Shuffle off",
    );
  }
  function togglePlayer() {
    if (problem) return play();
    if (!player || !ready) return toast("Connecting to YouTube…");
    if (running) player.pauseVideo();
    else player.playVideo();
  }
  function minimize() {
    $("deck").classList.add("compact");
    $("deck").scrollTop = 0;
    document.body.classList.remove("openPlayer");
    document.body.classList.add("docked");
  }
  function expand() {
    $("deck").hidden = false;
    $("deck").classList.remove("compact");
    $("deck").scrollTop = 0;
    document.body.classList.add("openPlayer");
    document.body.classList.remove("docked");
  }
  function closePlayer(advance = false) {
    if (!advance) {
      clearTimeout(sleepHandle);
      sleepHandle = null;
    }
    clearTimeout(readinessTimer);
    renderedQueue = null;
    ++playVersion;
    ready = running = false;
    problem = "";
    mediaId = "";
    if (player) {
      player.destroy();
      player = null;
    }
    $("screen").innerHTML = '<div id="embed"></div>';
    $("deck").hidden = true;
    document.body.classList.remove("docked", "openPlayer");
    for (const id of ["info", "deckTop", "next"]) {
      listeners[id] = {};
      $(id).innerHTML = "";
    }
  }
  function playerError() {
    problem =
      "YouTube couldn’t play this track here. It may require sign-in or have embedding disabled.";
    running = false;
    refreshPlayer();
  }
  async function play() {
    const t = playing();
    if (!t) return;
    closePlayer(true);
    const token = playVersion;
    mediaId = t.id;
    expand();
    refreshPlayer();
    try {
      await youtube();
      if (playVersion !== token) return;
      readinessTimer = setTimeout(() => {
        if (token === playVersion && !ready) playerError();
      }, 16000);
      player = new YT.Player("embed", {
        height: "100%",
        width: "100%",
        videoId: t.id,
        playerVars: {
          playsinline: 1,
          controls: 1,
          autoplay: 0,
          origin: location.origin,
        },
        events: {
          onReady: (e) => {
            if (token !== playVersion) return;
            clearTimeout(readinessTimer);
            ready = true;
            problem = "";
            if (!document.hidden && !background) e.target.playVideo();
          },
          onStateChange: (e) => {
            if (token !== playVersion) return;
            running = e.data === 1;
            if (running) {
              if (document.hidden || background) {
                e.target.pauseVideo();
                return;
              }
              problem = "";
              update("playing", { id: t.id }).catch(failure);
            }
            if (e.data === 0 && !document.hidden && !background)
              step("ended").catch(failure);
            refreshPlayer();
          },
          onAutoplayBlocked: () => {
            if (token === playVersion) toast("Tap Play on the YouTube player");
          },
          onError: () => {
            if (token === playVersion) playerError();
          },
        },
      });
    } catch (e) {
      if (token === playVersion) playerError();
    }
  }
  async function select(t, list, shuffle = false, radio = false) {
    const items = songs(list);
    await update("select", { item: t, items, shuffle });
    play();
    if (radio || items.length <= 1) {
      const token = playVersion;
      try {
        const results = await get({ kind: "radio", id: t.id });
        if (playVersion !== token || mediaId !== t.id) return;
        await update("radio", { id: t.id, items: songs(all(results)) });
        refreshPlayer();
      } catch (e) {
        if (radio && token === playVersion)
          toast("Radio is unavailable for this track");
      }
    }
  }
  async function step(op, args = {}) {
    const token = playVersion;
    const action = await update(op, args);
    if (action === "play" && token === playVersion) return play();
    if (action === "stop") refreshPlayer();
  }
  window.reoPause = () => {
    background = true;
    if (ready && player) player.pauseVideo();
  };
  window.reoResume = () => {
    background = false;
  };
  document.addEventListener("visibilitychange", () => {
    if (document.hidden) window.reoPause();
    else window.reoResume();
  });
  window.addEventListener("message", async (event) => {
    if (channel || event.data !== "ready" || !event.ports?.[0]) return;
    channel = event.ports[0];
    channel.onmessage = (e) => {
      const { seq, data } = JSON.parse(e.data);
      const fn = pending.get(seq);
      pending.delete(seq);
      if (fn) fn(data);
    };
    try {
      await update("init");
    } catch (e) {
      failure(e);
    }
    go({ kind: "home" }, true);
  });
})();
