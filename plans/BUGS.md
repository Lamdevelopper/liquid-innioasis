# Bugs abiertos

## 001 · Calculadora deja sin camino de vuelta a Solar (23-11-2026)

- **Pasos:** desde Solar abrir Calculadora → el Y1 cae en el firmware original → no hay forma de volver a Solar directamente.
- **Rodeo actual:** original → Rockbox → original → Solar.
- **Esperado:** al salir de Calculadora se vuelve a Solar (o el original ofrece volver a Solar a la primera).
- **Pistas a revisar:** cómo se lanza Calculadora (intent / `Atajo.java` / `Inicio.java`) y si cambia el launcher por defecto o el estado que lee el selector Launcher; qué hace el paso por Rockbox que «desbloquea» la vuelta. Solo se confirma en el Y1 (selector Launcher, ver `CLAUDE.md`).
