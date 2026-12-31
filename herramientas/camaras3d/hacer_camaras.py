"""Las cámaras de la vitrina de Argeus, en 3D. Se ejecuta DENTRO de Blender (5.x):

    blender -b --factory-startup -P hacer_camaras.py -- <carpeta_png> [ids...] [--muestras N] [--ancho W]

Cada cámara se monta con piezas sencillas (cajas con chaflán, cilindros, una cúpula de cristal, textos) y materiales de
verdad (plástico, metal cepillado, nácar, cuero, cristal con su tratamiento de colores, el flash estriado) en un estudio
con tres ventanas de luz y una sombra suave debajo (fondo transparente). Todo es nuestro: ninguna forma copia un modelo
real y no lleva ninguna marca; solo los nombres de las cámaras de Argeus. Después, posproceso.py las deja en WebP.

Ejes de Blender: X a la derecha, Y hacia el fondo (la cara de delante mira a −Y), Z arriba.
"""
import math
import os
import sys

import bpy
from mathutils import Vector

argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []


def opcion(nombre, defecto):
    if nombre in argv:
        i = argv.index(nombre)
        v = int(argv[i + 1])
        del argv[i:i + 2]
        return v
    return defecto


MUESTRAS = opcion("--muestras", 160)
ANCHO = opcion("--ancho", 960)
ALTO = ANCHO * 3 // 4
SAL = argv[0]
SOLO = set(argv[1:])
AQUI = os.path.dirname(os.path.abspath(__file__))
FUENTES = os.path.normpath(os.path.join(AQUI, "..", "..", "app", "src", "main", "res", "font"))


# ------------------------------------------------------------------------------------------------- materiales

def lineal(hexa):
    """Un color sRGB «#RRGGBB» a la luz lineal que usa Blender."""
    h = hexa.lstrip("#")
    c = [int(h[i:i + 2], 16) / 255.0 for i in (0, 2, 4)]
    return tuple(x / 12.92 if x <= 0.04045 else ((x + 0.055) / 1.055) ** 2.4 for x in c) + (1.0,)


def nodos(idblock):
    try:
        idblock.use_nodes = True
    except Exception:
        pass
    return idblock.node_tree


def poner(nodo, nombres, valor):
    for n in nombres if isinstance(nombres, (list, tuple)) else [nombres]:
        if n in nodo.inputs:
            try:
                nodo.inputs[n].default_value = valor
            except Exception:
                pass
            return True
    return False


def material(nombre, color="#cccccc", metal=0.0, rug=0.4, capa=0.0, capa_rug=0.04, transmision=0.0, ior=1.45,
             pelicula=0.0, emision=None, fuerza=0.0, relieve=None, fuerza_relieve=0.2, escala_relieve=1.0, brillo=0.5):
    m = bpy.data.materials.new(nombre)
    nt = nodos(m)
    b = nt.nodes.get("Principled BSDF")
    poner(b, "Base Color", lineal(color))
    poner(b, "Metallic", metal)
    poner(b, "Roughness", rug)
    poner(b, ["Specular IOR Level", "Specular"], brillo)
    if capa:
        poner(b, ["Coat Weight", "Coat"], capa)
        poner(b, ["Coat Roughness", "Clearcoat Roughness"], capa_rug)
    if transmision:
        poner(b, ["Transmission Weight", "Transmission"], transmision)
    poner(b, "IOR", ior)
    if pelicula:
        poner(b, "Thin Film Thickness", pelicula)
        poner(b, "Thin Film IOR", 1.38)
    if emision:
        poner(b, ["Emission Color", "Emission"], lineal(emision))
        poner(b, "Emission Strength", fuerza)
    if relieve:
        tc = nt.nodes.new("ShaderNodeTexCoord")
        mp = nt.nodes.new("ShaderNodeMapping")
        nt.links.new(tc.outputs["Object"], mp.inputs["Vector"])
        if relieve == "cepillado":
            # rayas finas a lo largo de X: ruido estirado
            tx = nt.nodes.new("ShaderNodeTexNoise")
            mp.inputs["Scale"].default_value = (2.0 * escala_relieve, 900.0 * escala_relieve, 900.0 * escala_relieve)
            poner(tx, "Scale", 1.0)
            poner(tx, "Detail", 6.0)
            salida = tx.outputs["Fac"]
        elif relieve == "cuero":
            tx = nt.nodes.new("ShaderNodeTexVoronoi")
            mp.inputs["Scale"].default_value = (260.0 * escala_relieve,) * 3
            salida = tx.outputs["Distance"]
        elif relieve == "fino":
            tx = nt.nodes.new("ShaderNodeTexNoise")
            mp.inputs["Scale"].default_value = (500.0 * escala_relieve,) * 3
            poner(tx, "Detail", 2.0)
            salida = tx.outputs["Fac"]
        elif relieve == "estrias":
            # la lente de Fresnel del flash: franjas horizontales
            tx = nt.nodes.new("ShaderNodeTexWave")
            tx.wave_type = "BANDS"
            tx.bands_direction = "Z"
            mp.inputs["Scale"].default_value = (90.0 * escala_relieve,) * 3
            salida = tx.outputs["Fac"]
        elif relieve == "moleteado":
            # el moleteado de las ruedas y los anillos de enfoque: franjas a lo largo de Z (alrededor del eje)
            tx = nt.nodes.new("ShaderNodeTexWave")
            tx.wave_type = "BANDS"
            tx.bands_direction = "X"
            mp.inputs["Scale"].default_value = (160.0 * escala_relieve,) * 3
            salida = tx.outputs["Fac"]
        else:
            raise ValueError(relieve)
        nt.links.new(mp.outputs["Vector"], tx.inputs["Vector"])
        bp = nt.nodes.new("ShaderNodeBump")
        bp.inputs["Strength"].default_value = fuerza_relieve
        bp.inputs["Distance"].default_value = 0.002
        nt.links.new(salida, bp.inputs["Height"])
        nt.links.new(bp.outputs["Normal"], b.inputs["Normal"])
    return m


