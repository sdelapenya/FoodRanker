# -*- coding: utf-8 -*-
"""Comprueba que nadie construye un User con `name` y sin `nameLower`.

## Por que existe

La busqueda de personas NO consulta `name`: consulta `orderBy("nameLower")`. Firestore
ordena las cadenas por bytes, asi que "S" (0x53) va antes que cualquier minuscula y un
prefijo en minusculas no casaria nunca con un nombre capitalizado. De ahi el campo espejo.

Eso tiene dos consecuencias que no se ven leyendo el codigo de al lado:

  * un User escrito SIN `nameLower` nace con "" (el valor por defecto del modelo), y
  * la regla `allow create` de `users` lo acepta: `nameLower` esta en el `hasOnly` pero
    NADIE lo valida contra `name.lower()`.

O sea que la ficha se crea tan campante y queda invisible en la busqueda, sin error, sin
aviso y sin nada que lo delate hasta que alguien se queja de que no le encuentran.

## El fallo real que lo motiva

El 15 de diciembre de 2026, `TerminosViewModel.fichaDeRespaldo()` -- escrita dos dias
DESPUES de anadir `nameLower` -- construia el User sin el campo. No llego a produccion
porque ese camino no es alcanzable hoy, pero el fallo estaba escrito y ningun comprobador
lo veia. Esto es ese comprobador.

## Que exige

Toda construccion `User(` que fije `name =` tiene que fijar tambien `nameLower =`, salvo
que lleve encima un comentario `// namelower-ok: <razon>`. La marca no es un interruptor
para callar al comprobador: es una razon escrita que alguien puede leer y discutir -- por
ejemplo "no se escribe en Firestore, es solo para pintar". Una marca sin texto detras se
rechaza.

## Como se comprobo que sirve

No basta con que diga "0 sin cubrir" sobre el codigo bueno: eso lo dice tambien un script
que no mire nada. Se le quito a mano el `nameLower` a `AuthRepository` y a
`TerminosViewModel`, por separado, y senalo los dos. Ver `REVISION_UI.md`.
"""
import io
import os
import re
import sys

RAIZ = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..')
FUENTES = os.path.join(RAIZ, 'app', 'src', 'main', 'java')

MARCA = re.compile(r'//\s*namelower-ok:\s*(\S.*)$')


def bloques_user(texto):
    """Devuelve (linea_inicio, cuerpo) de cada construccion `User(` equilibrando parentesis.

    Hay que equilibrar y no cortar por lineas: una construccion ocupa varias lineas y
    puede llevar llamadas con parentesis dentro (`?: "Usuario"`, `.lowercase()`).
    """
    fuera = []
    for m in re.finditer(r'\bUser\s*\(', texto):
        i = m.end() - 1          # el parentesis de apertura
        nivel = 0
        j = i
        while j < len(texto):
            c = texto[j]
            if c == '(':
                nivel += 1
            elif c == ')':
                nivel -= 1
                if nivel == 0:
                    break
            j += 1
        if nivel != 0:
            continue             # sin cerrar: no es una construccion
        fuera.append((texto.count('\n', 0, m.start()) + 1, texto[i:j + 1]))
    return fuera


def main():
    fallos = []
    marcados = []
    revisados = 0

    for base, _, ficheros in os.walk(FUENTES):
        for f in ficheros:
            if not f.endswith('.kt'):
                continue
            ruta = os.path.join(base, f)
            texto = io.open(ruta, encoding='utf-8').read()
            if 'User(' not in texto:
                continue
            lineas = texto.split('\n')
            for n, cuerpo in bloques_user(texto):
                # Solo interesan las que fijan el nombre. `User(id = doc.id)` es un hueco
                # para pintar algo donde falta el documento, no una ficha.
                if not re.search(r'\bname\s*=', cuerpo):
                    continue
                revisados += 1
                if re.search(r'\bnameLower\s*=', cuerpo):
                    continue
                # Marca justa encima (hasta 6 lineas, para dejar sitio a un comentario).
                razon = None
                for k in range(max(0, n - 7), n):
                    m = MARCA.search(lineas[k])
                    if m and m.group(1).strip():
                        razon = m.group(1).strip()
                rel = os.path.relpath(ruta, RAIZ).replace('\\', '/')
                if razon:
                    marcados.append((rel, n, razon))
                else:
                    fallos.append((rel, n))

    print('construcciones de User que fijan `name`: %d' % revisados)
    if marcados:
        print('con marca `namelower-ok` (%d):' % len(marcados))
        for r, n, razon in marcados:
            print('   %s:%d  -> %s' % (r, n, razon))
    if fallos:
        print()
        print('*** %d construccion(es) fijan `name` y NO `nameLower`:' % len(fallos))
        for r, n in fallos:
            print('   %s:%d' % (r, n))
        print()
        print('Esa ficha nace con nameLower="" y queda INVISIBLE en la busqueda de')
        print('personas, sin error ninguno. Anade `nameLower = <lo mismo>.lowercase()`,')
        print('o un comentario `// namelower-ok: <razon>` encima si de verdad no se')
        print('escribe en Firestore.')
        return 1

    print('OK: ninguna construccion de User se deja `nameLower`.')
    return 0


if __name__ == '__main__':
    sys.exit(main())
