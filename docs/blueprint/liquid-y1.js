BLUEPRINT.scene('liquid-y1', {
  title: 'Cómo funciona Liquid Y1',
  fig: 1,
  size: [800, 400],
  parts: [
    { id: 'android', kind: 'box', at: [90, 200], size: [104, 60], label: 'ANDROID 4.2', n: 1, lead: 'nw', name: 'Android 4.2', note: 'el sistema del Y1; al encender busca la pantalla de inicio' },
    { id: 'stock', kind: 'box', at: [240, 330], size: [124, 56], hatch: true, label: 'BETTER-Y\nROCKBOX', labelAt: 'w', n: 2, lead: 'sw', name: 'Better-Y y Rockbox', note: 'el software de base; sigue instalado y es la vía de rescate' },
    { id: 'inicio', kind: 'switch', at: [240, 200], outs: [0, 90], to: 0, label: 'INICIO', labelAt: 'n', n: 3, lead: 'nw', name: 'Inicio', note: 'la pantalla de inicio fijada; no dibuja nada, solo reparte' },
    { id: 'liquid', kind: 'screen', at: [420, 200], size: [120, 86], label: 'HOME', n: 4, lead: 'ne', name: 'LiquidActivity', note: 'la app que dibuja cada pantalla a mano, a 480 × 360' },
    { id: 'wheel', kind: 'wheel', at: [240, 70], size: [44, 44], label: 'RUEDA', labelAt: 'w' },
    { id: 'keys', kind: 'sieve', at: [420, 70], label: 'KEYROUTER', labelAt: 'e', n: 5, lead: 'ne', name: 'KeyRouter', note: 'traduce cada botón por su código físico, sin importar el mapa de teclas' },
    { id: 'motor', kind: 'press', at: [600, 200], size: [58, 82], label: 'MOTOR', n: 6, lead: 'ne', name: 'Motor Liquid', note: 'decodifica y ecualiza en 64 bits; perfiles por canción' },
    { id: 'phones', kind: 'box', at: [730, 200], size: [80, 48], label: 'SALIDA' },
    { id: 'atajo', kind: 'clock', at: [420, 330], label: 'ATAJO', labelAt: 'e', n: 7, lead: 'ne', name: 'Atajo', note: 'el guardián: mira qué hay delante y devuelve a Liquid' }
  ],
  lines: [
    { id: 'boot', from: 'android.e', to: 'inicio.w' },
    { id: 'toLiquid', from: 'inicio.e', to: 'liquid.w', arrow: true },
    { id: 'toStock', from: 'inicio.s', to: 'stock.n', arrow: true },
    { id: 'keysIn', from: 'wheel.e', to: 'keys.w' },
    { id: 'keysOut', from: 'keys.s', to: 'liquid.n', arrow: true },
    { id: 'audio', from: 'liquid.e', to: 'motor.w', kind: 'belt' },
    { id: 'out', from: 'motor.e', to: 'phones.w', kind: 'pipe' },
    { id: 'watch', from: 'stock.e', to: 'atajo.w', kind: 'wire' },
    { id: 'back', from: 'atajo.n', to: 'liquid.s', kind: 'wire', arrow: true }
  ],
  steps: [
    {
      say: 'Enciendes el Y1 y Android 4.2 (1) busca qué app es la pantalla de inicio.',
      draw: ['android'],
      glow: ['android']
    },
    {
      say: 'Pero hay dos: la de Better-Y (2) y la de Liquid. Android preguntaría cada vez.',
      draw: ['stock'],
      ring: ['stock']
    },
    {
      say: 'Así que Inicio (3), instalado en el sistema con prioridad 1, gana sin preguntar.',
      draw: ['boot', 'inicio', 'toStock'],
      run: [{ on: 'boot', item: 'chip', text: 'HOME', dur: 0.9, arrive: { glow: ['inicio'] } }]
    },
    {
      say: 'Inicio no dibuja nada: abre Liquid (4), que pinta cada pantalla a mano.',
      draw: ['toLiquid', 'liquid'],
      run: [{ on: 'toLiquid', item: 'ball', dur: 0.8, arrive: { ok: ['liquid'] } }],
      note: { at: 'liquid.s', text: '480 × 360', dy: 18, anchor: 'middle' }
    },
    {
      say: 'Pero cada launcher carga otro mapa de teclas: la rueda llegaría como otra tecla.',
      view: ['wheel', 'liquid'],
      draw: ['wheel'],
      spin: ['wheel'],
      run: [{ from: 'wheel.e', to: 'liquid.n', item: 'chip', text: 'PLAY?', dur: 1.1, arrive: { fail: ['liquid'] } }]
    },
    {
      say: 'Así que KeyRouter (5) lee el código físico de cada botón y lo traduce.',
      draw: ['keysIn', 'keys', 'keysOut'],
      spin: ['wheel'],
      run: [
        { on: 'keysIn', item: 'chip', text: 'SCAN 103', dur: 0.9, arrive: { glow: ['keys'] } },
        { on: 'keysOut', item: 'chip', text: 'RUEDA ↑', dur: 0.8, arrive: { ok: ['liquid'] } }
      ]
    },
    {
      say: 'Con el centro eliges una canción y el motor (6) la procesa hasta los auriculares.',
      view: 'all',
      draw: ['audio', 'motor', 'out', 'phones'],
      set: { liquid: { text: 'NOW PLAYING' } },
      run: [
        { on: 'audio', item: 'packet', count: 3, gap: 0.3, dur: 0.9 },
        { on: 'out', item: 'packet', count: 3, gap: 0.3, dur: 0.8, arrive: { set: { motor: { down: 1 } } } }
      ],
      note: { at: 'motor.n', text: '64 BITS', dy: -12, anchor: 'middle' }
    },
    {
      say: 'Pero si abres la radio de serie, ↩ te deja en Better-Y (2) sin vuelta.',
      view: ['inicio', 'atajo'],
      set: { inicio: { to: 1 }, motor: { down: 0 } },
      run: [{ on: 'toStock', item: 'chip', text: '↩', dur: 0.9, arrive: { fail: ['stock'] } }]
    },
    {
      say: 'Así que Atajo (7) mira cada medio segundo qué hay delante y vuelve a Liquid (4).',
      draw: ['watch', 'atajo', 'back'],
      spin: ['atajo'],
      run: [
        { on: 'watch', item: 'ball', dur: 0.8 },
        { on: 'back', item: 'chip', text: 'LIQUID', dur: 0.8, arrive: { ok: ['liquid'], set: { inicio: { to: 0 } } } }
      ],
      note: { at: 'atajo.s', text: 'CADA 500 MS', dy: 18, anchor: 'middle' }
    },
    {
      say: 'Y ↩ mantenido 5 s va a Better-Y o Rockbox (2); otros 5 s, de vuelta a Liquid.',
      view: 'all',
      set: { inicio: { to: 1 } },
      run: [
        { on: 'toStock', item: 'chip', text: '↩ 5 S', dur: 0.9, arrive: { glow: ['stock'] } },
        { on: 'watch', item: 'chip', text: '↩ 5 S', dur: 0.8 },
        { on: 'back', item: 'ball', dur: 0.8, arrive: { ok: ['liquid'], set: { inicio: { to: 0 } } } }
      ],
      note: { at: [640, 330], text: 'BETTER-Y DEBAJO · LIQUID ENCIMA', anchor: 'middle' }
    }
  ]
});