def material_pantalla(nombre, arriba="#7ec3ff", abajo="#1d3f9e", fuerza=2.2, barra="#2a58d8"):
    """Una pantalla encendida: degradado de arriba abajo, con su barra de estado de otro azul, y cristal brillante."""
    m = bpy.data.materials.new(nombre)
    nt = nodos(m)
    b = nt.nodes.get("Principled BSDF")
    poner(b, "Base Color", lineal("#050608"))
    poner(b, "Roughness", 0.04)
    poner(b, "Emission Strength", fuerza)
    tc = nt.nodes.new("ShaderNodeTexCoord")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    nt.links.new(tc.outputs["Generated"], sep.inputs["Vector"])
    rampa = nt.nodes.new("ShaderNodeValToRGB")
    cr = rampa.color_ramp
    cr.interpolation = "LINEAR"
    cr.elements[0].position = 0.0
    cr.elements[0].color = lineal(abajo)
    cr.elements[1].position = 0.8
    cr.elements[1].color = lineal(arriba)
    e = cr.elements.new(0.82)
    e.color = lineal(barra)
    e2 = cr.elements.new(1.0)
    e2.color = lineal(barra)
    nt.links.new(sep.outputs["Z"], rampa.inputs["Fac"])
    nt.links.new(rampa.outputs["Color"], b.inputs["Emission Color"] if "Emission Color" in b.inputs else b.inputs["Emission"])
    return m


def material_franjas(nombre, franjas, rug=0.55, capa=0.25):
    """Cartón impreso (la de usar y tirar): franjas de color de abajo arriba. franjas = [(hasta, «#color»), ...]."""
    m = bpy.data.materials.new(nombre)
    nt = nodos(m)
    b = nt.nodes.get("Principled BSDF")
    poner(b, "Roughness", rug)
    poner(b, ["Coat Weight", "Coat"], capa)
    tc = nt.nodes.new("ShaderNodeTexCoord")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    nt.links.new(tc.outputs["Generated"], sep.inputs["Vector"])
    rampa = nt.nodes.new("ShaderNodeValToRGB")
    cr = rampa.color_ramp
    cr.interpolation = "CONSTANT"
    # con «constante», cada parada pinta su color desde su sitio hasta la siguiente: la franja k empieza donde acaba la k−1
    cr.elements[0].position = 0.0
    cr.elements[0].color = lineal(franjas[0][1])
    cr.elements[1].position = franjas[0][0]
    cr.elements[1].color = lineal(franjas[1][1] if len(franjas) > 1 else franjas[0][1])
    for k in range(2, len(franjas)):
        el = cr.elements.new(franjas[k - 1][0])
        el.color = lineal(franjas[k][1])
    nt.links.new(sep.outputs["Z"], rampa.inputs["Fac"])
    nt.links.new(rampa.outputs["Color"], b.inputs["Base Color"])
    return m


class M:
    """Los materiales de siempre (se crean una vez por escena)."""

    def __init__(self):
        self.negro = material("negro", "#0b0b0d", rug=0.32)
        self.negro_brillo = material("negro_brillo", "#060607", rug=0.12, capa=1.0)
        self.goma = material("goma", "#141416", rug=0.78, relieve="fino", fuerza_relieve=0.15)
        self.cuero = material("cuero", "#080706", rug=0.5, relieve="cuero", fuerza_relieve=0.35, brillo=0.35)
        self.plata = material("plata", "#c9ccd1", metal=1.0, rug=0.24, relieve="cepillado", fuerza_relieve=0.06)
        self.plata_lisa = material("plata_lisa", "#d6d8dc", metal=1.0, rug=0.12)
        self.cromo = material("cromo", "#e8e9ec", metal=1.0, rug=0.05)
        self.metal_oscuro = material("metal_oscuro", "#3a3c42", metal=1.0, rug=0.32)
        self.interior = material("interior", "#030304", metal=0.6, rug=0.35)
        self.cristal = material("cristal", "#e6ecff", rug=0.0, transmision=1.0, ior=1.62, pelicula=420.0)
        self.cristal_oscuro = material("cristal_oscuro", "#101318", rug=0.04, capa=1.0, pelicula=300.0)
        self.flash = material("flash", "#f2f1ea", rug=0.3, transmision=0.45, ior=1.49, relieve="estrias", fuerza_relieve=0.5)
        self.esmerilado = material("esmerilado", "#e9e7df", rug=0.55, transmision=0.3)
        self.blanco = material("pintura_blanca", "#f1f1ee", rug=0.42)
        self.gris_pintura = material("pintura_gris", "#9b9ea6", rug=0.45)
        self.rojo = material("rojo", "#d8282c", rug=0.3, capa=0.6)
        self.naranja = material("naranja_led", "#ff7a1a", rug=0.2, emision="#ff7a1a", fuerza=0.6)
        self.moleteado = material("moleteado", "#2a2b30", metal=0.8, rug=0.35, relieve="moleteado", fuerza_relieve=0.5)
        self.pantalla = material_pantalla("pantalla")


# ------------------------------------------------------------------------------------------------- piezas

def activo():
    return bpy.context.view_layer.objects.active


def suavizar(o, chaflan, segmentos=5, angulo=None):
    if chaflan > 0:
        d = o.dimensions
        b = o.modifiers.new("chaflan", "BEVEL")
        b.width = min(chaflan, 0.49 * min(x for x in d if x > 1e-6))
        b.segments = segmentos
        b.profile = 0.5
        if angulo is not None:
            b.limit_method = "ANGLE"
            b.angle_limit = math.radians(angulo)
        else:
            b.limit_method = "NONE"
        try:
            b.harden_normals = True
        except Exception:
            pass
    bpy.ops.object.shade_smooth()


def dar(o, mat):
    if mat is not None:
        o.data.materials.clear()
        o.data.materials.append(mat)
    return o


def caja(ancho, fondo, alto, x=0.0, y=0.0, z=0.0, chaflan=0.02, mat=None, segmentos=5, giro=(0, 0, 0)):
    bpy.ops.mesh.primitive_cube_add(size=1, location=(x, y, z), rotation=giro)
    o = activo()
    o.scale = (ancho, fondo, alto)
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    suavizar(o, chaflan, segmentos)
    return dar(o, mat)


