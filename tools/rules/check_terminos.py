# -*- coding: utf-8 -*-
"""Prueba la regla de ACEPTACION DE TERMINOS contra el motor REAL de Firestore.

Mismo metodo que `check_bloqueo.py`: manda `firestore.rules` a
`firebaserules.projects.test`, el evaluador que corre en produccion.
**No escribe nada en ninguna base de datos.**

## Por que hace falta probarla

El registro de "acepto los terminos" solo sirve de constancia si NO se puede falsear. La
regla deja que el propio usuario escriba su aceptacion --es su declaracion, no una
decision de moderacion como `banned` o `xp`-- pero le pone dos condiciones:

  1. La fecha tiene que ser la de AHORA (margen de un minuto por el reloj del movil).
     Sin esto, un cliente manipulado podria declarar que acepto en 2019.
  2. Version y fecha van JUNTAS. Si se pudiera cambiar solo la version, alguien
     actualizaria la version aceptada conservando una fecha vieja.

Nada de eso se puede comprobar leyendo la regla: depende de comparaciones con
`request.time`, que solo evalua el motor.

## ⚠️ El caso que no se puede quitar: crear usuario

`allow create` usa `hasOnly`, asi que **anadir un campo al modelo User sin anadirlo a esa
lista tumba TODA creacion de cuentas**. Ya paso en este proyecto con el prefijo `is` de
Kotlin. Los dos ultimos casos de aqui abajo son esa red: si alguien toca el modelo y se
olvida de la regla, fallan.

## Uso

    python -I tools/rules/check_terminos.py

Usa las credenciales de firebase-tools (`~/.config/configstore/firebase-tools.json`).
Sale 0 si pasan todos los casos, 1 si falla alguno.
"""
import io
import json
import os
import sys
import time
import urllib.parse
import urllib.request

RAIZ = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
PROYECTO = "foodranker-51270"
# Cliente publico de firebase-tools: no es un secreto, va en su codigo fuente.
CLIENT_ID = "563584335869-fgrhgmd47bqnekij5i8b5pr03ho849e6.apps.googleusercontent.com"
CLIENT_SECRET = "j9iVZfS8kkCEFUPaAeJV0sAi"

B = "/databases/(default)/documents"
A = "userA"
RUTA_A = B + "/users/userA"

VERSION = "2026-10"
AHORA_MS = int(time.time() * 1000)
# La misma marca, en el formato que pide el API (RFC3339 en UTC).
AHORA_RFC = time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime(AHORA_MS / 1000))


def token():
    ruta = os.path.expanduser("~/.config/configstore/firebase-tools.json")
    if not os.path.exists(ruta):
        print("No hay credenciales de firebase-tools. Haz `firebase login` primero.")
        sys.exit(2)
    cfg = json.load(io.open(ruta, encoding="utf-8-sig"))
    datos = urllib.parse.urlencode({
        "client_id": CLIENT_ID, "client_secret": CLIENT_SECRET,
        "refresh_token": cfg["tokens"]["refresh_token"], "grant_type": "refresh_token",
    }).encode()
    return json.load(urllib.request.urlopen("https://oauth2.googleapis.com/token", datos))["access_token"]


def auth(uid):
    return {"uid": uid, "token": {"sub": uid, "firebase": {"sign_in_provider": "password"}}}


# Un usuario tal y como esta ANTES de aceptar nada.
PERFIL = {
    "id": A, "name": "A", "photoUrl": "", "bio": "", "city": "", "website": "",
    "premium": False, "xp": 0, "level": 1, "badges": [], "banned": False,
    "referralCount": 0, "referredByUserId": "", "createdAt": 1,
    "termsAcceptedVersion": "", "termsAcceptedAt": 0,
}


def tras_aceptar(version=VERSION, cuando=None, **extra):
    """El documento como queda DESPUES de aceptar."""
    d = dict(PERFIL)
    d["termsAcceptedVersion"] = version
    d["termsAcceptedAt"] = AHORA_MS if cuando is None else cuando
    d.update(extra)
    return d


def caso(nombre, nuevo, espera, previo=PERFIL, metodo="update", quien=A):
    # ⚠️ `time` hay que darselo: en el banco de pruebas `request.time` NO existe solo, y
    # sin el la evaluacion revienta con "Property time is undefined on object". Eso
    # importa mas de lo que parece: un error de evaluacion cuenta como DENY, asi que los
    # casos que esperan denegacion pasaban en verde SIN PROBAR NADA. Un caso que espera
    # DENY y se cumple por un error de la regla es peor que un caso que falla.
    c = {"expectation": espera, "pathEncoding": "URL_ENCODED",
         "request": {"path": RUTA_A, "method": metodo, "auth": auth(quien),
                     "time": AHORA_RFC, "resource": {"data": nuevo}},
         "functionMocks": []}
    if previo is not None:
        c["resource"] = {"data": previo}
    return (nombre, c)


UN_DIA = 24 * 60 * 60 * 1000

