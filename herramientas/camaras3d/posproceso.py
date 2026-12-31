"""Paso 2 de las cámaras de la vitrina: de los PNG de Blender a los WebP de la app.

    python posproceso.py <carpeta_png> <carpeta_res_drawable> [--hoja <muestra.png>]

Cada foto se recorta a lo que ocupa la cámara (sin contar la sombra suave), se escala para que todas se vean del mismo
tamaño y se coloca centrada y apoyada abajo, con su sombra, en un lienzo de 480 × 360 transparente. Con --hoja hace
además una hoja de muestra sobre gris oscuro (para mirarlas juntas, no va en la app).
"""
import os
import sys

from PIL import Image, ImageDraw

ANCHO, ALTO = 480, 360
# la cámara ocupa como mucho este ancho y este alto del lienzo, y se apoya en esta altura
OCUPA_ANCHO, OCUPA_ALTO, SUELO = 0.86, 0.8, 0.88


def caja_objeto(img):
    """La caja de lo que es cámara: píxeles casi opacos (la sombra del suelo es más transparente)."""
    a = img.getchannel("A").point(lambda v: 255 if v > 235 else 0)
    return a.getbbox()


def colocar(img):
    x0, y0, x1, y1 = caja_objeto(img)
    w, h = x1 - x0, y1 - y0
    k = min(ANCHO * OCUPA_ANCHO / w, ALTO * OCUPA_ALTO / h)
    grande = img.resize((round(img.width * k), round(img.height * k)), Image.LANCZOS)
    lienzo = Image.new("RGBA", (ANCHO, ALTO), (0, 0, 0, 0))
    # el centro de la cámara al centro del lienzo; su base a la altura del suelo
    dx = round(ANCHO / 2 - (x0 + w / 2) * k)
    dy = round(ALTO * SUELO - y1 * k)
    lienzo.alpha_composite(grande, (dx, dy)) if dx >= 0 and dy >= 0 else lienzo.paste(grande, (dx, dy), grande)
    return lienzo


def main():
    args = sys.argv[1:]
    hoja = None
    if "--hoja" in args:
        i = args.index("--hoja")
        hoja = args[i + 1]
        del args[i:i + 2]
    ent, sal = args[0], args[1]
    os.makedirs(sal, exist_ok=True)
    hechas = []
    for nombre in sorted(os.listdir(ent)):
        if not nombre.endswith(".png"):
            continue
        ident = nombre[:-4]
        img = Image.open(os.path.join(ent, nombre)).convert("RGBA")
        lista = colocar(img)
        destino = os.path.join(sal, f"camara_{ident}.webp")
        lista.save(destino, "WEBP", quality=90, method=6)
        hechas.append((ident, lista))
        print(f"{ident}: {os.path.getsize(destino) // 1024} KB")
    if hoja and hechas:
        cols = 4
        celda_w, celda_h = 240, 210
        filas = (len(hechas) + cols - 1) // cols
        h = Image.new("RGBA", (cols * celda_w, filas * celda_h), (28, 28, 31, 255))
        d = ImageDraw.Draw(h)
        for k, (ident, img) in enumerate(hechas):
            cx, cy = (k % cols) * celda_w, (k // cols) * celda_h
            # la balda: una banda gris con su borde claro
            d.rectangle([cx, cy + 150, cx + celda_w, cy + 176], fill=(58, 58, 63, 255))
            d.line([cx, cy + 150, cx + celda_w, cy + 150], fill=(96, 96, 102, 255))
            pequena = img.resize((celda_w, celda_w * ALTO // ANCHO), Image.LANCZOS)
            h.alpha_composite(pequena, (cx, cy + 150 - round(celda_w * ALTO / ANCHO * SUELO)))
            d.text((cx + celda_w // 2, cy + 190), ident, fill=(225, 225, 230, 255), anchor="mm")
        h.convert("RGB").save(hoja)
        print("hoja:", hoja)


if __name__ == "__main__":
    main()