EJES = {"X": (0.0, math.pi / 2, 0.0), "Y": (math.pi / 2, 0.0, 0.0), "Z": (0.0, 0.0, 0.0)}


def cilindro(radio, largo, x=0.0, y=0.0, z=0.0, eje="Y", mat=None, chaflan=0.004, vertices=128):
    bpy.ops.mesh.primitive_cylinder_add(vertices=vertices, radius=radio, depth=largo, location=(x, y, z), rotation=EJES[eje])
    o = activo()
    suavizar(o, chaflan, 3, angulo=40)
    return dar(o, mat)


def cupula(radio, alto, x, y, z, eje="Y", mat=None):
    """Media esfera aplastada: el cristal de delante de un objetivo (de ahí salen los brillos curvos)."""
    bpy.ops.mesh.primitive_uv_sphere_add(segments=96, ring_count=48, radius=radio, location=(x, y, z))
    o = activo()
    s = [1.0, 1.0, 1.0]
    s["XYZ".index(eje)] = alto / radio
    o.scale = s
    bpy.ops.object.shade_smooth()
    return dar(o, mat)


FUENTE = {}


def fuente(peso="800"):
    if peso not in FUENTE:
        ruta = os.path.join(FUENTES, f"intertight_{peso}.ttf")
        FUENTE[peso] = bpy.data.fonts.load(ruta) if os.path.exists(ruta) else None
    return FUENTE[peso]


def texto(cadena, tam, x, y, z, mat, alinear="CENTER", cara="-Y", peso="800", espacio=1.0, extruir=0.0006):
    """Un texto impreso en una cara (−Y = delante, +Z = arriba, −X = el lado izquierdo, +X el derecho)."""
    giro = {"-Y": (math.pi / 2, 0, 0), "+Z": (0, 0, 0), "-X": (math.pi / 2, 0, -math.pi / 2), "+X": (math.pi / 2, 0, math.pi / 2)}[cara]
    bpy.ops.object.text_add(location=(x, y, z), rotation=giro)
    t = activo()
    t.data.body = cadena
    t.data.size = tam
    t.data.align_x = alinear
    t.data.align_y = "CENTER"
    t.data.extrude = extruir
    t.data.space_character = espacio
    f = fuente(peso)
    if f is not None:
        t.data.font = f
    t.data.materials.append(mat)
    return t


def objetivo(m, x, z, cara_y, radio, saliente, aro, estilo="zoom", eje="Y", signo=-1.0, centro_otro=0.0):
    """
    Un objetivo que sale de la cara del cuerpo ([cara_y] = dónde está esa cara en el eje [eje]; sale hacia [signo]).
    Estilos: «zoom» (dos tubos que se meten uno en otro), «fijo» (un aro grueso), «plano» (un cristal casi a ras),
    «grande» (de carrete: anillo de enfoque moleteado y aro con números).
    """
    def p(d, a=x, b=z):
        """Un punto a [d] de la cara, en las otras dos coordenadas (a, b)."""
        if eje == "Y":
            return a, cara_y + signo * d, b
        if eje == "X":
            return cara_y + signo * d, a, b
        return a, b, cara_y + signo * d

    piezas = []

    def tubo(r, desde, hasta, mat, chaflan=0.004):
        cx, cy, cz = p((desde + hasta) / 2)
        piezas.append(cilindro(r, abs(hasta - desde), cx, cy, cz, eje, mat, chaflan))

    if estilo == "plano":
        tubo(radio * 1.25, -0.005, 0.006, m.negro_brillo)
        tubo(radio, 0.0, 0.009, m.interior)
        cx, cy, cz = p(0.004)
        piezas.append(cupula(radio * 0.82, radio * 0.18, cx, cy, cz, eje, m.cristal))
        return piezas
    if estilo == "zoom":
        tubo(radio, -0.01, saliente * 0.45, aro, 0.01)
        tubo(radio * 0.86, saliente * 0.4, saliente * 0.78, aro, 0.006)
        tubo(radio * 0.74, saliente * 0.74, saliente, m.negro, 0.005)
    elif estilo == "fijo":
        tubo(radio, -0.01, saliente * 0.7, aro, 0.012)
        tubo(radio * 0.8, saliente * 0.6, saliente, m.negro, 0.006)
    elif estilo == "grande":
        tubo(radio, -0.01, saliente * 0.3, m.metal_oscuro, 0.006)
        tubo(radio * 0.97, saliente * 0.28, saliente * 0.62, m.moleteado, 0.004)
        tubo(radio * 0.9, saliente * 0.6, saliente * 0.86, aro, 0.006)
        tubo(radio * 0.78, saliente * 0.84, saliente, m.negro, 0.005)
    r_int = radio * (0.6 if estilo != "fijo" else 0.62)
    # dentro: el fondo negro, un aro fino de metal y el cristal abombado
    tubo(r_int, saliente - 0.006, saliente + 0.002, m.interior, 0.002)
    tubo(r_int * 1.04, saliente - 0.002, saliente + 0.004, m.metal_oscuro, 0.002)
    cx, cy, cz = p(saliente)
    piezas.append(cupula(r_int * 0.94, r_int * 0.3, cx, cy, cz, eje, m.cristal))
    cx, cy, cz = p(saliente - 0.02)
    piezas.append(cupula(r_int * 0.6, r_int * 0.2, cx, cy, cz, eje, m.cristal_oscuro))
    return piezas


# ------------------------------------------------------------------------------------------------- las cámaras

