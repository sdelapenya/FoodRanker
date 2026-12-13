# -*- coding: utf-8 -*-
"""Busca texto ilegible: pares fondo/texto que no llegan al contraste minimo.

Por que existe. `check_theme_colors.py` comprueba que las pantallas no clavan los
colores DEL TEMA (que nadie escriba 0xFFF8F9FA en vez de FoodTheme.colors.background).
Eso deja fuera el fallo que de verdad se ve: una tarjeta con un fondo fijo claro
-- un crema, un verde palido -- y encima un `Text` que si usa el token del tema.
En claro se lee; en oscuro el token se vuelve casi blanco y el texto desaparece
sobre el crema. La tarjeta "Invita amigos" del perfil llevaba meses asi.

Que saca, en dos bloques:

  1. TABLA DE TOKENS. Todas las combinaciones de texto y fondo del tema, en claro
     y en oscuro. Es exacta: no depende de adivinar nada, solo de Color.kt.

  2. FONDO FIJO + TEXTO DEL TEMA. El patron de arriba. Un fondo escrito a mano no
     cambia con el tema y el texto si, asi que uno de los dos modos va a fallar
     casi siempre. Estos son los que hay que mirar.

    python -I tools/ui/check_contrast.py [--todo]

Umbrales WCAG 2.1 AA: 4.5 para texto normal, 3.0 para texto grande (>=18sp, o
>=14sp en negrita) y para iconos.

Limites. Es analisis estatico: empareja cada Text con el ultimo fondo declarado
en el mismo composable y a menos de VENTANA lineas, asi que puede emparejar mal.
El texto sobre una FOTO no se puede evaluar y se ignora a proposito. Lo que sale
son candidatos a mirar en pantalla, no una sentencia.
"""
import io
import os
import re
import sys
import itertools

RAIZ = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
FUENTES = os.path.join(RAIZ, "app/src/main/java/com/app/foodranker")
VENTANA = 25          # lineas que un fondo declarado sigue valiendo

# Tokens del tema con su valor en (claro, oscuro). Salen de ui/theme/Color.kt y el
# script avisa si alli cambian.
TOKENS = {
    "background":    ("FFF8F9FA", "FF0D0D0D"),
    "surface":       ("FFFFFFFF", "FF1C1C1E"),
    "surfaceMuted":  ("FFEEF0F4", "FF2C2C2E"),
    "textPrimary":   ("FF1A1A2E", "FFF2F2F7"),
    "textSecondary": ("FF6B7280", "FF9098A6"),
    "divider":       ("FFE5E7EB", "FF2C2C2E"),
    # Pares de acento suave: fondo de tarjeta destacada y su texto.
    "accentSoft":         ("FFFFF3E0", "FF3A2A1C"),
    "accentSoftBorder":   ("FFFFCC80", "FF5C4327"),
    "onAccentSoft":       ("FF5D3A00", "FFF3DCC4"),
    "onAccentSoftMuted":  ("FF7A5020", "FFD2B394"),
    "successSoft":        ("FFEAF7EE", "FF17291F"),
    "successSoftBorder":  ("FFB9DEC6", "FF2F4F3C"),
    "onSuccessSoft":      ("FF153B2A", "FFD5EEE0"),
    "onSuccessSoftMuted": ("FF516D5E", "FF9EC6B0"),
    "successStrong":      ("FF117A56", "FF3FD69B"),
    # Error: el par suave de la tarjeta de aviso, y el rojo legible COMO LETRA.
    # `ErrorRed` (el de colorScheme.error) no vale de letra: 3,76 sobre blanco.
    "errorSoft":          ("FFFFEDED", "FF3A1E1E"),
    "onErrorSoft":        ("FFB00020", "FFF3C9C4"),
    "errorStrong":        ("FFC62828", "FFFF8A8A"),
    # Texto e iconos sobre el naranja de marca. Negro en los dos modos: el blanco que
    # usaba el esquema claro daba 2,84, por debajo incluso del 3,0 del texto grande.
    "onOrange":           ("FF000000", "FF000000"),
    "orange":             ("FFFF6B35", "FFFF6B35"),
    # El naranja legible COMO LETRA (el de marca se queda en 2,84 sobre blanco).
    "orangeStrong":       ("FFC64600", "FFFF8A50"),
    # Oro, plata y bronce del ranking. Umbral 3,0: el numero va a 18-19sp en negrita.
    "rankGold":           ("FFAA8500", "FFC9A227"),
    "rankSilver":         ("FF7A8699", "FF7A8699"),
    "rankBronze":         ("FFB87333", "FFB87333"),
}
FIJOS_TEMA = {
    "OrangePrimary": "FFFF6B35", "OrangeLight": "FFFF8E53", "OrangeDark": "FFE85520",
    "StarYellow": "FFFFC107", "SuccessGreen": "FF10B981", "ErrorRed": "FFEF4444",
    "Color.White": "FFFFFFFF", "Color.Black": "FF000000",
}
FONDOS_TOKEN = ["background", "surface", "surfaceMuted"]
TEXTOS_TOKEN = ["textPrimary", "textSecondary"]
# Los acentos suaves solo tienen sentido con SU texto, no con cualquiera: medirlos
# contra background daria ruido. Se comprueban como pares cerrados.
PARES_ACENTO = [
    ("onAccentSoft", "accentSoft"), ("onAccentSoftMuted", "accentSoft"),
    ("onSuccessSoft", "successSoft"), ("onSuccessSoftMuted", "successSoft"),
    ("successStrong", "successSoft"), ("successStrong", "surface"),
    ("textPrimary", "surface"), ("textSecondary", "surface"),
    ("onOrange", "orange"),
    ("orangeStrong", "surface"), ("orangeStrong", "background"),
    ("rankGold", "surface"), ("rankSilver", "surface"), ("rankBronze", "surface"),
    ("onErrorSoft", "errorSoft"),
    ("errorStrong", "surface"), ("errorStrong", "background"), ("errorStrong", "errorSoft"),
]

