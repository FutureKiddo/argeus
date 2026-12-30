"""Los sonidos de Argeus, hechos desde cero (nada de bancos de sonidos): «cristal y prisma».

Uso: python -I herramientas/sonidos.py            -> escribe app/src/main/res/raw/i_*.wav
     python -I herramientas/sonidos.py --muestra  -> además, herramientas/muestra_sonidos.wav con todos seguidos

Cada sonido es corto, suave y sin chasquidos (ataque y salida con rampa). 44,1 kHz, mono, 16 bits.
"""
import math
import pathlib
import random
import struct
import sys
import wave

TASA = 44100
RAIZ = pathlib.Path(__file__).resolve().parent.parent
SALIDA = RAIZ / "app" / "src" / "main" / "res" / "raw"
azar = random.Random(7)


def vacio(segundos: float) -> list[float]:
    return [0.0] * int(TASA * segundos)


def mezclar(base: list[float], otro: list[float], desde: float = 0.0, volumen: float = 1.0) -> list[float]:
    i0 = int(TASA * desde)
    if len(base) < i0 + len(otro):
        base = base + [0.0] * (i0 + len(otro) - len(base))
    for i, v in enumerate(otro):
        base[i0 + i] += v * volumen
    return base


def campana(f: float, dur: float, caida: float, parciales=((1.0, 1.0), (2.76, 0.28), (5.40, 0.08)),
            ataque: float = 0.004, desde_f: float | None = None, glide: float = 0.0) -> list[float]:
    """Una nota de cristal: senos con caída exponencial (los parciales altos caen antes)."""
    n = int(TASA * dur)
    out = []
    fases = [0.0] * len(parciales)
    for i in range(n):
        t = i / TASA
        fi = f if desde_f is None or glide <= 0 else f + (desde_f - f) * math.exp(-t / glide)
        env = min(1.0, t / ataque) * math.exp(-t / caida)
        v = 0.0
        for k, (mult, amp) in enumerate(parciales):
            fases[k] += 2 * math.pi * fi * mult / TASA
            v += amp * math.sin(fases[k]) * math.exp(-t * (mult - 1) * 2.2)
        out.append(v * env)
    return out


def ruido(dur: float, desde_corte: float, hasta_corte: float, forma=lambda x: math.sin(math.pi * x)) -> list[float]:
    """Soplo: ruido por un paso bajo que se abre o se cierra (un «fiu»)."""
    n = int(TASA * dur)
    out, y = [], 0.0
    for i in range(n):
        x = i / max(1, n - 1)
        corte = desde_corte * (hasta_corte / desde_corte) ** x
        a = 1 - math.exp(-2 * math.pi * corte / TASA)
        y += a * ((azar.random() * 2 - 1) - y)
        out.append(y * forma(x))
    return out


def rampa_final(s: list[float], ms: float = 12) -> list[float]:
    n = int(TASA * ms / 1000)
    for i in range(min(n, len(s))):
        s[-1 - i] *= i / n
    return s


def normalizar(s: list[float], pico: float) -> list[float]:
    m = max(1e-9, max(abs(v) for v in s))
    return [v / m * pico for v in s]


def guardar(nombre: str, s: list[float], pico: float) -> None:
    s = normalizar(rampa_final(s), pico)
    SALIDA.mkdir(parents=True, exist_ok=True)
    with wave.open(str(SALIDA / f"{nombre}.wav"), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(TASA)
        w.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, v)) * 32767)) for v in s))
    TODOS.append((nombre, s))
    print(f"{nombre:14} {len(s) / TASA * 1000:5.0f} ms")


TODOS: list[tuple[str, list[float]]] = []


def clic(dur: float, corte: float, pico_t: float = 0.0015) -> list[float]:
    """Un clic mecánico suave: ruido muy corto con caída rápida, filtrado (la cortinilla del obturador)."""
    n = int(TASA * dur)
    out, y = [], 0.0
    a = 1 - math.exp(-2 * math.pi * corte / TASA)
    for i in range(n):
        t = i / TASA
        y += a * ((azar.random() * 2 - 1) - y)
        out.append(y * min(1.0, t / 0.0004) * math.exp(-t / pico_t))
    return out


# toque: un tic de cristal, más alto que el de Kosmia (botones, pastillas)
guardar("i_toque", mezclar(campana(2200, 0.05, 0.010, ((1.0, 1.0), (2.1, 0.2))), ruido(0.004, 6000, 9000), 0, 0.25), 0.3)