def compacta(m, c):
    ancho, alto, fondo = c.get("tam", (1.0, 0.6, 0.22))
    cuerpo = c["cuerpo"]
    caja(ancho, fondo, alto, 0, 0, alto / 2, c.get("chaflan", 0.05), cuerpo, 6)
    cy = -fondo / 2
    if c.get("placa"):
        # la placa de delante, de otro material (metal sobre plástico, o al revés)
        pw, ph, pz = c["placa"]
        caja(pw, 0.012, ph, c.get("placa_x", 0.0), cy - 0.002, pz, 0.02, c["placa_mat"], 4)
        cy -= 0.008
    if c.get("agarre"):
        caja(0.1, 0.05, alto * 0.72, -ancho / 2 + 0.09, cy - 0.012, alto * 0.48, 0.045, c.get("agarre_mat", m.goma), 6)
    lx, lz, lr, ls = c["objetivo"]
    if c.get("ventana"):
        # la ventana de cristal de las compactas con el zoom por dentro
        vw, vh = c["ventana"]
        caja(vw, 0.012, vh, lx, cy - 0.004, lz, 0.03, m.cristal_oscuro, 5)
        objetivo(m, lx, lz, cy - 0.006, lr, 0.0, c.get("aro", m.plata_lisa), "plano")
    else:
        objetivo(m, lx, lz, cy, lr, ls, c.get("aro", m.plata_lisa), c.get("estilo", "zoom"))
    fx, fz, fw, fh = c["flash"]
    caja(fw + 0.022, 0.01, fh + 0.022, fx, cy - 0.002, fz, 0.008, m.negro_brillo, 4)
    caja(fw, 0.012, fh, fx, cy - 0.005, fz, 0.006, m.flash, 4)
    if c.get("visor"):
        vx, vz = c["visor"]
        caja(0.085, 0.012, 0.058, vx, cy - 0.004, vz, 0.012, m.cristal_oscuro, 4)
    if c.get("luz_af"):
        ax, az = c["luz_af"]
        cilindro(0.018, 0.012, ax, cy - 0.004, az, "Y", m.naranja)
    # arriba: el disparador con su aro, el botón de encender
    dx = ancho / 2 - c.get("disparador_x", 0.17)
    cilindro(0.064, 0.012, dx, 0.0, alto + 0.004, "Z", c.get("aro_disparador", m.metal_oscuro), 0.003)
    cilindro(0.048, 0.03, dx, 0.0, alto + 0.012, "Z", c.get("disparador", m.plata_lisa), 0.008)
    cilindro(0.024, 0.014, dx - 0.16, 0.0, alto + 0.004, "Z", m.negro_brillo, 0.004)
    for t in c.get("textos", []):
        cadena, tam, tx, tz = t[:4]
        mat = (t[4] if len(t) > 4 else None) or m.blanco
        alinear = t[5] if len(t) > 5 else "CENTER"
        texto(cadena, tam, tx, cy - 0.004, tz, mat, alinear)
    if c.get("parachoques"):
        # las esquinas de goma de las compactas «todoterreno»
        for sx in (-1, 1):
            caja(0.035, fondo + 0.016, alto * 0.86, sx * (ancho / 2 - 0.006), 0, alto / 2, 0.017, c["parachoques"], 6)


def movil(m, c):
    ancho, alto, fondo = c.get("tam", (0.5, 1.0, 0.11))
    cuerpo = c["cuerpo"]
    z0 = 0.0
    if c.get("deslizante"):
        # el móvil abierto: la parte de las teclas (más estrecha de fondo y un poco más atrás) asoma por debajo
        # de la de la pantalla, que está subida
        caja(ancho * 0.97, fondo * 0.8, alto * 0.62, 0, fondo * 0.12, alto * 0.31, 0.04, c.get("teclado_mat", m.metal_oscuro), 6)
        cy_t = fondo * 0.12 - fondo * 0.4
        for fila in range(3):
            for col in range(3):
                caja(0.12, 0.02, 0.05, (col - 1) * 0.145, cy_t - 0.006, 0.075 + fila * 0.085, 0.018, c.get("tecla_mat", m.plata_lisa), 4)
        z0 = alto * 0.36
    caja(ancho, fondo, alto * (0.78 if c.get("deslizante") else 1.0), 0, 0, z0 + alto * (0.39 if c.get("deslizante") else 0.5), 0.045, cuerpo, 6)
    arriba = z0 + alto * (0.78 if c.get("deslizante") else 1.0)
    cy = -fondo / 2
    # la pantalla con su marco negro
    pw, ph = c.get("pantalla", (ancho * 0.8, alto * 0.36))
    pz = arriba - 0.11 - ph / 2
    caja(pw + 0.04, 0.008, ph + 0.05, 0, cy - 0.002, pz, 0.012, m.negro_brillo, 4)
    caja(pw, 0.009, ph, 0, cy - 0.005, pz, 0.004, m.pantalla, 2)
    caja(0.13, 0.008, 0.016, 0, cy - 0.003, arriba - 0.05, 0.007, m.negro, 3)  # el altavoz
    # las teclas de navegación: la cruz y dos teclas a cada lado
    nz = pz - ph / 2 - 0.12
    cilindro(0.082, 0.014, 0, cy - 0.007, nz, "Y", c.get("cruz_mat", m.plata_lisa), 0.006)
    cilindro(0.044, 0.02, 0, cy - 0.011, nz, "Y", c.get("centro_mat", m.metal_oscuro), 0.006)
    for sx in (-1, 1):
        caja(0.1, 0.016, 0.05, sx * 0.17, cy - 0.006, nz + 0.035, 0.02, c.get("tecla_mat", m.plata_lisa), 4)
        caja(0.1, 0.016, 0.05, sx * 0.17, cy - 0.006, nz - 0.04, 0.02, c.get("tecla_mat", m.plata_lisa), 4)
    if not c.get("deslizante"):
        # el teclado de números
        for fila in range(4):
            for col in range(3):
                caja(0.115, 0.016, 0.052, (col - 1) * 0.135, cy - 0.006, nz - 0.13 - fila * 0.072, 0.02, c.get("tecla_mat", m.plata_lisa), 4)
    for t in c.get("textos", []):
        cadena, tam, tz = t[:3]
        texto(cadena, tam, 0, cy - 0.005, tz if tz > 0 else arriba + tz, t[3] if len(t) > 3 else m.blanco)


