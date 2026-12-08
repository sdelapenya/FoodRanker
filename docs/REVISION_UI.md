# Revisión de UI pantalla a pantalla — v30 (1.13)

Empezada el 2026-12-08. Banco de pruebas: emulador `FoodRanker_Test` a **720×1640,
densidad 320, barra de tres botones** — la geometría real del Redmi, no la del emulador por
defecto, que es más alto y ya ocultó un fallo durante dos versiones.

Capturas en el directorio de trabajo de la sesión (`scratchpad/caps`). **No se copian al
repo**: son material de trabajo, no documentación.

Estado: `⬜ pendiente` · `🔍 en revisión` · `✅ cerrada`

---

## Orden de revisión

| # | Pantalla | Captura | Estado |
|---|---|---|---|
| 1 | Entrada (`AuthScreen`) | `01_auth.png` | 🔍 cambios hechos, **sin ver todavía** |
| 2 | Inicio · Top (`DiscoverScreen`) | `10_inicio.png` | ⬜ |
| 3 | Inicio · Cerca | `11_inicio_cerca.png` | ⬜ |
| 4 | Inicio · Siguiendo | `12_inicio_siguiendo.png` | ⬜ |
| 5 | Explorar · Platos (`ExploreScreen`) | `14_explorar.png` | ⬜ |
| 6 | Explorar · Personas | `34_explorar_personas.png` | ⬜ |
| 7 | Explorar · cuadrícula y orden | `38`, `39` | ⬜ |
| 8 | Detalle de plato (`PlateDetailScreen`) | `32`, `29`, `30` | ⬜ |
| 9 | Publicar plato (`AddPlateScreen`) | `26`, `27` | ⬜ |
| 10 | Qué pido aquí (`NearbyDishesScreen`) | `16`, `17` | ⬜ |
| 11 | Liga semanal (`LeagueScreen`) | `18_liga.png` | ⬜ |
| 12 | Notificaciones (`NotificationsScreen`) | `13_notificaciones.png` | ⬜ |
| 13 | Mi perfil (`ProfileScreen`) | `19`–`22` | ⬜ |
| 14 | Editar perfil | `25_editar_perfil.png` | ⬜ |
| 15 | Perfil ajeno | `35`, `36` | ⬜ |
| 16 | Seguidores / Siguiendo (`FollowListScreen`) | `37_seguidores.png` | ⬜ |
| 17 | Invita amigos (`ReferralScreen`) | `23_invita_amigos.png` | ⬜ |
| 18 | Usuarios bloqueados (`BloqueadosScreen`) | `24_bloqueados.png` | ⬜ |
| 19 | Idioma | `40_idioma.png` | ⬜ |
| 20 | Términos de Servicio (`TermsOfServiceScreen`) | `02_terminos.png` | ⬜ |
| 21 | Política de Privacidad (`PrivacyPolicyScreen`) | `03_privacidad.png` | ⬜ |
| 22 | **Onboarding** (`OnboardingScreen`) | ⚠️ sin captura | ⬜ |
| 23 | **Splash** (`SplashScreen`) | ⚠️ sin captura | ⬜ |
| 24 | **Aceptar términos** (`AceptarTerminosScreen`) | ⚠️ sin captura | ⬜ |

⚠️ **Las tres últimas solo salen en un arranque limpio**, y para verlas hay que borrar los
datos de la app, lo que cierra la sesión. Se dejan para el final, cuando ya no haga falta
estar dentro. Si no se llegan a capturar, se revisan leyendo el código.

---

## Fallos detectados antes de empezar

Vistos de pasada al hacer las capturas, **sin analizar todavía**. Cada uno se trata al
llegar a su pantalla, no antes.

### F1 · El título del plato sale dos veces, y la primera ocupa seis líneas
**Pantalla 8 · Detalle de plato** — `29_detalle_plato.png`

