package com.nocheconfy.iridia.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.annotation.RequiresApi
import androidx.compose.runtime.compositionLocalOf
import com.nocheconfy.iridia.logica.Ajustes
import com.nocheconfy.iridia.logica.Ayudas
import com.nocheconfy.iridia.logica.Efectos
import com.nocheconfy.iridia.logica.Lut3D
import com.nocheconfy.iridia.logica.Pelicula
import com.nocheconfy.iridia.logica.enTira

/**
 * Lo que la imagen de la cámara tiene que enseñar en directo: el look entero (con sus efectos) y las ayudas de Pro.
 * Lo pone el visor; la cámara de verdad lo pinta con la GPU (Android 13 o más) y, si no puede, con la matriz de color.
 */
data class Vivo(
    val pelicula: Pelicula = Pelicula.NATURAL,
    val extra: Ajustes = Ajustes(),
    val efectos: Efectos = Efectos(),
    val ayudas: Ayudas = Ayudas(),
) {
    /** Si hay algo que se mueve solo (grano, ruido, la cinta, las cebras): entonces se repinta a menudo. */
    val animado get() = efectos.grano > 0f || efectos.ccd > 0f || efectos.cinta > 0f || ayudas.cebras
}

val LocalVivo = compositionLocalOf { Vivo() }

/**
 * El look en directo con un sombreador de la GPU (AGSL): la tabla de color 3D de verdad (no la aproximación de la matriz),
 * el grano y el ruido que se mueven, la viñeta, el color corrido, los píxeles gordos, las líneas de vídeo, el brillo de
 * las luces y, en Pro, las cebras, el enfoque resaltado y el color falso. Si algo falla al crearlo, no se usa.
 */
@RequiresApi(33)
class LookVivo {
    private val sombreador = RuntimeShader(CODIGO)
    private var tablaDe: Pair<String, Ajustes>? = null