def carrete(m, c):
    ancho, alto, fondo = c.get("tam", (1.1, 0.6, 0.32))
    if c.get("telemetro"):
        bajo = alto * 0.74
        caja(ancho, fondo, bajo, 0, 0, bajo / 2, 0.03, m.cuero, 5)
        caja(ancho * 1.01, fondo * 1.02, alto - bajo, 0, 0, bajo + (alto - bajo) / 2, 0.03, c["placa"], 5)
        cy = -fondo / 2 - 0.004
        # las ventanas del telémetro y la del visor
        caja(0.12, 0.01, 0.07, -ancho / 2 + 0.17, cy, bajo + (alto - bajo) / 2, 0.012, m.cristal_oscuro, 4)
        caja(0.07, 0.01, 0.06, ancho / 2 - 0.2, cy, bajo + (alto - bajo) / 2, 0.012, m.esmerilado, 4)
        caja(0.05, 0.01, 0.05, ancho / 2 - 0.08, cy, bajo + (alto - bajo) / 2, 0.012, m.cristal_oscuro, 4)
        objetivo(m, 0.0, bajo * 0.55, cy, 0.22, 0.2, m.plata_lisa, "grande")
        # arriba: el disparador, la palanca de arrastre y la manivela de rebobinar
        cilindro(0.04, 0.03, ancho / 2 - 0.16, 0, alto + 0.012, "Z", m.cromo, 0.006)
        cilindro(0.075, 0.02, ancho / 2 - 0.3, 0, alto + 0.008, "Z", m.moleteado, 0.004)
        cilindro(0.07, 0.035, -ancho / 2 + 0.2, 0, alto + 0.015, "Z", m.moleteado, 0.004)
        for t in c.get("textos", []):
            texto(t[0], t[1], t[2], cy - 0.002, t[3], t[4] if len(t) > 4 else m.negro)
        return
    caja(ancho, fondo, alto, 0, 0, alto / 2, c.get("chaflan", 0.06), c["cuerpo"], 6)
    cy = -fondo / 2
    caja(ancho * 0.98, 0.01, alto * 0.42, 0, cy - 0.002, alto * 0.3, 0.02, m.cuero, 4)
    lx, lz, lr, ls = c["objetivo"]
    objetivo(m, lx, lz, cy - 0.006, lr, ls, c.get("aro", m.negro), c.get("estilo", "fijo"))
    fx, fz, fw, fh = c["flash"]
    caja(fw + 0.02, 0.01, fh + 0.02, fx, cy - 0.002, fz, 0.008, m.negro_brillo, 4)
    caja(fw, 0.012, fh, fx, cy - 0.005, fz, 0.006, m.flash, 4)
    vx, vz = c["visor"]
    caja(0.1, 0.012, 0.075, vx, cy - 0.004, vz, 0.014, m.cristal_oscuro, 4)
    cilindro(0.075, 0.05, ancho / 2 - 0.16, fondo * 0.2, alto + 0.0, "Z", m.moleteado, 0.004)
    cilindro(0.045, 0.026, ancho / 2 - 0.36, 0, alto + 0.01, "Z", c.get("disparador", m.plata_lisa), 0.006)
    for t in c.get("textos", []):
        texto(t[0], t[1], t[2], cy - 0.006, t[3], t[4] if len(t) > 4 else m.blanco)


def desechable(m, c):
    ancho, alto, fondo = c.get("tam", (1.0, 0.52, 0.3))
    caja(ancho, fondo, alto, 0, 0, alto / 2, 0.025, m.negro, 4)
    caja(ancho * 0.84, fondo + 0.012, alto + 0.006, -0.02, 0, alto / 2, 0.012, c["envoltorio"], 3)
    cy = -fondo / 2 - 0.006
    objetivo(m, c.get("objetivo_x", 0.02), alto * 0.46, cy, 0.075, 0.0, m.negro, "plano")
    caja(0.2, 0.01, 0.1, ancho / 2 - 0.2, cy, alto * 0.74, 0.008, m.flash, 4)
    caja(0.1, 0.01, 0.07, -ancho / 2 + 0.22, cy, alto * 0.76, 0.012, m.cristal_oscuro, 4)
    caja(0.06, 0.012, 0.035, ancho / 2 - 0.16, cy - 0.002, alto * 0.2, 0.01, m.rojo, 3)
    # la rueda del arrastre, que asoma por arriba detrás
    cilindro(0.085, 0.045, ancho / 2 - 0.12, fondo * 0.28, alto - 0.03, "X", m.moleteado, 0.004)
    cilindro(0.03, 0.02, ancho / 2 - 0.3, 0, alto + 0.012, "Z", m.negro_brillo, 0.005)
    for t in c.get("textos", []):
        texto(t[0], t[1], t[2], cy - 0.002, t[3], t[4] if len(t) > 4 else m.blanco)


def instantanea(m, c):
    ancho, alto, fondo = c.get("tam", (0.95, 0.9, 0.55))
    caja(ancho, fondo, alto, 0, 0, alto / 2, 0.14, c["cuerpo"], 8)
    cy = -fondo / 2
    # la banda de arriba con el visor y el flash
    caja(ancho * 0.86, 0.012, alto * 0.22, 0, cy - 0.001, alto * 0.8, 0.04, m.negro_brillo, 5)
    caja(0.14, 0.012, 0.1, -ancho * 0.26, cy - 0.006, alto * 0.8, 0.02, m.cristal_oscuro, 4)
    caja(0.24, 0.012, 0.1, ancho * 0.2, cy - 0.006, alto * 0.8, 0.01, m.flash, 4)
    objetivo(m, 0, alto * 0.4, cy, 0.25, 0.12, m.negro_brillo, "fijo")
    caja(ancho * 0.66, 0.014, 0.025, 0, cy - 0.002, alto * 0.08, 0.01, m.interior, 3)  # la ranura de la foto
    caja(0.03, 0.01, alto * 0.5, -ancho * 0.4, cy - 0.002, alto * 0.42, 0.012, c["raya"], 3)
    cilindro(0.04, 0.02, ancho * 0.32, cy - 0.006, alto * 0.18, "Y", m.rojo, 0.006)
    for t in c.get("textos", []):
        texto(t[0], t[1], t[2], cy - 0.004, t[3], t[4] if len(t) > 4 else m.blanco)