AA_NORMAL, AA_GRANDE = 4.5, 3.0


def canal(c):
    c = c / 255.0
    return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4


def luminancia(h):
    return (0.2126 * canal(int(h[2:4], 16)) + 0.7152 * canal(int(h[4:6], 16))
            + 0.0722 * canal(int(h[6:8], 16)))


def contraste(a, b):
    la, lb = luminancia(a), luminancia(b)
    if la < lb:
        la, lb = lb, la
    return (la + 0.05) / (lb + 0.05)


def mezcla(frente, fondo, alpha):
    out = "FF"
    for i in (2, 4, 6):
        f, d = int(frente[i:i+2], 16), int(fondo[i:i+2], 16)
        out += "%02X" % int(round(f * alpha + d * (1 - alpha)))
    return out


LITERAL = re.compile(r"Color\(0x([0-9A-Fa-f]{8})\)")
TOKEN = re.compile(r"FoodTheme\.colors\.(\w+)")
NOMBRADO = re.compile(r"\b(OrangePrimary|OrangeLight|OrangeDark|StarYellow|SuccessGreen|ErrorRed|Color\.White|Color\.Black)\b")
ALPHA = re.compile(r"\.copy\(\s*alpha\s*=\s*([0-9.]+)f?\s*\)")
# Fondo de verdad. `contentColor` NO entra: es el color del contenido, no del fondo.
#
# ⚠️ `Surface\(\s*color\s*=` solo caza `Surface(color = X)` TODO EN UNA LINEA, y asi no
# se escribe casi nunca. Lo normal es:
#
#     Surface(
#         shape = RoundedCornerShape(20.dp),
#         color = OrangePrimary
#     ) {
#
# Con solo este patron el script se perdia CATORCE pastillas y chips de texto blanco
# sobre el naranja de marca -- la nota "★ 10,0" del feed y del detalle, el chip de
# categoria, el banner de reto, dos pastillas de racha... -- y daba "0 criticos"
# mientras estaban ahi, a la vista, en la primera pantalla de la app. Por eso ahora
# hay ademas un seguimiento de la lista de argumentos de `Surface(` (ver SURFACE_ABRE
# y el uso en `analiza`): dentro de ella, un `color =` suelto ES el fondo.
FONDO = re.compile(r"(containerColor\s*=|Surface\(\s*color\s*=|\.background\()")
SURFACE_ABRE = re.compile(r"\bSurface\s*\(")
# ⚠️ El `containerColor` de un `Scaffold` NO es el fondo de lo que va en sus slots.
# `Scaffold(containerColor = background, topBar = { ... })` pinta el cuerpo, pero los
# iconos del `topBar` van sobre la cabecera -- en el perfil, sobre un degradado naranja.
# Emparejarlos daba cuatro "blanco sobre casi blanco, contraste 1,05" que son mentira.
SCAFFOLD_ABRE = re.compile(r"\bScaffold\s*\(")
COLOR_SUELTO = re.compile(r"^\s*color\s*=")
# Marca para silenciar un caso deliberado, en la misma linea o en la de encima:
#     // contraste-ok: es el logotipo, y WCAG exime los logotipos
CONTRASTE_OK = re.compile(r"//\s*contraste-ok")
PINTA_TEXTO = re.compile(r"\b(color|tint)\s*=")
GRANDE = re.compile(r"fontSize\s*=\s*(\d+)\.sp")
NEGRITA = re.compile(r"FontWeight\.(Bold|SemiBold|ExtraBold|Black)")
NUEVO_BLOQUE = re.compile(r"^\s*(@Composable|(private\s+)?fun\s+\w+)")