# obturador: dos cortinillas (abre y cierra) y un destello de prisma que se queda un momento
obt = mezclar(clic(0.03, 2600, 0.004), clic(0.03, 3400, 0.003), 0.055, 0.8)
obt = mezclar(obt, campana(2637, 0.32, 0.09, ((1.0, 1.0), (1.5, 0.35), (2.0, 0.15))), 0.06, 0.18)
obt = mezclar(obt, ruido(0.12, 3000, 9000, lambda x: (1 - x) ** 2), 0.05, 0.08)
guardar("i_obturador", obt, 0.7)

# ráfaga: solo la cortinilla, cortita (diez seguidas no cansan)
guardar("i_rafaga", mezclar(clic(0.022, 3000, 0.003), clic(0.02, 3600, 0.0025), 0.03, 0.7), 0.5)

# cuenta atrás: un tic de madera y cristal por segundo
guardar("i_cuenta", campana(1567.98, 0.12, 0.03, ((1.0, 1.0), (2.0, 0.25), (3.0, 0.1))), 0.45)

# encaja: cuando la postura coincide con la guía, una quinta que sube (la, mi)
enc = mezclar(campana(880, 0.5, 0.16), campana(1318.5, 0.7, 0.24), 0.09, 0.9)
guardar("i_encaja", enc, 0.55)

# look: un soplo de prisma que sube y un brillo muy bajito (al cambiar de película)
look = mezclar(ruido(0.18, 900, 6000, lambda x: math.sin(math.pi * x) ** 2), campana(1760, 0.22, 0.07, ((1.0, 1.0), (2.76, 0.15))), 0.08, 0.05)
guardar("i_look", look, 0.24)

# guardar (me quedo con la foto): la gota que sube y brilla
gota = campana(988, 0.2, 0.06, ((1.0, 1.0), (2.4, 0.18)), desde_f=740, glide=0.02)
guardar("i_guardar", mezclar(gota, campana(1479.98, 0.4, 0.15), 0.04, 0.3), 0.58)

# pasar (a la papelera): soplo que baja, sin nota (no es un error)
guardar("i_pasar", ruido(0.22, 2600, 300, lambda x: math.sin(math.pi * min(1, x * 1.6)) * (1 - x)), 0.3)

# revelar (guardada en la galería): arpegio de La mayor con cola y un poco de aire
rev = vacio(1.6)
for k, f in enumerate((880.0, 1108.73, 1318.5, 1760.0)):
    rev = mezclar(rev, campana(f, 1.3, 0.5), 0.07 * k, 0.85)
rev = mezclar(rev, ruido(0.8, 5000, 9000, lambda x: (1 - x) ** 3 * min(1, x * 20)), 0.25, 0.05)
guardar("i_revelar", rev, 0.66)

# abrir / cerrar una hoja: un soplo que se abre o se cierra
guardar("i_abrir", mezclar(ruido(0.24, 420, 2800), campana(587.33, 0.24, 0.09), 0.02, 0.06), 0.26)
guardar("i_cerrar", ruido(0.2, 2600, 440), 0.2)

# enfoque fijado: dos tics de cristal muy seguidos
guardar("i_enfoque", mezclar(campana(2793, 0.05, 0.01, ((1.0, 1.0),)), campana(3136, 0.07, 0.012, ((1.0, 1.0),)), 0.06, 0.9), 0.32)

# error: dos notas graves suaves que bajan
error = mezclar(campana(349.23, 0.22, 0.08, ((1.0, 1.0), (2.0, 0.3))), campana(277.18, 0.32, 0.11, ((1.0, 1.0), (2.0, 0.3))), 0.12)
guardar("i_error", error, 0.5)

# tic: cada paso de la rueda de los mandos (ISO, velocidad…)
guardar("i_tic", campana(2600, 0.022, 0.004, ((1.0, 1.0),)), 0.18)

if "--muestra" in sys.argv:
    muestra: list[float] = []
    for _, s in TODOS:
        muestra = muestra + s + vacio(0.35)
    with wave.open(str(RAIZ / "herramientas" / "muestra_sonidos.wav"), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(TASA)
        w.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, v)) * 32767)) for v in muestra))
    print("muestra:", RAIZ / "herramientas" / "muestra_sonidos.wav")