def video(m, c):
    largo, alto, fondo = c.get("tam", (1.35, 0.5, 0.42))
    caja(largo, fondo, alto, 0, 0, alto / 2, c.get("chaflan", 0.07), c["cuerpo"], 6)
    # el objetivo sale por delante (−X)
    objetivo(m, 0.0, alto * 0.5, -largo / 2, c.get("radio_obj", 0.19), c.get("saliente", 0.16), c.get("aro", m.negro), "fijo", eje="X")
    if c.get("asa"):
        caja(largo * 0.5, 0.11, 0.06, 0.05, 0, alto + 0.14, 0.03, m.goma, 5)
        for sx in (-1, 1):
            caja(0.08, 0.1, 0.16, 0.05 + sx * largo * 0.22, 0, alto + 0.06, 0.03, c["cuerpo"], 5)
        cilindro(0.06, 0.32, largo / 2 - 0.12, -0.02, alto + 0.04, "X", m.goma, 0.01)
    cy = -fondo / 2
    if c.get("pantalla_abierta"):
        # la pantalla que se abre a un lado, mirando hacia delante en diagonal
        px = -largo * 0.12
        caja(0.42, 0.03, 0.3, px, cy - 0.17, alto * 0.55, 0.02, c["cuerpo"], 5, giro=(0, 0, math.radians(-18)))
        caja(0.36, 0.005, 0.25, px - 0.004, cy - 0.188, alto * 0.55, 0.004, m.pantalla, 2, giro=(0, 0, math.radians(-18)))
        caja(0.04, 0.05, 0.18, px + 0.2, cy - 0.06, alto * 0.55, 0.015, m.metal_oscuro, 4)
    else:
        caja(largo * 0.42, 0.012, alto * 0.5, largo * 0.08, cy - 0.004, alto * 0.48, 0.03, m.metal_oscuro, 5)
    cilindro(0.028, 0.012, largo / 2 - 0.22, cy - 0.004, alto * 0.78, "Y", m.rojo, 0.004)
    for t in c.get("textos", []):
        texto(t[0], t[1], t[2], cy - 0.008, t[3], t[4] if len(t) > 4 else m.blanco)


def despegable(m, c):
    ancho, alto, fondo = c.get("tam", (1.0, 0.72, 0.62))
    caja(ancho, fondo, alto, 0, 0, alto / 2, 0.045, m.negro, 5)
    cy = -fondo / 2
    caja(ancho * 0.96, 0.012, alto * 0.7, 0, cy - 0.002, alto * 0.4, 0.02, c["frente"], 4)
    objetivo(m, 0, alto * 0.42, cy - 0.008, 0.22, 0.2, m.plata_lisa, "grande")
    caja(ancho * 0.5, fondo * 0.7, 0.14, -ancho * 0.12, 0, alto + 0.06, 0.035, m.negro, 5)
    caja(0.12, 0.01, 0.08, -ancho * 0.3, -fondo * 0.35 - 0.006, alto + 0.06, 0.012, m.cristal_oscuro, 4)
    caja(0.2, 0.01, 0.08, ancho * 0.05, -fondo * 0.35 - 0.006, alto + 0.06, 0.01, m.flash, 4)
    # las lengüetas de papel del pack, que asoman por el lado
    for k in range(3):
        caja(0.008, 0.08, 0.05, ancho / 2 + 0.004, fondo * 0.05 + k * 0.012, alto * (0.32 + 0.1 * k), 0.003, m.blanco, 2)
    for t in c.get("textos", []):
        texto(t[0], t[1], t[2], cy - 0.01, t[3], t[4] if len(t) > 4 else m.plata_lisa)


# ------------------------------------------------------------------------------------------------- el catálogo