# ── Chips: FilterChip / AssistChip / InputChip ────────────────────────────────
#
# ⚠️ Punto ciego que este script tuvo desde el principio y que tapaba cinco chips de
# blanco sobre el naranja de marca (2,84). Dos motivos, los dos tontos:
#
#   a) En la forma de una línea --
#          filterChipColors(selectedContainerColor = OrangePrimary, selectedLabelColor = Color.White)
#      -- FONDO caza `containerColor =` dentro de `selectedContainerColor`, se guarda
#      OrangePrimary como fondo y se hace `continue`. El texto de ESA MISMA línea no se
#      mira nunca, porque el bucle da por hecho que el fondo y el texto van en líneas
#      distintas.
#   b) En la forma de dos líneas, PINTA_TEXTO busca `color =` en minúscula y aquí pone
#      `selectedLabelColor =`, con C mayúscula. No caza.
#
# Un par declarado así no necesita NADA de la maquinaria de bloques ni de niveles de
# llave: el autor ha dicho en el mismo sitio cuál es el fondo y cuál la etiqueta. Se
# resuelven los dos lados y se mide, y punto.
CHIP_FONDO = re.compile(r"\b(disabledSelected|selected|disabled)?ContainerColor\s*=")
CHIP_TEXTO = re.compile(r"\b(disabledSelected|selected|disabled)?LabelColor\s*=")
VENTANA_CHIP = 6      # líneas que el fondo de un chip sigue valiendo


def hay_marca(lineas, n):
    """¿Hay un `// contraste-ok` en la línea n (1-based) o hasta 8 por encima?

    ⚠️ Mira hasta 8 líneas hacia arriba, no una. La primera versión solo miraba la
    inmediatamente anterior y las marcas no suprimían nada: un motivo que merezca
    escribirse nunca cabe en una línea, y el comentario acaba a cuatro o cinco del
    sitio marcado. Se corta al llegar a una línea que no sea comentario, para que una
    marca no se escape y silencie el bloque siguiente.
    """
    if CONTRASTE_OK.search(lineas[n - 1]):
        return True
    k = n - 2
    while k >= 0 and n - k <= 8:
        anterior = lineas[k].strip()
        if CONTRASTE_OK.search(anterior):
            return True
        if anterior and not anterior.startswith(("//", "*", "/*")):
            break
        k -= 1
    return False


def resuelve(txt, modo):
    """(hex, etiqueta, es_token) del primer color de `txt`, o None."""
    m = LITERAL.search(txt)
    if m:
        return m.group(1).upper(), "0x" + m.group(1).upper(), False
    m = TOKEN.search(txt)
    if m and m.group(1) in TOKENS:
        return TOKENS[m.group(1)][modo].upper(), m.group(1), True
    m = NOMBRADO.search(txt)
    if m:
        return FIJOS_TEMA[m.group(1)].upper(), m.group(1), False
    return None


