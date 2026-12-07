/* Liquid Y1 · simulador del firmware.
 * Meta: personalización de Rockbox, navegación y UX de Apple, confiabilidad
 * del Innioasis original. Esta lógica (pila de pantallas, mapa de botones,
 * ida y vuelta, pulsaciones largas) es la que se portará al Y1.
 */
(function () {
  "use strict";

  const LIB = window.LIB;
  const screenEl = document.getElementById("screen");
  const wheelEl = document.getElementById("wheel");

  const VISIBLE_ROWS = 7;
  const ROW_PITCH = 44;
  const HOLD_MS = 400;           // pulsación larga
  const SCREEN_OFF_MS = 3000;    // centro: apagar pantalla
  const POWER_OFF_MS = 10000;    // centro: apagar el Y1
  const POWER_ON_MS = 2000;
  const CONFIRM_MS = 2000;    // mantener para acciones que no se deshacen

  const WALLPAPERS = {
    "Prisma": "fondos/prisma.png",
    "Órbita": "fondos/orbita.png",
    "Grafito": "fondos/grafito.png",
    "Marea": "fondos/marea.png",
  };

  // --- Estado ------------------------------------------------------------------
  const S = {
    stack: [],
    ret: null,                 // pantalla a la que vuelve la ida y vuelta
    player: { queue: [], i: -1, pos: 0, playing: false, vol: 9, speed: 1 },
    last: null,                // lo último escuchado, para «Reanudar»
    recents: [],
    fm: 91.3,
    cc: null, menu: null, modal: null,
    sleep: false, off: false,
    // El Wi-Fi no es un botón: Sinc web lo enciende solo mientras sincroniza.
    toggles: { bt: true, shuffle: false, lock: false, light: false },
    repeat: 0,                 // 0 no · 1 todo · 2 una
    liked: new Set(),
    brightness: 75,
    timer: 0,
    settings: {
      reduced: false,
      clickType: "Clásico",      // Clásico · Suave · Madera · Ninguno
      clickVolume: "Medio",      // Bajo · Medio · Alto
      clickPitch: true,          // tono según velocidad de giro
      clickInMenus: true,
      edgeSound: true,
      statusTitle: false,        // false: hora · true: hora y canción
      clock24: true,
      wallpaper: "Marea",
      theme: "Liquid Glass · Marea",
      eq: "Plano",
      solid: false,              // transparencia reducida
      textSize: "Normal",
      screenTimeout: "30 s",
      wheelSensitivity: "Media",
      wheelAccel: true,
      vibration: true,
      autoLock: false,
      idleOff: "30 min",
      resumeOnBoot: true,
      pauseOnUnplug: true,
      resumeOnPlug: false,
      seekStep: "5 s",
      onPick: "Reemplazar la cola",
      party: false,
      gapless: true,
      crossfade: "Apagado",
      fadePause: true,
      replaygain: "Álbum",
      balance: "Centro",
      channels: "Estéreo",
      crossfeed: false,
      compressor: false,
      volLimit: "Sin límite",
      stereoWidth: "100 %",
      dither: false,
      groupCompilations: true,
      skipShort: true,
      ignoreArticles: true,
      showExt: false,
      scrobble: true,
      language: "Español",
      batteryPct: true,
      keyTone: true,
      stockEq: "Normal",
      albumSort: "Nombre",
      songSort: "Nombre",
    },
  };

  const INITIAL_SETTINGS = JSON.parse(JSON.stringify(S.settings));
  const top = () => S.stack[S.stack.length - 1];
  const fmt = (s) => { s = Math.max(0, Math.floor(s)); return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, "0")}`; };
  const esc = (t) => String(t).replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]));
  const letterOf = (t) => t.normalize("NFD").replace(/[̀-ͯ]/g, "").charAt(0).toUpperCase();
  const current = () => S.player.queue[S.player.i] || null;

  // --- Iconos (trazo uniforme, 24 px de lienzo) --------------------------------
  const P = {
    wave: '<path d="M4 10v4M8 7v10M12 4v16M16 8v8M20 11v2"/>',
    note: '<path d="M9 18V5l10-2v13"/><circle cx="6.5" cy="18" r="2.5"/><circle cx="16.5" cy="16" r="2.5"/>',
    shuffle: '<path d="M3 7h4l10 10h4M3 17h4l3-3M14 10l3-3h4M18 4l3 3-3 3M18 14l3 3-3 3"/>',
    book: '<path d="M4 5h6a2 2 0 0 1 2 2v12a2 2 0 0 0-2-2H4zM20 5h-6a2 2 0 0 0-2 2v12a2 2 0 0 1 2-2h6z"/>',
    radio: '<rect x="3" y="8" width="18" height="12" rx="3"/><path d="M7 8l11-5M6 12h3M6 16h3"/><circle cx="15" cy="14" r="3"/>',
    grid: '<rect x="4" y="4" width="7" height="7" rx="2"/><rect x="13" y="4" width="7" height="7" rx="2"/><rect x="4" y="13" width="7" height="7" rx="2"/><rect x="13" y="13" width="7" height="7" rx="2"/>',
    gear: '<circle cx="12" cy="12" r="3"/><circle cx="12" cy="12" r="7"/><path d="M12 2v3M12 19v3M2 12h3M19 12h3M4.9 4.9 7 7M17 17l2.1 2.1M4.9 19.1 7 17M17 7l2.1-2.1"/>',
    clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
    person: '<circle cx="12" cy="8" r="4"/><path d="M4 21c1-4 4-6 8-6s7 2 8 6"/>',
    disc: '<circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="2"/>',
    list: '<path d="M8 6h12M8 12h12M8 18h12M4 6h.01M4 12h.01M4 18h.01"/>',
    folder: '<path d="M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/>',
    flow: '<rect x="9" y="5" width="6" height="14" rx="1"/><path d="M6 7 3 8v8l3 1M18 7l3 1v8l-3 1"/>',
    chev: '<path d="M9 6l6 6-6 6"/>',
    bt: '<path d="M7 7l10 10-5 4V3l5 4L7 17"/>',
    wifi: '<path d="M2 9a15 15 0 0 1 20 0M5 13a10 10 0 0 1 14 0M8.5 16.5a5 5 0 0 1 7 0M12 20h.01"/>',
    repeat: '<path d="M17 2l3 3-3 3M4 11V9a4 4 0 0 1 4-4h12M7 22l-3-3 3-3M20 13v2a4 4 0 0 1-4 4H4"/>',
    lock: '<rect x="5" y="11" width="14" height="10" rx="2"/><path d="M8 11V7a4 4 0 0 1 8 0v4"/>',
    sun: '<circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M2 12h2M20 12h2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"/>',
    plane: '<path d="M21 16v-2l-8-5V4a1.5 1.5 0 0 0-3 0v5l-8 5v2l8-2.5V19l-2 1.5V22l3.5-1 3.5 1v-1.5L13 19v-5.5z"/>',
    moon: '<path d="M20 14A8 8 0 1 1 10 4a6 6 0 0 0 10 10z"/>',
    timer: '<circle cx="12" cy="13" r="8"/><path d="M12 9v4l2 2M10 2h4"/>',
    sync: '<path d="M4 12a8 8 0 0 1 14-5l2 2M20 4v5h-5M20 12a8 8 0 0 1-14 5l-2-2M4 20v-5h5"/>',
    star: '<path d="M12 3l2.6 6 6.4.3-5 4.3 1.6 6.4-5.6-3.4-5.6 3.4L8 13.6 3 9.3 9.4 9z"/>',
    sliders: '<path d="M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12"/><circle cx="16" cy="6" r="2"/><circle cx="10" cy="12" r="2"/><circle cx="18" cy="18" r="2"/>',
    help: '<circle cx="12" cy="12" r="9"/><path d="M9.5 9a2.5 2.5 0 1 1 3.5 2.3c-.6.3-1 .9-1 1.7V14M12 17h.01"/>',
    info: '<circle cx="12" cy="12" r="9"/><path d="M12 11v6M12 7h.01"/>',
    speaker: '<path d="M4 9h4l5-4v14l-5-4H4zM17 9a4 4 0 0 1 0 6"/>',
    queue: '<path d="M4 6h16M4 12h10M4 18h10M17 15v6M14 18h6"/>',
    bookmark: '<path d="M7 3h10v18l-5-4-5 4z"/>',
    ab: '<path d="M4 18 7 6l3 12M5.2 14h3.6M14 6h3a3 3 0 0 1 0 6h-3zM14 12h3.5a3 3 0 0 1 0 6H14z"/>',
    speed: '<path d="M12 14l4-4M4 18a9 9 0 1 1 16 0"/>',
    photo: '<rect x="3" y="5" width="18" height="14" rx="2"/><circle cx="9" cy="10" r="2"/><path d="M21 16l-5-5-9 8"/>',
    video: '<rect x="3" y="5" width="18" height="14" rx="2"/><path d="M10 9l5 3-5 3z"/>',
    game: '<rect x="2" y="7" width="20" height="10" rx="5"/><path d="M7 12h4M9 10v4M16 11h.01M18 13h.01"/>',
    calc: '<rect x="5" y="3" width="14" height="18" rx="2"/><path d="M8 7h8M8 12h.01M12 12h.01M16 12h.01M8 16h.01M12 16h.01M16 16h.01"/>',
    cal: '<rect x="3" y="5" width="18" height="16" rx="2"/><path d="M3 10h18M8 3v4M16 3v4"/>',
    watch: '<circle cx="12" cy="13" r="8"/><path d="M12 13l3-3M10 2h4M12 2v3"/>',
    metro: '<path d="M6 21h12L14 3h-4zM12 15l5-8"/>',
    tuner: '<path d="M4 16a8 8 0 0 1 16 0M12 16l4-5M4 20h16"/>',
    stats: '<path d="M4 20V10M10 20V4M16 20v-8M22 20H2"/>',
    light: '<path d="M9 2h6l-1 6h-4zM10 8h4v13h-4z"/>',
    power: '<path d="M12 3v9M6.3 6.3a8 8 0 1 0 11.4 0"/>',
    stop: '<rect x="6" y="6" width="12" height="12" rx="2"/>',
    heart: '<path d="M12 20s-7-4.4-9.3-8.8A5.2 5.2 0 0 1 12 6.4a5.2 5.2 0 0 1 9.3 4.8C19 15.6 12 20 12 20z"/>',
    lyrics: '<path d="M4 5h16v11H9l-5 4zM8 9h8M8 12h5"/>',
    play: '<path d="M7 4l13 8-13 8z" fill="currentColor"/>',
    pause: '<rect x="6" y="4" width="4" height="16" rx="1" fill="currentColor"/><rect x="14" y="4" width="4" height="16" rx="1" fill="currentColor"/>',
  };
  const icon = (n) => `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${P[n] || ""}</svg>`;

  // --- Sonido de la rueda (configurable, como en Rockbox) ----------------------
  let audio = null;
  function ensureAudio() {
    if (!audio) { try { audio = new (window.AudioContext || window.webkitAudioContext)(); } catch (e) { audio = null; } }
    if (audio && audio.state === "suspended") audio.resume();
  }
  const VOL = { Bajo: 0.06, Medio: 0.14, Alto: 0.28 };
  function click(kind = "step", speed = 0) {
    const st = S.settings;
    if (!audio || st.clickType === "Ninguno") return;
    if (kind === "edge" && !st.edgeSound) return;
    const t = audio.currentTime;
    const g = audio.createGain();
    const gain = VOL[st.clickVolume] * (kind === "edge" ? 1.3 : 1);
    g.gain.setValueAtTime(gain, t);
    g.gain.exponentialRampToValueAtTime(0.0001, t + (st.clickType === "Suave" ? 0.03 : 0.012));
    g.connect(audio.destination);
    const pitch = (st.clickPitch ? 1 + Math.min(speed, 4) * 0.08 : 1) * (kind === "edge" ? 0.55 : 1);
    if (st.clickType === "Suave") {
      const o = audio.createOscillator();
      o.frequency.value = 1900 * pitch;
      o.connect(g); o.start(t); o.stop(t + 0.03);
    } else {
      const buf = audio.createBuffer(1, Math.floor(audio.sampleRate * 0.012), audio.sampleRate);
      const d = buf.getChannelData(0);
      for (let i = 0; i < d.length; i++) d[i] = (Math.random() * 2 - 1) * Math.pow(1 - i / d.length, 3);
      const src = audio.createBufferSource();
      src.buffer = buf;
      const f = audio.createBiquadFilter();
      f.type = st.clickType === "Madera" ? "bandpass" : "highpass";
      f.frequency.value = (st.clickType === "Madera" ? 900 : 2400) * pitch;
      src.connect(f); f.connect(g); src.start(t);
    }
  }

  // --- Reproducción simulada -----------------------------------------------------
  function playQueue(tracks, i, opts = {}) {
    S.player.queue = tracks;
    S.player.i = i;
    S.player.pos = 0;
    S.player.playing = true;
    noteRecent(current());
    if (opts.openNowPlaying) openNowPlaying(opts.ida);
    else refresh();
  }
  // Pista de un álbum: suena i..fin y luego las anteriores (álbum entero).
  function playAlbumFrom(tracks, i) {
    playQueue([...tracks.slice(i), ...tracks.slice(0, i)], 0, { openNowPlaying: true });
    if (S.toggles.shuffle) shuffleRest();
  }
  function noteRecent(track) {
    if (!track) return;
    S.last = { queue: S.player.queue, i: S.player.i };
    if (track.albumId != null) {
      S.recents = [track.albumId, ...S.recents.filter((a) => a !== track.albumId)].slice(0, 12);
    }
  }
  function skip(dir) {
    const p = S.player;
    if (!p.queue.length) return;
    if (dir < 0 && p.pos > 3) { p.pos = 0; refresh(); return; }
    p.i = (p.i + dir + p.queue.length) % p.queue.length;
    p.pos = 0;
    noteRecent(current());
    refresh();
  }
  function togglePlay() {
    const p = S.player;
    if (!p.queue.length) {
      if (S.last) { p.queue = S.last.queue; p.i = S.last.i; }
      else { shuffleAll(false); return; }
    }
    p.playing = !p.playing;
    refresh();
  }
  function shuffleAll(open = true) {
    const all = LIB.tracks.slice();
    for (let i = all.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [all[i], all[j]] = [all[j], all[i]]; }
    S.toggles.shuffle = true;
    playQueue(all, 0, { openNowPlaying: open });
    toast("Aleatorio · toda la biblioteca");
  }
  let lastMinute = new Date().getMinutes();
  setInterval(() => {
    const m = new Date().getMinutes();
    if (m !== lastMinute) { lastMinute = m; if (!S.sleep && !S.off && top().type !== "np") refresh(); }
  }, 5000);
  setInterval(() => {
    const p = S.player;
    if (!p.playing || !current()) return;
    p.pos += 0.25 * p.speed;
    if (p.pos >= current().duration) {
      if (S.repeat === 2) { p.pos = 0; updateNowPlaying(); return; }                 // repetir una
      if (S.repeat === 0 && p.i === p.queue.length - 1) { p.playing = false; p.pos = 0; refresh(); return; }
      skip(1); return;                                                                // todo: vuelve al inicio
    }
    if (S.timer && (S.timer -= 0.25) <= 0) { S.timer = 0; p.playing = false; toast("Buenas noches"); refresh(); return; }
    updateNowPlaying();
  }, 250);

  // --- Pantallas -----------------------------------------------------------------
  function homeScreen() {
    return { type: "home", title: "", sel: 0, top: 0 };   // sin título: la hora ocupa su lugar
  }
  const HOME = [
    { id: "np", icon: "wave", label: () => (current() || !S.last ? "Now Playing" : "Reanudar") },
    { id: "music", icon: "note", label: () => "Música" },
    { id: "shuffle", icon: "shuffle", label: () => "Aleatorio" },
    { id: "pod", icon: "book", label: () => "Podcasts y libros" },
    { id: "fm", icon: "radio", label: () => "Radio FM" },
    { id: "extras", icon: "grid", label: () => "Extras" },
    { id: "settings", icon: "gear", label: () => "Ajustes" },
  ];

  function listScreen(title, items, extra = {}) {
    return Object.assign({ type: "list", title, items, sel: 0, top: 0 }, extra);
  }

  function albumItem(a) {
    return {
      label: a.title, sub: a.artist, art: a.id, letter: letterOf(a.title), chev: true,
      onSelect: () => push(albumScreen(a)),
      menu: () => [
        { label: "Reproducir", icon: "play", run: () => playQueue(a.tracks, 0, { openNowPlaying: true }) },
        { label: "A continuación", icon: "queue", run: () => queueNext(a.tracks) },
        { label: "Al final", icon: "list", run: () => queueLast(a.tracks) },
        { label: "Ver en Cover Flow", icon: "flow", run: () => push(coverFlowScreen(a.id)) },
      ],
    };
  }
  function trackItem(t, queue, i, showAlbum) {
    return {
      label: t.title, sub: fmt(t.duration), art: t.albumId, caption: showAlbum ? t.artist : null,
      letter: letterOf(t.title), prefix: showAlbum ? null : String(t.number),
      onSelect: () => playQueue(queue, i, { openNowPlaying: true }),
      menu: () => [
        { label: "A continuación", icon: "queue", run: () => queueNext([t]) },
        { label: "Al final", icon: "list", run: () => queueLast([t]) },
        { label: "Ir al álbum", icon: "disc", run: () => push(albumScreen(LIB.albums[t.albumId])) },
      ],
    };
  }
  function albumScreen(a) {
    const total = a.tracks.reduce((s, t) => s + t.duration, 0);
    return listScreen(a.title, a.tracks.map((t, i) => ({ ...trackItem(t, a.tracks, i, false), onSelect: () => playAlbumFrom(a.tracks, i) })),
      { footer: `${a.tracks.length} canciones · ${Math.round(total / 60)} min` });
  }
  function musicScreen() {
    const albumsSorted = LIB.albums.slice().sort((x, y) => x.title.localeCompare(y.title, "es"));
    const songsSorted = LIB.tracks.slice().sort((x, y) => x.title.localeCompare(y.title, "es"));
    return listScreen("Música", [
      { label: "Recientes", icon: "clock", chev: true, onSelect: () => push(recentsScreen()), preview: () => mosaicPreview(S.recents) },
      { label: "Artistas", icon: "person", chev: true, onSelect: () => push(listScreen("Artistas", LIB.artists.map((name) => {
          const albums = LIB.albums.filter((a) => a.artist === name);
          return { label: name, sub: `${albums.length} álbum`, art: albums[0].id, letter: letterOf(name), chev: true,
            onSelect: () => push(listScreen(name, albums.map(albumItem))) };
        }))) },
      { label: "Álbumes", icon: "disc", chev: true, onSelect: () => push(listScreen("Álbumes", albumsSorted.map(albumItem))) },
      { label: "Canciones", icon: "note", chev: true, onSelect: () => push(listScreen("Canciones", songsSorted.map((t, i) => trackItem(t, songsSorted, i, true)))) },
      { label: "Listas", icon: "list", chev: true, onSelect: () => push(listScreen("Listas", [
          { label: "Favoritas", icon: "star", sub: "24", chev: true, onSelect: () => push(listScreen("Favoritas", songsSorted.slice(0, 24).map((t, i, q) => trackItem(t, q, i, true)))) },
          { label: "Las 50 más escuchadas", icon: "stats", sub: "50", chev: true, onSelect: () => push(listScreen("Más escuchadas", songsSorted.slice(10, 60).map((t, i, q) => trackItem(t, q, i, true)))) },
        ])) },
      { label: "Cover Flow", icon: "flow", chev: true, onSelect: () => push(coverFlowScreen(current() ? current().albumId : 0)) },
      { label: "Carpetas", icon: "folder", chev: true, onSelect: () => push(placeholder("Carpetas", "Navegación por carpetas, como en Rockbox: Music / Artista / Álbum.")) },
    ]);
  }
  function recentsScreen() {
    const ids = S.recents.length ? S.recents : [0, 4, 7];
    return listScreen("Recientes", ids.map((id) => albumItem(LIB.albums[id])));
  }
  function podcastScreen() {
    const items = [];
    items.push({ label: "Seguir escuchando", icon: "bookmark", sub: "Cap. 7", onSelect: () => playEpisode(LIB.podcasts[1], 0, 1260) });
    LIB.podcasts.forEach((pc) => items.push({ label: pc.title, sub: pc.host, icon: "book", chev: true,
      onSelect: () => push(listScreen(pc.title, pc.episodes.map((ep, i) => ({ label: ep, sub: "42 min", onSelect: () => playEpisode(pc, i, 0) })))) }));
    return listScreen("Podcasts y libros", items);
  }
  function playEpisode(pc, i, pos) {
    const t = { id: `p-${pc.title}-${i}`, title: pc.episodes[i], artist: pc.host, album: pc.title, albumId: null, hue: pc.hue, duration: 2520 };
    playQueue([t], 0, { openNowPlaying: true });
    S.player.pos = pos;
    toast("Velocidad: " + S.player.speed + "×  ·  Mantén el centro para cambiarla");
  }
  /* Ajustes: lo frecuente arriba, lo potente de Rockbox un nivel más abajo,
   * lo que no se puede deshacer al final y con confirmación. */
  function settingsScreen() {
    const st = S.settings;
    const opt = (label, key, values, ic, after) => ({
      label, icon: ic, sub: () => st[key],
      onSelect: () => { st[key] = values[(values.indexOf(st[key]) + 1) % values.length]; if (after) after(); click(); refresh(); },
    });
    const yn = (label, key, ic, after) => ({
      label, icon: ic, sub: () => (st[key] ? "Sí" : "No"),
      onSelect: () => { st[key] = !st[key]; if (after) after(); click(); refresh(); },
    });
    const sub = (label, ic, items) => ({ label, icon: ic, chev: true, onSelect: () => push(listScreen(label, items())) });

    return listScreen("Ajustes", [
      sub("Taller", "sliders", () => tallerItems(opt, yn, sub)),
      { label: "Temas", icon: "photo", chev: true, onSelect: () => push(themesScreen()) },
      sub("Pantalla", "sun", () => [
        { label: "Brillo", icon: "sun", sub: () => S.brightness + " %", onSelect: () => { const v = [25, 50, 75, 100]; S.brightness = v[(v.indexOf(S.brightness) + 1) % v.length]; applyBrightness(); click(); refresh(); } },
        opt("Autoapagado", "screenTimeout", ["10 s", "15 s", "30 s", "45 s", "1 min", "2 min", "5 min", "Siempre"], "timer"),
        opt("Tamaño del texto", "textSize", ["Normal", "Grande"], "info", applySettings),
        { label: "Barra de estado", icon: "info", sub: () => (st.statusTitle ? "Hora y canción" : "Hora"), onSelect: () => { st.statusTitle = !st.statusTitle; click(); refresh(); } },
        yn("Menos movimiento", "reduced", "sliders", applySettings),
        yn("Vidrio sólido", "solid", "sliders", applySettings),
        yn("Porcentaje de batería", "batteryPct", "info"),
      ]),
      sub("Rueda y botones", "disc", () => [
        sub("Sonido de la rueda", "speaker", () => [
          opt("Tipo", "clickType", ["Clásico", "Suave", "Madera", "Ninguno"], "speaker"),
          opt("Volumen", "clickVolume", ["Bajo", "Medio", "Alto"], "speaker"),
          yn("Tono por velocidad", "clickPitch", "speed"),
          yn("Sonar en menús", "clickInMenus", "list"),
          yn("Tope de lista", "edgeSound", "list"),
        ]),
        opt("Sensibilidad", "wheelSensitivity", ["Baja", "Media", "Alta"], "disc"),
        yn("Aceleración", "wheelAccel", "speed"),
        yn("Vibración", "vibration", "wave"),
        yn("Bloqueo automático", "autoLock", "lock"),
        yn("Tono de teclas", "keyTone", "speaker"),
        { label: "Bloqueo de teclas", icon: "lock", onSelect: () => { S.toggles.lock = true; toast("Teclas bloqueadas · mantén ↩ para desbloquear"); refresh(); } },
      ]),
      { label: "Bluetooth", icon: "bt", sub: () => (S.toggles.bt ? "Auriculares Liquid" : "Apagado"), onSelect: () => { S.toggles.bt = !S.toggles.bt; click(); refresh(); } },
      { label: "Sinc web", icon: "sync", chev: true, onSelect: openSync },
      sub("Energía", "power", () => [
        opt("Inactividad", "idleOff", ["Nunca", "10 min", "30 min", "1 h"], "power"),
        yn("Reanudar al encender", "resumeOnBoot", "play"),
        yn("Pausa sin auriculares", "pauseOnUnplug", "pause"),
        yn("Reanudar con auriculares", "resumeOnPlug", "play"),
        { label: "Apagado programado", icon: "timer", sub: () => (S.timer ? Math.ceil(S.timer / 60) + " min" : "No"), onSelect: () => { const v = [0, 10, 20, 30, 60, 90, 120]; const cur = Math.round(S.timer / 60); S.timer = v[(v.indexOf(cur) + 1) % v.length] * 60; click(); refresh(); } },
        { label: "Apagar", icon: "power", chev: true, onSelect: () => push(confirmScreen("Apagar", ["Se guardan la cola y la posición.", "Mantén el centro 2 s para encenderlo de nuevo."], () => { S.stack.pop(); powerOff(); })) },
      ]),
      sub("Sistema", "gear", () => [
        { label: "Fecha y hora", icon: "clock", sub: () => clockText(), onSelect: () => { st.clock24 = !st.clock24; click(); refresh(); } },
        opt("Idioma", "language", ["Español", "English", "Português"], "info"),
        { label: "Almacenamiento", icon: "folder", sub: () => "41 de 128 GB", onSelect: () => push(placeholder("Almacenamiento", "Música 38 GB · Podcasts 2,1 GB · Audiolibros 0,9 GB · Libre 87 GB.")) },
        { label: "Borrar caché", icon: "sync", chev: true, onSelect: () => push(confirmScreen("Borrar caché", ["Se borran carátulas y miniaturas guardadas; se regeneran solas.", "Tu música y tus ajustes no se tocan."], () => { S.stack.pop(); show("pop"); toast("Caché borrada"); })) },
        { label: "Exportar ajustes", icon: "queue", onSelect: () => toast("Guardado en /Liquid/ajustes.cfg") },
        { label: "Importar ajustes", icon: "list", onSelect: () => toast("Sin archivos .cfg nuevos") },
        { label: "Restablecer", icon: "sync", chev: true, onSelect: () => push(confirmScreen("Restablecer ajustes",
            ["Vuelven los valores de fábrica de Liquid Y1.", "Tu música, listas, marcadores y temas no se tocan."],
            () => { resetSettings(); S.stack = [S.stack[0]]; show("pop"); toast("Ajustes restablecidos"); })) },
        { label: "Launcher", icon: "grid", chev: true, onSelect: () => push(launcherScreen()) },
        { label: "Firmware de fábrica", icon: "power", chev: true, onSelect: () => push(confirmScreen("Volver al firmware de fábrica",
            ["Solo si quieres quitarlo todo: para usar el launcher original o Rockbox basta con «Cambiar de launcher».", "Se guarda un respaldo de ajustes, listas y posiciones en la tarjeta.", "Después: conecta el Y1 al ordenador y abre Innioasis Updater. Tu música y tus temas no se borran."],
            () => { S.stack.push(placeholder("Listo", "Respaldo guardado en /Liquid/respaldo.zip. Conecta el Y1 al ordenador y abre Innioasis Updater.")); show("push"); })) },
      ]),
      { label: "Ayuda", icon: "help", chev: true, onSelect: () => push(placeholder("Ayuda",
          "↩ volver · mantener: Home. ⏯ mantener: ir a lo que suena y volver. ⏮ ⏭ en listas: saltar de letra. Centro mantenido: acciones; 3 s apaga la pantalla; 10 s apaga el Y1. Centro de control: tres muescas hacia arriba en la primera fila de Home.")) },
      { label: "Acerca de", icon: "info", chev: true, onSelect: () => push(placeholder("Liquid Y1", "Personalización de Rockbox, navegación de Apple, confiabilidad del Innioasis.")) },
    ]);
  }
  /* Taller: el poder de Rockbox por niveles. */
  function tallerItems(opt, yn, sub) {
    const st = S.settings;
    return [
      { label: "Ecualizador de serie", icon: "sliders", sub: () => st.stockEq, onSelect: () => { const v = ["Normal", "Clásica", "Dance", "Plana", "Folk", "Heavy metal", "Hip hop", "Jazz", "Pop", "Rock"]; st.stockEq = v[(v.indexOf(st.stockEq) + 1) % v.length]; click(); refresh(); } },
      ...PRESETS.map((name) => ({ label: name, sub: () => (st.eq === name ? "Activo" : ""), onSelect: () => { st.eq = name; click(); toast(name); refresh(); } })),
      sub("Reproducción", "play", () => [
        opt("Fundido", "crossfade", ["Apagado", "Al saltar", "Siempre"], "wave"),
        yn("Sin silencios", "gapless", "wave"),
        yn("Fundido al pausar", "fadePause", "pause"),
        opt("Salto al buscar", "seekStep", ["5 s", "10 s", "30 s"], "speed"),
        opt("Al elegir canción", "onPick", ["Reemplazar la cola", "Añadir a la cola"], "queue"),
        yn("Modo fiesta", "party", "star"),
        { label: "Aleatorio", icon: "shuffle", sub: () => (S.toggles.shuffle ? "Sí" : "No"), onSelect: () => { S.toggles.shuffle = !S.toggles.shuffle; if (S.toggles.shuffle) shuffleRest(); click(); refresh(); } },
        { label: "Repetir", icon: "repeat", sub: () => ["No", "Todo", "Una"][S.repeat], onSelect: () => { S.repeat = (S.repeat + 1) % 3; click(); refresh(); } },
      ]),
      sub("Sonido avanzado", "sliders", () => [
        opt("ReplayGain", "replaygain", ["Apagado", "Pista", "Álbum"], "speaker"),
        yn("Crossfeed", "crossfeed", "speaker"),
        yn("Compresor", "compressor", "sliders"),
        opt("Balance", "balance", ["Izquierda", "Centro", "Derecha"], "sliders"),
        opt("Canales", "channels", ["Estéreo", "Mono", "Intercambiar", "Karaoke"], "speaker"),
        opt("Ancho estéreo", "stereoWidth", ["50 %", "100 %", "150 %"], "sliders"),
        opt("Volumen máximo", "volLimit", ["Sin límite", "85 %", "70 %"], "speaker"),
        yn("Dither", "dither", "sliders"),
        { label: "Ecualizador", icon: "sliders", chev: true, onSelect: () => push(placeholder("Ecualizador paramétrico", "Diez bandas con frecuencia, ganancia y Q, como en Rockbox, con vista previa en vivo.")) },
      ]),
      sub("Biblioteca", "disc", () => [
        yn("Recopilatorios", "groupCompilations", "disc"),
        yn("Ignorar pistas cortas", "skipShort", "note"),
        yn("Ignorar artículos", "ignoreArticles", "list"),
        yn("Extensiones", "showExt", "folder"),
        yn("Registro Last.fm", "scrobble", "stats"),
        opt("Orden de álbumes", "albumSort", ["Nombre", "Artista", "Año"], "disc"),
        opt("Orden de canciones", "songSort", ["Nombre", "Número de pista"], "note"),
        { label: "Reconstruir biblioteca", icon: "sync", chev: true, onSelect: () => push(confirmScreen("Reconstruir la base de datos",
            ["Se vuelven a leer las etiquetas de toda la música.", "Tarda unos minutos; tus listas y escuchas se conservan."],
            () => { S.stack.pop(); show("pop"); toast(`Reconstruida · ${LIB.tracks.length} canciones`); })) },
      ]),
    ];
  }
  function themesScreen() {
    const st = S.settings;
    const ours = Object.keys(WALLPAPERS).map((name) => ({
      label: "Liquid Glass · " + name, icon: "photo",
      preview: () => `<div class="art" style="background-image:url('${WALLPAPERS[name]}')"></div><div class="shade"></div>`,
      onSelect: () => { st.theme = "Liquid Glass · " + name; st.wallpaper = name; click(); measureWallpaper(); toast("Tema aplicado"); },
    }));
    const stock = ["Minecraft Black", "iPod-ish", "AppleMusic", "Vista", "Dark Academia", "HoloBubble"].map((name) => ({
      label: name, icon: "grid",
      preview: () => tilePreview("grid", name),
      onSelect: () => { click(); toast(`${name}: tema de serie, se lee igual que en el firmware original`); },
    }));
    return listScreen("Temas", [...ours, ...stock]);
  }
  /* Liquid Y1 es un launcher más sobre Better-Y (o el firmware de serie):
   * convive con el launcher original y con Rockbox-Y1, y se cambia sin flashear. */
  function launcherScreen() {
    const go = (name, text) => () => push(confirmScreen("Cambiar a " + name, text,
      () => { S.stack.push(placeholder(name, `Arrancando ${name}… (simulado). Para volver a Liquid Y1: ajuste «Launcher» de ${name}.`)); show("fade"); }));
    return listScreen("Cambiar de launcher", [
      { label: "Liquid Y1", icon: "wave", sub: () => "En uso", onSelect: () => toast("Ya estás en Liquid Y1") },
      { label: "Original (Better-Y)", icon: "grid", sub: () => "Instalado", onSelect: go("el launcher original", ["El Y1 vuelve a la interfaz de Better-Y.", "Tus temas, música y ajustes de Liquid Y1 se quedan guardados."]) },
      { label: "Rockbox", icon: "disc", sub: () => "Instalado", onSelect: go("Rockbox", ["El Y1 arranca Rockbox-Y1.", "Rockbox usa su propia carpeta .rockbox; tu biblioteca es la misma."]) },
    ]);
  }
  function confirmScreen(title, lines, action) { return { type: "confirm", title, lines, action }; }
  function resetSettings() {
    Object.assign(S.settings, INITIAL_SETTINGS);
    S.brightness = 75;
    applySettings(); applyBrightness(); measureWallpaper();
  }
  function clockText() {
    const d = new Date();
    if (S.settings.clock24) return d.toTimeString().slice(0, 5);
    const h = d.getHours() % 12 || 12;
    return `${h}:${String(d.getMinutes()).padStart(2, "0")} ${d.getHours() < 12 ? "a. m." : "p. m."}`;
  }
  function placeholder(title, text) { return { type: "placeholder", title, text }; }
  function coverFlowScreen(albumId) { return { type: "coverflow", title: "Cover Flow", sel: albumId, flipped: false, trackSel: 0 }; }
  const EXTRAS = [
    ["Vídeos", "video", "Último: Concierto en vivo"], ["Fotos", "photo", "128 fotos"], ["E-Book", "book", "Cap. 3 · pág. 41"],
    ["Juegos", "game", "Bloques, rompeladrillos, sudoku"], ["Calendario", "cal", "Domingo 22"], ["Calculadora", "calc", ""],
    ["Cronómetro", "watch", "00:00,0"], ["Metrónomo", "metro", "92 ppm"], ["Afinador", "tuner", "La 440 Hz"],
    ["Archivos", "folder", "Almacenamiento"], ["Estadísticas", "stats", "Tu mes en música"],
  ];

  // --- Navegación ---------------------------------------------------------------
  function push(screen) { S.stack.push(screen); show("push"); }
  function pop() {
    if (S.stack.length <= 1) { click("edge"); return; }
    S.stack.pop();
    show("pop");
  }
  function goHome() { if (S.stack.length > 1) { S.stack = [S.stack[0]]; show("pop"); } }
  function openNowPlaying(ida) {
    if (top().type === "np") return;
    if (ida) S.ret = S.stack.slice();
    S.stack.push({ type: "np", face: 0 });
    show("np-in");
  }
  /* ⏯ largo: ir a lo que suena y volver exactamente a donde estabas. */
  function idaYVuelta() {
    if (top().type === "np") {
      if (S.ret) { S.stack = S.ret; S.ret = null; show("np-out"); }
      else pop();
      return;
    }
    if (!current()) {
      if (S.last) { S.player.queue = S.last.queue; S.player.i = S.last.i; }
      else { toast("Nada sonando"); return; }
    }
    openNowPlaying(true);
  }
  function queueNext(tracks) {
    const p = S.player;
    if (!p.queue.length) { playQueue(tracks, 0); return; }
    p.queue = [...p.queue.slice(0, p.i + 1), ...tracks, ...p.queue.slice(p.i + 1)];
    click(); toast("A continuación");
  }
  function queueLast(tracks) {
    const p = S.player;
    if (!p.queue.length) { playQueue(tracks, 0); return; }
    p.queue = [...p.queue, ...tracks];
    click(); toast("Al final de la cola");
  }

  function openHome(id) {
    switch (id) {
      case "np": idaYVuelta(); break;
      case "music": push(musicScreen()); break;
      case "shuffle": shuffleAll(true); break;
      case "pod": push(podcastScreen()); break;
      case "fm": push({ type: "radio", title: "Radio FM", on: false }); break;
      case "extras": push({ type: "extras", title: "Extras", sel: 0 }); break;
      case "settings": push(settingsScreen()); break;
    }
  }

  // --- Entrada: rueda ------------------------------------------------------------
  let lastSteps = [];
  function rotate(dir) {
    if (S.off || S.sleep) return;             // la rueda no despierta la pantalla
    if (S.toggles.light) { S.toggles.light = false; renderOverlays(); return; }
    if (S.toggles.lock) { lockedHint(); return; }
    const now = performance.now();
    lastSteps = lastSteps.filter((t) => now - t < 260);
    lastSteps.push(now);
    const speed = lastSteps.length;           // pasos en 260 ms
    const accelerate = (n) => S.settings.wheelAccel && n > 30 && speed >= 6;   // solo en listas largas
    if (S.modal) return;
    if (S.menu) { moveSel(S.menu, dir, S.menu.items.length); renderOverlays(); return; }
    if (S.cc) { moveSel(S.cc, dir, CC_ITEMS.length, "focus"); renderOverlays(); return; }
    const s = top();
    switch (s.type) {
      case "home":
        if (dir < 0 && s.sel === 0) { pullCC(now); return; }
        resetPull();
        moveSel(s, dir, HOME.length);
        if (s.sel === 0) pull.arrivedAt = now;
        break;
      case "list":
        moveSel(s, dir * (accelerate(s.items.length) ? 3 : 1), s.items.length, "sel", speed);
        break;
      case "np":
        if (s.actions) { moveSel(s.actions, dir, NP_ACTIONS.length); armActions(s); refresh(); return; }
        S.player.vol = Math.max(0, Math.min(16, S.player.vol + dir));
        showVolume();
        click("step", 0);
        return;
      case "extras": moveSel(s, dir, EXTRAS.length); break;
      case "coverflow":
        if (s.flipped) moveSel(s, dir, LIB.albums[s.sel].tracks.length, "trackSel");
        else moveSel(s, dir, LIB.albums.length);
        break;
      case "radio": S.fm = Math.round((Math.min(108, Math.max(87.5, S.fm + dir * 0.1))) * 10) / 10; click(); break;
      default: return;
    }
    refresh();
  }
  function moveSel(obj, delta, count, key = "sel", speed = 0) {
    const before = obj[key];
    obj[key] = Math.max(0, Math.min(count - 1, obj[key] + delta));
    if (obj[key] === before) { click("edge"); return; }
    if (S.settings.clickInMenus || top().type !== "home") click("step", speed);
    if (obj.top != null && key === "sel") {
      if (obj.sel < obj.top) obj.top = obj.sel;
      if (obj.sel >= obj.top + VISIBLE_ROWS) obj.top = obj.sel - VISIBLE_ROWS + 1;
    }
  }

  // --- Entrada: botones con pulsación larga ------------------------------------
  const holds = {};
  function press(btn) {
    if (holds[btn]) return;
    ensureAudio();
    const h = (holds[btn] = { t0: performance.now(), long: false, stage: 0, timers: [], repeat: null });
    setPressed(btn, true);
    const later = (ms, fn) => h.timers.push(setTimeout(fn, ms));
    if (S.off) {
      if (btn === "center") later(POWER_ON_MS, () => { h.long = true; powerOn(); });
      return;
    }
    // La linterna se apaga con cualquier botón, sin hacer nada más.
    if (S.toggles.light) { S.toggles.light = false; h.consumed = true; renderOverlays(); return; }
    switch (btn) {
      case "center":
        if (S.sleep) return;                   // la pulsación corta despierta al soltar
        if (top().type === "confirm" && !S.menu && !S.cc && !S.modal) {
          // Acción que no se deshace: mantener para confirmar, soltar para cancelar.
          const bar = screenEl.querySelector(".view:not(.leaving) .hold-confirm");
          if (bar) bar.classList.add("holding");
          h.confirm = true;
          later(CONFIRM_MS, () => { h.long = true; click("edge"); const s = top(); s.action(); });
          return;
        }
        if (!S.menu && !S.cc && !S.modal && !S.toggles.lock) markHold(true);
        later(HOLD_MS, () => { h.long = true; h.stage = 1; click("edge"); });
        later(1000, () => holdBar("Suelta: acciones  ·  Mantén: apagar pantalla"));
        later(SCREEN_OFF_MS, () => { h.stage = 2; markHold(false); setSleep(true); countdown(h); });
        later(POWER_OFF_MS, () => { h.stage = 3; powerOff(); });
        break;
      case "back":
        later(HOLD_MS, () => {
          h.long = true;
          if (S.toggles.lock) { S.toggles.lock = false; click(); toast("Teclas desbloqueadas"); return; }
          if (!S.sleep) { closeOverlays(); goHome(); }
        });
        break;
      case "prev": case "next":
        later(HOLD_MS, () => {
          h.long = true;
          const d = btn === "next" ? 5 : -5;
          h.repeat = setInterval(() => { if (current()) { S.player.pos = Math.max(0, Math.min(current().duration - 1, S.player.pos + d)); updateNowPlaying(); } }, 200);
        });
        break;
      case "play":
        if (!S.sleep) screenEl.querySelectorAll(".playglyph").forEach((e) => e.classList.add("hold"));
        later(HOLD_MS, () => {
          h.long = true;
          if (S.toggles.lock) { lockedHint(); return; }   // bloqueado: no se navega
          if (!S.sleep) { closeOverlays(); idaYVuelta(); }
        });
        break;
    }
  }
  function release(btn) {
    const h = holds[btn];
    if (!h) return;
    delete holds[btn];
    h.timers.forEach(clearTimeout);
    clearInterval(h.repeat);
    clearInterval(h.countdown);
    setPressed(btn, false);
    holdBar(null);
    markHold(false);
    screenEl.querySelectorAll(".playglyph.hold").forEach((e) => e.classList.remove("hold"));
    if (S.off || h.consumed) return;
    if (btn === "center") {
      if (h.confirm) { const bar = screenEl.querySelector(".hold-confirm"); if (bar) bar.classList.remove("holding"); if (!h.long) toast("Mantén 2 s para confirmar"); return; }
      if (S.sleep) { if (h.stage < 2) setSleep(false); return; }
      if (S.toggles.lock) { if (h.stage < 2) lockedHint(); return; }
      if (!h.long) centerShort();
      else if (h.stage === 1) openMenu();
      return;
    }
    if (h.long) return;
    // Con la pantalla apagada siguen funcionando los botones de música.
    if (S.sleep && btn === "back") return;
    if (btn === "back") { if (S.toggles.lock) lockedHint(); else back(); }
    if (btn === "prev" || btn === "next") prevNext(btn === "next" ? 1 : -1);
    if (btn === "play") togglePlay();
  }
  function countdown(h) {
    let left = Math.round((POWER_OFF_MS - SCREEN_OFF_MS) / 1000);
    holdBar(`Mantén para apagar el Y1 · ${left} s`);
    h.countdown = setInterval(() => { left -= 1; if (left > 0) holdBar(`Mantén para apagar el Y1 · ${left} s`); }, 1000);
  }

  function centerShort() {
    if (S.modal) { S.modal = null; renderOverlays(); return; }
    if (S.menu) { const it = S.menu.items[S.menu.sel]; S.menu = null; renderOverlays(); it.run(); return; }
    if (S.cc) { ccActivate(); return; }
    const s = top();
    switch (s.type) {
      case "home": openHome(HOME[s.sel].id); break;
      case "list": { const it = s.items[s.sel]; if (it && it.onSelect) it.onSelect(); break; }
      case "np": if (!s.actions) { s.actions = { sel: 0 }; armActions(s); click(); refresh(); } else npAction(s); break;
      case "extras": push(placeholder(EXTRAS[s.sel][0], "Próximamente en Extras: " + EXTRAS[s.sel][0] + ".")); break;
      case "coverflow": {
        const a = LIB.albums[s.sel];
        if (!s.flipped) { s.flipped = true; s.trackSel = 0; refresh(); }
        else playAlbumFrom(a.tracks, s.trackSel);
        break;
      }
      case "radio": s.on = !s.on; toast(s.on ? `Radio ${S.fm.toFixed(1)}` : "Radio apagada"); refresh(); break;
    }
  }
  function back() {
    if (S.modal) { S.modal = null; renderOverlays(); return; }
    if (S.menu) { S.menu = null; renderOverlays(); return; }
    if (S.cc) { closeCC(); return; }
    const s = top();
    if (s.type === "coverflow" && s.flipped) { s.flipped = false; refresh(); return; }
    if (s.type === "np" && s.actions) { s.actions = null; refresh(); return; }
    if (s.type === "np" && S.ret) S.ret = null;
    pop();
  }
  function prevNext(dir) {
    const s = top();
    if (!S.sleep && !S.menu && !S.cc && s.type === "list" && s.items.some((i) => i.letter)) {
      jumpLetter(s, dir); return;
    }
    if (!S.sleep && s.type === "coverflow" && !s.flipped) { moveSel(s, dir, LIB.albums.length); refresh(); return; }
    skip(dir);
  }
  function jumpLetter(s, dir) {
    const cur = s.items[s.sel].letter;
    let i = s.sel;
    if (dir > 0) { while (i < s.items.length - 1 && s.items[i].letter === cur) i++; }
    else {
      while (i > 0 && s.items[i - 1].letter === cur) i--;
      if (i === s.sel && i > 0) { i--; const prev = s.items[i].letter; while (i > 0 && s.items[i - 1].letter === prev) i--; }
    }
    if (i === s.sel) { click("edge"); return; }
    s.sel = i;
    s.top = Math.max(0, Math.min(i, s.items.length - VISIBLE_ROWS));
    click();
    refresh();
    showLetter(s.items[i].letter);
  }

  // --- Menú ⋯, Centro de control, Sinc web ------------------------------------
  function openMenu() {
    const s = top();
    let items = [];
    if (s.type === "list" && s.items[s.sel] && s.items[s.sel].menu) items = s.items[s.sel].menu();
    if (s.type === "np") {
      const t = current();
      items = [
        t && t.albumId != null ? { label: "Ver álbum en Cover Flow", icon: "flow", run: () => push(coverFlowScreen(t.albumId)) } : null,
        { label: "Sonido de esta canción", icon: "sliders", run: () => push(tallerScreen()) },
        { label: `Velocidad: ${S.player.speed}×`, icon: "speed", run: () => { const v = [1, 1.25, 1.5, 2, 0.75]; S.player.speed = v[(v.indexOf(S.player.speed) + 1) % v.length]; toast(`Velocidad ${S.player.speed}×`); } },
        { label: s.face === 2 ? "Ocultar vúmetro" : "Vúmetro", icon: "wave", run: () => { s.face = s.face === 2 ? 0 : 2; show(null); } },
        { label: "Repetición A-B", icon: "ab", run: () => toast("Marca A… y B") },
        { label: "Guardar marcador", icon: "bookmark", run: () => toast(`Marcador en ${fmt(S.player.pos)}`) },
        { label: "Detener", icon: "stop", run: () => { S.player.playing = false; S.player.pos = 0; refresh(); } },
      ].filter(Boolean);
    }
    if (!items.length) { click("edge"); return; }
    const y = s.type === "list" ? 36 + (s.sel - s.top) * ROW_PITCH + 22 : 120;
    S.menu = { items, sel: 0, y };
    click("edge");
    renderOverlays(true);
  }

  /* Lo que se cambia mientras se escucha, a un gesto. El Y1 no recibe
   * notificaciones (no molestar sobra), el modo avión casi no se usa y el
   * Wi-Fi solo hace falta para Sinc web, que lo enciende por su cuenta. */
  const CC_ITEMS = ["lock", "light", "timer", "bright", "btdev", "sound", "mini"];
  const PRESETS = ["Plano", "Más graves", "Voz clara", "Noche", "Natural"];
  /* El Centro de control no se abre por pasarse una muesca: hacen falta
   * PULL_STEPS muescas hacia arriba en la primera fila, seguidas, y no
   * cuenta el impulso con el que se llega a esa fila subiendo por el menú. */
  const PULL_STEPS = 3;
  const PULL_ARRIVAL_GUARD = 350;   // ms tras llegar a la fila 1 en los que no se tira
  const PULL_TIMEOUT = 700;         // ms sin girar y el tirón se suelta
  const pull = { n: 0, arrivedAt: 0, timer: null };
  function pullCC(now) {
    if (now - pull.arrivedAt < PULL_ARRIVAL_GUARD) { click("edge"); return; }
    pull.n += 1;
    clearTimeout(pull.timer);
    if (pull.n >= PULL_STEPS) { resetPull(); openCC(); return; }
    click("edge");
    pull.timer = setTimeout(() => { resetPull(); renderOverlays(); }, PULL_TIMEOUT);
    renderOverlays();
  }
  function resetPull() { pull.n = 0; clearTimeout(pull.timer); }
  function openCC() { S.cc = { focus: 0, entering: true }; click(); renderOverlays(true); }
  function closeCC() {
    const el = screenEl.querySelector(".cc-drawer");
    const dim = screenEl.querySelector(".cc-dim");
    S.cc = null;
    if (el) { el.classList.add("a-cc-out"); dim && dim.classList.add("a-pop"); setTimeout(renderOverlays, 230); }
    else renderOverlays();
  }
  function ccActivate() {
    const id = CC_ITEMS[S.cc.focus];
    click();
    switch (id) {
      case "lock":
        S.toggles.lock = true; S.cc = null;
        toast("Teclas bloqueadas · mantén ↩ para desbloquear");
        return;
      case "light":
        S.toggles.light = true; S.cc = null; renderOverlays();
        return;
      case "btdev":
        S.toggles.bt = !S.toggles.bt;
        toast(S.toggles.bt ? "Auriculares Liquid" : "Bluetooth apagado");
        break;
      case "timer": {
        const v = [0, 15, 30, 60]; const cur = Math.round(S.timer / 60);
        S.timer = v[(v.indexOf(cur) + 1) % v.length] * 60 || 0;
        toast(S.timer ? `Temporizador ${S.timer / 60} min` : "Temporizador apagado");
        break;
      }
      case "sound":
        S.settings.eq = PRESETS[(PRESETS.indexOf(S.settings.eq) + 1) % PRESETS.length];
        toast(S.settings.eq);
        break;
      case "bright": {
        const v = [25, 50, 75, 100];
        S.brightness = v[(v.indexOf(S.brightness) + 1) % v.length];
        applyBrightness();
        break;
      }
      case "mini": S.cc = null; renderOverlays(); idaYVuelta(); return;
    }
    renderOverlays();
  }
  /* Now Playing como en el Innioasis: el centro abre Me gusta, Aleatorio,
   * Letras y Repetir; la rueda elige, el centro activa, ↩ cierra. */
  const NP_ACTIONS = ["like", "shuffle", "lyrics", "repeat"];
  let actionsTimer = null;
  function armActions(s) {
    clearTimeout(actionsTimer);
    actionsTimer = setTimeout(() => { if (s.actions) { s.actions = null; if (top() === s) refresh(); } }, 4000);
  }
  function npAction(s) {
    const t = current();
    const id = NP_ACTIONS[s.actions.sel];
    click();
    if (id === "like" && t) {
      if (S.liked.has(t.id)) { S.liked.delete(t.id); toast("Quitada de Me gusta"); }
      else { S.liked.add(t.id); toast("Añadida a Me gusta"); }
    }
    if (id === "shuffle") {
      S.toggles.shuffle = !S.toggles.shuffle;
      if (S.toggles.shuffle) shuffleRest();
      toast(S.toggles.shuffle ? "Aleatorio activado" : "Aleatorio desactivado");
    }
    if (id === "lyrics") s.face = s.face === 1 ? 0 : 1;
    if (id === "repeat") {
      S.repeat = (S.repeat + 1) % 3;
      toast(["Repetir: no", "Repetir: todo", "Repetir: esta canción"][S.repeat]);
    }
    armActions(s);
    show(null);
  }
  function shuffleRest() {
    const p = S.player;
    if (!p.queue.length) return;
    const rest = p.queue.slice(p.i + 1);
    for (let i = rest.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [rest[i], rest[j]] = [rest[j], rest[i]]; }
    p.queue = [...p.queue.slice(0, p.i + 1), ...rest];
  }
  function applyBrightness() { screenEl.style.filter = `brightness(${0.45 + 0.55 * S.brightness / 100})`; }
  function lockedHint() { toast("Bloqueado · mantén ↩ para desbloquear"); click("edge"); }
  function openSync() { S.modal = { type: "sync", pin: String(1000 + Math.floor(Math.random() * 9000)) }; renderOverlays(true); }

  function closeOverlays() { S.menu = null; S.cc = null; S.modal = null; renderOverlays(); }

  // --- Energía --------------------------------------------------------------------
  function setSleep(on) { S.sleep = on; renderOverlays(); }
  function powerOff() { S.sleep = false; S.off = true; S.player.playing = false; holdBar(null); renderOverlays(); }
  function powerOn() {
    S.off = false;
    S.stack = [homeScreen()];
    S.ret = null;
    renderOverlays();
    show("fade");
    toast("Liquid Y1");
  }

  // --- Render ---------------------------------------------------------------------
  let wallLum = 0.2;
  function measureWallpaper() {
    const img = new Image();
    img.onload = () => {
      const c = document.createElement("canvas");
      c.width = 48; c.height = 36;
      const g = c.getContext("2d");
      g.drawImage(img, 0, 0, 48, 36);
      const d = g.getImageData(0, 0, 22, 36).data;
      let sum = 0;
      for (let i = 0; i < d.length; i += 4) sum += (0.2126 * d[i] + 0.7152 * d[i + 1] + 0.0722 * d[i + 2]) / 255;
      wallLum = sum / (d.length / 4);
      refresh();
    };
    img.src = WALLPAPERS[S.settings.wallpaper];
    refresh();
  }
  function wallpaperLayer(dim) {
    return `<div class="layer wallpaper" style="background-image:url('${WALLPAPERS[S.settings.wallpaper]}')"></div><div class="layer dim" style="--dim:${dim}"></div>`;
  }
  function statusBar(title) {
    const t = current();
    const now = S.settings.statusTitle && t && S.player.playing && !title ? `<span class="now">${esc(t.title)}</span>` : "";
    const glyph = t ? (S.player.playing ? P.play : P.pause) : "";
    const clock = title ? `<span>${clockText()}</span>` : "";
    const lock = S.toggles.lock ? `<svg class="playglyph" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4">${P.lock}</svg>` : "";
    return `<div class="status"><span class="title">${title ? esc(title) : clockText()}</span><span class="right">${lock}${now}${clock}${glyph ? `<svg class="playglyph" viewBox="0 0 24 24">${glyph}</svg>` : ""}<i class="battery"></i></span></div>`;
  }
  function artUrl(albumId, size = 300) { return albumId == null ? null : LIB.cover(albumId, size); }
  function nowCard() {
    const t = current() || (S.last && S.last.queue[S.last.i]);
    if (!t) return `<div class="center"><div><div class="tile">${icon("wave")}</div><p>Nada sonando</p></div></div>`;
    const art = artUrl(t.albumId);
    return `${art ? `<div class="art" style="background-image:url('${art}')"></div>` : `<div class="center"><div class="tile">${icon("book")}</div></div>`}<div class="shade"></div>
      <div class="caption"><b>${esc(t.title)}</b><span>${esc(t.artist)}</span></div>`;
  }
  function mosaicPreview(ids) {
    const list = (ids && ids.length ? ids : [0, 3, 7, 12]).concat([1, 2, 5, 9]).slice(0, 4);
    return `<div class="center"><div class="mosaic">${list.map((id) => `<div style="background-image:url('${artUrl(id, 160)}')"></div>`).join("")}</div></div>`;
  }
  function tilePreview(ic, line1) {
    return `<div class="center"><div><div class="tile" style="margin:0 auto">${icon(ic)}</div><p style="margin:12px 0 0;font-weight:600">${esc(line1)}</p></div></div>`;
  }
  /* El valor de un ajuste, grande, donde el Innioasis muestra el estado. */
  function valuePreview(value) {
    return `<div class="center"><div class="value">${esc(value)}</div></div>`;
  }
  function homePreview(id) {
    switch (id) {
      case "np": return nowCard();
      case "music": return mosaicPreview(S.recents);
      case "shuffle": return tilePreview("shuffle", "Toda la biblioteca");
      case "pod": return tilePreview("book", "Libros en voz alta");
      case "fm": return `<div class="center"><div class="big-number">${S.fm.toFixed(1)}</div></div>`;
      case "extras": return tilePreview("grid", "Extras");
      case "settings": return tilePreview("gear", "Ajustes");
    }
    return "";
  }
  function rowsHtml(items, sel, topIdx, labelFn) {
    let html = "";
    const visible = items.slice(topIdx, topIdx + VISIBLE_ROWS);
    html += `<div class="lens" style="top:${(sel - topIdx) * ROW_PITCH + 1}px"></div>`;
    visible.forEach((it, k) => {
      const lead = it.icon ? icon(it.icon) : it.prefix ? `<span style="width:16px;text-align:right;opacity:.6;font-size:14px">${it.prefix}</span>` : "";
      html += `<div class="row${topIdx + k === sel ? " sel" : ""}" style="top:${k * ROW_PITCH + 1}px">${lead}<span class="row-label"><span class="mq">${esc(labelFn ? labelFn(it) : it.label)}</span></span>${it.chev ? `<span class="chev">${icon("chev").replace('<svg', '<svg style="width:12px;height:12px"')}</span>` : ""}</div>`;
    });
    if (items.length > VISIBLE_ROWS) {
      const h = Math.max(24, (VISIBLE_ROWS / items.length) * 300);
      const y = (topIdx / (items.length - VISIBLE_ROWS)) * (300 - h);
      html += `<div class="scroll-hint" style="top:${y + 4}px;height:${h}px"></div>`;
    }
    return html;
  }

  function buildView() {
    const s = top();
    const v = document.createElement("div");
    v.className = "layer view";
    const light = wallLum > 0.55 ? " light" : "";
    if (s.type === "home") {
      const id = HOME[s.sel].id;
      v.innerHTML = `${wallpaperLayer(0)}<div class="preview">${homePreview(id)}</div>
        <div class="panel${light}" style="--tint:.42">${statusBar(s.title)}<div class="rows">${rowsHtml(HOME, s.sel, 0, (it) => it.label())}</div></div>`;
    } else if (s.type === "list") {
      const it = s.items[s.sel];
      let preview = "";
      if (it && it.preview) preview = it.preview();
      else if (it && it.art != null) preview = `<div class="art" style="background-image:url('${artUrl(it.art)}')"></div><div class="shade"></div><div class="caption"><b>${esc(LIB.albums[it.art].title)}</b><span>${esc(it.caption || LIB.albums[it.art].artist)}</span></div>`;
      else if (it && it.sub != null && (typeof it.sub === "function" ? it.sub() : it.sub)) preview = valuePreview(typeof it.sub === "function" ? it.sub() : it.sub);
      else if (current()) preview = nowCard();
      v.innerHTML = `${wallpaperLayer(0.25)}<div class="preview">${preview}</div>
        <div class="panel" style="--tint:.55">${statusBar(s.title)}<div class="rows">${rowsHtml(s.items, s.sel, s.top)}</div></div>`;
    } else if (s.type === "np") {
      v.innerHTML = nowPlayingHtml(s);
    } else if (s.type === "extras") {
      const card = (i, cls, y) => {
        if (i < 0 || i >= EXTRAS.length) return "";
        const [name, ic, sub] = EXTRAS[i];
        return `<div class="card ${cls}" style="top:${y}px"><div class="tile">${icon(ic)}</div><div><div class="ct">${esc(name)}</div>${cls === "focus" && sub ? `<div class="cs">${esc(sub)}</div>` : ""}</div></div>`;
      };
      v.innerHTML = `${wallpaperLayer(0.3)}<div class="panel full" style="--tint:.35">${statusBar("Extras")}</div>
        <div class="carousel">${card(s.sel - 1, "small", 8)}${card(s.sel, "focus", 92)}${card(s.sel + 1, "small", 222)}</div>`;
    } else if (s.type === "coverflow") {
      v.innerHTML = coverFlowHtml(s);
    } else if (s.type === "radio") {
      v.innerHTML = `${wallpaperLayer(0.45)}<div class="panel full" style="--tint:.3">${statusBar("Radio FM")}
        <div style="position:absolute;inset:36px 0 0;display:grid;place-items:center;text-align:center"><div>
        <div class="big-number" style="font-size:84px">${S.fm.toFixed(1)}</div><p style="margin:0;opacity:.7">MHz · gira para sintonizar · centro: ${s.on ? "apagar" : "encender"}</p></div></div></div>`;
    } else if (s.type === "confirm") {
      v.innerHTML = `${wallpaperLayer(0.55)}<div class="panel full" style="--tint:.55">${statusBar(s.title)}
        <div class="confirm">${s.lines.map((l) => `<p>${esc(l)}</p>`).join("")}
        <div class="hold-confirm"><i></i><span>Mantén el centro 2 s para confirmar · ↩ cancela</span></div></div></div>`;
    } else if (s.type === "placeholder") {
      v.innerHTML = `${wallpaperLayer(0.45)}<div class="panel full" style="--tint:.45">${statusBar(s.title)}
        <div style="padding:24px 28px;font-size:17px;line-height:1.5">${esc(s.text)}</div></div>`;
    }
    return v;
  }

  let lastTrackId = null;
  function nowPlayingHtml(s) {
    const t = current();
    if (!t) return `${wallpaperLayer(0.5)}<div class="panel full">${statusBar("Now Playing")}<p style="padding:30px">Nada sonando</p></div>`;
    const hue = t.albumId != null ? LIB.albums[t.albumId].hue : t.hue;
    const art = artUrl(t.albumId);
    const changed = lastTrackId !== t.id;
    lastTrackId = t.id;
    const fade = changed ? " a-fade" : "";
    const p = S.player;
    const pct = (p.pos / t.duration) * 100;
    let face = "";
    if (s.face === 1) {
      const n = Math.floor((p.pos / t.duration) * LIB.lyrics.length);
      face = `<div class="lyrics-full">${LIB.lyrics.map((l, i) => `<div class="${i === n ? "on" : ""}">${esc(l)}</div>`).slice(Math.max(0, n - 1), n + 4).join("")}</div>`;
    } else if (s.face === 2) {
      face = `<div class="np-face"><div class="vu"><div class="scale"></div><div class="needle"></div><div class="label">VU</div></div></div>`;
    }
    return `<div class="np-bg${fade}" style="background:linear-gradient(135deg,hsl(${hue} 35% 24%),hsl(${(hue + 30) % 360} 40% 11%))"></div>
      ${art ? `<div class="np-blur${fade}" style="background-image:url('${art}')"></div>` : ""}
      <div class="layer" style="background:rgba(0,0,0,.18)"></div>
      <div class="np-status"><span>${clockText()}</span><span style="display:flex;gap:7px;align-items:center"><svg class="playglyph" viewBox="0 0 24 24">${p.playing ? P.play : P.pause}</svg><i class="battery"></i></span></div>
      ${s.face === 1 ? face : `<div class="np-art${fade}" style="${art ? `background-image:url('${art}')` : `background:hsl(${hue} 40% 40%)`}"></div>${face}
      <div class="np-text${fade}"><div class="t">${esc(t.title)}</div><div class="a">${esc(t.artist)}</div>
        <div class="m">${esc(t.album)} · ${p.i + 1} de ${p.queue.length}</div></div>`}
      <div class="np-progress"><div class="bar"><i style="width:${pct}%"></i></div><div class="times"><span class="t-pos">${fmt(p.pos)}</span><span class="t-left">-${fmt(t.duration - p.pos)}</span></div></div>
      ${s.actions ? npActionsHtml(s, t) : `<div class="np-controls"><span style="display:flex;gap:8px;align-items:center">${icon("bt")}${S.toggles.bt ? "Auriculares Liquid" : "Altavoz"}</span><span style="display:flex;gap:8px;align-items:center">${S.liked.has(t.id) ? `<svg viewBox="0 0 24 24" width="14" height="14" fill="#ff375f" stroke="none">${P.heart}</svg>` : ""}${S.toggles.shuffle ? icon("shuffle") : ""}${S.repeat ? icon("repeat") : ""}${S.player.speed !== 1 ? S.player.speed + "×" : ""}<span>centro: opciones</span></span></div>`}
      <div class="volume"><svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2">${P.speaker}</svg><div class="bar"><i style="width:${(p.vol / 16) * 100}%"></i></div><span>${p.vol}</span></div>`;
  }
  function npActionsHtml(s, t) {
    const items = [
      ["like", S.liked.has(t.id), "Me gusta"],
      ["shuffle", S.toggles.shuffle, "Aleatorio"],
      ["lyrics", s.face === 1, "Letras"],
      ["repeat", S.repeat > 0, ["Repetir", "Repetir todo", "Repetir una"][S.repeat]],
    ];
    return `<div class="np-actions a-menu">${items.map(([id, on, label], i) => {
      const glyph = id === "like" ? `<svg viewBox="0 0 24 24" fill="${on ? "currentColor" : "none"}" stroke="currentColor" stroke-width="2" stroke-linejoin="round">${P.heart}</svg>` : icon(id === "lyrics" ? "lyrics" : id);
      return `<div class="act${on ? " on" : ""}${i === s.actions.sel ? " sel" : ""}${id === "like" && on ? " liked" : ""}"><div class="round">${glyph}${id === "repeat" && S.repeat === 2 ? '<b class="badge1">1</b>' : ""}</div><span>${label}</span></div>`;
    }).join("")}</div>`;
  }
  function updateNowPlaying() {
    const s = top();
    if (s.type !== "np" || S.sleep || S.off) return;
    const t = current();
    if (!t) return;
    if (lastTrackId !== t.id) { show(null); return; }
    const p = S.player;
    const bar = screenEl.querySelector(".view:not(.leaving) .np-progress .bar i");
    if (bar) bar.style.width = (p.pos / t.duration) * 100 + "%";
    const a = screenEl.querySelector(".view:not(.leaving) .t-pos"), b = screenEl.querySelector(".view:not(.leaving) .t-left");
    if (a) a.textContent = fmt(p.pos);
    if (b) b.textContent = "-" + fmt(t.duration - p.pos);
    if (s.face === 1) show(null);
  }
  function coverFlowHtml(s) {
    let items = "";
    for (let d = -5; d <= 5; d++) {
      const i = s.sel + d;
      if (i < 0 || i >= LIB.albums.length) continue;
      const x = d === 0 ? 0 : (d < 0 ? d * 34 - 70 : d * 34 + 70);
      const tr = d === 0 ? "translateZ(70px)" : `translateX(${x}px) rotateY(${d < 0 ? 58 : -58}deg)`;
      items += `<div class="cf-item" style="transform:${tr};z-index:${20 - Math.abs(d)};background-image:url('${artUrl(i, 200)}');opacity:${s.flipped && d !== 0 ? 0.25 : 1}"></div>`;
    }
    const a = LIB.albums[s.sel];
    let back = "";
    if (s.flipped) {
      const start = Math.max(0, Math.min(s.trackSel - 4, a.tracks.length - 10));
      back = `<div class="cf-back a-menu"><div style="color:var(--cream);font-weight:600;padding-bottom:6px">${esc(a.title)}</div>${a.tracks.slice(start, start + 10).map((t, k) => `<div class="${start + k === s.trackSel ? "sel" : ""}"><span>${t.number}. ${esc(t.title)}</span><span>${fmt(t.duration)}</span></div>`).join("")}</div>`;
    }
    return `<div class="cf">${items}${back}<div class="cf-caption"><b>${esc(a.title)}</b><span>${esc(a.artist)} · ${a.year}</span></div></div>`;
  }

  /* Reemplaza la vista. Las salidas (pop, vuelta de Now Playing) animan la
   * vista vieja por encima; las entradas animan la nueva. Cualquier render
   * posterior cancela la animación en curso: nada bloquea la rueda. */
  function show(anim) {
    const old = screenEl.querySelector(".view:not(.leaving)");
    const v = buildView();
    if (old && (anim === "pop" || anim === "np-out")) {
      old.classList.add("leaving", anim === "pop" ? "a-pop" : "a-np-out");
      old.style.zIndex = 5;
      screenEl.insertBefore(v, old);
      setTimeout(() => old.remove(), 240);
    } else {
      screenEl.querySelectorAll(".view.leaving").forEach((e) => e.remove());
      if (old) old.remove();
      screenEl.insertBefore(v, screenEl.firstChild);
      const cls = { push: "a-push", "np-in": "a-np-in", fade: "a-fade" }[anim];
      if (cls) v.classList.add(cls);
    }
    marquee(v);
    renderOverlays();
  }
  function refresh() { show(null); }
  /* Si la fila seleccionada no cabe, su texto se desplaza despacio tras una
   * pausa, como en el iPod. Con «Menos movimiento» se queda cortada. */
  function marquee(view) {
    const label = view.querySelector(".row.sel .row-label");
    if (!label || S.settings.reduced) return;
    const inner = label.firstElementChild;
    const over = inner.scrollWidth - label.clientWidth;
    if (over > 2) { label.classList.add("scrolling"); inner.style.setProperty("--dx", `-${over + 6}px`); inner.style.setProperty("--dur", `${Math.max(3, over / 18)}s`); }
  }

  // --- Overlays -----------------------------------------------------------------
  function renderOverlays(animate) {
    screenEl.querySelectorAll(".ov").forEach((e) => e.remove());
    const add = (html) => { screenEl.insertAdjacentHTML("beforeend", html); return screenEl.lastElementChild; };
    if (S.cc) {
      const f = S.cc.focus;
      const fr = (id) => (CC_ITEMS[f] === id ? " focus-ring" : "");
      const t = current();
      add(`<div class="ov layer cc-dim${animate ? " a-fade" : ""}" style="z-index:39;background:rgba(0,0,0,.72)"></div>`);
      add(`<div class="ov cc cc-drawer${animate && S.cc.entering ? " a-cc-in" : ""}" style="background:none">
        <div class="cc-status"><span>${new Date().toLocaleDateString("es", { weekday: "long", day: "numeric", month: "long" })}</span><span>70 %</span></div>
        <div class="cc-grid">
          <div class="round${fr("lock")}">${icon("lock")}</div>
          <div class="round${fr("light")}">${icon("light")}</div>
          <div class="round${S.timer ? " on" : ""}${fr("timer")}" style="position:relative">${icon("timer")}${S.timer ? `<b class="badge1">${Math.ceil(S.timer / 60)}</b>` : ""}</div>
          <div class="round${fr("bright")}" style="position:relative">${icon("sun")}<b class="badge1">${S.brightness}</b></div>
        </div>
        <div class="caps">
          <div class="cap${fr("btdev")}">${icon("bt")}<div>Bluetooth<small>${S.toggles.bt ? "Auriculares Liquid" : "Apagado"}</small></div></div>
          <div class="cap${fr("sound")}">${icon("sliders")}<div>Sonido<small>${esc(S.settings.eq)}</small></div></div>
          <div class="cap wide mini${fr("mini")}">${t ? `<div class="art" style="background-image:url('${artUrl(t.albumId, 120) || ""}')"></div><div>${esc(t.title)}<small>${esc(t.artist)}</small></div>` : `${icon("wave")}<div>Nada sonando</div>`}</div>
        </div></div>`);
      S.cc.entering = false;
    }
    if (S.menu) {
      const m = S.menu;
      const h = m.items.length * 36 + 12;
      const y = Math.max(8, Math.min(360 - h - 8, m.y - h / 2));
      add(`<div class="ov menu${animate ? " a-menu" : ""}" style="top:${y}px;transform-origin:50% ${m.y - y}px">${m.items.map((it, i) => `<div class="mi${i === m.sel ? " sel" : ""}">${icon(it.icon)}${esc(it.label)}</div>`).join("")}</div>`);
    }
    if (S.modal && S.modal.type === "sync") {
      add(`<div class="ov modal${animate ? " a-fade" : ""}"><div class="box"><canvas class="qr" width="25" height="25"></canvas><div>
        <b>Sinc web</b><p style="margin:6px 0"><code>liquid-y1.local</code><br><span style="opacity:.7;font-size:13px">o 192.168.1.42</span></p>
        <div style="font-size:12px;opacity:.7">PIN</div><div class="pin">${S.modal.pin}</div>
        <p style="margin:6px 0 0;font-size:12px;opacity:.7">Se apaga sola en 10 min · centro: cerrar</p></div></div></div>`);
      drawQR(screenEl.querySelector(".qr"), S.modal.pin);
    }
    if (S.toggles.light && !S.sleep && !S.off) add(`<div class="ov light-on"><span>Linterna · cualquier botón la apaga</span></div>`);
    if (S.sleep || S.off) {
      add(`<div class="ov sleep on"></div>`);
      if (S.off) add(`<div class="ov hold-bar">Apagado · mantén el centro 2 s para encender</div>`);
    }
    if (pull.n > 0 && !S.cc && top().type === "home") {
      // Asomo del Centro de control: crece con cada muesca, sin abrirse aún.
      add(`<div class="ov cc-peek" style="height:${pull.n * 14 + 8}px"><span>${pull.n < PULL_STEPS - 1 ? "Sigue girando para el Centro de control" : "Una más"}</span></div>`);
    }
    if (holdText) add(`<div class="ov hold-bar">${esc(holdText)}</div>`);
    if (toastText) add(`<div class="ov toast a-fade">${esc(toastText)}</div>`);
    screenEl.classList.toggle("reduced", S.settings.reduced);
    screenEl.classList.toggle("solid", S.settings.solid);
  }
  let toastText = null, toastTimer = null, holdText = null;
  function toast(text) { toastText = text; clearTimeout(toastTimer); toastTimer = setTimeout(() => { toastText = null; renderOverlays(); }, 1600); renderOverlays(); }
  function holdBar(text) { holdText = text; renderOverlays(); }
  let volTimer = null;
  function showVolume() {
    const el = screenEl.querySelector(".view:not(.leaving) .volume");
    if (!el) return;
    el.querySelector(".bar i").style.width = (S.player.vol / 16) * 100 + "%";
    el.querySelector("span").textContent = S.player.vol;
    el.classList.add("on");
    clearTimeout(volTimer);
    volTimer = setTimeout(() => el.classList.remove("on"), 1200);
  }
  let letterTimer = null;
  function showLetter(ch) {
    let el = screenEl.querySelector(".letter");
    if (!el) { screenEl.insertAdjacentHTML("beforeend", '<div class="letter"></div>'); el = screenEl.querySelector(".letter"); }
    el.textContent = ch;
    el.classList.add("on");
    clearTimeout(letterTimer);
    letterTimer = setTimeout(() => el.classList.remove("on"), 600);
  }
  function markHold(on) {
    const lens = screenEl.querySelector(".view:not(.leaving) .lens");
    if (lens) lens.classList.toggle("hold", on);
  }
  function drawQR(canvas, seed) {
    if (!canvas) return;
    const g = canvas.getContext("2d");
    let s = Number(seed);
    const r = () => ((s = (s * 9301 + 49297) % 233280) / 233280);
    g.fillStyle = "#fff"; g.fillRect(0, 0, 25, 25);
    g.fillStyle = "#000";
    for (let y = 0; y < 25; y++) for (let x = 0; x < 25; x++) if (r() > 0.55) g.fillRect(x, y, 1, 1);
    [[0, 0], [18, 0], [0, 18]].forEach(([x, y]) => {
      g.fillStyle = "#000"; g.fillRect(x, y, 7, 7);
      g.fillStyle = "#fff"; g.fillRect(x + 1, y + 1, 5, 5);
      g.fillStyle = "#000"; g.fillRect(x + 2, y + 2, 3, 3);
    });
  }
  function applySettings() {
    screenEl.classList.toggle("reduced", S.settings.reduced);
    screenEl.classList.toggle("solid", S.settings.solid);
    screenEl.classList.toggle("big-text", S.settings.textSize === "Grande");
  }

  // Vúmetro: solo se anima en la cara VU de Now Playing.
  function vuLoop() {
    const needle = screenEl.querySelector(".view:not(.leaving) .vu .needle");
    if (needle && S.player.playing && !S.sleep) {
      const t = performance.now() / 1000;
      const level = 0.55 + 0.25 * Math.sin(t * 7.3) * Math.sin(t * 2.1) + 0.12 * Math.sin(t * 17);
      needle.style.transform = `rotate(${-50 + level * 100}deg)`;
    }
    requestAnimationFrame(vuLoop);
  }

  function setPressed(btn, on) {
    const el = document.querySelector(`[data-btn="${btn}"]`);
    if (el) el.classList.toggle("pressed", on);
  }

  // --- Dispositivos de entrada ----------------------------------------------------
  const KEYMAP = { Enter: "center", Escape: "back", Backspace: "back", ArrowLeft: "prev", ArrowRight: "next", " ": "play" };
  document.addEventListener("keydown", (e) => {
    if (e.key === "ArrowUp" || e.key === "ArrowDown") { e.preventDefault(); ensureAudio(); rotate(e.key === "ArrowDown" ? 1 : -1); return; }
    if (e.key === "+" || e.key === "-") { S.player.vol = Math.max(0, Math.min(16, S.player.vol + (e.key === "+" ? 1 : -1))); showVolume(); return; }
    const btn = KEYMAP[e.key];
    if (!btn) return;
    e.preventDefault();
    if (!e.repeat) press(btn);
  });
  document.addEventListener("keyup", (e) => { const btn = KEYMAP[e.key]; if (btn) { e.preventDefault(); release(btn); } });

  document.querySelectorAll("[data-btn]").forEach((el) => {
    const btn = el.dataset.btn;
    el.addEventListener("pointerdown", (e) => { e.stopPropagation(); el.setPointerCapture(e.pointerId); press(btn); });
    el.addEventListener("pointerup", () => release(btn));
    el.addEventListener("pointercancel", () => release(btn));
  });

  // Anillo: arrastre circular, un paso cada 18°. Sentido horario = bajar.
  let drag = null;
  const angleAt = (e) => { const r = wheelEl.getBoundingClientRect(); return Math.atan2(e.clientY - (r.top + r.height / 2), e.clientX - (r.left + r.width / 2)); };
  wheelEl.addEventListener("pointerdown", (e) => { ensureAudio(); drag = { a: angleAt(e), acc: 0 }; wheelEl.setPointerCapture(e.pointerId); });
  wheelEl.addEventListener("pointermove", (e) => {
    if (!drag) return;
    const a = angleAt(e);
    let d = a - drag.a;
    if (d > Math.PI) d -= Math.PI * 2;
    if (d < -Math.PI) d += Math.PI * 2;
    drag.a = a;
    drag.acc += d;
    const STEP = Math.PI / 10;
    while (Math.abs(drag.acc) >= STEP) { const dir = Math.sign(drag.acc); drag.acc -= dir * STEP; rotate(dir); }
  });
  const endDrag = () => { drag = null; };
  wheelEl.addEventListener("pointerup", endDrag);
  wheelEl.addEventListener("pointercancel", endDrag);
  let wheelAcc = 0;
  wheelEl.addEventListener("wheel", (e) => { e.preventDefault(); ensureAudio(); wheelAcc += e.deltaY; while (Math.abs(wheelAcc) >= 40) { const d = Math.sign(wheelAcc); wheelAcc -= d * 40; rotate(d); } }, { passive: false });
  screenEl.addEventListener("wheel", (e) => { e.preventDefault(); ensureAudio(); wheelAcc += e.deltaY; while (Math.abs(wheelAcc) >= 40) { const d = Math.sign(wheelAcc); wheelAcc -= d * 40; rotate(d); } }, { passive: false });

  // --- Arranque -------------------------------------------------------------------
  // El aparato escala para caber en la ventana; la pantalla sigue siendo 480 × 360.
  const deviceEl = document.querySelector(".device");
  function fit() {
    const scale = Math.min(1, (window.innerHeight - 24) / 790, (window.innerWidth - 24) / 580);
    deviceEl.style.zoom = String(Math.max(0.4, scale));
  }
  window.addEventListener("resize", fit);
  fit();
  S.stack = [homeScreen()];
  measureWallpaper();
  show("fade");
  requestAnimationFrame(vuLoop);
  window.__liquid = S; // para inspección durante el desarrollo
})();
