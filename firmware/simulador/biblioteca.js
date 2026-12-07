/* Biblioteca de demostración: artistas y discos inventados, carátulas generadas. */
(function () {
  "use strict";

  function rng(seed) {
    let s = seed >>> 0;
    return function () {
      s = (s + 0x6d2b79f5) >>> 0;
      let t = s;
      t = Math.imul(t ^ (t >>> 15), t | 1);
      t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
      return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
    };
  }

  const ALBUMS = [
    ["Aurora Vela", "Mareas lentas", 2021, 205],
    ["Bruma", "Ciudad de vidrio", 2019, 190],
    ["Calma Norte", "Faros", 2023, 175],
    ["Delta Sur", "Kilómetro cero", 2018, 20],
    ["Eco Lumen", "Señales", 2022, 260],
    ["Fiona Grey", "Late light", 2020, 330],
    ["Golden Hour Club", "Summer static", 2017, 35],
    ["Helios", "Órbita baja", 2024, 45],
    ["Isla Roja", "Coral", 2016, 5],
    ["Jardín Polar", "Invierno claro", 2021, 195],
    ["Kairo", "Tiempo exacto", 2019, 280],
    ["Luna Ámbar", "Noches de radio", 2015, 30],
    ["Marea Alta", "Oleaje", 2022, 210],
    ["Nube Nueve", "Altitud", 2023, 230],
    ["Oro Viejo", "Vinilo", 2014, 40],
    ["Prisma", "Refracción", 2025, 250],
    ["Quietud", "Habitaciones", 2020, 160],
    ["Rumbo", "Mapas", 2018, 120],
    ["Sol de Medianoche", "Horizonte", 2021, 15],
    ["Tierra Firme", "Raíces", 2016, 90],
    ["Vidrio Azul", "Líquido", 2025, 200],
  ];

  const WORDS_A = ["Luz", "Mar", "Calle", "Faro", "Norte", "Cielo", "Ruta", "Agua", "Viento", "Eco",
    "Noche", "Sal", "Hilo", "Bruma", "Polvo", "Estrella", "Río", "Puerto", "Arena", "Isla"];
  const WORDS_B = ["de enero", "lento", "lejano", "en calma", "sin prisa", "de cristal", "abierto",
    "del sur", "que vuelve", "de neón", "en espiral", "interior", "y madera", "a medias", "cero"];

  const LYRIC_LINES = [
    "Camino despacio por la orilla", "la luz se queda en el cristal", "cuento las olas sin mirar",
    "y la ciudad apaga el ruido", "vuelvo al principio de la canción", "todo cabe en un segundo",
    "la radio suena en otra parte", "y el mar repite lo que digo", "nos quedamos un poco más",
    "hasta que el día cambie de color",
  ];

  function title(r) {
    const a = WORDS_A[Math.floor(r() * WORDS_A.length)];
    if (r() < 0.35) return a;
    return a + " " + WORDS_B[Math.floor(r() * WORDS_B.length)];
  }

  function hsl(h, s, l) { return `hsl(${h} ${s}% ${l}%)`; }

  /* Carátula abstracta: degradado, círculos y una franja, determinista. */
  function drawCover(album, size) {
    const r = rng(album.seed);
    const c = document.createElement("canvas");
    c.width = c.height = size;
    const g = c.getContext("2d");
    const h = album.hue;
    const grad = g.createLinearGradient(0, 0, size, size);
    grad.addColorStop(0, hsl(h, 55, 58));
    grad.addColorStop(1, hsl((h + 40) % 360, 60, 26));
    g.fillStyle = grad;
    g.fillRect(0, 0, size, size);
    for (let i = 0; i < 3; i++) {
      g.beginPath();
      g.fillStyle = hsl((h + 180 * r()) % 360, 70, 50 + 25 * r());
      g.globalAlpha = 0.35 + 0.35 * r();
      g.arc(size * r(), size * r(), size * (0.15 + 0.35 * r()), 0, Math.PI * 2);
      g.fill();
    }
    g.globalAlpha = 0.85;
    g.fillStyle = "rgba(255,255,255,0.9)";
    g.fillRect(size * 0.08, size * 0.78, size * 0.84, Math.max(2, size * 0.012));
    g.globalAlpha = 1;
    g.font = `600 ${Math.round(size * 0.075)}px Inter, sans-serif`;
    g.fillText(album.title.toUpperCase(), size * 0.08, size * 0.9);
    return c.toDataURL("image/png");
  }

  function averageColor(album) {
    return { h: album.hue, s: 45, l: 26 };
  }

  const albums = ALBUMS.map(([artist, name, year, hue], i) => {
    const r = rng(1000 + i * 77);
    const count = 6 + Math.floor(r() * 5);
    const album = { id: i, artist, title: name, year, hue, seed: 4242 + i * 31, tracks: [] };
    for (let n = 0; n < count; n++) {
      album.tracks.push({
        id: `${i}-${n}`,
        title: title(r),
        artist,
        album: name,
        albumId: i,
        number: n + 1,
        duration: 160 + Math.floor(r() * 170),
      });
    }
    return album;
  });

  const coverCache = new Map();
  function cover(albumId, size = 300) {
    const key = albumId + ":" + size;
    if (!coverCache.has(key)) coverCache.set(key, drawCover(albums[albumId], size));
    return coverCache.get(key);
  }

  const podcasts = [
    { title: "Ondas cortas", host: "Radio Faro", episodes: ["Ep. 41 · Señales", "Ep. 40 · Mapas", "Ep. 39 · Faros"], hue: 210 },
    { title: "Libros en voz alta", host: "Biblioteca", episodes: ["Cap. 7 · El puerto", "Cap. 6 · La isla"], hue: 30 },
    { title: "Diseño lento", host: "Estudio Bruma", episodes: ["Ep. 12 · Vidrio", "Ep. 11 · Tipos"], hue: 280 },
  ];

  window.LIB = {
    albums,
    tracks: albums.flatMap((a) => a.tracks),
    artists: [...new Set(albums.map((a) => a.artist))].sort((a, b) => a.localeCompare(b, "es")),
    podcasts,
    lyrics: LYRIC_LINES,
    cover,
    averageColor,
  };
})();