CASOS = [
    # ── El camino bueno ───────────────────────────────────────────────────────
    caso("acepta la version vigente, con la fecha de ahora",
         tras_aceptar(), "ALLOW"),
    caso("reacepta una version nueva mas adelante",
         tras_aceptar(version="2027-03"), "ALLOW",
         previo=tras_aceptar(version="2026-10", cuando=AHORA_MS - 90 * UN_DIA)),

    # ── Antedatar: el motivo de que exista la regla ───────────────────────────
    caso("NO puede declarar que acepto hace un ano",
         tras_aceptar(cuando=AHORA_MS - 365 * UN_DIA), "DENY"),
    caso("NO puede declarar que acepto manana",
         tras_aceptar(cuando=AHORA_MS + UN_DIA), "DENY"),
    caso("un minuto de margen SI se tolera (reloj del movil)",
         tras_aceptar(cuando=AHORA_MS - 30 * 1000), "ALLOW"),

    # ── Version y fecha van juntas ────────────────────────────────────────────
    caso("NO puede cambiar la version sin tocar la fecha",
         tras_aceptar(version="2027-03", cuando=AHORA_MS - 90 * UN_DIA), "DENY",
         previo=tras_aceptar(version="2026-10", cuando=AHORA_MS - 90 * UN_DIA)),
    caso("NO puede refrescar la fecha sin la version",
         tras_aceptar(version="2026-10", cuando=AHORA_MS), "DENY",
         previo=tras_aceptar(version="2026-10", cuando=AHORA_MS - 90 * UN_DIA)),

    # ── Basura en el campo ────────────────────────────────────────────────────
    caso("NO acepta una version vacia",
         tras_aceptar(version=""), "DENY"),
    caso("NO acepta una version absurdamente larga",
         tras_aceptar(version="x" * 50), "DENY"),

    # ── Que sigan protegidos los campos que NO son suyos ──────────────────────
    caso("NO puede colar `banned` aprovechando la aceptacion",
         tras_aceptar(banned=True), "DENY"),
    caso("NO puede colar `xp` aprovechando la aceptacion",
         tras_aceptar(xp=9999), "DENY"),
    caso("otra persona NO puede aceptar por ti",
         tras_aceptar(), "DENY", quien="userB"),

    # ── ⚠️ REGRESION: LA v29, QUE ESTA EN PRODUCCION AHORA MISMO ──────────────
    #
    # Su modelo `User` no conoce los dos campos nuevos, asi que NO los manda. Si alguna
    # de las condiciones nuevas diera por hecho que existen, al desplegar estas reglas
    # dejarian de poder registrarse cuentas y de poder editarse el perfil en todos los
    # moviles instalados. Esto no se razona, se prueba.
    caso("v29 crea cuenta SIN los campos nuevos (no los conoce)",
         {k: v for k, v in PERFIL.items()
          if k not in ("termsAcceptedVersion", "termsAcceptedAt")},
         "ALLOW", previo=None, metodo="create"),
    caso("v29 edita su perfil sin tocar los terminos",
         dict(PERFIL, name="Nombre nuevo", bio="Hola"), "ALLOW"),
    caso("v29 guarda su fcmToken y su idioma",
         dict(PERFIL, fcmToken="abc123", language="es"), "ALLOW",
         previo=dict(PERFIL, fcmToken="", language="")),
    caso("un perfil YA existente sin los campos puede aceptar despues",
         dict({k: v for k, v in PERFIL.items()
               if k not in ("termsAcceptedVersion", "termsAcceptedAt")},
              termsAcceptedVersion=VERSION, termsAcceptedAt=AHORA_MS),
         "ALLOW",
         previo={k: v for k, v in PERFIL.items()
                 if k not in ("termsAcceptedVersion", "termsAcceptedAt")}),

    # ── La red del `hasOnly` en create (ver la cabecera) ──────────────────────
    caso("crear cuenta con los campos nuevos vacios",
         PERFIL, "ALLOW", previo=None, metodo="create"),
    caso("crear cuenta YA aceptada no cuela: hay una pantalla para eso",
         tras_aceptar(), "DENY", previo=None, metodo="create"),
]


def main():
    tok = token()
    fuente = io.open(os.path.join(RAIZ, "firestore.rules"), encoding="utf-8").read()
    cuerpo = {"source": {"files": [{"name": "firestore.rules", "content": fuente}]},
              "testSuite": {"testCases": [c for _, c in CASOS]}}
    peticion = urllib.request.Request(
        "https://firebaserules.googleapis.com/v1/projects/%s:test" % PROYECTO,
        data=json.dumps(cuerpo).encode(),
        headers={"Authorization": "Bearer " + tok, "Content-Type": "application/json",
                 "x-goog-user-project": PROYECTO})
    res = json.load(urllib.request.urlopen(peticion))

    mal = 0
    for (nombre, c), t in zip(CASOS, res.get("testResults", [])):
        esperado = "permite" if c["expectation"] == "ALLOW" else "deniega"
        ok = t.get("state") == "SUCCESS"
        if not ok:
            mal += 1
        print("  %-4s %-52s (esperado: %s)" % ("OK" if ok else "MAL", nombre, esperado))
        if not ok and t.get("debugMessages"):
            for m in t["debugMessages"][:3]:
                print("         %s" % str(m)[:120])
    print("\n  %d de %d" % (len(CASOS) - mal, len(CASOS)))
    return 1 if mal else 0


if __name__ == "__main__":
    sys.exit(main())