    /** Prepara los uniformes para [v] en una vista de [ancho]×[alto]; la tabla de color solo se rehace si cambia el look. */
    fun preparar(v: Vivo, ancho: Int, alto: Int) {
        val clave = v.pelicula.id to v.extra
        if (tablaDe != clave) {
            val lut = Lut3D.desde(v.pelicula.ajustes + v.extra, N)
            val bmp = Bitmap.createBitmap(lut.enTira(), N * N, N, Bitmap.Config.ARGB_8888)
            val s = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR }
            sombreador.setInputShader("tabla", s)
            tablaDe = clave
        }
        val e = v.efectos
        fun f(nombre: String, valor: Float) = runCatching { sombreador.setFloatUniform(nombre, valor) }
        runCatching { sombreador.setFloatUniform("tam", ancho.toFloat().coerceAtLeast(1f), alto.toFloat().coerceAtLeast(1f)) }
        f("n", N.toFloat())
        f("grano", e.grano); f("tamGrano", e.tamanoGrano); f("granoColor", e.granoColor)
        f("vineta", e.vineta); f("aberracion", e.aberracion); f("ccd", e.ccd)
        f("pixelado", e.pixelado); f("entrelazado", e.entrelazado); f("cinta", e.cinta)
        f("halo", (e.halacion + e.bruma * 0.7f + e.resplandor).coerceIn(0f, 1f))
        f("cebras", if (v.ayudas.cebras) 1f else 0f); f("umbral", v.ayudas.umbralCebras)
        f("picos", if (v.ayudas.picos) 1f else 0f); f("falso", if (v.ayudas.falso) 1f else 0f)
    }

    /** El efecto para la vista, en el momento [segundos] (el grano y la cinta cambian con él). */
    fun efecto(segundos: Float): RenderEffect {
        runCatching { sombreador.setFloatUniform("tiempo", segundos % 1000f) }
        return RenderEffect.createRuntimeShaderEffect(sombreador, "imagen")
    }

    companion object {
        /** Lado de la tabla de color en la GPU (17³ basta: entre medias se interpola). */
        const val N = 17

        // AGSL (el lenguaje de sombreadores de Android, como GLSL). Todo en float; half solo al devolver.
        const val CODIGO = """
uniform shader imagen;
uniform shader tabla;
uniform float2 tam;
uniform float n;
uniform float tiempo;
uniform float grano;
uniform float tamGrano;
uniform float granoColor;
uniform float vineta;
uniform float aberracion;
uniform float ccd;
uniform float pixelado;
uniform float entrelazado;
uniform float cinta;
uniform float halo;
uniform float cebras;
uniform float umbral;
uniform float picos;
uniform float falso;

float azar(float2 p) {
    return fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453);
}

float luz(float3 c) {
    return dot(c, float3(0.2126, 0.7152, 0.0722));
}

float3 leer(float2 p) {
    return float3(imagen.eval(p).rgb);
}

float3 mirarTabla(float3 c) {
    float3 v = clamp(c, 0.0, 1.0) * (n - 1.0);
    float b0 = floor(v.b);
    float b1 = min(b0 + 1.0, n - 1.0);
    float fb = v.b - b0;
    float3 a = float3(tabla.eval(float2(v.r + b0 * n + 0.5, v.g + 0.5)).rgb);
    float3 b = float3(tabla.eval(float2(v.r + b1 * n + 0.5, v.g + 0.5)).rgb);
    return mix(a, b, fb);
}

float3 colorFalso(float l) {
    if (l < 0.02) return float3(0.43, 0.16, 0.63);
    if (l < 0.10) return float3(0.16, 0.35, 0.82);
    if (l > 0.99) return float3(0.90, 0.16, 0.16);
    if (l > 0.94) return float3(0.96, 0.86, 0.24);
    if (l > 0.38 && l < 0.45) return float3(0.27, 0.75, 0.35);
    if (l > 0.56 && l < 0.64) return float3(0.94, 0.59, 0.67);
    return float3(l, l, l);
}

half4 main(float2 p) {
    float lado = max(tam.x, tam.y);
    float2 q = p;
    // los píxeles gordos de los móviles de antes
    if (pixelado > 0.0) {
        float celda = lado / mix(1200.0, 160.0, pixelado);
        q = (floor(p / celda) + 0.5) * celda;
    }
    // la cinta: cada línea tiembla un poco de lado
    if (cinta > 0.0) {
        float linea = floor(q.y / 3.0);
        q.x += (azar(float2(linea, floor(tiempo * 24.0))) - 0.5) * 2.0 * cinta * (lado / 900.0);
    }
    float3 c = leer(q);
    float3 original = c;
    // el color corrido de los bordes (aberración)
    if (aberracion > 0.0) {
        float2 d = (q - tam * 0.5) / lado;
        float k = aberracion * 0.012 * lado;
        c.r = leer(q + d * k).r;
        c.b = leer(q - d * k).b;
    }
    // la cinta: el color llega tarde (se corre a la derecha)
    if (cinta > 0.0) {
        float3 izq = leer(q - float2(lado * 0.008 * cinta, 0.0));
        float y = luz(c);
        c = float3(y) + mix(c - float3(y), izq - float3(luz(izq)), 0.75 * cinta);
    }
    // el brillo de las luces (halación, bruma, resplandor): ocho muestras alrededor, en «trama»
    if (halo > 0.0) {
        float3 s = float3(0.0);
        float r = lado * 0.014;
        for (int i = 0; i < 8; i++) {
            float a = float(i) * 0.785398;
            s += leer(q + float2(cos(a), sin(a)) * r);
        }
        s = s / 8.0;
        float3 brillo = max(s - float3(0.5), float3(0.0)) * 2.0;
        c = float3(1.0) - (float3(1.0) - c) * (float3(1.0) - brillo * halo * 0.8);
    }
    // el look: la tabla de color 3D
    c = mirarTabla(c);
    float2 uv = p / tam;
    // viñeta
    if (vineta > 0.0) {
        float2 d = (uv - 0.5) * float2(tam.x / lado, tam.y / lado) * 2.0;
        c *= 1.0 - vineta * 0.75 * smoothstep(0.25, 1.35, dot(d, d));
    }
    // ruido del sensor: más en las sombras, con un poco de color
    if (ccd > 0.0) {
        float2 g = floor(p / max(1.0, lado / 700.0));
        float ruido = azar(g + float2(fract(tiempo * 7.3) * 91.0, 13.0)) - 0.5;
        float verde = azar(g + float2(37.0, fract(tiempo * 5.1) * 57.0)) - 0.5;
        float sombra = 1.0 - smoothstep(0.0, 0.6, luz(c));
        c += float3(ruido * 0.7, ruido + verde * 0.6, ruido * 0.8) * ccd * 0.11 * (0.35 + sombra);
    }
    // grano de película
    if (grano > 0.0) {
        float2 g = floor(p / max(1.0, tamGrano * lado / 1400.0));
        float t = fract(tiempo * 24.0) * 173.0;
        float m = azar(g + float2(t, 0.0)) - 0.5;
        float3 col = float3(azar(g + float2(0.0, t)), azar(g + float2(t, 11.0)), azar(g + float2(7.0, t))) - float3(0.5);
        float l = luz(c);
        float medio = 0.45 + 0.55 * (1.0 - abs(l - 0.5) * 2.0);
        c += (float3(m) * (1.0 - granoColor) + col * granoColor) * grano * 0.16 * medio;
    }
    // vídeo entrelazado: una línea sí y otra no, un poco más oscura
    if (entrelazado > 0.0) {
        float linea = floor(p.y / max(1.0, tam.y / 480.0));
        if (mod(linea, 2.0) > 0.5) c *= 1.0 - 0.18 * entrelazado;
    }
    // la cinta: líneas de tele y la franja de ruido de abajo
    if (cinta > 0.0) {
        if (mod(floor(p.y / max(1.0, tam.y / 320.0)), 3.0) < 1.0) c *= 1.0 - 0.12 * cinta;
        float y = uv.y;
        if (y > 0.90 && y < 0.96) {
            float r = azar(float2(floor(p.x / 3.0), floor(p.y / 2.0) + floor(tiempo * 24.0)));
            c = mix(c, float3(r), 0.35 * cinta);
        }
        c = c * 0.94 + float3(0.04);
    }
    c = clamp(c, 0.0, 1.0);
    // ---- las ayudas de Pro (miden la imagen tal cual llega de la cámara)
    float l0 = luz(original);
    if (falso > 0.5) c = colorFalso(l0);
    if (picos > 0.5) {
        float d = max(1.0, lado / 900.0);
        float gx = luz(leer(p + float2(d, 0.0))) - luz(leer(p - float2(d, 0.0)));
        float gy = luz(leer(p + float2(0.0, d))) - luz(leer(p - float2(0.0, d)));
        float borde = sqrt(gx * gx + gy * gy);
        c = mix(c, float3(0.77, 0.65, 1.0), clamp((borde - 0.16) * 7.0, 0.0, 1.0));
    }
    if (cebras > 0.5 && l0 >= umbral) {
        float raya = mod(floor((p.x + p.y + tiempo * 60.0) / max(4.0, lado / 160.0)), 2.0);
        c = mix(c, float3(raya), 0.75);
    }
    return half4(c.r, c.g, c.b, 1.0);
}
"""
    }
}