def analiza(ruta, modo):
    lineas = io.open(ruta, encoding="utf-8", errors="replace").read().split("\n")
    fondo = None   # (hex, linea, etiqueta, es_token, nivel)
    salida = []
    nivel = 0
    # Parentesis abiertos de un `Surface(` cuya lista de argumentos seguimos leyendo.
    # Mientras sea > 0, un `color =` suelto es el fondo del Surface.
    en_surface = 0
    en_scaffold = 0   # ver SCAFFOLD_ABRE
    chip_fondo = None  # (hex, linea, etiqueta) del ...ContainerColor de un chip
    for n, linea in enumerate(lineas, 1):
        if NUEVO_BLOQUE.match(linea):
            fondo = None
            chip_fondo = None
        if linea.strip().startswith("//"):
            continue
        sin_txt_par = re.sub(r'"(\\.|[^"\\])*"', '""', linea)
        if SCAFFOLD_ABRE.search(sin_txt_par):
            en_scaffold = 12      # lineas durante las que se ignora un containerColor
        elif en_scaffold:
            en_scaffold -= 1
        if SURFACE_ABRE.search(sin_txt_par):
            # desde el `Surface(` hasta el final de la linea
            resto = sin_txt_par[sin_txt_par.index("Surface") :]
            en_surface = max(0, resto.count("(") - resto.count(")"))
        elif en_surface:
            en_surface = max(0, en_surface + sin_txt_par.count("(") - sin_txt_par.count(")"))
        # Profundidad de llaves al EMPEZAR la linea. Un fondo declarado en
        # `Button(colors = ...)` solo vale dentro del bloque que viene detras: cuando
        # las llaves vuelven a su nivel, el `Text` siguiente ya esta sobre el fondo de
        # la pantalla, no sobre el boton. Sin esto salian once falsos positivos y una
        # herramienta que siempre miente no la ejecuta nadie.
        nivel_al_entrar = nivel
        sin_texto = re.sub(r'"(\\.|[^"\\])*"', '""', linea)
        nivel += sin_texto.count("{") - sin_texto.count("}")
        # ⚠️ El fondo NO se puede invalidar por nivel hasta que su bloque ha ABIERTO.
        #
        # Con `Surface(color = X) {` todo en una linea, la llave entra en la misma
        # linea del fondo y el `Text` de dentro ya esta un nivel mas abajo: la
        # comprobacion funciona. Pero con la forma normal
        #
        #     Surface(
        #         color = OrangePrimary
        #     ) {
        #
        # el fondo se declara ANTES de la llave, asi que en la linea `) {` el nivel
        # todavia no ha subido, `nivel_al_entrar <= fondo[4]` sale cierto y el fondo se
        # tiraba a la basura justo antes de llegar al texto. Ese era el motivo real de
        # que el script no viera catorce pastillas blancas sobre naranja. `abierto`
        # (fondo[5]) aguanta el fondo vivo hasta que su bloque empieza de verdad.
        if fondo:
            ya_abierto = fondo[5]          # abierto ANTES de esta linea
            if n - fondo[1] > VENTANA:
                fondo = None
            elif ya_abierto and nivel_al_entrar <= fondo[4]:
                # el bloque se cerro: lo que venga ya no esta sobre este fondo
                fondo = None
            elif not ya_abierto and (nivel > fondo[4] or "{" in sin_texto):
                # esta linea es la que abre el bloque (`) {`). Se marca abierto, pero el
                # nivel NO se comprueba hasta la siguiente: aqui `nivel_al_entrar` sigue
                # valiendo lo de antes de la llave y caducaria el fondo recien puesto.
                #
                # F18: el `or "{" in sin_texto` cubre la forma con las llaves
                # COMPENSADAS, que es la que fallaba:
                #
                #     Button(
                #         colors = ButtonDefaults.buttonColors(containerColor = X)
                #     ) { Text(...) }
                #
                # Ahi `nivel` no sube, asi que sin esto el fondo no se marcaba abierto
                # y tampoco se podia cerrar por nivel: se quedaba vivo hasta caducar por
                # VENTANA lineas y se le colgaba a todo lo que viniera detras. En la
                # pantalla 18 eso fueron cuatro falsos criticos. Marcandolo abierto aqui,
                # el contenido de ESTA linea si se mide sobre el fondo del boton, y en la
                # siguiente `nivel_al_entrar <= fondo[4]` lo cierra, que es lo correcto:
                # un bloque de una sola linea empieza y acaba en esa linea.
                fondo = fondo[:5] + (True,)
        # Par explícito fondo/etiqueta de un chip (ver CHIP_FONDO). Va aquí, después del
        # recuento de llaves y antes del seguimiento genérico de fondos: la línea se
        # consume, porque ni el fondo ni la etiqueta de un chip tienen que entrar en esa
        # maquinaria -- que es justo lo que los perdía.
        mf, mt = CHIP_FONDO.search(linea), CHIP_TEXTO.search(linea)
        if mf or mt:
            if mf:
                # Si los dos van en la misma línea, el fondo acaba donde empieza la
                # etiqueta; si no, hasta el final.
                fin = mt.start() if (mt and mt.start() > mf.start()) else len(linea)
                r = resuelve(linea[mf.end():fin], modo)
                chip_fondo = (r[0], n, r[1]) if r else None
            if mt and chip_fondo and n - chip_fondo[1] <= VENTANA_CHIP:
                r = resuelve(linea[mt.end():], modo)
                if r:
                    hexa, etq, _ = r
                    a = ALPHA.search(linea[mt.end():])
                    if a:
                        hexa = mezcla(hexa, chip_fondo[0], float(a.group(1)))
                        etq += " @%s" % a.group(1)
                    # La etiqueta de un chip es `labelLarge`: 14sp normal. Umbral 4,5.
                    c = contraste(hexa, chip_fondo[0])
                    # Siempre crítico: `resuelve` solo devuelve valores conocidos, así
                    # que de este par se saben los dos lados. No hay nada que adivinar.
                    if c < AA_NORMAL and hexa != chip_fondo[0] and not hay_marca(lineas, n):
                        salida.append((n, chip_fondo[1], chip_fondo[2], etq, c, AA_NORMAL, True))
                chip_fondo = None
            continue
        es_fondo = FONDO.search(linea) or (en_surface and COLOR_SUELTO.match(linea))
        if es_fondo and en_scaffold and "containerColor" in linea:
            continue
        if es_fondo:
            r = resuelve(linea, modo)
            if r:
                hexa, etq, es_tok = r
                a = ALPHA.search(linea)
                if a:
                    hexa = mezcla(hexa, TOKENS["background"][modo].upper(), float(a.group(1)))
                    etq += " @%s" % a.group(1)
                fondo = (hexa, n, etq, es_tok, nivel_al_entrar, False)
            continue
        if not fondo or not PINTA_TEXTO.search(linea):
            continue
        if not ("Text(" in linea or "Icon" in linea or "tint" in linea
                or re.search(r"^\s*color\s*=", linea)):
            continue
        r = resuelve(linea, modo)
        if not r:
            continue
        hexa, etq, txt_es_token = r
        a = ALPHA.search(linea)
        if a:
            hexa = mezcla(hexa, fondo[0], float(a.group(1)))
            etq += " @%s" % a.group(1)
        if hexa == fondo[0]:
            continue
        tam = GRANDE.search(linea)
        sp = int(tam.group(1)) if tam else 14
        # ⚠️ Un ICONO no es texto: WCAG le pide 3,0, no 4,5. El docstring de arriba ya lo
        # decia desde el principio, pero el codigo no lo hacia: como un `Icon(tint = ...)`
        # no lleva `fontSize`, caia en el 14sp por defecto y se le exigia 4,5. Eso convertia
        # en "fallo" cada icono gris sobre un circulo gris que en realidad cumple.
        # Un indicador de progreso tampoco es texto: es un gráfico, umbral 3,0. Sin esto
        # se le exigían 4,5 a una barra de 3dp y a un spinner, que no se leen.
        es_icono = ("Icon" in linea or "tint" in linea
                    or "ProgressIndicator" in linea)
        if es_icono:
            umbral = AA_GRANDE
        else:
            umbral = AA_GRANDE if (sp >= 18 or (sp >= 14 and NEGRITA.search(linea))) else AA_NORMAL
        c = contraste(hexa, fondo[0])
        # Alta confianza, dos casos distintos:
        #
        #  a) fondo escrito a mano y texto que SI cambia con el tema -> uno de los dos
        #     modos va a fallar casi siempre. Es el patron original de este script.
        #  b) fondo Y texto los dos de valor CONOCIDO (un token, un color de marca o un
        #     literal). Aqui no hay nada que adivinar: el contraste es el que es, en los
        #     dos temas. Esto antes caia en el saco de "ruido" y por eso el script decia
        #     "0 criticos" con catorce pastillas blancas sobre naranja en pantalla. Un
        #     par del que se saben los dos lados no es ruido: es una medicion.
        conocidos = (fondo[3] or fondo[2].startswith("0x") or fondo[2] in FIJOS_TEMA)
        conocidos = conocidos and (txt_es_token or etq.startswith("0x") or etq in FIJOS_TEMA)
        critico = ((not fondo[3]) and txt_es_token) or conocidos
        # Escape para los casos deliberados (un logotipo, que WCAG exime).
        if hay_marca(lineas, n):
            critico = False
        if c < umbral:
            salida.append((n, fondo[1], fondo[2], etq, c, umbral, critico))
    return salida


