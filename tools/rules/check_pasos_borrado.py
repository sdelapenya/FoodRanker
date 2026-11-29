#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""Vigila que `deleteUserAccount` y `retryDeletions.js` hablen el mismo idioma.

## Por que existe

`deleteUserAccount` borra por pasos y cada paso tiene una **etiqueta de texto**. Cuando
uno falla, la etiqueta se apunta en `borradosIncompletos/{uid}`, y mas tarde
`scripts/retryDeletions.js` la lee para saber que reintentar. Las dos listas se unen
**solo por esa cadena de texto**: no hay tipo, ni constante compartida, ni nada que el
compilador pueda comprobar.

El propio `retryDeletions.js` ya avisaba del riesgo en un comentario:

    "Las etiquetas son la clave que une este script con la funcion: si alli se renombra
     un paso y aqui no, ese paso dejara de reintentarse en silencio."

Y aun asi paso: el 2026-11-28 se anadieron a `deleteUserAccount` los pasos
**"bloqueos y sus espejos"** y **"dispositivos"**, y nadie toco el script de reintentos.
El aviso escrito no basto. Por eso ahora lo comprueba una maquina.

## Que cuesta un desajuste

Que un borrado a medias **no se pueda recuperar**. Y el paso mas sensible es justo uno de
los dos que faltaban: `dispositivos` guarda tokens FCM, que son dato personal y lo que el
borrado de cuenta promete eliminar.

No puede no haber duplicacion: `retryDeletions.js` arranca Admin con sus propias
credenciales, asi que importar `lib/index.js` dispararia un segundo `initializeApp`.

## Uso

    python -I tools/rules/check_pasos_borrado.py

Devuelve 0 si las dos listas coinciden, 1 si no.
"""

import io
import os
import re
import sys

RAIZ = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
FUNCION = os.path.join(RAIZ, "functions", "src", "index.ts")
SCRIPT = os.path.join(RAIZ, "functions", "scripts", "retryDeletions.js")

# await step("etiqueta", ...)
PASO = re.compile(r'\bstep\(\s*"([^"]+)"')


def etiquetas_de_la_funcion(ruta):
    texto = io.open(ruta, encoding="utf-8", errors="replace").read()
    return [m.group(1) for m in PASO.finditer(texto)]


def etiquetas_del_script(ruta):
    """Claves de primer nivel del objeto que devuelve `pasosPara`.

    Se delimita al cuerpo de `pasosPara` para no recoger de paso cualquier otra cadena
    con dos puntos que haya en el fichero.
    """
    texto = io.open(ruta, encoding="utf-8", errors="replace").read()
    ini = texto.find("function pasosPara(")
    if ini == -1:
        print("MAL: no se encuentra `function pasosPara(` en " + ruta)
        sys.exit(1)
    fin = texto.find("\n}", ini)
    cuerpo = texto[ini:fin if fin != -1 else len(texto)]
    # Solo las claves con la indentacion del primer nivel del objeto (4 espacios).
    return [m.group(1) for m in re.finditer(r'^    "([^"]+)":', cuerpo, re.M)]


def main():
    de_la_funcion = etiquetas_de_la_funcion(FUNCION)
    del_script = etiquetas_del_script(SCRIPT)

    print("")
    print("  deleteUserAccount ... %d pasos" % len(de_la_funcion))
    print("  retryDeletions.js ... %d pasos" % len(del_script))
    print("")

    repetidas = [e for e in set(de_la_funcion) if de_la_funcion.count(e) > 1]
    sin_reintento = [e for e in de_la_funcion if e not in del_script]
    sobrantes = [e for e in del_script if e not in de_la_funcion]

    for etiqueta in de_la_funcion:
        marca = "ok " if etiqueta in del_script else "MAL"
        print("    %s  %s" % (marca, etiqueta))

    problemas = 0

    if sin_reintento:
        problemas += len(sin_reintento)
        print("")
        print("  PASOS QUE NO SE PODRAN REINTENTAR (estan en la funcion y no en el script):")
        for e in sin_reintento:
            print("    - " + e)
        print("    Si uno de estos falla, queda anotado en borradosIncompletos y la")
        print("    herramienta de recuperacion no sabra que hacer con el.")

    if sobrantes:
        problemas += len(sobrantes)
        print("")
        print("  PASOS DE MAS EN EL SCRIPT (ya no existen en la funcion):")
        for e in sobrantes:
            print("    - " + e)
        print("    O se renombro el paso y aqui quedo el nombre viejo, o sobra.")

    if repetidas:
        problemas += len(repetidas)
        print("")
        print("  ETIQUETAS REPETIDAS en deleteUserAccount: " + ", ".join(repetidas))
        print("    Dos pasos con el mismo nombre se pisan al anotarse y al reintentarse.")

    print("")
    if problemas == 0:
        print("  OK: los %d pasos coinciden en los dos ficheros." % len(de_la_funcion))
        return 0
    print("  %d DESAJUSTE(S)." % problemas)
    return 1


if __name__ == "__main__":
    sys.exit(main())