def catalogo(m):
    """Cada cámara de Argeus: su forma, su color y sus detalles (los colores siguen a colorCuerpo de Aparatos.kt)."""
    mat = material
    return {
        "agata": (compacta, dict(
            cuerpo=mat("agata", "#b9c2cc", metal=1.0, rug=0.26, relieve="cepillado", fuerza_relieve=0.05),
            objetivo=(0.17, 0.3, 0.19, 0.07), flash=(-0.3, 0.48, 0.16, 0.06), visor=(-0.08, 0.48), luz_af=(0.0, 0.48),
            textos=[("ÁGATA", 0.07, -0.43, 0.12, None, "LEFT"), ("2.0 MP", 0.04, 0.43, 0.08, None, "RIGHT")],
        )),
        "coral": (compacta, dict(
            tam=(1.0, 0.64, 0.27), chaflan=0.1, cuerpo=mat("coral", "#ff5a2e", rug=0.3, capa=0.7),
            objetivo=(0.28, 0.45, 0.075, 0.0), ventana=(0.24, 0.2), flash=(-0.24, 0.5, 0.15, 0.06), visor=(0.03, 0.5),
            parachoques=mat("coral_goma", "#2c2d31", rug=0.7), agarre=True, agarre_mat=mat("coral_agarre", "#2c2d31", rug=0.7),
            textos=[("CORAL", 0.1, 0.1, 0.17), ("ZOOM · AQUA", 0.036, 0.1, 0.08, None)],
        )),
        "nacar": (compacta, dict(
            tam=(1.0, 0.58, 0.19), chaflan=0.06, cuerpo=mat("nacar", "#f3d9e0", metal=0.35, rug=0.3, capa=1.0, pelicula=280.0),
            objetivo=(0.2, 0.29, 0.18, 0.06), aro=m.cromo, flash=(-0.3, 0.46, 0.14, 0.05), visor=(-0.1, 0.46),
            textos=[("Nácar", 0.08, -0.42, 0.12, m.gris_pintura, "LEFT")],
        )),
        "brisa": (compacta, dict(
            tam=(1.0, 0.62, 0.24), cuerpo=mat("brisa", "#d9c3a0", metal=1.0, rug=0.3, relieve="cepillado", fuerza_relieve=0.04),
            placa=(0.98, 0.56, 0.31), placa_mat=mat("brisa_placa", "#cdb48d", metal=1.0, rug=0.22),
            objetivo=(0.0, 0.31, 0.21, 0.09), flash=(0.32, 0.5, 0.15, 0.055), visor=(-0.3, 0.5),
            textos=[("BRISA 5", 0.06, -0.43, 0.1, m.negro, "LEFT")],
        )),
        "onix": (compacta, dict(
            cuerpo=m.negro_brillo, objetivo=(0.2, 0.28, 0.18, 0.07), aro=m.metal_oscuro,
            flash=(-0.16, 0.5, 0.34, 0.07), visor=(0.3, 0.5), aro_disparador=m.rojo,
            textos=[("ÓNIX", 0.07, -0.43, 0.11, m.plata_lisa, "LEFT"), ("FLASH", 0.04, -0.43, 0.04, m.rojo, "LEFT")],
        )),
        "pixel": (movil, dict(
            deslizante=True, cuerpo=mat("pixel", "#9aa6b5", metal=1.0, rug=0.24, relieve="cepillado", fuerza_relieve=0.05),
            teclado_mat=mat("pixel_teclado", "#5d6470", metal=1.0, rug=0.3), tecla_mat=m.plata_lisa,
            centro_mat=mat("pixel_centro", "#b8a08e", metal=1.0, rug=0.25),
            textos=[("PÍXEL 1.3", 0.034, -0.085, m.gris_pintura)],
        )),
        "lucerna": (carrete, dict(
            cuerpo=mat("lucerna", "#34373f", rug=0.45), objetivo=(-0.12, 0.3, 0.2, 0.12), aro=m.negro,
            flash=(0.3, 0.46, 0.18, 0.08), visor=(-0.36, 0.48),
            textos=[("LUCERNA 35", 0.05, 0.3, 0.32, m.blanco)],
        )),
        "sirena": (desechable, dict(
            envoltorio=material_franjas("sirena_carton", [(0.18, "#1f7f78"), (0.27, "#f6f3ea"), (0.36, "#ff7f6b"), (1.0, "#3fa7a0")]),
            textos=[("SIRENA", 0.085, -0.22, 0.31), ("27 · FLASH", 0.034, 0.27, 0.06, m.blanco)],
        )),
        "perla": (instantanea, dict(
            cuerpo=mat("perla", "#f2f0ea", rug=0.38, capa=0.4), raya=mat("perla_raya", "#9fd8c8", rug=0.4),
            textos=[("perla", 0.06, 0.3, 0.6, m.gris_pintura)],
        )),
        "bronce": (compacta, dict(
            cuerpo=mat("bronce", "#a9774a", metal=1.0, rug=0.35, relieve="cepillado", fuerza_relieve=0.04),
            agarre=True, objetivo=(0.12, 0.3, 0.2, 0.08), aro=m.negro, flash=(0.3, 0.5, 0.15, 0.055), visor=(-0.1, 0.5),
            textos=[("BRONCE", 0.06, 0.43, 0.08, m.negro, "RIGHT"), ("B/N 400", 0.035, -0.08, 0.08, m.negro, "LEFT")],
        )),
        "cinta90": (video, dict(
            cuerpo=mat("cinta90", "#45474e", rug=0.42), asa=True, radio_obj=0.2, saliente=0.18,
            textos=[("CINTA 90", 0.06, 0.15, 0.3, m.blanco)],
        )),
        "icaro": (video, dict(
            tam=(1.0, 0.46, 0.38), chaflan=0.09, cuerpo=mat("icaro", "#8e959e", metal=1.0, rug=0.26, relieve="cepillado", fuerza_relieve=0.04),
            pantalla_abierta=True, radio_obj=0.16, saliente=0.14, aro=m.plata_lisa,
            textos=[("ÍCARO DV", 0.05, 0.28, 0.12, m.negro)],
        )),
        "velorosa": (compacta, dict(
            tam=(1.0, 0.6, 0.24), chaflan=0.16, cuerpo=mat("velorosa", "#e8b7a6", metal=0.85, rug=0.32),
            objetivo=(0.0, 0.29, 0.19, 0.07), aro=mat("velorosa_aro", "#f0c9b8", metal=1.0, rug=0.12),
            flash=(0.3, 0.47, 0.13, 0.05), visor=(-0.3, 0.47),
            textos=[("Velo Rosa", 0.055, 0.0, 0.07, m.blanco)],
        )),
        "morfeo": (movil, dict(
            tam=(0.46, 1.0, 0.1), cuerpo=mat("morfeo", "#7a5cb3", metal=0.9, rug=0.28),
            tecla_mat=mat("morfeo_tecla", "#2a1f3f", rug=0.3, capa=0.6), cruz_mat=m.plata_lisa,
            textos=[("MORFEO", 0.032, -0.07, m.plata_lisa)],
        )),
        "calipso": (compacta, dict(
            tam=(1.0, 0.58, 0.2), cuerpo=mat("calipso", "#7fa7d9", metal=0.9, rug=0.27),
            objetivo=(-0.16, 0.3, 0.17, 0.06), aro=m.cromo, flash=(0.3, 0.46, 0.14, 0.05), luz_af=(0.1, 0.46),
            textos=[("calipso", 0.06, 0.42, 0.1, m.blanco, "RIGHT"), ("14 MP", 0.035, 0.42, 0.05, m.blanco, "RIGHT")],
        )),
        "hermes": (despegable, dict(
            frente=mat("hermes_frente", "#4a403a", rug=0.55, relieve="cuero", fuerza_relieve=0.3),
            textos=[("HERMES", 0.055, 0.0, 0.69), ("PACK", 0.03, 0.0, 0.64)],
        )),
        "ceres": (carrete, dict(
            telemetro=True, tam=(1.15, 0.62, 0.32), placa=mat("ceres", "#efe6d2", metal=1.0, rug=0.24, relieve="cepillado", fuerza_relieve=0.05),
            textos=[("CERES 100", 0.04, -0.08, 0.54, m.negro)],
        )),
    }


# ------------------------------------------------------------------------------------------------- escena y foto