def tabla_tokens():
    print("=" * 74)
    print("  1. TOKENS DEL TEMA ENTRE SI  (exacto: sale de Color.kt)")
    print("=" * 74)
    malos = 0
    for modo, etiqueta in ((0, "claro"), (1, "oscuro")):
        print("\n  tema %s" % etiqueta)
        for texto, fnd in itertools.product(TEXTOS_TOKEN, FONDOS_TOKEN):
            c = contraste(TOKENS[texto][modo], TOKENS[fnd][modo])
            marca = "ok " if c >= AA_NORMAL else ("~  " if c >= AA_GRANDE else "MAL")
            if c < AA_NORMAL:
                malos += 1
            print("    %s  %-14s sobre %-14s %5.2f" % (marca, texto, fnd, c))
    print("\n  pares de acento suave (fondo de tarjeta destacada y su texto)")
    for modo, etiqueta in ((0, "claro"), (1, "oscuro")):
        print("\n  tema %s" % etiqueta)
        for texto, fnd in PARES_ACENTO:
            c = contraste(TOKENS[texto][modo], TOKENS[fnd][modo])
            marca = "ok " if c >= AA_NORMAL else ("~  " if c >= AA_GRANDE else "MAL")
            if c < AA_NORMAL:
                malos += 1
            print("    %s  %-19s sobre %-14s %5.2f" % (marca, texto, fnd, c))
    print("\n  (ok = pasa AA para texto normal; ~ = solo vale para texto grande;"
          " MAL = no llega ni a eso)")
    return malos