La barra superior pinta el nombre completo (*"Nachos con jalapeños, salsa de guacamole,
verduras, carne picada y más salsas"*) en **seis líneas**, y se come un cuarto de la
pantalla. Justo debajo, la tarjeta lo repite **entero otra vez**. Dos veces lo mismo antes
de llegar a un solo dato útil.

### F2 · El botón de "Editar perfil" queda cortado por la barra de navegación
**Pantalla 14 · Editar perfil** — `25_editar_perfil.png`

De la pastilla naranja del fondo solo se ve la mitad superior. Huele a `navigationBars`
sin aplicar en el `BottomSheet`. ⚠️ Comprobar si pasa igual con navegación por gestos: con
tres botones la barra ocupa más, y es justo el caso que el emulador por defecto no
reproduce.

### F3 · "Likes dados" y "Valoraciones dadas" se cortan por abajo
**Pantalla 13 · Mi perfil** — `19_perfil.png`

En la tarjeta de estadísticas, la segunda línea de las etiquetas (*"dados"*, *"dadas"*)
queda partida por el borde inferior de la tarjeta.

### F4 · El primer plato del feed empieza al 40% de la pantalla
**Pantalla 2 · Inicio · Top** — `10_inicio.png`

Antes del contenido van tres bloques: la misión diaria, el contador de la liga y un aviso
de platos nuevos. El contenido por el que se abre la app queda debajo de todo eso.

### F5 · "Qué pido aquí" se contradice consigo misma
**Pantalla 10 · Qué pido aquí** — `17_locales_cercanos.png`

El titular dice *"Nada puntuado por aquí todavía"* y justo debajo lista cuatro locales
bajo *"Locales cerca de ti"*. El titular habla de **platos** y la lista de **locales**, y
leído de corrido parece un fallo.

---

## Hallazgos nuevos, encontrados al revisar el código

### ✅ F6 · La "G" de Google es una letra, no el logotipo — RESUELTO 2026-12-08
**Pantalla 1 · Entrada** — `AuthScreen.kt`, en el botón de Google

```kotlin
Text("G", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4285F4))
```

Es una **letra G en la tipografía de la app, pintada de azul**, no el logotipo de Google.
Las directrices de marca de *Sign in with Google* exigen el logotipo oficial de cuatro
colores. No es solo estética: es la clase de cosa por la que Google puede marcar una
ficha.

**Resuelto:** nuevo `app/src/main/res/drawable/ic_google_g.xml` con los cuatro trazos
oficiales (#4285F4, #34A853, #FBBC05, #EA4335), pintado con `Image` y no con `Icon`
—`Icon` aplica tinte y lo dejaría monocromo, que sería incumplir otra vez—.

⚠️ El drawable es propio y no de la librería **porque el proyecto migró a Credential
Manager**, que no trae los assets del botón que sí traía `play-services-auth`. Y depender
de un recurso interno de una librería es frágil: no es API pública.

### ✅ F7 · El naranja del final del degradado no admite texto blanco legible — RESUELTO 2026-12-08
**Pantalla 1 · Entrada** — `AuthScreen.kt`, el `Brush.verticalGradient`

Medido con la fórmula de WCAG sobre el tono real a cada altura:

| | contraste |
|---|---|
| Enlaces legales, blanco 55% (como estaban) | **1,98:1** |
| Blanco 80% (lo que propuse primero, **insuficiente**) | 2,71:1 |
| Blanco sólido (aplicado) | **3,42:1** |
| Blanco sólido sobre `OrangePrimary` puro | **2,84:1** ← techo |

⚠️ **El problema no es la opacidad, es el color de fondo.** `OrangePrimary` (#FF6B35) es
tan claro que ni el blanco sólido llega al 3:1 encima. Para pasar el 4,5:1 de texto normal
habría que oscurecer el final del degradado hasta ~#CC4414, que da 4,77:1.

**Resuelto:** el último tono del degradado pasa de `OrangePrimary` (#FF6B35) a **#CC4414**,
el naranja más vivo que aguanta el 4,5:1. Con él, todas las posiciones pasan con margen:

| posición | tono real | blanco |
|---|---|---|
| subtítulo | #B83B0F | 5,72:1 |
| pastillas | #C13E11 | 5,30:1 |
| "entrar con correo" | #C64112 | 5,04:1 |
| enlaces legales | #C84213 | 4,95:1 |
| borde inferior | #CC4414 | 4,77:1 |

⚠️ **`OrangePrimary` NO se ha tocado.** Es el color de marca de toda la app, y en el resto
de sitios lleva texto **negro** encima: el propio `check_contrast.py` da `onOrange sobre
orange = 7,41:1`. El token está bien; lo que estaba mal era poner blanco encima. Cambiarlo
globalmente para arreglar una pantalla habría roto las demás, así que el tono oscuro vive
solo en el `Brush` de `AuthScreen`.

### F8 · La entrada tarda 1,6 s en terminar de aparecer
**Pantalla 1 · Entrada** — cadena de `AnimatedVisibility`

Los retardos se encadenan: 400 ms la descripción, 550 las pastillas, 650 el botón de
Google, 750 el de correo, 800 los enlaces legales — más 800 ms de fundido cada uno. La
pantalla no está quieta hasta pasado un segundo y medio, **en cada arranque**, también
para quien solo quiere pulsar y entrar. Prioridad baja.

---

## Decisiones tomadas

### Pantalla 1 · Entrada — 2026-12-08

**Aplicado:**

1. **"Entrar con correo" pasa de `TextButton` pelado a `OutlinedButton`** con borde blanco
   al 70%, texto sólido a 15sp SemiBold y `heightIn(min = 52.dp)`. Antes no parecía
   pulsable: parecía el pie del botón de Google. Y es **el único camino que no pasa por
   Google**, el del revisor de Play.
2. **Enlaces legales a blanco sólido**, 12 → 13sp, peso Medium. De 1,98:1 a 3,42:1.
3. **Fuera el `\n` forzado del subtítulo**, en los dos idiomas. El salto obligaba un corte
   tras "mundo," que, al no caber ya la primera mitad en una línea, dejaba esa palabra
   huérfana en el centro. Subtítulo también de 0,80 a 0,95 de opacidad.
4. **`verticalScroll` en la columna**, como red de seguridad: iba centrada en un `Box` sin
   scroll, así que si no cabe se recorta en silencio por los dos extremos y se pierden a
   la vez el botón de entrar y los enlaces legales.

⚠️ **NO SE HA VISTO RENDERIZADO.** Compila y `check_strings.py` pasa, pero para ver la
pantalla de entrada hay que cerrar sesión. Queda pendiente de verificar en el lote final,
junto con Onboarding, Splash y Aceptar términos, **y con el texto del sistema al 130%**
para probar de verdad el punto 4.

5. **F6 · Logotipo oficial de Google** en lugar de la letra teñida.
6. **F7 · Último tono del degradado a #CC4414**, que es la causa del problema de
   contraste, en vez de parchear opacidades contra un techo.

**Verificaciones que pasan:** `compileDebugKotlin`, `assembleDebug`, `check_strings.py`
(608/607 claves, 11/11 plurales), `check_theme_colors.py`, `check_contrast.py` (0
críticos).

**Planteado y aparcado:** las tres pastillas (*Global · Valorar · Compartir*) son verbos
sueltos que ocupan una franja entera y dicen poco — "Compartir" además no es un beneficio
para quien entra, es algo que se le pide. Y no hay forma de ver nada sin cuenta: el muro
es total. Las dos son decisiones de producto, no de layout.
