# -*- coding: utf-8 -*-
"""El interruptor de banco de Crashlytics sigue entero.

Por que existe este comprobador
-------------------------------
Una build de RELEASE instalada en el emulador ENCIENDE la recogida de Crashlytics
(`setCrashlyticsCollectionEnabled` persiste su valor), asi que lo que se provoca a
proposito en una prueba acaba en la Crashlytics de PRODUCCION. Paso de verdad: el ANR
de `FirestoreCache.aplicar` del 17-12-2026 venia de `Sdk_gphone64_x86_64` y de la
1.14 (31), una version que nunca se publico.

`-PfoodrankerBench=true` apaga la recogida en esas builds. El peligro de un
interruptor asi NO es olvidarse de encenderlo, es olvidarse de apagarlo: un AAB
publicado sin Crashlytics no avisa de nada y nadie lo notaria en meses. Por eso hay
una red de seguridad que hace fallar el build del AAB si la propiedad esta puesta.

Esto comprueba que las TRES piezas siguen ahi. Quitar cualquiera deja el sistema
silenciosamente roto en uno de los dos sentidos.
"""
import io, re, sys

GRADLE = "app/build.gradle.kts"
APP    = "app/src/main/java/com/app/foodranker/FoodRankerApp.kt"

def lee(p):
    return io.open(p, encoding="utf-8", errors="replace").read()

fallos = []
g = lee(GRADLE)
a = lee(APP)

# 1) La propiedad se lee y alimenta el campo BuildConfig.
if not re.search(r'val\s+esBanco\s*=.*gradleProperty\(\s*"foodrankerBench"\s*\)', g):
    fallos.append('%s: falta `val esBanco = providers.gradleProperty("foodrankerBench")...`' % GRADLE)
if not re.search(r'buildConfigField\(\s*"boolean"\s*,\s*"BANCO"\s*,\s*esBanco\.toString\(\)\s*\)', g):
    fallos.append('%s: falta `buildConfigField("boolean", "BANCO", esBanco.toString())`' % GRADLE)

# 2) La red de seguridad: el AAB no se puede construir con la propiedad puesta.
#    Se exige que la condicion mire `esBanco` Y el nombre de la tarea, y que lance.
guardia = re.search(
    r'if\s*\(\s*esBanco\s*&&\s*gradle\.startParameter\.taskNames[^\)]*"bundle"[^{]*\{(.*?)\n\}',
    g, re.S)
if not guardia:
    fallos.append('%s: falta la red de seguridad que mira `esBanco` y las tareas `bundle`' % GRADLE)
elif "throw" not in guardia.group(1):
    fallos.append('%s: la red de seguridad existe pero NO lanza; el AAB saldria sin Crashlytics' % GRADLE)

# 3) La app respeta las dos condiciones.
llamada = re.search(r'setCrashlyticsCollectionEnabled\(([^)]*)\)', a, re.S)
if not llamada:
    fallos.append('%s: no se llama a setCrashlyticsCollectionEnabled' % APP)
else:
    arg = " ".join(llamada.group(1).split())
    if "!BuildConfig.DEBUG" not in arg:
        fallos.append('%s: la llamada no mira `!BuildConfig.DEBUG` (arg: %s)' % (APP, arg))
    if "!BuildConfig.BANCO" not in arg:
        fallos.append('%s: la llamada no mira `!BuildConfig.BANCO` (arg: %s)' % (APP, arg))

if fallos:
    print("Interruptor de banco de Crashlytics ROTO:")
    for f in fallos:
        print("   " + f)
    sys.exit(1)

print("Interruptor de banco de Crashlytics entero: propiedad, campo BANCO, red del AAB y las dos condiciones en la app.")