def main():
    todo = "--todo" in sys.argv
    col = io.open(os.path.join(FUENTES, "ui/theme/Color.kt"), encoding="utf-8").read().upper()
    for nombre, hexa in FIJOS_TEMA.items():
        if not nombre.startswith("Color.") and ("0X" + hexa) not in col:
            print("AVISO: %s ya no vale 0x%s en Color.kt -- actualiza este script" % (nombre, hexa))
    for nombre, (claro, oscuro) in TOKENS.items():
        for v in (claro, oscuro):
            if v in ("FF000000", "FFFFFFFF"):
                continue   # se escriben Color.Black / Color.White en Theme.kt
            if ("0X" + v) not in col:
                print("AVISO: %s=0x%s no esta en Color.kt -- actualiza este script" % (nombre, v))

    tabla_tokens()

    print("\n" + "=" * 74)
    print("  2. FONDO FIJO + TEXTO DEL TEMA  (el patron que rompe en un modo)")
    print("=" * 74)
    vistos, otros = [], []
    for modo, etiqueta in ((0, "CLARO"), (1, "OSCURO")):
        for base, _, ficheros in os.walk(FUENTES):
            if "/ui/theme" in base.replace("\\", "/"):
                continue
            for f in sorted(ficheros):
                if not f.endswith(".kt"):
                    continue
                ruta = os.path.join(base, f)
                rel = os.path.relpath(ruta, RAIZ).replace("\\", "/")
                for n, fl, fe, te, c, u, critico in analiza(ruta, modo):
                    fila = (etiqueta, rel, n, fe, fl, te, c, u)
                    (vistos if critico else otros).append(fila)

    for etiqueta, rel, n, fe, fl, te, c, u in vistos:
        print("\n  [%s] %s:%d" % (etiqueta, rel, n))
        print("      texto %s  sobre fondo fijo %s (linea %d)" % (te, fe, fl))
        print("      contraste %.2f  <  %.1f" % (c, u))
    if not vistos:
        print("\n  ninguno")

    print("\n  %d criticos" % len(vistos))
    if todo:
        print("\n  --- los demas pares por debajo del minimo (mas ruido) ---")
        for etiqueta, rel, n, fe, fl, te, c, u in otros:
            print("  [%s] %s:%d  %s sobre %s  %.2f < %.1f" % (etiqueta, rel, n, te, fe, c, u))
    else:
        print("  (%d pares mas por debajo del minimo, con --todo)" % len(otros))
    return 1 if vistos else 0


if __name__ == "__main__":
    sys.exit(main())