def escena():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    FUENTE.clear()  # las fuentes cargadas se van con la escena de antes
    sc = bpy.context.scene
    sc.render.engine = "CYCLES"
    prefs = bpy.context.preferences.addons["cycles"].preferences
    prefs.compute_device_type = "OPTIX"
    prefs.get_devices()
    for d in prefs.devices:
        d.use = d.type == "OPTIX"
    sc.cycles.device = "GPU"
    sc.cycles.samples = MUESTRAS
    sc.cycles.use_adaptive_sampling = True
    sc.cycles.adaptive_threshold = 0.01
    sc.cycles.use_denoising = True
    try:
        sc.cycles.denoiser = "OPTIX"
    except Exception:
        pass
    sc.cycles.max_bounces = 12
    sc.cycles.glossy_bounces = 8
    sc.cycles.transmission_bounces = 12
    sc.cycles.caustics_reflective = False
    sc.cycles.caustics_refractive = False
    sc.render.film_transparent = True
    sc.render.resolution_x = ANCHO
    sc.render.resolution_y = ALTO
    sc.render.resolution_percentage = 100
    sc.render.image_settings.file_format = "PNG"
    sc.render.image_settings.color_mode = "RGBA"
    sc.render.image_settings.color_depth = "8"
    try:
        sc.view_settings.view_transform = "AgX"
        sc.view_settings.look = "AgX - Punchy"
    except Exception:
        sc.view_settings.view_transform = "Standard"
    sc.view_settings.exposure = 0.0

    # el estudio: un degradado suave alrededor (para lo que se refleja) y tres ventanas de luz
    w = bpy.data.worlds.new("estudio")
    sc.world = w
    nt = nodos(w)
    fondo = nt.nodes.get("Background")
    tc = nt.nodes.new("ShaderNodeTexCoord")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    nt.links.new(tc.outputs["Generated"], sep.inputs["Vector"])
    rampa = nt.nodes.new("ShaderNodeValToRGB")
    # oscuro abajo y gris arriba: así el metal enseña un degradado (y no un gris liso)
    rampa.color_ramp.elements[0].position = 0.45
    rampa.color_ramp.elements[0].color = lineal("#0c0c0e")
    rampa.color_ramp.elements[1].position = 0.75
    rampa.color_ramp.elements[1].color = lineal("#8a8d94")
    nt.links.new(sep.outputs["Z"], rampa.inputs["Fac"])
    nt.links.new(rampa.outputs["Color"], fondo.inputs["Color"])
    fondo.inputs["Strength"].default_value = 0.35

    def ventana(nombre, pos, tam, fuerza, color="#ffffff"):
        luz = bpy.data.lights.new(nombre, "AREA")
        luz.shape = "RECTANGLE"
        luz.size, luz.size_y = tam
        luz.energy = fuerza
        luz.color = lineal(color)[:3]
        o = bpy.data.objects.new(nombre, luz)
        sc.collection.objects.link(o)
        o.location = pos
        dirc = Vector((0, 0, 0.3)) - Vector(pos)
        o.rotation_euler = dirc.to_track_quat("-Z", "Y").to_euler()
        return o

    ventana("principal", (-2.6, -3.2, 3.4), (2.6, 1.8), 900)
    ventana("relleno", (3.4, -2.2, 1.2), (1.6, 2.2), 220, "#eef3ff")
    ventana("contraluz", (0.6, 3.2, 3.0), (3.0, 0.5), 520)
    # una tira larga y baja detrás del fotógrafo: la franja de luz que se ve en las caras de delante
    ventana("tira", (1.2, -5.0, 0.9), (5.0, 0.7), 260)

    # el suelo solo recoge la sombra (el fondo queda transparente)
    bpy.ops.mesh.primitive_plane_add(size=30, location=(0, 0, 0))
    suelo = activo()
    suelo.is_shadow_catcher = True
    return sc


def encuadrar(sc, azimut=-32.0, elevacion=15.0, focal=75.0, holgura=0.9):
    """Pone la cámara de la foto a 3/4 y a la distancia justa para que quepa todo (salvo el suelo)."""
    # las posiciones de lo que se acaba de crear no están al día hasta que se actualiza la capa
    bpy.context.view_layer.update()
    dg = bpy.context.evaluated_depsgraph_get()
    puntos = []
    for o in sc.objects:
        if o.type not in ("MESH", "FONT") or getattr(o, "is_shadow_catcher", False):
            continue
        ev = o.evaluated_get(dg)
        puntos += [ev.matrix_world @ Vector(c) for c in ev.bound_box]
    lo = Vector((min(p.x for p in puntos), min(p.y for p in puntos), min(p.z for p in puntos)))
    hi = Vector((max(p.x for p in puntos), max(p.y for p in puntos), max(p.z for p in puntos)))
    centro = (lo + hi) / 2
    az, el = math.radians(azimut), math.radians(elevacion)
    dirc = Vector((math.sin(az) * math.cos(el), -math.cos(az) * math.cos(el), math.sin(el)))
    cam = bpy.data.cameras.new("foto")
    cam.lens = focal
    cam.sensor_fit = "HORIZONTAL"
    cam.sensor_width = 36.0
    tan_h = 18.0 / focal
    tan_v = tan_h * ALTO / ANCHO
    f = -dirc
    r = f.cross(Vector((0, 0, 1))).normalized()
    u = r.cross(f)

    def cabe(d):
        pos = centro + dirc * d
        m = 0.0
        for p in puntos:
            v = p - pos
            z = v.dot(f)
            m = max(m, abs(v.dot(r) / z) / tan_h, abs(v.dot(u) / z) / tan_v)
        return m

    a, b = 0.5, 80.0
    for _ in range(40):
        d = (a + b) / 2
        if cabe(d) > holgura:
            a = d
        else:
            b = d
    o = bpy.data.objects.new("foto", cam)
    sc.collection.objects.link(o)
    o.location = centro + dirc * b
    o.rotation_euler = f.to_track_quat("-Z", "Y").to_euler()
    sc.camera = o


def main():
    os.makedirs(SAL, exist_ok=True)
    escena()
    m0 = M()
    ids = list(catalogo(m0).keys())
    for ident in ids:
        if SOLO and ident not in SOLO:
            continue
        sc = escena()
        m = M()
        forma, c = catalogo(m)[ident]
        forma(m, c)
        alto = forma in (movil,)
        encuadrar(sc, azimut=-24.0 if alto else -32.0, elevacion=10.0 if alto else 15.0)
        sc.render.filepath = os.path.join(SAL, ident + ".png")
        bpy.ops.render.render(write_still=True)
        print("hecha", ident, flush=True)


main()
