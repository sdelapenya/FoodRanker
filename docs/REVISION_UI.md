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
| 1 | Entrada (`AuthScreen`) | `01_auth.png` | ✅ **verificado en el banco, 100% y 130%** |
| 2 | Inicio · Top (`DiscoverScreen`) | `10_inicio.png` | ✅ **verificado en el banco** |
| 3 | Inicio · Cerca | `11_inicio_cerca.png` | ✅ **verificado en el banco** |
| 4 | Inicio · Siguiendo | `12_inicio_siguiendo.png` | ✅ **verificado en el banco** |
| 5 | Explorar · Platos (`ExploreScreen`) | `14_explorar.png` | ✅ **arreglada** |
| 6 | Explorar · Personas | recapturada 2026-12-09 | ✅ **arreglada** (queda F13) |
| 7 | Explorar · cuadrícula y orden | recapturada 2026-12-09 | ✅ **arreglada** |
| 8 | Detalle de plato (`PlateDetailScreen`) | recapturada 2026-12-09 | ✅ **arreglada** |
| 9 | Publicar plato (`AddPlateScreen`) | recapturada 2026-12-09 | ✅ **arreglada** |
| 10 | Qué pido aquí (`NearbyDishesScreen`) | recapturada 2026-12-10 | ✅ **arreglada** (queda F17) |
| 11 | Liga semanal (`LeagueScreen`) | recapturada 2026-12-10 | ✅ **arreglada** (F10 cerrado) |
| 12 | Notificaciones (`NotificationsScreen`) | recapturada 2026-12-10 | ✅ **arreglada** |
| 13 | Mi perfil (`ProfileScreen`) | recapturada 2026-12-10 | ✅ **arreglada** (F3 no existía) |
| 14 | Editar perfil | recapturada 2026-12-11 | ✅ **arreglada** (F12 acertaba) |
| 15 | Perfil ajeno | recapturada 2026-12-11 | ✅ **arreglada** |
| 16 | Seguidores / Siguiendo (`FollowListScreen`) | recapturada 2026-12-11 | ✅ **arreglada** |
| 17 | Invita amigos (`ReferralScreen`) | recapturada 2026-12-11 | ✅ **arreglada** |
| 18 | Usuarios bloqueados (`BloqueadosScreen`) | recapturada 2026-12-12 | ✅ **arreglada** |
| 19 | Idioma (diálogo en `ProfileScreen`) | recapturada 2026-12-12 | ✅ **arreglada** |
| 20 | Términos de Servicio (`TermsOfServiceScreen`) | recapturada 2026-12-12 | ✅ **arreglada** |
| 21 | Política de Privacidad (`PrivacyPolicyScreen`) | recapturada 2026-12-12 | ✅ **revisada, sin fallos de UI** |
| 22 | Onboarding (`OnboardingScreen`) | recapturada 2026-12-12 | ✅ **arreglada** |
| 23 | Splash (`SplashScreen`) | `23b_splash_marca_130.png` | ✅ **capturada y arreglada** |
| 24 | Aceptar términos (`AceptarTerminosScreen`) | capturada 2026-12-12 | ✅ **arreglada** |

⚠️ **Las tres últimas solo salen en un arranque limpio**, y para verlas hay que borrar los
datos de la app, lo que cierra la sesión. Se dejan para el final, cuando ya no haga falta
estar dentro. Si no se llegan a capturar, se revisan leyendo el código.

---

## Fallos detectados antes de empezar

Vistos de pasada al hacer las capturas, **sin analizar todavía**. Cada uno se trata al
llegar a su pantalla, no antes.

### ✅ F1 · El título del plato sale TRES veces, y la primera ocupa seis líneas — RESUELTO 2026-12-09
**Pantalla 8 · Detalle de plato** — `PlateDetailScreen.kt:124`

La barra superior pintaba el nombre completo (*"Nachos con jalapeños, salsa de guacamole,
verduras, carne picada y más salsas"*) en **seis líneas**. Justo debajo, la tarjeta lo
repite **entero otra vez**.

⚠️ **Dos cosas que esta nota no decía y que solo se ven con la captura delante:**

1. **La barra está ANCLADA.** No se va al bajar. Así que no era "se come un cuarto de la
   primera pantalla": eran **298px de 1640 — un 18% — en TODAS las posiciones de
   scroll**, repitiendo un texto que estaba entero ahí debajo.
2. **El nombre aparece TRES veces, no dos**: la barra (`:124`), la tarjeta a 24sp (`:336`)
   y sobre el degradado cuando el plato no tiene foto (`:305`).

Y un efecto secundario feo: la flecha de volver y los iconos de guardar y compartir
quedaban **centrados verticalmente contra un bloque de seis líneas**, flotando en mitad
del texto.

**Arreglo: `maxLines = 1` con puntos suspensivos.** La barra vuelve a los 64dp estándar,
los iconos se recolocan solos y el nombre completo sigue justo debajo. Medido en el banco:
de **298px a 127px**, 171px recuperados en cada pantalla — ahora la tarjeta entera y el
encabezado "Comentarios (2)" caben en el primer vistazo, donde antes el título de la
tarjeta apenas empezaba abajo del todo.

⚠️ **Descartado: que el título aparezca solo al bajar.** Es más trabajo, y
**precisamente porque la barra está anclada** una sola línea ya cumple su función de
contexto en todo el scroll.

### ✅ F2 · El botón de guardar de "Editar perfil" era inalcanzable — RESUELTO 2026-12-08

**Por qué se arregló ya, fuera de turno:** el arreglo de la pantalla 3 abrió el camino
Inicio · Cerca → Perfil → lápiz → esta hoja. Dejarlo roto era dejar el camino sin último
escalón.

**El diagnóstico de F2 se quedaba corto.** No era solo que el botón quedara medio tapado:
eran tres fallos a la vez, y el que mandaba no era el de los insets.

1. **La hoja se abría a media pantalla.** `ModalBottomSheet` sin `skipPartiallyExpanded`
   arranca en *partially expanded*. El formulario son tres campos más el botón y no cabe
   en esa mitad, así que el botón quedaba fuera de la parte visible y **solo se alcanzaba
   arrastrando la hoja hacia arriba**, cosa que nadie adivina. Esta era la causa real.
2. **El inset de la barra no estaba puesto**, y con `enableEdgeToEdge()` la hoja se dibuja
   por debajo de la barra de navegación.
3. **No había scroll.** Al tocar *Ciudad* sale el teclado y tapa justo el botón de
   guardar, sin forma de subir el contenido.

**La receta ya estaba escrita en el repo y no se había aplicado aquí.** `EmailAuthSheet`
la documenta entera porque **se aprendió rompiéndola en las v24 y v25** — las dos
versiones que se subieron sin arreglar nada. Su propio comentario dice *"Mismo fallo que
el botón de guardar de la v22"*: el arreglo se hizo allí y nunca se trajo a esta hoja.
Ahora `EditProfileSheet` usa las tres piezas: `skipPartiallyExpanded = true`, el hueco de
la barra leído con `WindowInsets.navigationBars.asPaddingValues()` y aplicado en un `Box`
**fuera** del scroll, y `verticalScroll` + `imePadding` dentro.

⚠️ Pendiente de ver renderizado, con el teclado abierto.

**Pantalla 14 · Editar perfil** — `25_editar_perfil.png`

De la pastilla naranja del fondo solo se ve la mitad superior. Huele a `navigationBars`
sin aplicar en el `BottomSheet`. ⚠️ Comprobar si pasa igual con navegación por gestos: con
tres botones la barra ocupa más, y es justo el caso que el emulador por defecto no
reproduce.

### ⚠️ F3 · NO EXISTE — comprobado en el banco 2026-12-10
**Pantalla 13 · Mi perfil**

Decía: *"en la tarjeta de estadísticas, la segunda línea de las etiquetas (dados, dadas)
queda partida por el borde inferior de la tarjeta"*.

**No se reproduce.** Buscado al 100% y al 130%, en claro y en oscuro: las etiquetas sí se
parten en dos líneas, pero la tarjeta crece con ellas y no se corta nada. Leído el código,
`ProfileStats2x2` no tiene ningún mecanismo que pueda recortar — ni altura fija ni `clip`;
la `Column` deja 16dp por debajo. La captura que lo documentaba (`19_perfil.png`) ya no
está en el repo, así que no hay con qué comparar.

**Lección, la tercera de la misma familia en dos días**: una ficha de la libreta no vale
como prueba. F9 en Publicar plato ya estaba arreglada, la barra de navegación de F15 no
estaba afectada, y esto directamente no pasa. Comprobar siempre contra el código y contra
la pantalla antes de "arreglar".

### F4 · El primer plato del feed empieza al 40% de la pantalla
**Pantalla 2 · Inicio · Top** — `10_inicio.png`

Antes del contenido van tres bloques: la misión diaria, el contador de la liga y un aviso
de platos nuevos. El contenido por el que se abre la app queda debajo de todo eso.

### ✅ F5 · "Qué pido aquí" se contradice consigo misma — RESUELTO (el `when` de tres mensajes de `NearbyDishesScreen`)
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

### ✅ F9 · El blanco sobre naranja claro se repite en TRES pantallas más — RESUELTO (pantallas 9, 13 y 17; el último resto vivo se fue con `TrendingScreen`)
**Pantallas 9, 13 y 17** — encontrado al comprobar que el arreglo de la 1 no rompía nada

Al revisar los diez ficheros con `verticalGradient` apareció que **el fallo de la pantalla
de entrada no era suyo, era un patrón**:

| pantalla | tono | blanco |
|---|---|---|
| **Perfil**, cabecera (arriba) | #FF8C42 | **2,31:1** |
| **Perfil**, cabecera (abajo) | #FF6B35 | **2,84:1** |
| **Invita amigos**, tarjeta (abajo) | #FF8C00 | **2,33:1** |
| **Invita amigos**, tarjeta (arriba) | #FF5722 | 3,16:1 |
| **Publicar plato**, cabecera (abajo) | #FF6B35 | **2,84:1** |
| *Publicar plato, cabecera (medio)* | *#CE4310* | *4,74:1* ✓ |
| *Entrada, ya arreglada* | *#CC4414* | *4,77:1* ✓ |

⚠️ **La cabecera del perfil es la peor de todas**: #FF8C42 da 2,31:1, y encima van el
nombre del usuario y las etiquetas, en blanco. Es la pantalla con 16 `Color.White`.

⚠️ **`AddPlateScreen` ya tiene la respuesta dentro**: su tono intermedio (#CE4310) pasa
con 4,74:1. Solo falla el último. No hace falta inventar una paleta nueva, basta con no
terminar en el naranja claro.

**No se tocan ahora**: cada una se arregla al llegar a su pantalla, con su captura
delante. Anotado para no perderlo.

### F8 · La entrada tarda 1,6 s en terminar de aparecer
**Pantalla 1 · Entrada** — cadena de `AnimatedVisibility`

Los retardos se encadenan: 400 ms la descripción, 550 las pastillas, 650 el botón de
Google, 750 el de correo, 800 los enlaces legales — más 800 ms de fundido cada uno. La
pantalla no está quieta hasta pasado un segundo y medio, **en cada arranque**, también
para quien solo quiere pulsar y entrar. Prioridad baja.

---

### F10 · RESUELTO (2026-12-10) · El reloj de la liga, a 1 Hz, en `LeagueScreen`

`LeagueScreen` repetía literal el patrón que se quitó de Inicio: `remainingMs` con un
`LaunchedEffect` a 1 Hz y las cuatro divisiones **en el cuerpo de la función**. En Compose
leer un estado en el cuerpo invalida ese ámbito entero, así que cada segundo se recomponía
la pantalla y con ella la lambda del `LazyColumn`: cabecera, podio y todas las filas
visibles, una vez por segundo mientras la pantalla estuviera abierta.

La nota pedía elegir entre dos caminos y daba por hecho que el `buildAnnotatedString` de
tres tramos complicaba el arreglo bueno. **No lo complica**: lo que se extrae no es el
`Text` del contador, es la frase entera. `LeagueCountdownLine()` se lleva los tres tramos
dentro, y el estado deja de leerse en el cuerpo. El tercer camino no estaba en la lista.

Síntoma visible, no solo teórico: la cabecera ponía **"3d 15:07:21"**, segundos a tres días
vista, mientras Inicio ya ponía **"3d 15h"**. Ahora las dos ponen lo mismo.

⚠️ **El color NO se copia de Inicio, y es el detalle que más fácil sería estropear.**
`LeagueCountdownText()` usa `orangeStrong` porque allí el reloj va sobre el fondo claro.
Aquí va sobre la cabecera oscura, que es un degradado **fijo en los dos temas**. Medido en
el píxel de la captura, bajo esa línea el fondo es `#282D26`:

| color | sobre `#282D26` | veredicto |
|---|---|---|
| `OrangePrimary` (el que hay) | **5,16** | pasa los 4,5 |
| `orangeStrong` claro | **2,98** | lo rompería |

La razón queda escrita junto al `color =`, con los números, para que no se "arregle" luego.

### ✅ F11 · `check_theme_colors.py` solo cazaba los colores del tema CLARO — RESUELTO 2026-12-13

**Cerrado con una regla deliberadamente estrecha: solo el hexadecimal opaco usado como
FONDO DE CONTENEDOR** (`containerColor =`, `Surface(color =`, `.background(`).

El motivo de no ir más allá está medido: hay **65 literales `Color(0xFF……)` en la UI** fuera
del tema, y la inmensa mayoría son paradas de degradado, la paleta de 18 categorías de
Explorar, el azul del logotipo de Google y el rojo del corazón. Ninguno de esos debería
cambiar con el tema, y marcarlos todos habría convertido el script en ruido. Lo que sí tiene
que seguir al tema es **la superficie sobre la que se escribe**, porque es la que decide si
el texto de encima se lee. Por eso la regla mira el sitio, no el color.

Con esa regla salen **cuatro**, y los cuatro resultaron legítimos, así que llevan ahora su
`// tema-fijo:` con el motivo:

| | por qué es correcto |
|---|---|
| snackbar de Inicio y de Invita amigos (`#2A2A2A`) | es una pastilla oscura en los dos temas, como la de Material |
| franja de "sin conexión" (`#B71C1C`) | color de alarma; una alarma que cambia de tono deja de leerse como alarma |
| marcador en vivo del detalle (`#1A1F19`) | oscuro a propósito para que parezca un marcador; medido en la pantalla 8 |

**Se amplió el marcador**: ahora vale en la propia línea **o en el bloque de comentarios
pegado justo encima**. Un fondo de contenedor suele necesitar dos frases, y al final de una
línea de 90 caracteres no las lee nadie. Lo que se sigue rechazando es una lista de
excepciones aparte, por lo de siempre: se desfasa y deja la razón lejos.

**Probado en los dos sentidos.** El caso que abrió F11 —`Color(0xFF1A2419)` como
`containerColor` de la tarjeta de Misión diaria— se vuelve a marcar; una copia con el
comentario puesto, no; la regla vieja de las constantes con nombre sigue funcionando.

---

#### El texto original del hallazgo



Encontrado al revisar la pantalla 2. La tarjeta de Misión diaria llevaba un
`Color(0xFF1A2419)` clavado e idéntico en los dos temas, y el comprobador la daba por
buena: su lista de prohibidas son las **constantes con nombre** del tema claro
(`SurfaceWhite`, `TextPrimary`…), no los literales hexadecimales, y menos aún uno oscuro.

El agujero es simétrico al que el comprobador cerró en noviembre: entonces el fallo era
pintar de claro en oscuro, y ahora es pintar de oscuro en claro. Un `Color(0xFF……)` oscuro
usado como fondo de tarjeta funciona en tema oscuro y se convierte en una mancha negra en
claro, o al revés como aquí.

Cerrarlo no es añadir cuatro líneas: hay literales hexadecimales **legítimos** (el
logotipo de Google, los degradados de categoría, los velos negros sobre foto) y harían
falta una marca de exención y una regla que distinga "fondo de contenedor" de "velo sobre
imagen". Queda propuesto, no hecho.

### ✅ `TrendingScreen` borrada — 2026-12-14

**No estaba cancelada: se quedó huérfana por accidente.** Existía desde el primer commit
(2026-05-16) y su única entrada vivía en una `HomeScreen` que se borró el **2026-06-28**,
en el commit `b03790a`, cuyo mensaje dice *"HomeScreen muerta eliminada"*. Trending perdió
la puerta de rebote. Seis meses inalcanzable, y el README la seguía anunciando como
*"Trending screen — See what's hot right now (in progress)"*, con su casilla sin marcar.

⚠️ **Lección de método.** La primera búsqueda se limitó a `app/src` y dio "solo la nombra
el `NavHost`". Repetida sobre **el repo entero**, aparecieron tres referencias más:
`README.md` (dos líneas y una mención de pasada en Features), `docs/RATINGS.md:462` y
`tools/ui/check_bloqueo_cliente.py`. La tercera cambió el diagnóstico de "código muerto" a
"función prometida y huérfana", que no es lo mismo y no se decide igual.

Comprobado antes de borrar, para que no se llevara nada por delante:

| | |
|---|---|
| `navigate(Screen.Trending…)` | ninguno |
| `navigate("…")` por cadena en toda la app | ninguno |
| deep links del manifest | `user`, `plate`, `invite` y tres de `foodranker.web.app` — **ninguno** apunta aquí |
| entradas externas | solo `plateId` desde un aviso |
| índices de Firestore | sus dos consultas son `orderBy` de **un solo campo**: usan índices automáticos, no queda ninguno compuesto huérfano |
| dependencias inyectadas | `BloqueoRepository` y `FirebaseFirestore`, compartidas |
| `PlateCard` / `PlateCardHorizontal` | las usan 8 y 4 ficheros más |
| `TrendingUiState` | no se usa fuera |

Se fueron **421 líneas**: la pantalla (300), su ViewModel (100), la ruta de `Navigation.kt`,
el bloque del `NavHost`, y `tr_title` + `tr_empty_hint` en los dos idiomas. Actualizados el
README y `docs/RATINGS.md`. En `check_bloqueo_cliente.py` la mención **se deja**: es el
relato de cómo se validó el comprobador a sí mismo rompiéndole el filtro a ese ViewModel,
y sigue siendo cierto como historia.

De paso se lleva **el último resto vivo de F9**: el degradado `OrangePrimary → #FF8C42` con
texto blanco encima, que no se había arreglado precisamente porque nadie lo veía.

Verificado: compila, los **cinco** comprobadores en verde (incluido el de bloqueo), y pasada
de humo en el banco con las cuatro entradas del `NavHost` — Ranking, Liga, Perfil y Subir
responden y el botón Atrás vuelve donde debe.

---

### ✅ Lote de "lo anotado de pasada" — RESUELTO 2026-12-14

Ocho cosas sueltas que se fueron viendo al revisar otras pantallas y nunca se tocaron.
**Dos no eran lo que decía la nota, y de las dos conviene quedarse con el porqué.**

#### Lo que se arregló

| | qué pasaba | verificado |
|---|---|---|
| **El € saltaba de línea** | `det_price_one` y `det_price_usual` separaban importe y símbolo con un espacio normal, así que *"1,80 €"* rompía en dos líneas. Espacio duro (U+00A0) en los **4** strings (2 claves × 2 idiomas). Comprobado antes de tocar que `%1$s` es el importe y `%2$s` la moneda. | solo por código: llegar ahí necesita un plato con precio reportado |
| **"Seguir" sin estado de carga** | El guardia de doble-tap `isTogglingFollow` ya existía, pero era `private` y no salía del ViewModel: el botón seguía pulsable y con el mismo aspecto durante todo el viaje de red. Ahora se publica en `uiState`, el botón se bloquea y enseña indicador — **con los colores `disabled` repetidos a propósito** (caso B de F19: ocupado ≠ inactivo). | solo por código: verlo exige seguir a una persona real |
| **La lista de seguidores se vaciaba al refrescar** | `uiState.isLoading ->` era la primera rama del `when`, así que el estado de carga **sustituía** al contenido. Ahora `isLoading && users.isEmpty()`, y el refresco se avisa desde la barra, donde el icono deja su sitio al indicador. | **banco, antes y después** |
| **El avatar pisaba el icono de compartir** | Ver abajo. | **banco, antes y después** |
| **`searchNearbyViaPlaces()` sin guardia** | Cada llamada a Places **se factura**. El botón seguía en pantalla y pulsable durante todo el viaje (`searchedPlaces` solo pasa a true DESPUÉS de la respuesta), así que tres toques impacientes eran tres búsquedas cobradas para pintar lo mismo. Guardia en el ViewModel + el botón deja su sitio al indicador. | solo por código: la rama no es alcanzable con la ubicación del banco |

#### El avatar, que es el que mejor se ve

`ProfileHero` tenía `heightIn(min = 220.dp + paddingTop)` y la columna `align(BottomCenter)`.
En cuanto el contenido pasa del mínimo, la caja mide **justo** lo que la columna, así que el
avatar aterriza en y=0 — bajo la barra de estado, pisando los iconos que se dibujan encima.
El `LazyColumn` no aplica el padding superior **a propósito** (la cabecera se dibuja bajo la
barra), así que el hueco hay que reservarlo en la columna: `padding(top = paddingTop, ...)`.

Reproducido con bio larga inyectada en la build local:

| | arriba del avatar | píxel en el centro del icono de compartir (472,112) |
|---|---|---|
| antes | **y=0**, cortado por la barra de estado | `(254,107,52)` — **el naranja del avatar** |
| después | y=176 | `(58,28,16)` — el degradado de la cabecera |

**Y con los datos reales no cambia nada**, que es lo que había que demostrar: con la bio
vacía del revisor, las dos versiones dan cabecera a **y=616** y avatar a **y=278**,
idénticas. El alineado reparte el sobrante arriba cuando la caja está al mínimo.

#### Las dos que NO eran lo que decía la nota

**`TrendingScreen` es código muerto.** La nota pedía arreglarle el degradado viejo
(`OrangePrimary → FF8C42`). La ruta `Screen.Trending` está registrada en el `NavHost`
(`MainActivity.kt:297`) y **no la llama nadie**: ni un `navigate(Screen.Trending…)`, ni la
cadena `"trending"`, ni deep link ni shortcut. Son ~300 líneas de pantalla más su ViewModel.
No se tocó: arreglarle los colores es pintar una pared que nadie ve. **Borrarla o dejarla es
decisión de producto, no de esta revisión.**

**El perfil bloqueado no necesita scroll.** La nota lo daba por fallo. Medido: el bloque son
icono 56dp + título + una frase corta + botón. Con una estimación muy generosa (título a 2
líneas, cuerpo a 4) da **622 px de 1474** al 130%, y **1010** al 200%, que es la escala
máxima de Android. No desborda nunca. No se tocó nada. ⚠️ **Es la tercera vez en esta
revisión que una nota "de pasada" se cae al medirla.**

**Y las escuchas de `BloqueoRepository` tampoco mueren en silencio**: las dos
`addSnapshotListener` **sí** llaman a `Fallos.reportar`. Lo que falta es reintento, no aviso.
Valor bajo y arreglo poco claro; se deja anotado y sin tocar.

#### De regalo, dos bytes basura

`ProfileScreen.kt` tenía `"historias"\x9d` y `"historia"\x9d` en dos comentarios, de una
edición anterior con la codificación mal — uno dejaba *"detr?s"* sin la a. Reparados.
Barrido el árbol entero: eran los **únicos dos** en todo el código Kotlin.

---

### ✅ F12 · Cinco hojas inferiores más sin la receta de "hoja que cabe" — RESUELTO 2026-12-14

Barrido de las ocho `ModalBottomSheet` de la app al arreglar F2. Dos están bien; **cinco
no**, y una la tiene mal puesta:

| fichero | línea | `skipPartiallyExpanded` | scroll | `imePadding` | hueco de barra |
|---|---|---|---|---|---|
| `EmailAuthSheet.kt` | 92 | ✅ | ✅ | ✅ | ✅ `asPaddingValues` |
| `ProfileScreen.kt` (editar perfil) | 1435 | ✅ | ✅ | ✅ | ✅ `asPaddingValues` |
| `PlateDetailScreen.kt` | 666 | ❌ | ❌ | ❌ | ❌ |
| `PlateDetailScreen.kt` | 701 | ❌ | ❌ | ❌ | ❌ |
| `PlateDetailScreen.kt` | 1252 | ✅ | ✅ | ❌ | ❌ |
| `ProfileScreen.kt` | 1707 | ❌ | ❌ | ❌ | ❌ |
| `ProfileScreen.kt` | 1828 | ❌ | ❌ | ❌ | ❌ |
| `ProfileScreen.kt` (editar plato) | 1901 | ❌ | ✅ | ✅ | ⚠️ `navigationBarsPadding` |

#### Lo aplicado (2026-12-14)

**El fallo se reprodujo antes de tocar nada**, con ocho listas de prueba metidas en la
build local. La hoja de "Añadir a lista" de `PlateDetailScreen`:

| | antes | después |
|---|---|---|
| al abrir | a **media pantalla**: 3 listas y media de 8 | altura completa: 7 de 8 |
| la cuarta | **detrás de los botones de navegación** | despejada |
| arrastrando hasta arriba | la octava **seguía sin alcanzarse** | se alcanza con el dedo |

O sea que faltaban las tres piezas, no una: `skipPartiallyExpanded`, `verticalScroll` y
el hueco de la barra. Aplicadas a las dos hojas de `PlateDetailScreen` (`:678` y `:713`)
y a la de "Nueva lista" de `ProfileScreen`.

**`imePadding` NO se puso en ninguna, y es deliberado.** Las dos de `PlateDetailScreen`
no tienen campos de texto. Y las que sí los tienen no lo necesitan: está comprobado en el
banco que `ModalBottomSheet` gestiona el teclado por su cuenta en la versión que usamos
(ver más abajo, la predicción de F12 sobre "Nueva lista" que falló).

**La hoja de valorar (`:1274`)** ya tenía `skipPartiallyExpanded` y scroll; solo le
faltaba el hueco. Medido con el formulario desplazado hasta el fondo: *"Publicar
valoración"* acaba ahora a **161 px** de la barra de navegación.

#### La de los platos de una lista va distinto, y a propósito

`ProfileScreen` (`openCollection`) lleva dentro un `LazyVerticalGrid`. Meterlo en un
`verticalScroll` es justo lo que revienta con *"measured with infinity maximum height
constraints"*; aquí probablemente lo salvaría su `heightIn(max = 500.dp)`, pero sería
frágil y no aporta: **la rejilla ya se desplaza sola**. Lleva solo `skipPartiallyExpanded`
y el hueco.

⚠️ **Y aquí hay que rebajar lo que yo mismo dije al verlo.** Mirando la captura conté que
las tarjetas quedaban *debajo* de la barra de navegación. **Es falso, y lo desmiente la
medida**: el `heightIn(max = 500.dp)` ya impedía que llegaran. Lo que cambia de verdad:

| | antes | después |
|---|---|---|
| la hoja se abre en | y≈290 | y≈190 (altura completa) |
| la rejilla llega hasta | y=1479 — **65 px** de la barra | y=1383 — **161 px** |

Son 96 px, que es exactamente el inset de la barra. Es más aire y más contenido a la
vista, no un solapamiento arreglado. **Lección: leer un solapamiento en una captura no
es medirlo.**

Comprobado además que la rejilla sigue desplazándose sola y que el plato 12 de 12 se
alcanza, acabando en y=1352.

Las pruebas se hicieron con listas y platos **inventados en la build local**. Verificado
después contra producción: la cuenta del revisor sigue con **0 valoraciones y 0 listas**.

Dos cosas que mirar cuando toquen esas pantallas:

- **`ProfileScreen.kt:1828` es el mismo caso que F2**: dos campos de texto y un botón, sin
  nada de la receta. Es el que más papeletas tiene de estar roto igual.
- **`ProfileScreen.kt:1901` usa `navigationBarsPadding()`, que según la lección de la v24
  no hace nada dentro de un `ModalBottomSheet`** porque el componente ya consume ese
  inset. Su hueco de barra probablemente sea ficticio; se salva porque tiene scroll y el
  contenido se puede subir a mano. Comprobarlo antes de darlo por bueno.

### ✅ El permiso de avisos tapaba la página 1 del onboarding — RESUELTO 2026-12-13
**Pantalla 22 · Onboarding** — `MainActivity.kt`

El `LaunchedEffect(Unit)` pedía `POST_NOTIFICATIONS` al crear la pantalla, así que el
diálogo del sistema caía **encima del emoji y del título** antes de que nadie hubiera
leído qué es la app. Ahora se pide al terminar el onboarding, con `rememberSaveable` para
que un giro no lo repita.

**Verificado en el banco de punta a punta**, no solo leyendo el código:

| | |
|---|---|
| página 1 | limpia, sin diálogo |
| páginas 2 y 3 | limpias |
| al pulsar "¡Empezar a descubrir!" | sale *"Allow FoodRanker to send you notifications?"* |

⚠️ **Receta para repetirlo**, que es lo que más cuesta: el permiso estaba en
`granted=false` con la marca `USER_FIXED`, y con esa marca Android **no vuelve a enseñar
el diálogo nunca** — `launch()` devuelve denegado sin pintar nada. Sin limpiarla, la
prueba da un falso "no sale el diálogo" que parece un acierto.

```
adb shell pm clear-permission-flags com.app.foodranker android.permission.POST_NOTIFICATIONS user-fixed user-set
adb shell "run-as com.app.foodranker sed -i 's/onboarding_done\" value=\"true\"/onboarding_done\" value=\"false\"/' /data/data/com.app.foodranker/shared_prefs/foodranker_prefs.xml"
```

Y para dejar el banco como estaba: `pm set-permission-flags … user-set user-fixed` y el
`sed` al revés. Comprobado con `dumpsys` antes y después.

### ✅ El campo "Web o red social" se guardaba y no se enseñaba — RESUELTO 2026-12-13
**Pantalla 13 · Perfil** — `ProfileScreen.kt` `ProfileHero`

El campo existía en la hoja de editar perfil: se validaba con su expresión regular, se
limpiaba con `sanitized()` y se guardaba en Firestore. Y **no se pintaba en ningún sitio**
— ni en tu cabecera ni en el perfil de otro. El único lugar donde se volvía a leer era el
propio formulario que lo pedía.

Ahora va bajo la ciudad, con icono de enlace, subrayado, `maxLines = 1`, y al tocarlo abre
el navegador (`abrirWeb` antepone `https://` si falta y envuelve el `startActivity` en
try/catch, porque un móvil sin navegador lanzaría `ActivityNotFoundException`).

**Hizo falta tocar la altura de la cabecera, y verificar que no era un cambio gratuito.**
`ProfileHero` tenía `.height(220.dp + paddingTop)`, fijo. Con bio + ciudad + web a 130% de
letra la fila nueva **desaparecía entera**. Comparado en el banco con el mismo contenido:

| | `.height()` (lo que había) | `.heightIn(min = …)` |
|---|---|---|
| 100%, bio + ciudad + web | todo visible | **idéntico** |
| 130%, bio 3 líneas + ciudad + web | la web **no se ve** | la web se ve, truncada con `…` |

A 100% el cambio es un no-op: el contenido cabe en 220dp. Solo actúa cuando no cabe.

⚠️ **Anterior y NO causado por esto**: con una bio larga el avatar se sale por arriba y
**pisa el icono de compartir**. Comprobado montando las dos versiones con el mismo
contenido: pasa igual con `.height()` y con `.heightIn()`, a 100% y a 130%. La columna va
alineada abajo y lo que se sale es el avatar. Es de la pantalla 13, que ya estaba cerrada.

Contraste del enlace, medido en el píxel sobre el degradado: **6,28** (umbral 4,5), igual
en claro y en oscuro porque la cabecera lleva sus colores fijos.

Para verlo en el banco se metieron bio, ciudad y web de prueba **en la build local**, nunca
en Firestore: la ficha del revisor sigue con los tres campos vacíos.

### ✅ F13 · La búsqueda de personas distinguía mayúsculas — RESUELTO 2026-12-13
**Pantalla 6 · Explorar · Personas** — `ExploreViewModel.kt:126`

```kotlin
firestore.collection("users").orderBy("name").startAt(q).endAt(q + "")
```

Firestore ordena las cadenas por bytes, así que la `S` mayúscula (0x53) va **antes** que
la `s` minúscula (0x73) y el prefijo no casa nunca. **Probado en el banco:**

| se escribe | sale |
|---|---|
| `ros` | **"Sin resultados"** |
| `Ros` | Rosa Jimenez |

El teclado de Android pone mayúscula a la primera letra y eso lo disimula.

#### ⚠️ Lo que escribí aquí y era FALSO

Esta ficha decía: *"buscar por apellido falla siempre: `jimenez` no encuentra a Rosa
Jimenez"*, dando a entender que el arreglo lo resolvía. **No lo resuelve, y no podía.**
La consulta es un prefijo sobre el nombre **entero**, así que `jimenez` no encuentra a
"Rosa Jimenez" ni antes ni después. Sondeado contra producción:

| consulta | resultado |
|---|---|
| `orderBy(name)` + `"Ros"` | Rosa Jimenez ← lo único que funcionaba |
| `orderBy(name)` + `"ros"` | **(nada)** ← el fallo de verdad |
| `orderBy(nameLower)` + `"ros"` | Rosa Jimenez ✅ |
| `orderBy(nameLower)` + `"jimenez"` | **(nada)** ← sigue sin ir, y es correcto |

Buscar por apellido necesitaría otra cosa (un array de palabras, o un buscador de
verdad). **Lección: el ejemplo con el que se justifica un fallo también hay que
comprobarlo.** Me lo creí por plausible y sostuvo la ficha durante días.

#### Lo aplicado (2026-12-13)

Campo `nameLower` en `users`, escrito por quien escribe `name`:
`AuthRepository.syncUserDocument` (las dos ramas, alta y refresco) y el alta perezosa de
`ProfileViewModel`. Comprobado por grep que **no hay ningún otro escritor**: la hoja de
editar perfil guarda bio/ciudad/web y el nombre no se puede cambiar desde la app, así que
los dos campos no pueden desincronizarse.

**`firestore.rules` desplegado a producción**, con `'nameLower'` añadido al `hasOnly` del
`create` y al `changedKeys()` del `update`. Probado antes en el emulador de Firestore
contra las reglas de verdad, y lo que más importaba era la compatibilidad hacia atrás:

```
cliente NUEVO crea con nameLower        -> PERMITIDO
cliente VIEJO (1.13) crea SIN nameLower -> PERMITIDO   <- los que hay en produccion
cliente VIEJO cambia solo name          -> PERMITIDO
cliente NUEVO cambia name + nameLower   -> PERMITIDO
colar un xp por el mismo sitio          -> RECHAZADO
```

**Migración ejecutada**: 15 de 15 documentos, un solo campo por `update()`. Relectura de
comprobación: `con nameLower: 15 de 15 ; cuadran con name: 15`.

⚠️ El campo **NO** se valida contra `name.lower()` en las reglas, a propósito. Si la
versión de Kotlin y la de las reglas discreparan en un carácter raro, **nadie podría
registrarse** — es exactamente la forma del bug del prefijo `is`. Y lo que protegería es
casi nada: solo sirve para buscar, y quien quisiera falsearlo ya controla `name`.

⚠️ La migración no era opcional: `orderBy(campo)` **excluye los documentos que no tienen
el campo**, así que sin ella la búsqueda no habría devuelto a nadie en absoluto.

**Verificado en el banco**, no solo por sonda: `ros` → Rosa Jimenez, y `Sandra` con
mayúscula → Sandra Gutiérrez Juárez (la app baja la `q`, y hace falta: `orderBy(nameLower)`
con `"Ros"` no devuelve nada).

⚠️ Lo que **no** es: el `endAt(q + "")` **sí** lleva el ``. Son los bytes
`EF A3 BF`, y como es un carácter de uso privado no se imprime ni en `grep` ni en una
salida de terminal. Estuve a punto de dar por roto algo que estaba bien.

### ✅ F14 · Las hojas inferiores y los menús salían en el lila de Material — RESUELTO 2026-12-09
**Toda la app** — `Theme.kt:72` y `:88`

Encontrado al revisar el menú de orden de la pantalla 7, pero no es de esa pantalla: es
global. **Medido en el píxel sobre el banco, no de memoria:**

| | color real | debería ser |
|---|---|---|
| fondo del menú de orden | **`#F3EDF7`** | `#FFFFFF` |
| fondo de la hoja "Editar perfil" | **`#F7F2FA`** | `#FFFFFF` |

`lightColorScheme(...)` fijaba `primary`, `background`, `surface`, `onSurface`… pero
**nunca la familia `surfaceContainer*`**. Y desde Material3 1.2, `ModalBottomSheet` saca su
fondo de `surfaceContainerLow` y `DropdownMenu` de `surfaceContainer`. Sin valor propio,
Material genera los suyos, y los suyos son el **morado de referencia**.

Así que **las 8 hojas inferiores de la app** (las de F12) y el menú de orden llevaban
desde siempre saliendo en lila dentro de una app blanca y naranja. Es sutil — por eso
nadie lo había visto — pero una vez lo ves no se va.

**Arreglo**: la escalera completa en los dos esquemas, apoyada en los tokens que ya
existían.

| | claro | oscuro |
|---|---|---|
| `surfaceContainerLowest` | `SurfaceWhite` | `BackgroundDark` |
| `surfaceContainerLow` — **hojas** | `SurfaceWhite` | `SurfaceDark` |
| `surfaceContainer` — **menús** | `SurfaceWhite` | `SurfaceDark` |
| `surfaceContainerHigh` | `BackgroundLight` | `SurfaceMutedDark` |
| `surfaceContainerHighest` | `SurfaceMuted` | `SurfaceMutedDark` |
| `surfaceBright` / `surfaceDim` | `SurfaceWhite` / `SurfaceMuted` | `SurfaceMutedDark` / `BackgroundDark` |

⚠️ **La barra inferior no se ve afectada**: `DiscoverScreen.kt:408` ya ponía su
`containerColor` a mano. Comprobado antes de tocar nada.

### F15 · ✅ RESUELTO 2026-12-09 — el lila de Material, otra vez, por otros cuatro tokens
**Toda la app** — `Theme.kt`

Encontrado mientras se arreglaba F14 y dejado abierto a propósito. **Confirmado como real
el 9 de diciembre midiendo el píxel en la pantalla de publicar**, no estaba solo sobre el
papel:

| | antes | después | lo nuestro |
|---|---|---|---|
| Etiqueta de campo, claro | `49454F` lila | `6B7280` | `6B7280` |
| Borde del campo, claro | `79747E` lila | `6B7280` | — |
| Etiqueta de campo, oscuro | `CAC4D0` lila | `9098A6` | `9098A6` |
| Borde del campo, oscuro | `2C2C2E` (**1,22**) | `9098A6` (**5,86**) | — |

Lo delator es que en la MISMA tarjeta convivían "Nombre del plato" en el gris morado de
Material y "Categoría" en nuestro gris azulado. No era un problema de contraste — los dos
de Material pasan de sobra (9,34 y 4,55) — sino de familia de color.

**Pero arrastraba algo peor que el lila.** En el esquema oscuro `outline` SÍ estaba puesto,
a `DividerDark`: o sea, a un color de SEPARADOR. Resultado: `2C2C2E` sobre `1C1C1E`,
**1,22 de contraste**, los campos de texto de toda la app sin borde visible en modo oscuro.
`outline` es el borde de un control; lo que divide es `outlineVariant`, que es quien se
queda ahora con `DividerDark`.

**Alcance, comprobado antes de tocar nada:** no hay ni un uso explícito de `outline`,
`surfaceVariant` ni `onSurfaceVariant` en las pantallas, y los ocho `HorizontalDivider`
fijan su color a mano. Lo que cambia son los bordes y etiquetas SIN FOCO de los campos de
texto. De los 13 `OutlinedTextField` de la app, los 6 de `ProfileScreen` y los de
`ExploreScreen`, `PlateDetailScreen` y `AddPlateScreen` fijan solo sus colores CON foco,
así que también les llega.

⚠️ **Una afirmación mía que resultó falsa y se corrigió en el propio código:** di por hecho
que esto también alcanzaba a los iconos no seleccionados de la barra inferior, porque su
color por defecto es `onSurfaceVariant`. **No es verdad**: "Liga" y "Perfil" ya fijaban su
`unselectedIconColor` en `DiscoverScreen.kt`. Medido el píxel antes y después: `6B7280` las
dos veces. Lo escribí en un comentario antes de comprobarlo.

**Verificado en el banco** en claro y en oscuro: publicar plato (pasos 1 y 2), el buscador
de Explorar, el campo de comentario del detalle y la hoja de editar perfil.

⚠️ **Lo que NO se ha podido verificar:** los tres campos de `EmailAuthSheet`, que son los
únicos de la app sin `colors=` propio. Para verlos hay que cerrar sesión, y la cuenta del
banco es la del revisor de Play. Por código les toca la misma mejora que al resto.

### ✅ F16 · `TextButton` sin color, que salía en naranja de marca — RESUELTO 2026-12-13

El último que quedaba era el "ponerle otro nombre" del diálogo de plato duplicado,
`AddPlateScreen.kt:164`. Va en `orangeStrong`, el mismo token que el "Seguir editando" del
diálogo de descartar unas líneas más arriba. Sobre el fondo del diálogo
(`surfaceContainerHigh`, que en claro es `#F8F9FA` y en oscuro `#2C2C2E`): **2,69 → 4,66** en
claro y 4,92 → 5,97 en oscuro. F16 queda cerrado.

---

#### El texto original del hallazgo



Un `TextButton` sin `color` explícito pinta su texto en `colorScheme.primary`, o sea el
naranja de marca: **2,69** sobre los fondos claros de la app, con umbral 4,5. Fue cayendo
pantalla a pantalla según llegaba la revisión, y el último lote grande fue el "Cancelar"
de `ReportReasonDialog` (pantalla 15, compartido con las denuncias de plato y comentario).

⚠️ **La cuenta que yo mismo apunté aquí estaba muy mal.** Escribí "16 repartidos por
siete pantallas". Contados de verdad el 2026-12-11, emparejando llaves en vez de mirar una
ventana de caracteres: de los **30** `TextButton` de la app queda **UNO** sin color.

**Lo que queda:** `AddPlateScreen.kt:164`, el "ponerle otro nombre" del diálogo de "ese
plato ya existe en ese local". Es de la pantalla 9, ya cerrada, y es una línea.

**Lección de método:** el detector de a ojo da falsos positivos Y falsos negativos. Cuatro
casos que parecían sin color sí lo tenían, solo que más abajo del trozo que yo miraba.

---

### ✅ F17 · "Sin ubicación" y "sin permiso" se trataban como lo mismo — RESUELTO 2026-12-13

`currentLocation()` devuelve null por **tres** motivos, no dos, y ahora cada uno tiene su
salida:

| | qué se ve | qué hace el botón |
|---|---|---|
| sin permiso | "Necesitamos tu ubicación" | pide el permiso (como antes) |
| permiso dado, **ubicación del móvil apagada** | "La ubicación está desactivada" | **abre los ajustes de ubicación del sistema** |
| permiso dado, ubicación encendida, sin fijación | "No hemos podido saber dónde estás…" | es transitorio: se puede reintentar |

El tercero merece su propio caso: mandar a alguien a unos ajustes donde ya está todo bien
es tan inútil como pedirle un permiso que ya tiene.

**Reproducido y verificado en el banco**, que era lo que faltaba. Con los dos permisos
concedidos (`dumpsys` lo confirma) y `settings put secure location_mode 0`:

- antes: *"Necesitamos tu ubicación — activa el permiso de ubicación"*, y el botón no hacía
  nada;
- ahora: *"La ubicación está desactivada — tienes el permiso dado, pero el móvil tiene la
  ubicación apagada"*, y al pulsar el botón el sistema abre
  `com.android.settings/.Settings$LocationSettingsActivity`, comprobado con `dumpsys
  activity activities`.

Y el camino bueno sigue bien: con `location_mode 3` y una posición fijada, la pantalla vuelve
al estado vacío de siempre ("Nada puntuado por aquí todavía"), sin pasar por ninguna de las
ramas nuevas.

Se mira **COARSE y FINE**: con la aproximada basta para esta pantalla, cuyo radio es de
1.600 m, y el sistema puede conceder solo esa. Si no hubiera `LocationManager` se da la
ubicación por encendida, porque sin el servicio no se puede afirmar lo contrario.

---

#### El texto original del hallazgo


**`NearbyDishesViewModel.load()`** — ABIERTO, encontrado 2026-12-10

```kotlin
val location = venueRepository.currentLocation()
if (location == null) {
    _uiState.value = NearbyDishesUiState(noLocationPermission = true)
    return@launch
}
```

`currentLocation()` devuelve null por DOS motivos distintos: que no haya permiso, o que la
ubicación del sistema esté apagada / no haya fijación. Los dos acaban en
`noLocationPermission = true`.

**Reproducido por accidente durante la verificación de la pantalla 10**, con el permiso
concedido (comprobado en `dumpsys package`: `granted=true` en las dos) y la ubicación del
sistema apagada:

- La pantalla dice **"Necesitamos tu ubicación — activa el permiso de ubicación"**, cuando
  el permiso ya está activo.
- El botón "Activar ubicación" relanza la petición de permiso. Como ya está concedido, el
  sistema responde al instante sin enseñar nada, `load()` se vuelve a ejecutar, vuelve a
  fallar y se vuelve a la misma pantalla. **Pulsarlo no hace absolutamente nada**, y no hay
  ninguna pista de qué hay que tocar de verdad.

No se arregla dentro de la pasada de la pantalla 10 porque **no es un fallo de UI**: toca el
ViewModel y necesita decidir qué mensaje y qué acción dar en el caso nuevo (lo normal sería
abrir los ajustes de ubicación del sistema con `Settings.ACTION_LOCATION_SOURCE_SETTINGS`).
Merece su propio cambio y su propia verificación.

### ✅ F18 · `check_contrast.py` pegaba el fondo de un botón a lo que venía DESPUÉS — RESUELTO 2026-12-13

Arreglado con tres palabras: la condición que marca el bloque como abierto pasa de
`nivel > fondo[4]` a `nivel > fondo[4] or "{" in sin_texto`. Con las llaves compensadas el
nivel no sube, pero la línea **sí** abre un bloque; marcándolo abierto ahí, el contenido de
esa misma línea se mide sobre el fondo del botón y en la siguiente `nivel_al_entrar <=
fondo[4]` lo cierra — que es lo correcto, porque un bloque de una línea empieza y acaba en
ella.

**Reproducido antes de tocar nada y comprobado en los dos sentidos**, con un fichero de
prueba de dos funciones:

| | antes | después |
|---|---|---|
| tres textos DESPUÉS de un botón de llaves compensadas | **3 falsos críticos** | 0 |
| los mismos, con el botón escrito en una línea | 0 | 0 |
| un texto MAL **dentro** del botón de llaves compensadas | 1 | **1** (sigue avisando) |
| el proyecto entero | — | 0 críticos |

El rodeo de `BloqueadosScreen` (escribir el `Button` en una sola línea) ya no es un rodeo;
se deja por consistencia con `FollowListScreen` y el comentario se corrigió para que no
siga diciendo que es obligatorio.

---

#### El texto original del hallazgo


**`tools/ui/check_contrast.py`** — ABIERTO, encontrado 2026-12-12

Hermano de F11: otra cosa que el comprobador no ve bien. Esta vez no es un falso negativo
sino **cuatro falsos críticos**, lo cual es peor, porque obliga a decidir si uno se fía.

El script sigue el fondo vigente con un nivel de llaves y un indicador `abierto`
(`fondo[5]`), para no caducar el fondo entre la línea que lo declara y la línea `) {` que
abre su bloque. Eso funciona con

```kotlin
Button(onClick = { ... }, colors = ButtonDefaults.buttonColors(containerColor = X)) {
    Text(...)
}
```

y **no** funciona con la forma repartida en varias líneas:

```kotlin
Button(
    onClick = { ... },
    colors = ButtonDefaults.buttonColors(containerColor = X)
) { Text(...) }
```

En la segunda, la línea que cierra y abre, `) { Text(...) }`, tiene las llaves
**compensadas**: el nivel no sube, así que el fondo nunca se marca como abierto y tampoco
se puede cerrar por nivel. Se queda vivo hasta que caduca por `VENTANA` líneas, y mientras
tanto se le atribuye a todo lo que venga detrás. En la pantalla 18 le colgó el naranja del
botón de reintentar a los textos del **estado vacío**, que van sobre el fondo gris claro, y
los marcó en 1,71 y 1,02.

Rodeado en la pantalla 18 escribiendo el `Button` en una sola línea, igual que en
`FollowListScreen`, con un comentario que lo explica. **El arreglo de verdad es del
comprobador**: marcar el fondo como abierto también cuando la línea tiene al menos una `{`,
aunque las llaves se compensen.

### ✅ F19 · Un `color =` explícito pisaba el `disabledContentColor` — RESUELTO 2026-12-13

Cerrado en **seis** sitios, no en los cinco que estaban anotados: el sexto es el "Guardar"
de la hoja de lista (`ProfileScreen.kt:2087`), que apareció al barrer el patrón completo.
También se comprobó que los otros cinco botones naranjas de la app (`EmptyStateCentered`,
los tres de `LeagueScreen`, `PlateDetailScreen:1313`) **no tienen `enabled`**, así que nunca
se apagan y F19 no les aplica.

**El arreglo es un ayudante compartido**, `ui/theme/BotonNaranja.kt`, porque la distinción
que hay que hacer no la sabe hacer Material y conviene que esté en un sitio y con su razón:

```kotlin
botonNaranjaColors(ocupado: Boolean)
```

- `ocupado = false` → gris de Material. WCAG 1.4.3 exime a los controles inactivos, y ese
  gris es la señal convencional de "esto todavía no".
- `ocupado = true` → **sigue naranja**. Un botón apagado *porque está trabajando* no es un
  control inactivo: es realimentación, y el indicador tiene que verse.

| sitio | ocupado | |
|---|---|---|
| `AddPlateScreen` "Siguiente →" | no | el paso 1 aún no está completo |
| `AddPlateScreen` "Publicar" | `state is Loading` | los dos motivos |
| `PlateDetailScreen` "Valorar" | `isLoading` | los dos motivos |
| `ProfileScreen` "Guardar cambios" | `isSaving` | los dos motivos |
| `ProfileScreen` "Crear lista" | no | falta el nombre |
| `ProfileScreen` "Guardar" de la hoja de lista | no | falta el nombre |
| `AceptarTerminosScreen` "Acepto" | sí, siempre | unificado con el ayudante |

**Medido en pantalla, no calculado:**

| | antes | después |
|---|---|---|
| "Siguiente →" apagado, **oscuro** | contenedor `#282829`, tinta `#000000` → **1,43** | tinta `#757577` → **3,20** |
| "Siguiente →" apagado, claro | `#DDDEE2` con tinta negra → 16,36, **parecía encendido** | `#93949D` → 2,24 |
| "Guardar cambios" apagado (web inválida) | `#E3E3E6` con tinta negra → 16,40, **parecía encendido** | `#9797A0` → 2,26 |
| "Guardar cambios" **encendido** | negro sobre naranja, 7,41 | **igual**, 7,41 |

Esa última fila importa: al quitar el `color =` explícito el estado encendido podía haber
cambiado, y no lo hace, porque `onPrimary` es negro en los dos esquemas.

⚠️ **La rama `ocupado = true` no está verificada en pantalla.** Para verla hay que pulsar
"Publicar", "Valorar", "Guardar" o "Acepto", y las cuatro escriben datos reales. Va contra el
código y contra el par negro-sobre-naranja, que sí está medido decenas de veces.

⚠️ **Y un aviso de método**: la primera medida del botón apagado dio **1,00**, o sea tinta
invisible. Era falso: el punto de muestra del "fondo" había caído encima de una letra. Al
medir un contenedor hay que coger el píxel de una fila **sin texto**, no uno cualquiera de
dentro del rectángulo.

---

#### El texto original del hallazgo



Abierto el 2026-12-12 al revisar la pantalla 24. **Cerrado solo en esa pantalla**; los demás
sitios caen cuando se revise cada uno.

**El mecanismo.** `ButtonDefaults.buttonColors(containerColor = OrangePrimary)` deja el
`disabledContainerColor` por defecto de Material (`onSurface` al 12% compuesto sobre el fondo),
pero un `color =` explícito en el hijo —`Text`, `CircularProgressIndicator`— **pisa el
`disabledContentColor`**. Como el idioma de la casa es poner `color = FoodTheme.colors.onOrange`,
que en este tema es **negro**, el resultado es tinta negra sobre gris oscuro.

Medido en pantalla en la 24: contenedor **`#252525`** en oscuro, tinta `#000000` → **1,37**. En
claro el contenedor es `#E2E3E6` y da 16,36, así que **solo se ve en tema oscuro**.

**Hay que separar dos casos, y no llevan el mismo arreglo:**

- **Deshabilitado e inactivo** (el formulario aún no es válido). WCAG 1.4.3 **exime a los
  controles inactivos** del requisito de contraste, así que aquí no hay fallo que corregir en
  sentido estricto. Lo que sí es un problema es que el negro nítido no se lee como "apagado",
  se lee como roto — y es **peor que el propio valor por defecto de Material**. Arreglo: quitar
  el `color =` explícito y dejar actuar al `disabledContentColor` (calculado: 3,20 en oscuro y
  2,24 en claro, que es el aspecto convencional de un control apagado).
- **Deshabilitado por estar ocupado** (el indicador mientras guarda, el "Subiendo %d%%"). Eso
  **no** es un control inactivo: es realimentación y tiene que verse. Arreglo:
  `disabledContainerColor = OrangePrimary` + `disabledContentColor = onOrange`, o sea que el
  botón siga naranja mientras trabaja → negro sobre naranja = **7,41 en los dos temas**, y sigue
  sin poder pulsarse. Es el que no depende de ningún cálculo: elimina el gris del problema.

**Dónde queda pendiente** (enumerado con grep el 2026-12-12):

| sitio | caso | estado |
|---|---|---|
| `AceptarTerminosScreen.kt:98/104` — aceptar | ocupado | ✅ hecho en la pantalla 24 |
| `AddPlateScreen.kt:302` — "Siguiente →" | inactivo (**es el estado normal al abrir**) | ⬜ pantalla 9 |
| `AddPlateScreen.kt:473/482` — publicar + "Subiendo %d%%" | ocupado | ⬜ pantalla 9 |
| `PlateDetailScreen.kt:1436` — valorar | los dos | ⬜ pantalla 8 |
| `ProfileScreen.kt:1602` — guardar perfil | los dos | ⬜ pantalla 14 |
| `ProfileScreen.kt:1951` — crear lista | inactivo | ⬜ pantalla 13 |

Se decidió **no arreglarlos en bloque**: son seis ficheros repartidos por cuatro pantallas ya
cerradas, y hacerlo obligaría a otra vuelta de banco completa por Publicar plato, el detalle y
el perfil, en claro y en oscuro. Mismo criterio con el que se llevaron F9 y F16: cae pantalla a
pantalla.

Arrastra además un detalle menor: un `TextButton` con `color =` explícito tampoco cambia de
aspecto al deshabilitarse (el "No acepto" de la pantalla 24 se queda en 4,83 y no señala que
está bloqueado). Mismo arreglo, misma espera.

## Decisiones tomadas

### Pantalla 12 · Notificaciones — 2026-12-10

Esta pantalla no arrastraba deuda anotada: se revisó entera de cero.

**El hallazgo que solo da la cara leyendo el píxel: el separador se pintaba ENCIMA de la
fila.** `NotificationItem` emítía un `Row` y un `HorizontalDivider` como **dos hermanos
sin `Column`** que los ordenara. Como el composable se llama dentro de un
`AnimatedVisibility`, cuyo ámbito de contenido es un **Box**, los dos hijos se alineaban
arriba a la izquierda y se superponían.

Medido: `#2C2C2E` (`DividerDark`) en el borde SUPERIOR del elemento, y nada donde caería
si estuvieran en columna. El síntoma visible era una **raya suelta encima de la primera
fila**, pegada a la barra de título. Con la lista llena el resultado *parecía* correcto
por casualidad — cada línea quedaba en el borde de arriba de su fila — y por eso llevaba
ahí sin que nadie lo notara.

**Aplicado:**

1. **El separador**, a un `Column` de verdad, y solo cuando no es el último elemento.
2. **Los diez círculos de icono** estaban escritos a pelo y **solo en claro**: en tema
   oscuro eran discos casi blancos sobre `#0D0D0D`, entre **16,45 y 18,29** de contraste.
   Clase F11 exacta: el comprobador caza constantes con nombre, no literales hex.
   Ahora son tokens. **Son cinco pares nuevos, no nueve**, porque cuatro de los colores ya
   existían en el tema con diferencia imperceptible (máximo por canal entre paréntesis):
   `#FFF4E0`→`accentSoft` (1), `#E8F5E9`→`successSoft` (5), `#FDECEA`→`errorSoft` (3),
   `#EEEEEE`→`surfaceMuted` (6). Los oscuros conservan el tono y llevan la luminancia a la
   banda de los soft que ya había (1,27–1,41 contra el fondo); los cinco quedan en 1,33.
3. **"Borrar todas" no preguntaba nada.** `clearAll()` hace `batch.delete()` contra
   Firestore de un solo toque, irreversible y sin deshacer. Ahora hay diálogo, con los dos
   `TextButton` coloreados a mano (F16): `errorStrong` el destructivo, `orangeStrong` el de
   cancelar, igual que el diálogo de descartar de la pantalla 9.
4. **Dos contrastes a `orangeStrong`**: el indicador de carga y el punto de "no leída",
   los dos en **2,69** de los 3,0 que pide un gráfico.

⚠️ **Un susto que no era nuestro.** La captura de después salía 37 px más abajo que la de
antes. En vez de darlo por bueno, se instaló la versión VIEJA **en la misma sesión del
emulador**: también medía 212. Es el inset de la barra de estado, que cambia entre
arranques del emulador. **Comparar capturas de sesiones distintas no vale para medir
posiciones.**

**Comprobado y NO era fallo:** `commentText` ya viene cortado a 120 caracteres en el
servidor (`functions/lib/index.js:1891`), así que no hay filas que crezcan sin límite; a
130 % no se corta nada, ni la lista ni el diálogo; `LightStatusBarIcons` lleva contador de
referencias y se restaura al salir, así que esta pantalla no lo necesita; marcar como
leídas después de pintar es deliberado y está comentado; y no hay ni un `TextButton`
previo, así que F16 no tenía deuda aquí.

**Visto y no tocado:** el tinte de fila no leída (`OrangePrimary` al 5 %) da **1,05** de
contraste, casi invisible — pero da lo mismo en los dos temas, y la negrita más el punto
llevan la señal. Y los dos botones del diálogo miden 1,15 **entre sí** por luminancia;
en pantalla se separan por tono y se distinguen bien, así que se deja como en la 9.

**Verificado en el banco**: lista y diálogo, en claro y oscuro, al 100 % y al 130 %, con
antes/después real del separador y del círculo. El diálogo se canceló siempre: **no se
borró ninguna notificación**.

### Pantalla 11 · Liga semanal — 2026-12-10

**Lo que iba a reportar como el peor fallo de la sesión y no existía.** El texto del CTA
(`Text(ctaText, …)`) no lleva color explícito y su contenedor puede ser `successStrong`.
Di por hecho que ahí entraba `contentColorFor`, que para un color ajeno al esquema
devuelve `Unspecified` y cae a `LocalContentColor`: casi-blanco sobre verde brillante,
**1,66** en oscuro.

Lo comprobé desensamblando material3 1.4.0 (el AAR de la caché de Gradle) antes de
contarlo. `buttonColors(containerColor = X)` hace
`getDefaultButtonColors(scheme).copy(…)`, y ese `copy` es un `takeOrElse` inlineado que
compara cada argumento contra `16L` — el valor empaquetado de `Color.Unspecified` — y se
queda con el del objeto base. **No hay ninguna llamada a `contentColorFor`.** El color de
contenido se queda en `onPrimary`, que en este tema es negro: **3,94** en claro y
**11,30** en oscuro. No hay fallo y no se tocó nada.

⚠️ **Lección: una creencia sobre cómo resuelve la librería es verificable, y hay que
verificarla.** La severidad del "fallo" dependía entera de esa creencia.

Lo mismo con el reloj: `millisUntilNextMonday()` ya cierra con `maxOf(0L, …)`, así que la
aritmética de esta pantalla no puede sacar negativos. El `coerceAtLeast(0L)` de Inicio es
cinturón y tirantes, no un arreglo que hubiera que portar.

**Aplicado:**

1. **F10, el reloj a 1 Hz** — ver su ficha. Extraído a `LeagueCountdownLine()`, con latido
   adaptativo y los formatos cortos. El color se queda en `OrangePrimary` a propósito.
2. **El indicador de carga**, `OrangePrimary` sobre `#F8F9FA` = **2,69** de los 3,0 que
   pide un gráfico. Leído en el píxel de la captura, no solo en el código. A
   `orangeStrong`: 4,66 en claro y 8,33 en oscuro.
3. **El "45 XP" de cada fila**, 14sp en negrita — texto grande para el comprobador, umbral
   3,0 — en `OrangePrimary` sobre `surface` = **2,84** en claro (en oscuro ya daba 6,00).
   A `orangeStrong`: 4,91 y 7,29.
4. **Nit**: el botón de la liga vacía era el único de los tres idénticos sin `color =`.
   Se pinta igual (negro); ahora los tres se leen igual.

**Verificado en pantalla**: la cabecera en claro y en oscuro, y al 130 % de escala de
fuente. El contador pone **"3d 14h"** donde antes ponía "3d 15:07:21", y al 130 % la frase
entera cabe en una línea — mejor que antes, porque el texto es más corto.

**NO verificado en pantalla**, y conviene saberlo:

- **Las filas, el CTA, la tarjeta de progreso y la de "fuera del top".** La cuenta del
  revisor no tiene ciudad, así que la pantalla cae a la liga global, que tiene **una sola
  entrada**: pinta el podio y debajo el "añade tu ciudad". Llegar a las filas exigiría
  escribir XP, que es solo Admin SDK y tocaría datos de usuarios reales.
- **El indicador de carga con su color nuevo.** Los datos de la liga vienen de la caché de
  Firestore y el estado de carga no dura ni un fotograma; cortar la red deja la app clavada
  en el splash, antes de llegar. Es el mismo token y el mismo cambio ya verificados en las
  pantallas 9 y 10.

**El título "⚔️ Liga Local ·" — lo descarté por dos razones y las dos eran falsas.**

Lo di por cosmético ("unos segundos al abrir") y por caro ("obliga a tocar los strings en
los dos idiomas"). Al revisarlo de verdad:

- **No es un parpadeo.** El `catch` de `load()` hace `.copy(…)` **sin tocar `weekKey`**, y
  la cabecera se pinta ANTES del `return@LazyColumn` de la rama `loadFailed`. Si falla la
  carga — sin red, o si `getLeagueId` peta — el título roto se queda **fijo** encima del
  "No se pudo cargar la liga". Reproducido en el banco cortando la red, con antes/después.
- **No cuesta tocar strings.** `LeagueViewModel.currentWeekKey()` ya existía, su propio
  comentario dice que es "solo para mostrar la semana en la pantalla añade tu ciudad", y
  **no la llamaba nadie**: código muerto. El arreglo es poner esa llamada como valor por
  defecto de `weekKey`.

⚠️ **Lección: clasificar la gravedad desde la captura, sin abrir el camino de error del
ViewModel, es justo lo que la regla de revisar contra el código existe para evitar.** Lo
descarté dos veces con un razonamiento que no había comprobado.

| | antes | después |
|---|---|---|
| Liga, carga fallida | `⚔️ Liga Local ·` (fijo) | `⚔️ Liga Local · Semana 50` |
| Liga, carga correcta | `⚔️ Liga semanal · Semana 50` | igual (lo sobrescribe el servidor) |

### Pantalla 10 · Qué pido aquí — 2026-12-10

**Dos cosas que PARECIAN fallos y no lo eran**, comprobadas antes de proponerlas: el
"★ 9,3" que salía pegado al nombre del plato **tiene** su hueco de 8dp (es el Spacer que
se añadió en la pantalla 5, funcionando), y `PlateCardHorizontal` ya usa los tokens de
medalla.

**Aplicado:**

1. **La lista de locales de Google no se podía recorrer.** La rama `results.isEmpty()` es un
   `Column` pelado con un `forEach`, **sin scroll**, y debajo del estado vacío mete hasta 10
   locales (`setMaxResultCount(10)` en `VenueRepository`). Medido en el banco: el bloque
   vacío ocupa **566 de los 1348 px** de contenido, quedan 782, la cabecera se lleva ~70 y
   cada fila ~138 → **caben unas cinco de las diez**. Y es justo el momento de "no hay nada
   nuestro por aquí, pero mira estos sitios donde podrías ser el primero". Resuelto con
   `Modifier.verticalScroll(rememberScrollState())`.

2. **El icono `+` de la fila iba a 2,69.** Tiene gracia: el comentario que hay encima dice
   que se añadió porque *"los testers informaron de que no se podía hacer nada con la
   lista"*. La pista que se puso porque no se veía, no se veía. → `orangeStrong` (4,66).

3. **Nombre y dirección de la sugerencia, a una línea**, y la dirección se salta si viene
   vacía. Esa misma lista, en `VenuePicker`, ya lo hacía así; aquí no, y hacía crecer unas
   filas más que otras en la única lista de la app que no cabía entera.

4. **Los dos `CircularProgressIndicator`**, de 2,69 a `orangeStrong`.

5. **El nombre del local en los resultados no tenía `weight` ni `maxLines`** y compartía
   `Row` con la distancia. Lo propuse como fallo LATENTE, diciendo que no lo había
   reproducido — el nombre más largo de los datos de hoy entra con unos ocho caracteres de
   margen. **Luego sí se reprodujo**, subiendo la escala de fuente al 130% (la misma técnica
   que se usó en la pantalla 1), con `git stash` para tener el antes y el después:

   | | antes | después |
   |---|---|---|
   | 130%, "Pastelería Panadería Fuentes" | `Pastelería Panadería Fuentes1,0` y **"km" solo en la línea siguiente** | `Pastelería Panadería Fue…  1,0 km`, en una línea |

   ⚠️ **Mi predicción del modo de fallo era inexacta**: dije que la distancia
   "desaparecería". Lo que hace de verdad es quedarse sin ancho, pegarse al nombre y partir
   en dos líneas. El arreglo es el mismo, pero conviene anotar que lo describí mal antes de
   verlo.

**Encontrado de rebote y NO arreglado:** ver F17 (callejón sin salida cuando el permiso está
concedido pero la ubicación del sistema está apagada).

**Verificado en el banco** a 720x1640 densidad 320: la lista de resultados en claro al 100% y
al 130%, con antes/después, y el indicador de carga en oscuro.

⚠️ **Lo que NO se ha podido verificar en pantalla:** la rama `results.isEmpty()` entera — o
sea el scroll nuevo, el icono `+` y las filas de sugerencia. Para llegar a ella hace falta
estar en un sitio sin platos propios cerca, y **el emulador no deja mover el GPS**: la
consola acepta `geo fix` y el proveedor sigue devolviendo la misma posición. Se llegó a la
OTRA rama vacía de la misma pantalla (quitando el permiso) para medir al píxel la altura del
bloque, que es el dato que sostiene el cálculo del scroll; el alto de fila sale del código.


### Pantalla 9 · Publicar plato — 2026-12-09

**Lo primero: la deuda anotada de F9 en esta pantalla ya no existía.** La cabecera del
selector de foto ya terminaba en `#CE4310`, con los textos blancos a 4,74 y 5,73, y con el
comentario que lo explica dentro del propio código. Se arregló en una sesión anterior y
la lista de pendientes no se enteró. Van tres veces esta semana: **la lista de pendientes
no es fuente de verdad, el código sí.**

**Aplicado:**

1. **El atrás del sistema en el paso 2 tiraba el formulario entero sin preguntar.**
   `BackHandler` estaba en `enabled = currentStep == 1 && hasData`, así que en el paso 2
   sencillamente no existía. Reproducido en el banco: con foto y nombre puestos, un gesto
   de atrás en el paso 2 llevaba al ranking, y al volver a entrar el formulario estaba
   vacío. La asimetría estaba del revés — protegía el caso barato (un nombre a medio
   escribir) y dejaba sin red el caro (foto, local, tres notas, precio y comentario):

   |                  | flecha de la barra   | atrás del sistema        |
   |------------------|----------------------|--------------------------|
   | Paso 1 con datos | pregunta             | pregunta                 |
   | **Paso 2**       | vuelve al paso 1     | **borraba todo, callado** |

   Ahora el atrás hace exactamente lo mismo que la flecha. Verificado en el banco: el
   formulario sobrevive, con foto, nombre y descripción intactos.

2. **F15 confirmado como real** (ver su ficha). Se dejó para su propio commit.

3. **Contraste de la pantalla**, todo medido sobre captura, no calculado sobre el código:
   - Etiqueta flotante del campo enfocado: `#FF6B35` sobre blanco, **2,84 de 4,5**. Son
     ~12sp SIN negrita, no hay rebaja de texto grande que valga. → `orangeStrong`.
     Afecta a `FoodTextField`, que también usa `PlateDetailScreen`.
   - **`placeholder` a `alpha = 0.5f`: 1,98 en claro y 2,46 en oscuro.** Se renderizaba
     como `#B5B8BF`. No es un adorno apagado, es la pista que te dice qué escribir. Sin el
     alpha, 4,83 y 5,86 — y sigue distinguiéndose de lo escrito, que va en `textPrimary`
     a 17,06. La jerarquía la daba el color, no la transparencia.
   - Los tres "7,0" de los deslizadores, 18sp negrita: 2,84 de 3,0. → `orangeStrong`.
     Aquí no vale el argumento de "nadie lo lee" que sí justifica el `contraste-ok` de la
     barra de progreso de 3dp: ese número **es** la nota que estás poniendo.
   - Botones Sí/No: `Color.White` sobre el naranja, 2,84. **No es un juicio de 0,16, es
     una incoherencia** — todos los demás botones de la pantalla ya usaban `onOrange`
     (negro, 7,41) y este se quedó descolgado. → `onOrange`.
   - Los dos indicadores de carga del `VenuePicker`: 2,84 de 3,0. → `orangeStrong`.
   - Los dos textos en `ErrorRed` (el de publicar y el del local): 3,76 sobre blanco.
     → `errorStrong`.
   - Los dos `TextButton` del diálogo de descartar: ver F16.

4. **La tarjeta de "no hemos detectado comida" estaba escrita a pelo en claro**
   (`0xFFFFEDED` con `0xFFB00020`) y no cambiaba con el tema. Visto en el banco: en modo
   **oscuro era un bloque casi blanco**, lo único claro de una pantalla negra. Hacía falta
   un trio de tokens de error que no existía:

   | token         | claro     | oscuro    | para qué                               |
   |---------------|-----------|-----------|----------------------------------------|
   | `errorSoft`   | `#FFEDED` | `#3A1E1E` | fondo de tarjeta de aviso              |
   | `onErrorSoft` | `#B00020` | `#F3C9C4` | su texto (10,09 entre sí)              |
   | `errorStrong` | `#C62828` | `#FF8A8A` | rojo legible COMO LETRA (5,62 / 7,50)  |

   Los valores claros se conservan tal cual: medían bien, solo les faltaba la pareja
   oscura. `ErrorRed` se queda donde estaba, en `colorScheme.error`, porque de fondo sí
   vale. `check_contrast.py` ya vigila los tres.

**Mirado y descartado como fallo:**

- El texto "Publicar plato" no lleva color explícito, pero `ButtonDefaults` lo resuelve a
  `onPrimary`, que en los dos esquemas es negro: 7,41. No era fallo.
- El `VenuePicker` ya estaba tratado en una pasada anterior (`accentSoft`/`successSoft`).
- La barra de progreso de 3dp sigue a 2,84, con su `contraste-ok` y su razón escrita.
- El pulgar y la pista activa del `Slider` siguen en el naranja de marca: ahí es un área
  de color, no una letra, y es el uso legítimo del color de marca.

**Verificado en el banco** (720x1640, densidad 320, tres botones) en claro y en oscuro,
midiendo el píxel de cada cambio: "7,0" `C64600`, texto de "Sí" `000000` sobre `FF6B35`,
"Descartar" `C62828`, "Seguir editando" `C64600`, tarjeta de error oscura `3A1E1E` con
texto `F3C9C4`. El formulario de prueba se descartó al terminar: **no se publicó nada**.

**Observación, no arreglada:** en oscuro "Seguir editando" (`FF8A50`) y "Descartar"
(`FF8A8A`) comparten R y G y solo se diferencian en el azul. Se distinguen, pero menos que
en claro. Si alguna vez molesta, lo suyo es dejar la opción segura en un color neutro para
que el rojo cante solo.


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

### Pantalla 2 · Inicio · Top — 2026-12-08

**Aplicado:**

1. **El reloj y el carrusel bajan al hijo.** `remainingMs` y `tickerIdx` se leían en el
   cuerpo de `DiscoverScreen`, y en Compose leer un estado ahí invalida el ámbito entero:
   cada segundo se volvían a ejecutar el `Scaffold` y el lambda de contenido del
   `LazyColumn` de toda la pantalla. Ahora `CountdownTickerRow(missionGoal, voteStreak)`
   es autosuficiente y el contador es un composable propio, `LeagueCountdownText`, para
   que el tic de 1 Hz no arrastre ni el `AnimatedContent` del carrusel ni la pastilla de
   racha. De paso, al vivir dentro de un item del `LazyColumn`, los dos temporizadores se
   cancelan solos al salirse la fila de pantalla.
2. **Latido adaptativo y sin segundos de adorno.** Ponía `5d 07:08:48`: los segundos no
   los mira nadie a cinco días vista y eran lo único que obligaba a latir cada segundo.
   Ahora `5d 7h` / `7h 08m` / `08m 45s`, con `delay` de 60 s mientras falte más de una
   hora. El formato pasa a tres cadenas nuevas (`countdown_days_hours`,
   `countdown_hours_mins`, `countdown_mins_secs`) en lugar de estar clavado en Kotlin.
3. **Fuera el mensaje repetido del carrusel.** Uno de los cinco era
   `league_resets_monday` → *"La liga semanal reinicia cada lunes"*, justo debajo de *"La
   liga acaba en …"*: una de cada cinco rotaciones decía dos veces lo mismo. Quedan cuatro
   mensajes y la cadena se ha borrado de los dos `strings.xml` para que `find_unused.py`
   siga a cero.
4. **El nombre del plato, a dos líneas.** Era el dato principal de la tarjeta y era el que
   se cortaba (*"Nachos con jalapeños, salsa de g…"*).
5. **El velo de la tarjeta, más alto.** Consecuencia del punto 4, no un capricho: con el
   título a dos líneas el texto sube ~20dp, y el degradado repartido a tercios solo daba
   ahí ~0,14 de negro — la segunda línea habría quedado sobre la foto desnuda. Con paradas
   explícitas (0% → 0,30 · 28% → transparente · 100% → 0,80) las **dos** líneas tienen más
   velo que antes la única, y el centro de la foto se ve más limpio.

⚠️ **NO SE HA VISTO RENDERIZADO.** Compila y los comprobadores pasan, pero el velo y el
título a dos líneas hay que verlos sobre fotos reales — sobre todo con una foto clara en
la mitad inferior. Al lote final, junto con la pantalla 1.

**Verificaciones que pasan:** `compileDebugKotlin` (antes y después),
`check_strings.py` (610/609 claves, 11/11 plurales), `check_args.py`, `find_unused.py`
(0 sin referencia), `check_theme_colors.py`, `check_contrast.py` (0 críticos).

**Comprobado y descartado como fallo:** el `contentPadding = PaddingValues(bottom = 24.dp)`
del `LazyColumn` parecía insuficiente para la barra inferior, pero el `Scaffold` ya aplica
su `padding` al contenedor, así que esos 24dp son holgura extra. No se toca.

**Planteado y aparcado (decisiones de producto, no de layout):**

- El subtítulo mete `local · N votos · ciudad` a una línea, así que **la ciudad es la
  primera que se cae** — y es justo el dato que dice si el plato está cerca. Decidir qué
  importa más no es cosa del layout.
- `🥇 #1` dice dos veces lo mismo: el oro ya significa primero.
- **F4 queda rebajado, no cerrado.** Medido: cabecera 60dp + pestañas 50dp son legítimos;
  lo "extra" son la misión (~68dp) y el contador (~45dp), un 17% de la pantalla útil. Y la
  tarjeta de misión **ya se oculta sola** en cuanto se cumple (`if (progress < goal)`).
  Sigue siendo cierto el primer rato de cada día, pero no es el 40% permanente que
  sugería el apunte original.

### Pantalla 2 · segunda pasada, ya con la captura delante — 2026-12-08

Repasando la imagen renderizada en vez de solo el código, tres sospechas **resultaron ya
resueltas** y no hubo que tocar nada: la etiqueta de la pestaña seleccionada y el rótulo
de la barra inferior ya usan `orangeStrong`, y la burbuja del "1" de la campana ya usa
`onOrange` (7,41). El `OrangePrimary` que `check_contrast.py --todo` señala en
`DiscoverScreen.kt:342` es el **subrayado** de la pestaña, un gráfico, y está marcado
`contraste-ok` con su motivo.

**6. La tarjeta de Misión diaria pasa a los tokens verdes del tema.** Llevaba un
`Color(0xFF1A2419)` clavado a mano y, al no pasar por el tema, idéntico en claro y en
oscuro:

| | separación tarjeta / fondo |
|---|---|
| tema claro | 15,20 — era la tarjeta más llamativa de la pantalla, por encima de los platos |
| tema oscuro | **1,21** — dejaba de existir como tarjeta; quedaba el texto flotando |

Y el tema sigue al sistema (`isSystemInDarkTheme()`), así que cualquiera con el móvil en
oscuro lo veía así. Ahora usa `successSoft` + `successSoftBorder`, con
`onSuccessSoft` / `onSuccessSoftMuted` en los textos y `successStrong` en el anillo — el
mismo patrón que ya usan `LeagueScreen` (dos veces), `VenuePicker` y `PlateDetailScreen`.
Medido: 11,26 y 5,15 en claro, 12,48 y 8,12 en oscuro; anillo 4,83 y 8,23. En oscuro lo
que dibuja la tarjeta es el **borde** (2,13 contra el fondo), no el relleno.

Efecto lateral buscado: la tarjeta deja de gritar más que los platos, lo que alivia F4.

Decidido con Sergio entre tres opciones (tokens / dos variantes a medida / no tocar).
El agujero del comprobador que dejó pasar esto queda apuntado como **F11**.

**Verificaciones que pasan:** `assembleDebug`, `check_strings.py`, `check_args.py`,
`find_unused.py`, `check_theme_colors.py`, `check_contrast.py` (0 críticos).

⚠️ **Sigue sin verse renderizado**, y ahora hay más que mirar: el tema claro cambia de
tarjeta negra a verde pálido, y el oscuro hay que verlo **en oscuro**. Al lote final.

**Apuntado y no tocado:** el anillo pone `0/3` y el texto de al lado pone *"0 de 3
votos"* — el mismo dato dos veces, como `🥇 #1`. Es cosmético.

### Pantalla 3 · Inicio · Cerca — 2026-12-08

**El fallo:** el estado vacío decía *"Configura tu ciudad en tu perfil para ver los platos
de tu zona"* y **no ofrecía ningún botón que llevara ahí**. No era un caso aislado — de
las cuatro ramas de `RankingEmptyState`, tres pedían una acción y ninguna la ofrecía:

| pestaña | lo que decía | botón que tenía |
|---|---|---|
| Top | *"Sé el primero: publica una comida real con foto"* | ninguno |
| Cerca, sin ciudad | *"Configura tu ciudad en tu perfil"* | ninguno |
| Cerca, con ciudad | *"¡Sé el primero en añadir uno!"* | ninguno |
| Siguiendo | *"Sigue a otros foodies…"* | ✅ Descubrir foodies |

Y el parámetro `onExplore` se pasaba desde el `LazyColumn` y **no se usaba dentro de la
función**: el cable de un botón que alguien quitó. Kotlin no avisa de parámetros sin usar.

**Lo aplicado, que no es lo que se propuso primero.** La propuesta inicial era añadir
botones a mano a `RankingEmptyState`. Revisando antes de escribir apareció
`ui/components/EmptyStateCentered.kt`: **el componente de estado vacío de la app, ya usado
en nueve sitios** (Explorar ×3, Qué pido aquí ×2, Perfil ×3…). El de Inicio era el único
que iba por libre. Reusarlo es mejor que añadir botones, porque de una vez:

- trae el botón ya pintado con `onOrange` sobre naranja (7,41), sin repetir la decisión;
- cambia el emoji a 52sp — que cada móvil dibuja a su manera — por un icono vectorial
  dentro de su círculo (`LocationOff`, `LocationOn`, `Group`, `Restaurant`);
- añade un **título en negrita** que estas pantallas no tenían: el "título" era la primera
  línea de la cadena, separada del resto con un `\n` a mano;
- borra una implementación duplicada en vez de ampliarla.

Las cuatro cadenas pasan a pares título/mensaje (`empty_ranking_title` / `_msg`, etc.),
más `empty_set_city_cta`. Las cuatro ramas tienen ya salida: *Publicar plato* en Top y en
Cerca-con-ciudad, *Poner mi ciudad* en Cerca-sin-ciudad, *Descubrir foodies* en Siguiendo.
`onExplore` desaparece de la firma; `onNavigateToExplore` se sigue usando para la lupa.

⚠️ **Esto toca también las pantallas 2 y 4**, porque las cuatro ramas son la misma
función. No hay forma de arreglar solo la de Cerca.

⚠️ **El camino nuevo no termina todavía:** *Poner mi ciudad* lleva a Perfil, y de ahí el
lápiz de la barra superior abre la hoja de edición — que es justo donde vive **F2**, con
el botón de guardar medio tapado por la barra de navegación. El arreglo cambia "no hay
forma de hacerlo" por "hay un camino con el último escalón roto", que es mejor pero no
está cerrado. F2 queda marcado como prioritario.

**Verificaciones que pasan:** `compileDebugKotlin`, `assembleDebug`, `check_strings.py`
(615/614 claves), `check_args.py`, `find_unused.py` (0 sin referencia, así que las nueve
cadenas nuevas se usan y las cuatro viejas no quedaron huérfanas), `check_theme_colors.py`,
`check_contrast.py` (0 críticos). Retirado el import de `TextAlign`, que se quedó sin uso.

**Descartado tras proponerlo — me equivoqué.** Propuse esconder la misión diaria y el
contador cuando la lista está vacía. **Es incorrecto:** las dos cosas son **globales, no
de la pestaña**. Que *Cerca* esté vacía no impide cumplir la misión ni para la liga: se
vota desde *Top*, a un toque. Esconderlas quitaría un aviso que sigue siendo cierto y
alcanzable. Además, la captura enseña que debajo del mensaje sobra espacio de sobra, así
que tampoco había problema de sitio.

**Pendiente de decidir (producto):** en el caso "sin ciudad", la cabecera tiene a dos
dedos un pin que lleva a *Qué pido aquí*, que usa **GPS** y no necesita que escribas nada.
La app dice "no sé dónde estás, configúralo a mano" teniendo al lado algo que lo sabría
sola. Ofrecerlo como segunda salida mete un permiso de ubicación en un estado vacío, y eso
es una decisión de producto. No aplicado. Enlaza con **F5**.

### Pantalla 2 · tercera pasada y cierre — 2026-12-08

Repaso completo del diff de la pantalla con la regla nueva: **revisar la propia propuesta
antes de presentarla y otra vez antes de aplicarla.** Resultado: un cambio aplicado, dos
"mejoras" descartadas por ser peores que el problema, y un punto abierto.

**7. El subtítulo de la tarjeta cambia de orden** — `local · ciudad · N votos` en vez de
`local · N votos · ciudad`. Va a `maxLines = 1`, así que lo que no cabe se pierde por la
derecha, y con el orden anterior la primera en caerse era la **ciudad**: justo el dato que
dice si el plato te pilla cerca. El recuento de votos es el más prescindible de los tres.
`votesLabel()` se sigue añadiendo siempre y sin separador delante: es el ancla que impide
que quede un `·` colgando cuando falten local o ciudad.

**Descartado al revisarlo: quitar el `#1` y dejar solo 🥇.** Parecía la limpieza obvia,
pero deja la pastilla dependiendo **entera** de un emoji — que es exactamente el motivo
por el que en la pantalla 3 se quitó el 📍 del estado vacío: cada móvil los dibuja
distinto. Redundante es menos malo que frágil. La versión buena (número sobre fondo
oro/plata/bronce, sin emoji) es un cambio mayor y queda para más adelante.

**Descartado al revisarlo: quitar "0 de 3 votos" por repetir el anillo `0/3`.** La
repetición es **load-bearing**: sin el texto, el anillo queda ambiguo — 0 de 3 ¿qué? El
texto no repite al anillo, lo explica.

**Punto abierto para el lote final, no cambio pendiente.** La tarjeta de misión pasó de
15,20 de separación contra la página a **1,05 de relleno y 1,39 de borde** en tema claro:
de ser el elemento que más grita al que menos. Encaja con el resto de la app (las tarjetas
verdes de Liga y Detalle tienen la misma presencia), pero es un salto grande y **con
números no se decide**. Hay que verlo renderizado. Si se queda corta, dos perillas de una
línea: devolverle la elevación, o usar `accentSoft` (naranja de marca) en lugar del verde.

**Aviso de verificación.** El arreglo de la pantalla 3 le dio a esta su estado vacío nuevo
(título, icono vectorial y botón *Publicar plato*), pero **solo se ve con el ranking
entero vacío**, cosa que no pasa con platos en la base. Verificarlo por la pestaña
*Siguiendo*, que es el mismo componente con otra rama y se deja vacía sin esfuerzo.

**Verificaciones que pasan:** `assembleDebug`, `check_strings.py`, `check_args.py`,
`find_unused.py`, `check_theme_colors.py`, `check_contrast.py` (0 críticos).

### Pantalla 4 · Inicio · Siguiendo — 2026-12-08

**Lo que esta captura demuestra sin tocar nada.** El icono del estado vacío sale **azul**
en una app naranja: es el emoji 👥, y el color no lo elige nadie, lo decide el móvil. Es
la prueba visual de por qué el cambio de la pantalla 3 (emoji → vector tintado con
`orangeStrong`) hacía falta. El botón *Descubrir foodies* ya salía con texto negro sobre
naranja, así que esa rama estaba bien de antes.

**8. El carrusel afirmaba algo que la app no sabe.** El cuarto mensaje era *"¡Nuevos
platos añadidos cerca de ti!"* — una cadena fija de una lista que rota cada 4 segundos. No
comprueba nada: ni que haya platos nuevos, ni que estén cerca, ni **dónde está el
usuario**. Con ~15 usuarios es falso casi todos los días.

Y produce una contradicción dentro de la misma pantalla: en *Cerca* sin ciudad, el usuario
lee *"¡Nuevos platos añadidos cerca de ti!"* tres centímetros encima de *"Nos falta tu
ciudad"*. La app presume de saber dónde estás justo encima del mensaje que dice que no.

De los cuatro mensajes era el único que fallaba: *"El ranking se actualiza con cada voto"*
es cierto siempre, *"Vota N platos hoy…"* es una invitación y *"¿Hay un récord en tu
ciudad hoy?"* es una **pregunta**. Hay precedente en el mismo fichero: el quinto mensaje
ya se cambió en su día porque *"Prometía un badge que no existe"*.

Ahora va como pregunta, con ciudad si la hay: *"¿Qué se come bien en Madrid?"* y si no
*"¿Qué se come bien cerca de ti?"*. Una pregunta no puede ser falsa.

**Dos trampas que se vieron al revisar la propuesta, antes de aplicarla:**

1. **Condicionar el mensaje a `nearbyPlates` era incorrecto.** Esa lista solo se carga al
   entrar en la pestaña *Cerca* (`DiscoverViewModel.setTab`, línea 124), así que en *Top*
   y en *Siguiendo* está vacía siempre y la condición habría escondido la variante buena
   casi todo el rato. Se condiciona a `userCity`, que sí se carga en la carga principal.
2. **La lista mantiene sus cuatro mensajes en los dos casos.** Lo que cambia es el texto
   del cuarto, no el tamaño. Si pudiera encoger, `tickerMessages[tickerIdx]` se saldría
   del índice entre recomposiciones: habría sido meter un crash para arreglar una frase.

**Verificaciones que pasan:** `assembleDebug`, `check_strings.py` (616/615 claves),
`check_args.py`, `find_unused.py`, `check_theme_colors.py`, `check_contrast.py`
(0 críticos).

**Planteado y aparcado:** el bloque vacío queda en la mitad superior con hueco de sobra
debajo, igual que en la 3. Centrarlo dentro de un `LazyColumn` obliga a trucos con
`fillParentMaxHeight` que valen menos que el problema.

---

### Pantalla 5 · Explorar · Platos — 2026-12-09

Cinco cosas, y la quinta se hizo **primero** a propósito: enseñarle al comprobador a ver
los chips, para que dijera él qué había en la pantalla antes de tocarla.

#### 5. `check_contrast.py` no veía los `FilterChip` — y eran su punto ciego más grande

Dos motivos, los dos tontos, y entre los dos tapaban **cinco chips** de blanco sobre el
naranja de marca (2,84):

1. En la forma de una línea —
   `filterChipColors(selectedContainerColor = OrangePrimary, selectedLabelColor = Color.White)`
   — el patrón `FONDO` caza `containerColor =` dentro de `selectedContainerColor`, guarda
   OrangePrimary como fondo y hace `continue`. **El texto de esa misma línea no se mira
   nunca**: el bucle da por hecho que el fondo y el texto van en líneas distintas.
2. En la forma de dos líneas, `PINTA_TEXTO` busca `color =` en minúscula, y aquí pone
   `selectedLabelColor =`, con C mayúscula. No caza.

Resultado: el script decía **0 críticos** con cinco chips ilegibles delante. Es el mismo
tipo de mentira que ya dio una vez con las catorce pastillas blancas sobre naranja.

**El arreglo no necesita nada de la maquinaria de bloques ni de niveles de llave**: un
`selectedContainerColor` y un `selectedLabelColor` son un par declarado explícitamente, el
autor ha dicho en el mismo sitio cuál es el fondo y cuál la etiqueta. Se resuelven los dos
lados con `resuelve()` y se mide. `CHIP_FONDO` / `CHIP_TEXTO` / `VENTANA_CHIP`, y la línea
se consume para que no entre en el seguimiento genérico.

⚠️ **Detalle que casi se me cuela**: la primera versión ponía el bloque al principio del
bucle, antes del recuento de llaves, y ese `continue` se habría saltado el `nivel +=`. Va
después del recuento y antes del seguimiento de fondos.

De paso, dos limpiezas: el escape `// contraste-ok` sale a la función `hay_marca()` (lo
usan ahora los dos caminos) y se calla el `AVISO: onOrange=0xFF000000 no esta en Color.kt`,
que era **mentira** — ese token se escribe `Color.Black` en `Theme.kt`, no como constante
en `Color.kt`, y el aviso pedía en cada ejecución actualizar un script que estaba bien.

**Comprobado que no rompe nada**: con `--todo`, la salida antes y después del cambio es
idéntica salvo los 10 hallazgos nuevos (5 sitios × 2 temas). Ni uno de los "otros" se
movió.

#### 1. Los cinco chips, a `onOrange`

| fichero | líneas |
|---|---|
| `ExploreScreen.kt` | 162, 168, 185, 195 |
| `AddPlateScreen.kt` | 267 |

`Color.White` sobre `OrangePrimary` = **2,84**. `FoodTheme.colors.onOrange` = **7,41**.
El contenedor se deja en `OrangePrimary`: es el naranja de marca y como **fondo** vale
(lo dice el comentario de `Color.kt:61`). Lo que no vale es la letra blanca encima.

⚠️ **Se toca `AddPlateScreen` aunque su pantalla (la 9) todavía no ha llegado**, y es una
excepción deliberada a lo que hicimos con F9. Motivo: si se deja, el comprobador se queda
en rojo hasta la pantalla 9, y **un comprobador que siempre está en rojo no lo mira
nadie**. Es la misma línea exacta que las otras cuatro.

#### 2. La ciudad y la nota de la tarjeta, a `orangeStrong`

En `PlateCard.kt`, las dos tarjetas tenían la ciudad en `OrangePrimary` a 11sp y la
horizontal además la nota a 16sp. Sobre la tarjeta blanca eso es **2,84**.
`orangeStrong` da **4,91** en claro y **7,29** en oscuro. También el `#N` del puesto a
partir del cuarto, que estaba igual.

#### 3. La ciudad a una línea, el nombre del plato a dos

`PlateCardHorizontal` tenía el reparto justo al revés: el **nombre del plato**, que es el
dato que se busca, cortado a una línea con puntos suspensivos, y la **ciudad**, que es el
dato menos importante, sin `maxLines` y por tanto libre de envolver a dos. Se intercambia.
La tarjeta no crece: lo que gana el nombre lo deja de gastar la ciudad.

#### 4. Oro, plata y bronce, a tokens del tema

Vivían como tres `private val` sueltos al final de `PlateCard.kt`, que es exactamente cómo
acaban los colores que nadie mide. Sobre la tarjeta:

| | claro | oscuro |
|---|---|---|
| oro `#C9A227` | **2,42** ✗ | 7,03 ✓ |
| plata `#7A8699` | 3,69 ✓ | 4,62 ✓ |
| bronce `#B87333` | 3,79 ✓ | 4,49 ✓ |

El umbral aquí es **3,0 y no 4,5**: el número del puesto va a 18–19sp en negrita, que es
texto grande. Así que **el único que fallaba de verdad era el oro**, y solo en el tema
claro. Se oscurece a `#AA8500` (**3,46**), lo justo para entrar en la misma banda que los
otros dos y seguir pareciendo oro; en oscuro se queda el `#C9A227` de siempre, que allí da
7,03.

Plata y bronce valen igual en los dos temas y aun así pasan a ser tokens con par
Light/Dark: el valor de esto no es cambiarlos hoy, es que `check_contrast.py` los vea y
que el día que haya que separarlos el sitio ya exista. Medio tokenizado sería peor que
nada.

#### Lo que destapó la captura, y que el código no decía

⚠️ **El cambio 3 abrió un fallo nuevo**, y solo se ve mirándolo. Entre la columna del
nombre y la columna de la nota **no había ningún hueco**: `Column(weight(1f))` y la
`Column` de la nota, pegadas en el mismo `Row`. Con el nombre a una línea casi nunca
llegaba al borde y no se notaba; con dos líneas, "jalapeños, salsa d…" acaba justo donde
empieza "★ 10,0", sin un píxel entre medias. Arreglado con un `Spacer` de 8dp.

**Es exactamente la lección de las v24 y v25**: un arreglo de layout no vale hasta verlo
reproducido en el banco.

Y cuatro naranjas más de 2,84 en esta misma pantalla, que el comprobador no caza porque en
ninguno hay un fondo declarado al lado:

| línea | qué es | arreglo |
|---|---|---|
| 250 | la etiqueta **"Mejor puntuación"**, 12sp — se ve en la captura | `orangeStrong` |
| 108 | el elemento marcado del menú de orden | `orangeStrong` |
| 148 | `focusedBorderColor` del buscador — es un **indicador de estado**, y WCAG pide 3,0 a un borde de componente | `orangeStrong` |
| 210, 256 | los dos `CircularProgressIndicator` — gráfico, 3,0, y el naranja de marca da 2,84 | `orangeStrong` |

⚠️ **Esto pasa de los cinco puntos aprobados**, y es deliberado: son la misma línea de un
token, en la pantalla que estamos mirando, y la alternativa era dar la pantalla por buena
con texto a 2,84 encima. Lo que **no** se toca aquí: `464-465`, la pastilla de XP de la
tarjeta de usuario (naranja sobre naranja al 10%), que es de la **pantalla 6**; y
`162/168/184/194/404`, donde `OrangePrimary` es **fondo** y ahí sí vale.

#### Verificado en el banco — 720x1640, densidad 320, tres botones

| | |
|---|---|
| chips `Platos` / `Todos` | etiqueta negra sobre naranja, legible |
| medallas 1-2-3 | las tres se distinguen entre sí en los **dos** temas |
| ciudad y nota | naranja oscuro, ya no el de marca |
| nombre del plato | dos líneas; la ciudad, una |
| hueco nombre / nota | presente |
| tema oscuro | todo legible, el oro vuelve a ser oro vivo |

#### Comprobaciones

`assembleDebug` ✅ · `check_contrast.py` **sale 0, sin críticos y sin AVISO** (antes salía
1 con 10) · los nueve de `tools/i18n/` ✅ · `check_theme_colors.py` ✅.

Y otra vez después del segundo lote de arreglos: todo sigue en verde.


### Pantalla 6 · Explorar · Personas — 2026-12-09

El hallazgo grande de esta pantalla es **F13**, y es funcional, no estético. Queda
apuntado y sin tocar: pide migración de datos. Lo que sí se arregla, cuatro cosas.

#### 1. El buscador decía "Buscar plato, restaurante o ciudad..." con Personas puesto

Contradicción directa, y bien visible en la captura: el chip dice Personas y el campo te
pide un plato. Cadena nueva `ex_search_hint_people` en los dos idiomas, y el placeholder
pasa a ser condicional.

#### 2. La cuadrícula y el orden siguen en la barra, y en Personas no hacen nada

`isGridView` solo se lee en la línea 260 y `uiState.sortBy` en la 249, las dos
**después** del `return@Column` de la 229 con el que termina la rama de usuarios. Así
que en Personas tocar "cuadrícula" cambia una bandera que nadie mira, y "orden" abre un
menú de criterios de plato que no afecta a la lista de gente. **Dos botones que mienten.**
Se ocultan.

⚠️ Al ocultarlos aparece un caso que había que cubrir: si el menú de orden se queda
abierto y cambias a Personas, su composable desaparece pero `showSortMenu` sigue en
`true`, y **al volver a Platos el menú se abriría solo**. Un `LaunchedEffect(enPlatos)`
lo baja al salir del modo.

#### 3. La pastilla de XP estaba a 2,55

Texto `OrangePrimary` sobre `OrangePrimary.copy(alpha = 0.1f)`. En la captura se ve
lavada ("430 XP", "155 XP").

| | contraste |
|---|---|
| como estaba | **2,55** |
| con `orangeStrong` | 4,42 — **no basta**: 11sp en negrita no es texto grande, pide 4,5 |
| con `accentSoft` + `onAccentSoft` | **9,25** claro, **10,37** oscuro |

Se usan los tokens de acento suave, que **ya existían y ya estaban medidos** para
exactamente este caso. Y el aspecto casi no cambia: la pastilla de ahora es `#FFF0EB` y
`accentSoft` es `#FFF3E0`.

#### 4. El nombre del usuario no tenía `maxLines` y la bio sí

Esto **no se ha visto fallar** — ningún usuario tiene un nombre largo —, así que es
seguro barato, no un defecto observado. Una línea y puntos suspensivos, como la bio.

#### Verificado en el banco — 720x1640, densidad 320, tres botones

| | |
|---|---|
| placeholder en Personas | "Buscar personas por nombre..." ✅ |
| cuadrícula y orden en Personas | **desaparecen** de la barra ✅ |
| cuadrícula y orden en Platos | siguen ahí ✅ |
| pastillas de XP | marrón oscuro sobre crema, se leen ✅ |
| ida y vuelta Platos → Personas → Platos | sin saltos y sin menú fantasma ✅ |

⚠️ **El `LaunchedEffect` del menú fantasma es razonamiento, no un fallo reproducido.** El
menú desplegable tiene scrim, así que tocar el chip de Personas con el menú abierto solo
lo cierra: a mano no se llega al caso. Lo que sí se ha comprobado es que la ida y vuelta
normal no abre nada sola.

#### Lo que se miró y NO era un fallo

- El estado vacío de Personas **no** dice "Sin resultados" nada más entrar: con la
  consulta en blanco `searchUsers()` lista 20 usuarios, así que solo sale cuando de
  verdad no hay. Iba a proponerlo y no toca.
- La letra de reserva del avatar (`textSecondary` sobre `divider`) da **3,90** en claro y
  **4,80** en oscuro, con umbral 3,0 porque va a 18sp en negrita. Pasa. Y en la práctica
  casi nunca se ve: los usuarios sin foto propia traen un avatar generado por URL.

### Pantalla 7 · Explorar · cuadrícula y orden — 2026-12-09

Tres cosas propias, más **F14**, que salió de aquí pero es de toda la app.

#### 1. "Mejor puntuación" parecía un botón y no lo era

En naranja, alineada a la derecha y nombrando un criterio de orden: lee como control.
Pero era un `Text` pelado, y el único sitio tocable estaba en la barra de arriba. Ahora
abre el mismo menú. El `padding` que lleva no es decorativo: ensancha el área de toque,
que con 12sp se queda muy por debajo de los 48dp.

#### 2. El degradado de la tarjeta de cuadrícula tenía DOS fallos, no uno

El que vi leyendo el código:

- **`startY = 100f` son píxeles, no dp.** Dónde empieza a oscurecer dependía de la
  densidad: a 320 arranca al 24% de la tarjeta, a 440 arrancaría más arriba y se comería
  más foto. Es el mismo fallo que ya se arregló en la tarjeta de Inicio con paradas
  fraccionarias; aquí se había quedado sin hacer.

Y el que solo apareció **al medirlo**, y que iba a dejar pasar:

- **Solo llegaba a 0,75 en el borde de abajo**, así que el **nombre del plato** cae donde
  la opacidad ronda 0,50. Sobre una foto clara — un arroz, un mantel blanco — eso da
  **3,95**, por debajo del 4,5 que pide 13sp en negrita.

| opacidad del degradado | blanco puro sobre foto blanca |
|---|---|
| 0,40 | 2,85 |
| 0,50 | **3,95** ← ahí caia el nombre |
| 0,55 | 4,74 |
| 0,60 | 5,74 |

Paradas nuevas: `0,30 → transparente`, `0,62 → negro 0,55`, `1,00 → negro 0,85`. Con eso
el bloque de texto entero queda entre 0,57 y 0,80, o sea de **4,9 para arriba** en el peor
caso.

⚠️ **Casi me lo salto.** Mi propuesta inicial era cambiar solo la dependencia de la
densidad y dejar el alfa como estaba, y lo justifiqué con un "la ciudad se ve un poco
floja" sin número. Al medirlo resultó que **la ciudad estaba bien** (6,66 en el peor
caso, porque cae donde el degradado ya es oscuro) **y el que fallaba era el nombre**. La
intuición apuntaba al sitio equivocado.

#### 3. `ExploreGridCard` era el único `Card` de la app sin `containerColor`

Solo se ve el instante que tarda en cargar la foto, pero heredaba el gris de Material.

#### Verificado en el banco — 720x1640, densidad 320, tres botones

**F14, medido en el píxel antes y después:**

| | antes | después |
|---|---|---|
| menú de orden (claro) | `#F3EDF7` | **`#FFFFFF`** |
| hoja "Editar perfil" (claro) | `#F7F2FA` | **`#FFFFFF`** |
| hoja "Entrar con correo" (oscuro) | — | **`#1C1C1E`** = `SurfaceDark`, no el `#211F26` de Material |

Y la pantalla 7: la etiqueta "Mejor puntuación" **abre el menú** al tocarla, y el
degradado de la cuadrícula se nota — los nombres de los platos caen ahora sobre banda
oscura de verdad.

#### Lo que se miró y NO era un fallo

- **El orden no coincide con la nota que se ve, y está bien.** "Mejor puntuación" ordena
  por `rankingScore` mientras la tarjeta muestra `averageScore`. Iba a darlo por bug hasta
  leer `Plate.kt:45-53`: es una **media bayesiana**, deliberada y documentada, para que un
  10,0 con un voto no encabece nada. No se toca.
- Las etiquetas del menú ("Mejor puntuación" / "Más valorados") se parecen, pero se
  distinguen, y en inglés más aún ("Highest rated" / "Most rated"). No se toca copia.

### Pantalla 8 · Detalle de plato — 2026-12-09

**F1** (arriba, ya resuelto) y un lote de 2,84, el mismo de siempre. Esta pantalla era la
que más concentraba.

#### Texto sobre tarjeta clara — pedían 4,5 y daban 2,84

| línea | qué |
|---|---|
| `:378` | **"Ver en mapa"**, 13sp |
| `:402` | "Ver más / Ver menos" de la descripción, 13sp |
| `:1171` | "Ver más / Ver menos" de un comentario, 12sp |
| `:1127` | **"★ 10,0"** de cada valoración, 14sp negrita |

#### Iconos y estados — pedían 3,0 y daban 2,84

Guardar cuando está activo (`:142`), compartir (`:147`), el mapa (`:376`), la flecha de
enviar (`:556`), el "+" (`:728`), los dos indicadores de carga (`:554`, `:674`), y el borde
con foco y el cursor del campo de comentario (`:527`, `:541`).

Todos a `orangeStrong`: **4,91** en claro, **7,29** en oscuro.

#### Lo que se miró y NO se toca

- **`Surface(color = OrangePrimary)` en `:312` y `:417`** — ahí el naranja es **fondo**, y
  como fondo vale. Igual que los contenedores de botón (`:764`, `:1291`, `:1411`), el del
  FAB (`:240`) y el del chip seleccionado (`:1379`).
- **El "8,5 / 10" del marcador en vivo (`:1323`)** estaba en mi lista hasta que miré el
  contenedor: va sobre una `Card` de `#1A1F19`, casi negra. Ahí el naranja de marca
  contrasta de sobra. **Otra vez la misma leccion: mirar el fondo antes de dar por malo un
  color.**
- **La chincheta de ubicación (`:349`)** ya llevaba su `contraste-ok` con el motivo
  escrito: es decorativa y el local y la ciudad van al lado.

#### Verificado en el banco — 720x1640, densidad 320, tres botones

Barra a una línea con los iconos bien alineados, "Ver en mapa", la flecha de enviar y la
nota de la valoración en el naranja oscuro. Comprobado en claro **y en oscuro**.

## El ANR era mío, y el interruptor para que no vuelva a pasar — 2026-12-18

### Los cuatro avisos de Crashlytics: resueltos

El cuarto aviso (**ANR en `FirestoreCache.aplicar`**) trae en la cabecera del evento
tres pruebas independientes de que **no es de un usuario**:

| | |
|---|---|
| versión | **1.14 (31)** — nunca publicada en Play |
| dispositivo | **`Sdk_gphone64_x86_64`** — el emulador |
| fecha | **17 dic 2026, 21:27** — durante las pruebas de R8 |
| alcance | 1 evento · 1 usuario · **100% en segundo plano** |

Y confirma el mecanismo que el día anterior era solo hipótesis: **un build de release
en el banco enciende la recogida y manda a producción lo que se provoca a propósito.**
Explica además por qué llegaron cuatro "nuevas incidencias" casi a la vez teniendo
edades distintas: Crashlytics **encola en disco** los informes y los envía en el primer
arranque con la recogida activa.

⚠️ **El análisis de IA de Crashlytics sobre este ANR es incorrecto y peligroso
seguirlo.** Especula con `Tasks.await()`, `.getResult()`, `Thread.sleep()`, bloques
`synchronized` y "parseo pesado de JSON" dentro de `aplicar()`: **no hay ni uno**, la
función solo asigna unos ajustes. Y su recomendación principal —hacerla `suspend` en
`Dispatchers.IO`— **reintroduciría un fallo conocido**: `setFirestoreSettings` solo vale
**antes** de la primera operación contra Firestore, así que en segundo plano perdería la
carrera y dejaría a todo el mundo **sin caché offline**. Eso ya pasó y se arregló el
23 de noviembre poniendo la llamada la primera de `onCreate`. La pila real muestra el
hilo principal **dentro del SDK** (`FirebaseFirestore.getInstance` → `firebase-auth`),
en estado `runnable`, no bloqueado por código nuestro.

### El interruptor: `-PfoodrankerBench=true`

Tres piezas, y la segunda es la que de verdad importa:

1. `val esBanco = providers.gradleProperty("foodrankerBench")` → `buildConfigField
   ("boolean", "BANCO", ...)`, y la app usa
   `setCrashlyticsCollectionEnabled(!BuildConfig.DEBUG && !BuildConfig.BANCO)`.
2. **Red de seguridad**: construir el **AAB** con la propiedad puesta **falla**. El
   peligro de un interruptor así no es olvidarse de encenderlo, es olvidarse de
   apagarlo — un AAB publicado sin Crashlytics no avisa de nada y nadie lo notaría en
   meses.
3. `tools/rules/check_crashlytics.py`, el comprobador 14, para que nadie quite ninguna
   de las piezas sin enterarse.

**Verificado, pieza por pieza:**

| | |
|---|---|
| `bundleRelease -PfoodrankerBench=true` | **falla** con el mensaje explicativo |
| `assembleRelease -PfoodrankerBench=true` | compila, `BuildConfig.BANCO = true` |
| `assembleRelease` normal | compila, `BuildConfig.BANCO = false` |
| el comprobador contra código roto | caza las **4** roturas probadas |

⚠️ **Lo que NO se pudo comprobar en el aparato, y por qué:** leer
`shared_prefs/com.google.firebase.crashlytics.xml` de un build de release es imposible
—no es depurable, y la imagen del emulador no admite `adb root`—. Y **la ausencia de
líneas de Crashlytics en el registro no prueba nada**: el build de depuración, con la
recogida ya apagada, sí las escribía. Así que esta pieza va por la cadena
`BANCO=true` (verificado en el `BuildConfig.java` generado) → expresión `false`
(aritmética) → `setCrashlyticsCollectionEnabled(false)` (verificado hoy en el aparato
sobre el build de depuración).

### Un tropiezo propio, anotado para no repetirlo

Al probar que el comprobador caza el código roto, se usó `git checkout -- <fichero>`
para deshacer cada rotura. **Eso revierte el fichero al último commit, y los cambios
del interruptor todavía no estaban commiteados**: se perdieron los dos ficheros enteros
y hubo que rehacerlos. La tercera prueba, además, dio un "lo caza" falso, porque falló
por el fichero ya revertido y no por la rotura.

**Regla: para deshacer una rotura de prueba sobre trabajo sin commitear, copia de
seguridad del fichero y `cp` de vuelta — nunca `git checkout`.** Repetido así, las
cuatro roturas se cazan de verdad.

---

## R8 sobre los arreglos de Places, y el AAB rehecho — 2026-12-18

Cierra el hueco que quedaba: la ronda de R8 en el aparato se hizo sobre `682a7c7`, y
los dos commits del 17 son posteriores.

### Lo mejor de la ronda: el tope de 15 s visto actuando bajo R8

El banco entró por el **modo de cuelgue** (la app estaba caliente cuando se puso el
modo avión), que es justo el que no se pudo ver en la verificación del 17. Sobre el
**APK minificado**:

| | |
|---|---|
| t+8 s | indicador girando, botón retirado |
| **t+22 s** | **indicador fuera, botón "Buscar locales cercanos" de vuelta** |
| registro | `W VenueRepository: nearbyVenues falló: Places no respondió en 15 s` |

Antes del arreglo esto giraba **más de 200 s** sin rendirse. Es la prueba de las dos
piezas a la vez: el tope corta, y el botón vuelve porque `searchedPlaces` se queda en
`false`.

### Lo demás de la ronda

- **118 pruebas unitarias** y **los 13 comprobadores** en verde sobre el código de hoy.
- Release compila y minifica: **1 dex de 9,72 MiB**, y `VenueRepository`,
  `NearbyDishesViewModel` y `Fallos` aparecen en `mapping.txt`.
- Recorrido minificado: Entrada con sus 65 platos, Ranking, Liga ("Semana 51 ·
  Termina en 3d 0h"), Perfil. **0 FATAL, 0 ClassNotFound, 0 NoSuchMethod,
  0 NoClassDefFound.**

⚠️ **`check_apk.py` llevaba vueltas en rojo y se había dado por "ambiental". No lo
era.** Solo le faltaba su entrada: audita el **APK ya construido** y espera un volcado
en `$TEMP/res.txt`. Se genera con
`aapt2 dump resources app/build/outputs/apk/debug/app-debug.apk > "$TEMP/res.txt"`.
Con eso pasa: **856 textos con los dos idiomas, 0 solo en castellano**, y los 9 que
salen en un idioma son todos de librería. **Lección: "falla por el entorno" es una
conclusión, no una excusa — hay que generarle la entrada y verlo.**

### AAB rehecho

El AAB que estaba listo para subir (`5405fab1dcfd`, del 16 de diciembre) **no llevaba
los arreglos del 17**. Rehecho: **`5262516a4f7b`**, 13.648.704 bytes, `versionCode 31`,
`versionName 1.14`.

**Firma comprobada**, porque la prueba de R8 usa la clave de depuración y no valía
confiarse:
```
jarsigner -verify -certs app-release.aab
  Signed by "ST=Madrid, L=Fuenlabrada, O=sdelapenya.dev, CN=Sergio de la Peña"
```
No es `CN=Android Debug`. Y `assembleRelease` **no** toca el AAB (comprobado por md5
antes y después), así que las dos cosas conviven.

### Hallazgo: una build de RELEASE en el banco enciende Crashlytics

`setCrashlyticsCollectionEnabled(!BuildConfig.DEBUG)` escribe un valor **persistido**.
Con el debug queda en `false`; con un release instalado en el banco pasa a `true`, y
**lo que ocurra durante esa prueba se reporta a la Crashlytics de producción**. Es un
mecanismo concreto por el que el trabajo de banco puede ensuciar los avisos reales, y
encaja con que las tres alertas llegaran el mismo día que la primera ronda de R8.

Comprobado en el aparato, leyendo `shared_prefs/com.google.firebase.crashlytics.xml`
antes y después de cambiar de build.

⚠️ **Se comprobó, y NO es el caso, que el tope nuevo genere ruido**: el mensaje
"Places no respondió en 15 s" no contiene "timeout" ni "DEADLINE_EXCEEDED", así que
`isTimeoutError` no lo filtraría… pero **ninguno de los dos `onFailure` que reciben ese
fallo llama a `Fallos.reportar`** (ni `NearbyDishesViewModel.searchNearbyViaPlaces` ni
`AddPlateViewModel.loadNearbyVenues`): solo ponen el mensaje en pantalla. Verificado
antes de reportarlo como problema.

---

## Tres avisos de Crashlytics: lo comprobado y lo que falta — 2026-12-17

Llegaron por correo tres alertas de "Nuevo error". Esto es lo que se pudo determinar
**sin** acceso a la consola, que no lo resuelve del todo.

### Lo verificado en el banco

**Los builds de depuración NO reportan a Crashlytics.** `FoodRankerApp.onCreate` llama
a `setCrashlyticsCollectionEnabled(!BuildConfig.DEBUG)` **desde el commit inicial**
(`bf50adb`, 16 de mayo). Comprobado que surte efecto, leyendo el estado persistido en
el propio aparato:

```
run-as com.app.foodranker cat shared_prefs/com.google.firebase.crashlytics.xml
  <boolean name="firebase_crashlytics_collection_enabled" value="false" />
```

Esto importa porque **el tercer aviso es `RuntimeException: PRUEBA DE BANCO -- quitar`**,
que es literalmente el `throw` inyectado a mano el 11 de diciembre para ver el estado de
error de `BloqueadosScreen`. Ese `throw` nunca se commiteó y solo existió en una build de
depuración local. Con la recogida apagada en depuración, **no debería haber llegado**.
La contradicción queda abierta.

**En uso normal la app no provoca denegaciones de permisos.** Recorrido completo con el
registro vigilando: cero `PERMISSION_DENIED`. Y ninguna colección cerrada en
`firestore.rules` (`saves`, `bloqueadoPor`, `moderacion`, `reports`,
`borradosIncompletos`, `venues`, `challenges`) recibe escrituras desde el cliente —
comprobado por grep, 0 en las siete.

⚠️ Se descartó la hipótesis obvia: la regla muerta de `challenges` **permite leer**
(`allow read: if isSignedIn()`), así que no puede ser la fuente del `PERMISSION_DENIED`.

### Un hueco real encontrado de paso: el filtro de ruido no mira las causas

`Fallos.reportar` descarta los errores del entorno para no llenar Crashlytics de ruido:

```kotlin
if (e is Exception && ErrorMapper.esDelEntorno(e)) return
```

Pero `isNetworkError`, `isTimeoutError` y `isCancelledError` solo miran **`e.message`**,
nunca `e.cause`. Un error de red **envuelto** en otra excepción cuyo propio mensaje no
lleve esas palabras **se cuela**. Es una explicación plausible del primer aviso
(`okhttp3.Dns…GaiException: EAI_NODATA`), aunque no está demostrada.

⚠️ Y una asimetría que **está bien y no hay que tocar**: `esDelEntorno` NO incluye
`isPermissionError`, aunque la función existe. Es deliberado — una denegación de
permisos **sí** es un fallo que hay que reportar. Así que el segundo aviso no es ruido
filtrable: la app lo reportó a propósito.

### Lo que falta, y solo se ve en la consola

Para cerrar los tres hace falta, por cada uno: **versión de la app, fecha y la pestaña
"Registros"** (el breadcrumb que escribe `Fallos.reportar` con `log(donde)`, una frase
corta en castellano que dice qué se estaba intentando).

---

## Places sin tope de tiempo, y el botón que mentía — 2026-12-17

Salió al querer **ver reproducido** el último punto abierto de la lista ("¿Qué pido
aquí?" muerta tras un fallo de red). Al montar el banco apareció un fallo mayor y
distinto del que se iba a arreglar, así que van los dos juntos.

### 1 · `nearbyVenues()` y `searchVenues()` no tenían tope de tiempo

`placesClient.searchNearby(...).await()` y `searchByText(...).await()` esperaban
indefinidamente. **Sin red el `Task` no completa**: el SDK reintenta la resolución de
DNS por su cuenta y no se rinde. Reproducido en el banco con el modo avión puesto —
**a los 200 segundos la llamada seguía viva**, sin error y sin resultado.

Consecuencia en pantalla: el indicador girando para siempre y ninguna forma de salir
salvo abandonar la pantalla. Afecta a **dos pantallas**, no a una: "¿Qué pido aquí?"
y el buscador de locales de Publicar plato, que llama a las mismas dos funciones.

Arreglo: `withTimeoutOrNull(BUSQUEDA_TIMEOUT_MS)` con **15 s**. Una respuesta buena
tarda 1-3 s.

⚠️ **`withTimeoutOrNull` y no `withTimeout`, a propósito.** El segundo lanza
`TimeoutCancellationException`, que **es** una `CancellationException`, y el
`runCatching` de fuera la confundiría con que el usuario se ha ido de la pantalla.

**Verificado que la rama del tope se ejecuta**, no deducido: bajado a 1 ms en una
build de banco, el registro dio `nearbyVenues falló: Places no respondió en 0 s`.
Devuelto a `15_000L` después, y comprobado que no queda rastro de la marca
`PRUEBA DE BANCO` en el fichero.

### 2 · Un fallo de red retiraba el botón y además mentía

`searchNearbyViaPlaces()` ponía `searchedPlaces = true` **también en el `onFailure`**.
El campo significa "se buscó y este es el resultado", así que un fallo lo dejaba
afirmando algo que no había pasado.

Viene de `11d8fe1` (29 de agosto), no de la ronda de diciembre.

**A/B en el banco, mismo fallo (`Unable to resolve host places.googleapis.com`),
mismo instante:**

| | antes | después |
|---|---|---|
| botón "Buscar locales cercanos" | **desaparece** | **sigue ahí** |
| mensaje | "Tampoco hemos encontrado locales cerca." | "Puedes buscar qué locales hay cerca…" |
| reintentar | imposible desde la pantalla | **segundo toque = segunda búsqueda** (20:19:07 → 20:19:51) |

El mensaje de "antes" es lo peor de los dos: afirma que se buscó y no había nada,
cuando no se llegó a buscar.

⚠️ **Corrección a lo que se dijo en su momento:** se afirmó que salir de la pantalla
y volver **tampoco** devolvía el botón. **Es falso, comprobado**: el ViewModel está
atado a la entrada de navegación, así que al volver nace limpio y el botón vuelve. El
fallo real es que no había forma de reintentar **sin salir**, más el mensaje falso.

### 3 · Lo que NO se rompió, y era lo que había que demostrar

La distinción entre "falló" y "se buscó y no había nada" es el objeto del cambio, así
que se gastó **una llamada deliberada a Places** para verla:

| camino | `searchedPlaces` | botón | mensaje |
|---|---|---|---|
| falla (DNS o tope) | `false` | sigue | "Puedes buscar…" + aviso de error |
| responde, 0 locales | `true` | se retira | "Tampoco hemos encontrado locales cerca." |

Con la ubicación en medio del Atlántico la búsqueda **respondió vacía**, el botón se
retiró y el mensaje pasó a ser el de "no hay nada" — que ahí **es verdad**. El mismo
texto que era mentira al fallar es cierto aquí.

### 4 · Una trampa del banco, anotada

El fallo sin red tiene **dos modos distintos**, y cuál sale depende del estado previo
de la red:

- **Cuelgue indefinido** (>200 s) si se activa el modo avión con la app ya caliente.
- **Fallo en menos de 1 s** (`Unable to resolve host`) desde un arranque en frío ya
  sin red.

La primera tanda de medidas salió por el segundo camino y **el tope de 1 s ni siquiera
llegó a saltar**: perdió la carrera contra el DNS. Hizo falta bajarlo a 1 ms para
ejercitar esa rama. Si solo se prueba un modo, media solución se queda sin verificar.

### Lo que no cubre

El tope **no** se puso en `resolveVenue()`, que va por Firebase Functions y ya tiene
el suyo propio (el del SDK de callables), ni en `currentLocation()`, que es pública y
la usan otras pantallas.

---

## R8 en el aparato, muerte de proceso, sin red y 130% — 2026-12-17

### El truco que hace posible probar R8 sin perder la sesión

El release no se podía instalar en el banco: mismo `applicationId` que el debug y firma
distinta, así que `adb install -r` exige desinstalar, y eso se lleva la sesión del
revisor, cuya contraseña no está en el repo (y no debe estarlo).

Pero **lo que hay que probar de R8 es el código minificado, no la firma**. Construyendo el
release con la clave de depuración, la firma coincide con lo instalado y entra encima:

```
./gradlew assembleRelease \
  -Pandroid.injected.signing.store.file=C:/Users/User/.android/debug.keystore \
  -Pandroid.injected.signing.store.password=android \
  -Pandroid.injected.signing.key.alias=androiddebugkey \
  -Pandroid.injected.signing.key.password=android
```

No toca ningún fichero del repo. Comprobado antes de fiarse:

| | |
|---|---|
| firma del APK | `CN=Android Debug`, sha256 `7f3c39d4…`, **idéntica** a `~/.android/debug.keystore` |
| minificado | **1 dex de 9,72 MB**, el mismo que el del AAB · `mapping.txt` generado |
| el AAB bueno | md5 `5405fab1dcfd` **antes y después**: no se tocó |
| instalación | `adb install -r` **sin desinstalar**, sesión del revisor viva |

Al terminar se devolvió el debug al banco, y la sesión sobrevivió a los **dos** cambios.

### R8: nada roto

Recorrido entero sobre el minificado. Lo que R8 puede romper es justo lo que se miró:

| | medido |
|---|---|
| deserialización de Firestore | **65 platos**, rankings, comentarios y valoraciones ✔ |
| búsqueda `nameLower` | `rosa` → Rosa Jimenez ✔ |
| reloj ISO de la liga | "Semana 51 · Termina en 3d 18h" ✔ |
| cadenas (`shrinkResources`) | la sección "Tu cuenta" completa, Términos con su fecha ✔ |
| barra de estado | Perfil 19,43 · Liga 5,63 ✔ |
| diálogo de idioma al girar | sobrevive ✔ |
| registro | **0 FATAL, 0 ClassNotFound, 0 NoSuchMethod, 0 errores de nivel E** |

Los únicos avisos son `Missing inline cache for void M2.t.r()`, del JIT de ART — y esos
nombres ofuscados son la prueba de que R8 está activo.

### Muerte de proceso: el diagnóstico importa más que el resultado

`am kill` con la app al fondo, y vuelta con el intent del lanzador (`monkey -c LAUNCHER`;
`MainActivity` es `singleTop`, así que la tarea no se descarta).

| | restaura |
|---|---|
| ruta (se volvió al Perfil) | **sí** |
| scroll del Perfil | **no** |
| diálogo de idioma abierto | **no** |
| **scroll de Términos** | **sí, exacto** ("12. Eliminación de cuenta" antes y después) |

Esa última fila es la que explica las otras dos y evita acusar al código de la ronda: el
estado guardado **sí se restaura** en esta app. Lo que no se restaura es el scroll de una
lista cuyo contenido llega **asíncrono**: al restaurar, la lista está vacía y el índice
guardado se recorta a 0. Y el diálogo de idioma vive en un `item { }` que queda muy abajo
en esa lista, así que ni se compone.

**No es una regresión, y el guardia nuevo no puede causarlo**: tras morir el proceso
`yaCompuesto` arranca en `false`, de modo que el efecto **no** desplaza. El arreglo que
hicimos cubre el giro —verificado dos veces— y la muerte de proceso es un caso más duro
que no alcanza, por una razón que es de carga asíncrona, no suya.

### Sin red: no se pueden reproducir los caminos de error

Modo avión (`Active default network: none`), app reiniciada para vaciar la memoria. Y sigue
funcionando entera: **65 platos**, el ranking, la búsqueda de personas por `nameLower`, e
incluso "¿Qué pido aquí?" con su local a 146 m. Todo de la caché de Firestore.

O sea que **cortar la red no sirve para probar los `catch` que cambiamos**. Es un dato útil
por partida doble: dice que la app aguanta bien sin cobertura, y dice que esos caminos
siguen sin poder ejercitarse sin un segundo usuario o un emulador de Firestore.

### 130% y oscuro sobre el minificado

| | medido |
|---|---|
| cabecera del perfil al 130% | avatar entero dentro del degradado; **"Seguidores"/"Siguiendo" a una línea** ✔ |
| Invita amigos al 130% | "Compartir mi código" nace **recortado a 24 px** y al desplazar se ve entero (y=790-853) ✔ |
| el texto de los 100 XP al 130% | y=1330-1456, dentro de pantalla ✔ |
| diálogo de idioma al 130% | las tres opciones y Cancelar, sin recortes ✔ |
| hoja de valorar, **oscuro + 130%** | "Publicar valoración" en y=1300-1365, barra en 1544 ✔ |
| reloj, oscuro al 130% | 17,01 ✔ |

La fila de Invita amigos es la mejor prueba de que el scroll que le añadimos no era
cosmético: **al 130% el botón principal nace inalcanzable sin él.**

### Una nota mía que estaba mal: F19 ya estaba cerrado

Llevaba varios resúmenes diciendo que F19 seguía pendiente "en cinco sitios". **Falso.** Se
cerró el **13 de diciembre** en `c1723b9`, y el documento ya lo decía; lo que arrastraba el
error eran mis recapitulaciones. Comprobado sitio por sitio: los **siete** botones naranjas
que pueden deshabilitarse usan ya `botonNaranjaColors(ocupado)`, el ayudante de
`ui/theme/BotonNaranja.kt` que resuelve los dos casos —ocupado se queda naranja, inactivo
usa el apagado de Material—. Las líneas que citaba mi nota ni siquiera existían ya.

De paso quedó medido el caso inactivo en vivo: **3,14** en oscuro. No es un fallo —WCAG
exime a los controles deshabilitados y es el gris estándar de Material, no un color
nuestro pisando nada—, pero ahora está el número.

### Producción, al cerrar: intacta

```
platos 0 · valoraciones 0 · seguimientos 0 · invitaciones 0 · bloqueados 0
usuarios: 15 | nameLower mal: 0 | platos en total: 65
```

Banco devuelto: tema claro, letra al 100%, auto-giro encendido, red restaurada y el build
de depuración (`b12cbce8`) reinstalado.

### Lo que sigue sin poder probarse aquí

- **Entrar con Google desde una instalación de Play.** Play re-firma con su clave y eso
  cambia el SHA-1 que ve Google Sign-In. Ya mató el login una vez. Exige subir a un canal
  de pruebas internas.
- Los caminos que escriben en datos de otra persona: seguir, bloquear, denunciar, publicar.
- **La actualización 1.13 → 1.14 se descartó tras comprobarla**: no hay base de datos local
  (ni Room ni SQLite) y **ninguna clave de preferencias cambió** en la ronda, así que no hay
  superficie persistente que pueda romperse al actualizar.

## Recorrido funcional sobre el build final — 2026-12-17

El hueco que justifica esta pasada, medido antes de hacerla: de los **35 ficheros Kotlin
que cambiaron en la ronda, 32 no los nombra ninguna prueba**, y cada pantalla se verificó
en su día contra un build que **no contenía los commits posteriores**. Nadie había
recorrido la app entera contra el build final.

Banco: emulador arrancado con `-no-snapshot-load`, 720x1640, densidad 320, tres botones,
tema claro, letra al 100%. **md5 de la APK construida e instalada iguales (`b12cbce8`)**,
del commit `fbea157`. La sesión del revisor se mantuvo viva en todo momento: no se
desinstaló ni se hizo `pm clear`.

A diferencia de las pasadas anteriores, esta **no mide colores**: ejercita los caminos de
lógica que cambiaron. Un color se ve en una captura; un `BackHandler` o un guardia de
scroll, no.

### El reloj de la liga, tres veces y contra el reloj de verdad

| | dispositivo (GMT) | la app | correcto |
|---|---|---|---|
| mié 16 dic 08:31 | faltan 4d 15h 29m | **4d 15h** | ✔ |
| jue 17 dic 05:06 | faltan 3d 18h 53m | **3d 18h** | ✔ |
| semana ISO de hoy | `2026-W51` (Python) | **Semana 51** | ✔ |

Esto vale **encima** de las 8.760 comprobaciones unitarias de `RelojDeLigaTest`, no en su
lugar: las pruebas comparan dos algoritmos, esto compara contra el reloj del aparato en
dos días distintos. Importa porque el servidor reparte el XP por esa misma clave.

### `BackHandler` de Publicar plato — las dos ramas

Era el fallo más destructivo de la ronda: en el paso 2 el atrás se llevaba foto, local,
notas, precio y comentario **sin preguntar**.

| | esperado | medido |
|---|---|---|
| paso 1 con datos → atrás | pregunta | **"¿Descartar plato?"** con sus dos botones ✔ |
| "Seguir editando" | conserva | nombre intacto en el campo ✔ |
| **paso 2 → atrás** | vuelve al paso 1 | **paso 1, nombre Y foto intactos** ✔ |

Para llegar al paso 2 hace falta foto, y ahí salió algo que no buscaba: **el detector de
comida de la app rechazó la captura de pantalla** que empujé a la galería ("No hemos
detectado comida en esta foto"). Hubo que usar una foto real que ya estaba en el
emulador. El detector funciona.

El borrador se cerró con **"Descartar"**, que no publica nada.

### Guardia de scroll del perfil (`yaCompuesto`) — las dos mitades

Es el arreglo más sutil de la ronda y tenía que cumplir dos cosas contrarias:

| | esperado | medido |
|---|---|---|
| girar a horizontal y volver | **conservar** la posición | seguía en "Tu galería está vacía" ✔ |
| cambiar de pestaña | **subir** al inicio | saltó a "Play reviewer" ✔ |

Sin el guardia, el `LaunchedEffect(activeTab)` dispara también en la primera composición y
tira la posición que `rememberLazyListState` acaba de restaurar.

### Diálogo de idioma al girar

Abierto en vertical, girado a horizontal: **sobrevive con las tres opciones**. Y el scroll
que se le añadió hace su trabajo: en horizontal (720 de alto) "English" sale recortado a
**12 px**, y desplazando dentro del diálogo pasa a sus **40 px completos**. Sin scroll era
inalcanzable. Cerrado con "Cancelar": el idioma no se tocó.

### Barra de estado al navegar (`darkStatusBarRequests`)

El traspaso completo, que es para lo que existe el contador:

| | reloj / fondo | contraste |
|---|---|---|
| A. Perfil (pide iconos claros) | `#FFFFFF` / `#190901` | **19,43** ✔ |
| B. Ranking tras soltar | `#666666` / `#FFFFFF` | **5,74** ✔ |
| C. Liga **después** del Perfil | `#636464` / `#F8F9FA` | **5,63** ✔ |

El 5,63 de la Liga es exactamente el valor que dio al arreglarla. No se queda en blanco.

⚠️ **Casi reporto un fallo que no existía.** Mi primera tanda dio "la Liga sale oscura al
llegar y blanca al volver". Era mentira: el toque en la barra inferior no había navegado,
porque **ni Liga ni Perfil llevan barra inferior** — las dos se abren desde Ranking como
pantalla propia. Lo que medí como "Liga" era el Perfil. Lo cacé mirando la captura.
**Leer el nombre de una pantalla en un volcado no prueba que estés en ella.**

### Permiso de avisos tras el onboarding

Reiniciado el onboarding (borrando `shared_prefs/foodranker_prefs.xml`, que solo contenía
ese booleano) y limpiada la marca `USER_FIXED`, sin la cual Android no vuelve a enseñar el
diálogo y la prueba da un falso acierto.

| | medido |
|---|---|
| página 1 | limpia, **sin diálogo encima**; reloj 19,27 ✔ |
| página 2 | limpia; reloj 17,65 ✔ |
| página 3 | limpia; reloj 19,27 ✔ |
| botón "¡Empezar a descubrir!" | acaba en y=1356, barra en 1544 ✔ |
| **al pulsarlo** | **sale el permiso**, en el momento correcto ✔ |

Denegado, y la app aterriza en Ranking con `onboarding_done` de vuelta a `true` **escrito
por ella misma**. El permiso quedó en `granted=false, flags=[USER_SET|USER_FIXED|…]`,
idéntico al original, comprobado antes y después.

### Lo demás, confirmado en el build final

- **Búsqueda de personas (F13):** `rosa` → Rosa Jimenez ✔ · `PATRI` → Patricia Nuñez ✔ ·
  `zzz` → estado vacío partido en título y mensaje ✔. Contra datos reales, en solo lectura.
- **Invita amigos:** el scroll llega al final; *"Tú ganas 100 XP y tu amigo 50 XP de
  bienvenida"* queda en y=1360-1456, dentro de pantalla. Antes era inalcanzable.
- **Términos:** la fecha dice **"noviembre 2026"**, y la pulsación larga sobre
  `foodranker.app@gmail.com` **lo selecciona**, con los dos tiradores visibles en la
  captura. (La barra flotante va en ventana aparte y no sale en el volcado.)
- **Hoja de valorar (F12):** "Publicar valoración" acaba en y=1356 con la barra en 1544.
  Abierta y cerrada con atrás, **sin publicar**.
- **Cabecera del perfil:** con la bio vacía del revisor, el avatar queda entero dentro del
  degradado y no pisa el icono de compartir.

### Producción, antes y después: intacta

Sonda de solo lectura con el Admin SDK al terminar:

```
platos del revisor       : 0 OK      seguimientos : 0 OK
valoraciones del revisor : 0 OK      bloqueados   : 0 OK
invitaciones del revisor : 0 OK      listas       : 0
usuarios: 15 | nameLower descuadrados: 0 OK
platos en total: 65
```

`adc_tmp.json` y el script borrados; `git status --untracked-files=all` vacío.

### Fase 4 (reglas contra el emulador local): no hace falta repetirla

El último commit que toca `firestore.rules` es `cb80693`, que es **exactamente** el que se
verificó contra el emulador local antes de desplegar —incluido que los clientes de la 1.13,
que no envían `nameLower`, siguen pudiendo registrarse y cambiar de nombre—. Y la paridad
repo ↔ producción ya está confirmada por sha256. Nada se ha movido desde entonces.

### Lo que esta pasada NO cubre

- **La app minificada en un móvil.** La verificación de R8 es estática (114/114 campos,
  15/15 strings nuevos, 0/8 borrados). Instalar el release exige desinstalar, y eso se
  lleva la sesión del revisor, cuya contraseña no está en el repo.
- **Entrar con Google desde una instalación de Play**, que sigue sin comprobarse desde la
  v29: Play re-firma con su clave y eso cambia el SHA-1 que ve Google Sign-In.
- Los caminos que escriben en datos de otra persona: seguir, bloquear, denunciar, publicar.

## Versión 1.14 (`versionCode 31`) — AAB construido 2026-12-16

El AAB firmado está en `app/build/outputs/bundle/release/app-release.aab`, **13,0 MB**.
Comprobado leyendo el manifest del propio bundle, no fiándose del build: `versionCode`
`31`, `versionName` `1.14`, firmado (`META-INF/KEY0.RSA`). Las notas de versión en los dos
idiomas están en `docs/NOTAS_VERSION_1.14.md`.

### ⚠️ Lo que NO se pudo hacer, y por qué

**No se puede instalar el build de release en el banco sin perder la cuenta del revisor.**
`debug` va firmado con la clave de depuración y `release` con el keystore, y los dos
comparten `applicationId` (no hay `applicationIdSuffix`). Instalar el release exige
**desinstalar** primero, y eso borra la sesión; la contraseña del revisor no está en el
repo a propósito. Así que las 24 pantallas **no** se han recorrido sobre código minificado.

Lo que sí se hizo es verificar R8 **estáticamente**, que cubre el riesgo concreto:

| comprobación | resultado |
|---|---|
| campos de los `data class` del modelo presentes en el DEX | **114 de 114** |
| strings nuevos de diciembre en el APK de release | **15 de 15** |
| strings borrados que aún aparezcan | **0 de 8** |
| traducciones al castellano | presentes |
| clases de `data.model` renombradas por R8 | **0** (identidad en el mapping) |

Eso importa porque **Firestore serializa por reflexión**: si R8 renombrase `nameLower` a
`a`, la búsqueda de personas funcionaría en debug y estaría rota sólo en release. El
`-keep` de `proguard-rules.pro:31` lo impide, y ahora está medido, no supuesto.

### El DEX da por contestado uno de los dos plazos de Play

**9,72 MB en un solo fichero DEX.** La exigencia de cobertura DEX de los *Product
Requirements* (plazo 15 de febrero de 2027) se aplica a apps con **más de 10 MB** de DEX,
así que por ahora **no nos aplica** — aunque por poco, conviene volver a medirlo en cada
versión. De referencia: el build de debug sin minificar son 87 MB en 19 ficheros DEX.

### Un falso positivo que hubo que perseguir

El barrido del DEX dio `isPremium` y `getPremium` como **ausentes**. No es que R8 los
quitara: **`User` no tiene ningún campo premium**. El modelo sólo guarda un comentario
explicando por qué `banned` se llama así y no `isBanned` (ver [[project_kotlin_firestore_is_prefix]]).
La ausencia era correcta.

## Paridad repo ↔ producción — 2026-12-16

Sondas de **solo lectura** contra producción, con el Admin SDK y la API de Rules. No se
desplegó ni se escribió nada. Las cuatro cuadran:

| qué | repo | producción | |
|---|---|---|---|
| índices de Firestore | 20 | 20 | **idénticos uno a uno** |
| `firestore.rules` | 37.263 B | 37.263 B | **mismo sha256**, `99564573f451` |
| `nameLower` en `users` | — | 15 de 15 | correctos, y `orderBy("nameLower")` los ve a los 15 |
| Cloud Functions | 20 en `src/` | 20 en europe-west1 | **mismos nombres**; `awardAdXp` no está en ninguno de los dos |

El ruleset vivo se actualizó por última vez el **2026-12-13 a las 11:35 UTC**, que es el
despliegue de la búsqueda de personas.

### ⚠️ La comparación de índices da 40 falsos si se hace a lo tonto

Firestore **añade siempre un `__name__` implícito** al final de cada índice, y el fichero
del repo no lo escribe. Comparar las dos listas tal cual dice que **sobran 20 y faltan 20**
—o sea, que un `deploy` borraría todo— cuando en realidad son los mismos 20 índices. Hay
que quitar ese campo antes de comparar. Esto importa porque
`firebase deploy --only firestore:indexes` **sí borra** lo que no esté en el fichero: creerse
ese falso desfase lleva a "arreglar" algo que no está roto.

### Dos cosas que la libreta tenía mal

- **Las funciones desplegadas son 20, no 18.** La nota venía de antes de que se añadieran
  `paginaInicio` y `paginaPlato`, que son las que sirven el hosting de los enlaces.
- **`functions/lib/` local estaba desfasado** (le faltaban esas dos). No es un problema:
  `lib/` está en `.gitignore` y `firebase.json` tiene un `predeploy` que corre
  `npm run build`, así que cada despliegue reconstruye desde `src/`. Lo que vale para
  comparar con producción es **`src/*.ts`**, no `lib/index.js`.

## Re-medición de las pantallas 1–8 contra el tema de hoy — 2026-12-16

Las pantallas 1 a 8 se midieron el 8 y el 9 de diciembre, y `Theme.kt`/`Color.kt`
cambiaron **cuatro veces después** (12-09, 12-10, 12-11 y 12-13). La sospecha era que
hubieran quedado medidas contra un tema que ya no existe.

### Lo primero: el diff del tema acota el problema

**Ningún token cambió de valor.** El diff de `Color.kt` son 22 líneas y las 22 son
constantes **nuevas** (`ErrorSoft*`, `ErrorStrong*`, `Notif*Soft*`, `Rank*`). Lo que sí
cambió son las ranuras de Material en `Theme.kt`:

| ranura | antes | ahora |
|---|---|---|
| `error` | `ErrorRed` | `ErrorStrongLight` / `ErrorStrongDark` |
| `surfaceVariant`, `onSurfaceVariant` | defecto de Material (lila) | `SurfaceMuted` / `TextSecondary` |
| `outline`, `outlineVariant` | `DividerColor` / defecto | `TextSecondary` / `DividerColor` |
| `surfaceContainer` ×6 | defecto de Material (lila) | superficies de la app |

Eso reduce la pregunta a: *¿qué componente de las pantallas 1–8 se apoya en esas
ranuras?* Contados en el código: `DiscoverScreen` (pantallas 2, 3 y 4) **ninguno**;
`AuthScreen` (1) ninguno; `ExploreScreen` (5, 6, 7) un campo de texto, dos menús y ocho
chips; `PlateDetailScreen` (8) un campo, siete menús, un diálogo y ocho hojas.

### El resultado: nada se movió, y la razón importa

Medido en el píxel, en claro **y** en oscuro: **36 comprobaciones, las 36 pasan.**

La razón de que nada se moviera es que **cada componente fija sus colores a mano** desde
`FoodTheme.colors`, en vez de dejárselos a Material. Verificado en el código, no deducido
de la captura: los dos únicos campos de texto de esas pantallas (`PlateDetailScreen:524`
y `ExploreScreen:136`) traen su propio bloque `OutlinedTextFieldDefaults.colors(...)`, y
los chips salen blancos (claro) o `SurfaceDark` (oscuro), no `surfaceVariant`.

O sea que **el remapeo de ranuras es una red de seguridad**, no un cambio de aspecto. En
las pantallas 1–8 el único que se apoya en esa red es `EmailAuthSheet.kt:230`, y la red
lo **mejoró**: `colorScheme.error` como letra pasó de **3,76 (fallaba)** a **5,62**.

⚠️ **Lo que NO se pudo ver**: la pantalla 1 (`AuthScreen`) y su `EmailAuthSheet` exigen
cerrar sesión, y la contraseña del revisor no está en el repo a propósito. Esos dos van
verificados **contra el código y el cálculo, no contra el banco**.

### Dos trampas de medición que casi producen hallazgos falsos

**1. En tema oscuro la tinta es el píxel más CLARO del rectángulo, no el más oscuro.**
La primera tanda en oscuro dio **nueve fallos de 1,00**: eran el fondo midiéndose contra
sí mismo. Con la regla invertida, los nueve pasan entre 5,86 y 17,42. ⚠️ Y hay una
excepción dentro de la excepción: en un chip o un botón **naranja** la tinta es negra
también en oscuro, así que ahí vuelve a valer la regla del píxel más oscuro.

**2. Un solapamiento visto en una captura puede ser transitorio.** En la pantalla 8 el
FAB de valorar aparecía encima de la última valoración, tapándole la bandera de denuncia.
Antes de anotarlo se bajó hasta el final de verdad: **abajo del todo no hay solapamiento**,
la lista tiene hueco de sobra. Era el FAB flotando sobre el contenido a media pasada, que
es lo que hace un FAB.

### ⚠️ Pendiente de revisar: el campo de comentario no tiene borde visible

El `OutlinedTextField` de comentarios usa `FoodTheme.colors.divider` como borde en reposo,
y eso da **~1,2 en los dos temas** (`#E5E7EB` sobre blanco, `#2C2C2E` sobre `#1C1C1E`).
Lo único que identifica el campo es su texto de pista, a 4,83 en claro y 5,86 en oscuro.

Dos matices antes de tratarlo como fallo: **es igual en los dos temas**, así que parece
una decisión de diseño y no un descuido del modo oscuro; y es **anterior** a esta revisión
(`1c43ebe`, 17 de noviembre de 2026). Pero conviene saber que el commit `077ba1e`, que
subió `outline` a `TextSecondaryDark` para que los campos tuvieran borde en oscuro, **no
alcanza a este campo**, porque este se lo fija a mano.

## Revisión del diff como código — 2026-12-15

Las 24 pantallas se revisaron **mirándolas**: *¿se ve bien?*. Esta pasada lee los mismos
cambios como código: *¿está bien escrito?*. Alcance `a79cb11^..f10fae0`: 38 commits,
47 ficheros, ~2.400 líneas de código (las otras 2.916 son este documento).

### Lo que salió limpio

Verificado uno a uno, no por encima: los 9 ViewModels con cambios, `MainActivity`,
`Theme.kt`/`Color.kt`, `firestore.rules`, `proguard-rules.pro`, los dos relojes
`while (true)`, el `BackHandler` de Publicar plato, el contador `darkStatusBarRequests`,
y los dos comprobadores.

Cuatro barridos de riesgo, los cuatro en cero:

| barrido | resultado |
|---|---|
| `!!` introducidos | **0** |
| strings borrados con referencias vivas | **0 de 8** — y no hay `getIdentifier` en toda la app, así que el compilador valida cada `R.string` |
| hex a pelo nuevos | los 7 son paradas de degradado, van marcados `// tema-fijo:`, o **están dentro de comentarios** que explican lo que se quitó |
| `remember` sin clave, efectos mal keyeados | ninguno |

### Lo que se arregló

**1 · `fichaDeRespaldo` nacía sin `nameLower`** (`TerminosViewModel`). El default del
modelo es `""`, y la regla `allow create` de `users` **no** valida ese campo contra
`name.lower()`, así que la ficha se habría creado tan campante y habría quedado
invisible para la búsqueda de personas, que consulta `orderBy("nameLower")` y no `name`.
Comprobado que el camino de verdad sí lo escribe (`AuthRepository.syncUserDocument`,
`nameLower = displayName.lowercase()`). **No era un fallo vivo**: hoy no se puede llegar
a esa ficha. Arreglo de una línea, con el nombre extraído a variable para no calcularlo
dos veces.

**2 · El KDoc de ese mismo ayudante afirmaba lo contrario que el código.** Decía *"solo
se ejecuta tras un `NOT_FOUND`"* cuando doce líneas más arriba, en la llamada, está
escrito que desde el cliente ese caso llega como **`PERMISSION_DENIED`** y que fiarse del
`NOT_FOUND` habría dejado el seguro muerto. Era exactamente la creencia que ya costó una
iteración, dejada escrita en el sitio donde alguien la lee primero.

**3 · `NearbyDishesViewModel` no tenía `clearError()`**, y su pantalla era la única de
cinco con snackbar de error que no lo llamaba:

| pantalla | `clearError()` antes |
|---|---|
| Liga, Detalle de plato, Perfil, Invita amigos | ✔ |
| **Platos cerca de ti** | ✘ |

El modo de fallo sería *el mismo mensaje dos veces seguidas no vuelve a avisar*, porque
`LaunchedEffect(uiState.error)` se dispara por CAMBIO de valor. **Se comprobó que hoy no
hay camino que lo provoque**: el `onFailure` pone `searchedPlaces = true` y eso retira el
botón de reintentar. Y se comprobó antes de tocarlo que `uiState.error` **no lo lee nada
más** en esa pantalla, así que limpiarlo no puede borrar ningún bloque de error. Es
cerrar la trampa, no arreglar un defecto.

### ⚠️ Pendiente de revisar: un fallo de red deja muerta "¿Qué pido aquí?" para toda la visita

Encontrado de paso y **anterior a esta revisión**: viene de `11d8fe1`, del 29 de agosto
de 2026. El `onFailure` de `searchNearbyViaPlaces()` pone `searchedPlaces = true`
**también al fallar**, así que el botón "Buscar cerca" desaparece y la única salida es
salir de la pantalla y volver a entrar.

Tiene su lógica —cada toque es una llamada **facturada** a Places, y de ahí el guardia de
reentrada que se le puso el 14 de diciembre—, pero una cosa es no dejar insistir y otra
es no dejar reintentar nunca. **No se toca: cambiarlo es decisión de producto y cuesta
dinero real si se elige mal.**


## Lote de verificación en el banco de pruebas — 2026-12-08

Emulador `FoodRanker_Test` con la geometría del Redmi (`wm size 720x1640`,
`wm density 320`, overlay `navbar.threebutton`), castellano por app, APK de depuración
recién hecho. Capturas en el directorio de trabajo de la sesión, prefijo `v`.

### Lo que se confirma que funciona

| cambio | resultado |
|---|---|
| Contador adaptativo (pantalla 2) | ✅ pone **"5d 1h"**, no "5d 07:08:48" |
| Carrusel sin la afirmación falsa (4) | ✅ **"¿Qué se come bien cerca de ti?"** |
| Título del plato a dos líneas (2) | ✅ se lee *"Nachos con jalapeños, salsa de guacamole, verduras, ca…"* en vez de cortarse en *"salsa de g…"* |
| Velo del degradado (2) | ✅ las **dos** líneas se leen sobre la foto |
| Subtítulo reordenado (2) | ✅ la ciudad va antes que los votos |
| Tarjeta de misión en verde (2) | ✅ **la duda queda resuelta: funciona.** No desaparece, el borde la define, y la jerarquía mejora — ahora lo que más llama son las fotos de los platos, que es lo correcto en una app de comida. No hace falta tocar la elevación ni pasar a `accentSoft` |
| Estado vacío con `EmptyStateCentered` (3 y 4) | ✅ icono vectorial naranja en vez del 📍 y el 👥 **azul**, título en negrita y botón en los dos casos |
| **F2 · hoja de editar perfil** | ✅ se abre expandida y el botón de guardar se ve entero. **Y con el teclado abierto el contenido sube y el botón queda pulsable**, que era lo imposible antes |

### Dos fallos NUEVOS que solo aparecen al verlo

**9. (pantalla 2) El nombre de la app se partía en dos al 130% de texto.** Salía
*"FoodRanke"* encima de *"r"*. La cabecera lleva el logo (32dp) y tres botones de icono
(48dp cada uno), así que a la marca le quedan ~142dp de los 360 del móvil: a 20sp cabe
justa y al 130% pasa de ~125dp a ~163dp. Arreglado con `autoSize` (`StepBased`, de 14 a
20sp) y `maxLines = 1`: crece con el sistema mientras quepa y solo entonces encoge.
Descartado truncar con ellipsis (deja la marca en *"FoodRanke…"*) y clavar el tamaño en
dp (le quita al usuario el ajuste de accesibilidad). **Verificado: ya cabe en una línea.**

**10. (pantalla 23 · Splash) La versión salía partida por la barra de navegación.** El
`v1.13` del pie tenía `.padding(bottom = 36.dp)` y nada más: con `enableEdgeToEdge()` la
pantalla se dibuja por debajo de la barra, que con tres botones ocupa 48dp. **Pasaba
también al 100% de texto**, no solo al 130%, así que llevaba roto en todos los móviles
con barra de tres botones. Es el mismo vicio que F2 en otra forma: un número inventado en
lugar del inset real — justo lo que ya avisaba el comentario de `ProfileScreen:1872`.
Arreglado con `navigationBarsPadding()`, que **aquí sí funciona**: lo de que no sirva es
cosa de `ModalBottomSheet`. **Verificado: `v1.13` se lee entero.**

### El resto a 130%

Las tarjetas de plato, la tarjeta de misión y los dos estados vacíos **aguantan** el texto
al 130% sin cortarse ni desbordar.

### Lo que falta del lote

Las pantallas **1 (Entrada)**, **22 (Onboarding)** y **24 (Aceptar términos)** necesitan
cerrar sesión, y para volver a entrar hace falta la contraseña del revisor, que no está en
el repo. Pendiente de hacerlo con Sergio delante.

**Verificaciones que pasan tras los dos arreglos nuevos:** `assembleDebug`,
`check_strings.py`, `check_args.py`, `find_unused.py`, `check_theme_colors.py`,
`check_contrast.py` (0 críticos).

## Lote de verificación, segunda parte (sesión cerrada) — 2026-12-08

### Pantalla 1 · Entrada — ✅ verificada, todo correcto

Los seis cambios se ven: degradado terminando en `#CC4414` (no en el naranja de marca),
**logotipo oficial de Google** multicolor en vez de la letra azul, *Entrar con correo*
como `OutlinedButton` con borde blanco, enlaces legales en blanco sólido y legibles, y el
tagline partiendo solo. Las tres pastillas (*Global · Valorar · Compartir*) no se truncan.

**Al 130% entra entera**, sin cortes. El botón de Google pasa a dos líneas pero **caben
dentro**: el `heightIn(min = 56.dp)` del 22 de noviembre está haciendo su trabajo, y el
comentario del código ya documentaba este caso exacto. No es un fallo.

*(Una prueba a densidad 560 mostró todo desbordado, pero 720px a 560dpi son 206dp de
ancho: un móvil que no existe. **No cuenta como hallazgo.**)*

### Pantalla 22 · Onboarding — capturada por primera vez, y trae cuatro cosas

No se arregla aún: toca revisarla en su turno. Lo observado:

1. **El permiso de notificaciones salta nada más abrir**, encima de la primera página,
   antes de que el usuario sepa qué es la app. Pedirlo en contexto es lo recomendado y lo
   que mejora la aceptación.
2. **Los botones son naranja de marca sobre blanco: 2,84.** *Siguiente →* y *¡Empezar a
   descubrir! 🚀* usan `contentColor = OrangePrimary` (`OnboardingScreen.kt:117`). Es el
   mismo fallo que F7/F9, sin aplicar aquí. Con `orangeStrong` sería **4,77**.
3. **La página 1 termina el degradado en `OrangePrimary`** (`gradientEnd`, línea 43) y
   encima va *Saltar* en blanco: **2,84**. Las otras dos páginas ya usan tonos más
   oscuros (`#2D7AAF` → 4,65 y `#BF3D10` → 5,40), así que **la página 1 es la única mala**
   — exactamente el F7 que se arregló en `AuthScreen` y que aquí quedó sin tocar.
4. **Los tres títulos llevan `\n` forzado** (`onb_1_title`, `onb_2_title`,
   `onb_3_title`). En el banco, *"Descubre los mejores"* no cabe en una línea y se
   re-parte: sale **"Descubre los / mejores / platos del mundo"**, con una palabra suelta
   en medio. Mismo vicio que el `auth_tagline` que ya se quitó en la pantalla 1.

**Comprobado y DESCARTADO:** el texto promete *"Desbloquea badges exclusivos"* y parecía
otra promesa sin respaldo, como la del carrusel. **No lo es:** los badges existen y los
concede el servidor (`functions/src/index.ts:621`, y `league_winner` en la 2256).

### Pantalla 24 · Aceptar términos — no alcanzable sin entrar

Tras el onboarding se va directo a la Entrada. Esa pantalla aparece después de
identificarse, así que queda para cuando se vuelva a entrar.

### Estado del banco

La app quedó con los datos locales borrados (`pm clear`, necesario para ver el
onboarding), en castellano, texto al 100%, con el correo `foodrankerreview2@gmail.com`
escrito y el foco en el campo de contraseña.

### Pantalla 24 · por qué sigue sin captura, y cómo conseguirla el día que haga falta

Al volver a entrar con `foodrankerreview2@gmail.com` la app **no pasa** por esta pantalla:
`TerminosViewModel.debeAceptar()` lee el campo de versión de términos del documento del
usuario en Firestore, y esa cuenta ya los tiene aceptados.

Las tres formas de forzarla y por qué se descartan hoy:

- **Borrarle el campo a la cuenta del revisor.** Es reversible y se auto-repara (al
  aceptar, la app lo reescribe), pero toca **producción** y justo la cuenta que Google usa
  para revisar la app. No se hace por una captura.
- **Dar de alta una cuenta nueva.** Crea un usuario real en Firestore y ensucia el
  recuento — ya hay una nota en el HANDOFF avisando de excluir `foodrankerreview2` al
  contar. Un segundo caso así no compensa.
- **Esperar.** El día que se suba la versión de los términos, la pantalla sale sola para
  todo el mundo y se captura sin tocar nada. Es la vía limpia.

Mientras tanto, se revisa **leyendo el código**, que ya se sabe que tiene al menos una
cosa buena: `AceptarTerminosScreen.kt:85` es de los pocos sitios de la app que **sí**
aplica `navigationBarsPadding()`.

### Confirmación extra al volver a entrar

El subtítulo de la tarjeta de plato, con la sesión iniciada, sale como
*"Acapulco Gastro Burgers · **Alcázar de San Juan** · 1 v…"*: con el reorden cabe la
ciudad **entera** y hasta empieza el recuento. Antes del cambio se cortaba en
*"Alcázar de …"*. El reorden rinde mejor de lo previsto.

## Pantalla 13 · Mi perfil (`ProfileScreen`) — 2026-12-10

Commits `4b0828e` (la pantalla) y `74c5535` (`Theme.kt`, global).

### Lo que la libreta daba por cierto y no lo era

- **F3 no existe.** Ver su ficha, reescrita arriba.
- **La predicción de F12 sobre la hoja de "Nueva lista" falla.** Decía que era *"la que más
  papeletas tiene de estar rota igual"* que F2, por no tener `imePadding`. Se abrió la hoja
  y se tocó el campo: **el teclado no lo tapa**, la hoja sube sola. `ModalBottomSheet` ya
  gestiona el IME por su cuenta en la versión que usamos. Las otras dos filas de F12 en
  este fichero (`:1707` platos de una lista, `:1901` editar plato) siguen sin comprobar:
  la primera necesita una lista con platos y la segunda un plato propio, y la cuenta del
  revisor no tiene ninguna de las dos cosas.

### Lo que sí había, y no estaba anotado

**Cinco de los doce emoji de "Nueva lista" no se podían elegir.** Doce opciones de 36dp
más sus huecos suman 520dp y en 360dp quedan ~312dp útiles: entran siete. Un `Row` no se
desplaza, así que las cinco últimas (♪ ☺ ✓ ● ▲) eran inalcanzables. Visto en el banco: la
octava aparecía cortada por el borde derecho. Arreglado con `horizontalScroll`, y
comprobado deslizando que las cinco se alcanzan.

**Los iconos de la barra de estado se quedaban oscuros sobre la cabecera oscura.** Es el
hallazgo global de esta pantalla y está en `Theme.kt`, no aquí. Detalle en el commit
`74c5535`: el `SideEffect` del tema se pisaba el `DisposableEffect` de
`LightStatusBarIcons()`, porque Compose despacha los `DisposableEffect` **antes** que los
`SideEffect` en una misma composición. Pasaba tras cualquier recreación de la Activity, y
el caso real es **cambiar el idioma desde esta misma pantalla**. 1,14 → 19,64.

### F9 en la cabecera del perfil — cerrado

El error de método que casi se cuela: medí el blanco contra la **última parada** del
degradado y daba 4,56, que pasa. Pero el nombre, la bio y la ciudad no caen ahí — caen
**entre la segunda y la tercera parada**, porque la columna está pegada abajo y la
cabecera mide 220dp más el inset. Midiendo el color interpolado en la banda de cada texto:

| | hoy | umbral | con la paleta nueva |
|---|---|---|---|
| nombre, 22sp | **2,51** | 3,0 | 5,99 |
| bio, 13sp al 85% | **2,14** | 4,5 | 4,99 |
| ciudad, 12sp al 75% | **1,91** | 4,5 | 5,14 |

Los dos tonos nuevos no son nuevos: `BF3D10` es el de Entrada y `A33308` el de Publicar
plato. La ciudad sube de 0,75 a 0,85 de alpha porque a 12sp es texto normal y al 75% se
quedaba en 4,32. Comprobado a tres alturas de barra de estado por si cambia el inset.
**Medido en pantalla: 2,43 → 6,56.**

### Decisiones de contraste

- Los cinco iconos de las filas de ajustes iban a `OrangePrimary` al 85% sobre su propio
  tinte al 6%: **2,33 leído en el píxel**, con umbral 3,0 por ser gráfico. Con
  `orangeStrong`, 4,61.
- La barra de progreso del nivel pasa a `orangeStrong`. **Es una excepción deliberada a lo
  que se hizo en Publicar plato**, donde una barra de 3dp a 2,84 se dejó con su
  `contraste-ok`. Aquí son 8dp sobre el `divider`, dan **2,29** —faltan 0,71, no 0,16— y
  es el gráfico principal de la tarjeta.
- Dos colores clavados a mano: `#D32F2F` en el "Eliminar" del diálogo de plato (2,80 en
  oscuro) y `#FFCC80` en el borde de la tarjeta de rival. El segundo es **exactamente**
  `AccentSoftBorderLight`: el par de tokens ya existía y `LeagueScreen` ya lo usaba. Sin
  él, en oscuro ese borde decorativo daba 9,29 — gritando como si fuese texto.
- Tres `TextButton` sin color (F16) igualados a `textSecondary`, que es lo que ya hacían
  los otros dos "Cancelar" de este mismo fichero.
- **No se tocó** `EditProfileSheet` (líneas 1450–1513): es la pantalla 14 y cae en su turno.

### Lo que queda abierto de esta pantalla

- ✅ **RESUELTO el 2026-12-11: la Liga tenía el problema contrario, y era mío de la
  pantalla 11.** Su cabecera oscura **no** se dibuja bajo la barra de estado —el
  `Scaffold` sin `topBar` le mete el inset por arriba—, así que la franja de la barra es
  `background` claro y los iconos blancos que pedía `LightStatusBarIcons()` quedaban a
  **1,05: el reloj invisible**. Comprobado con `git stash`, reconstruyendo e instalando la
  versión anterior, que **era previo** al arreglo de `Theme.kt` y no una regresión suya.
  El comentario de `LeagueScreen.kt:64` ("Cabecera oscura bajo la barra de estado") decía
  justo lo contrario de lo que pasaba. Arreglado quitando la llamada, que es lo mínimo:
  mover el layout habría cambiado el aspecto de la pantalla sin necesidad. Medido
  **1,05 → 5,63** en claro, 19,44 en oscuro, y comprobado el traspaso `Perfil → atrás →
  Liga`, que es el caso para el que se escribió el contador de `darkStatusBarRequests`.
- A 130% la pestaña "Guardados (1)" vuelve a partirse en mitad de palabra
  (*"Guardado / s (1)"*), pese al comentario que dice que bajar a 12sp lo evitaba. Evita
  el caso del 100%, no el del 130%.
- `TrendingScreen.kt:106` usa el mismo degradado `OrangePrimary → #FF8C42` que acabamos de
  retirar de aquí. Mirar al llegar a esa pantalla.

### Cierre del banco de esta pantalla

**No se creó ninguna lista** (la hoja se descartó las dos veces), no se publicó nada y no
se guardó ningún cambio de perfil. Tamaño de letra y modo claro/oscuro devueltos a su
sitio. Emulador apagado.

## Pantalla 14 · Editar perfil (`EditProfileSheet`) — 2026-12-11

Commits `a69b3a9` (la pantalla) y `7adab90` (`Theme.kt`, global).

### La libreta acierta por fin

F12 daba esta hoja por correcta y **lo es**: la receta de "hoja que cabe" está puesta y
funciona. El botón de guardar se ve entero, el teclado no lo tapa, y al 130% la hoja crece
sin perder nada. Es la primera ficha que acierta en tres sesiones.

### El hallazgo: una decisión nuestra que Material no respeta

En `Color.kt` está escrito que *"`ErrorRed` se queda para `colorScheme.error`, pero NO vale
como letra"*. La decisión es correcta y **estaba incompleta**:
`OutlinedTextField(isError = true)` pinta **la etiqueta flotante y el texto de apoyo** con
`colorScheme.error`. O sea que Material lo convierte en letra, y no hay forma de evitarlo
salvo pasar colores a mano campo por campo.

Visto en el banco escribiendo una URL inválida: etiqueta en rojo a **3,76** sobre blanco,
umbral 4,5. Con el par `errorStrong`, 5,62 en claro y 7,50 en oscuro — donde `ErrorRed`
llegaba por los pelos (4,52).

Comprobado el radio de alcance **antes** de tocarlo: nada usa `error` como contenedor y
nada usa `onError`, así que solo afecta a textos, bordes e iconos de error.

### Los ErrorRed a mano de `ProfileScreen.kt`

Cinco no llegaban, todos letra normal con umbral 4,5: "Bloquear" del diálogo (3,57), el
mensaje de error al borrar cuenta (3,76), el texto del botón de eliminar cuenta (3,76),
"URL no válida" (3,76) y el error del nombre del plato (3,76). **Dos de ellos son de la
pantalla 13 y se me pasaron al revisarla.**

Los otros cuatro **sí** pasaban (negrita o 24sp, 3,57 con umbral 3,0) y van también a
`errorStrong`: no por el contraste, sino para que no queden dos rojos de tinta distintos
una vez cambiado `colorScheme.error`. `ErrorRed` se queda sin un solo uso como tinta en
ese fichero.

### Dos cosas comprobadas que NO eran fallo

- **El validador de la web tiene la forma del ReDoS clásico** —un cuantificador dentro de
  otro, `([\w-]+\.)+`— y corre en cada pulsación de tecla. No lo es: `[\w-]` no puede
  casar un punto, así que cada repetición queda clavada a su punto y no hay ambigüedad
  donde retroceder. Cronometrado igualmente con el peor caso al tope de 200 caracteres:
  **0,6 ms**.
- El contador de la bio, los límites de `InputLimits` y el `sanitized()` son coherentes.

### Abierto, sin tocar

- ⚠️ **El campo "Web o red social" no hace nada.** Se valida, se limpia y se guarda en
  Firestore, y **no se muestra en ninguna parte**: ni en la cabecera propia ni en el perfil
  de otro. El único sitio donde se vuelve a leer es este mismo formulario. O se enseña o se
  quita; las dos son decisión de producto.
- **Tocar fuera de la hoja descarta todo sin preguntar.** Reproducido: escrito el campo de
  web, tocado fuera, perdido. **No se arregla a propósito**: `onDismissRequest` salta
  cuando la hoja ya se está cerrando, así que habría que volver a abrirla, y
  `confirmValueChange` no cubre el toque en el velo. Para tres campos cortos el remedio es
  peor que la enfermedad. Si se quiere, se hace.
- `EmailAuthSheet.kt:230` usa `colorScheme.error` como letra y se arregla solo con el
  cambio del tema, **pero no se ha podido ver en pantalla**: hay que cerrar sesión para
  llegar a esa hoja y la cuenta del banco es la del revisor.

### Cierre del banco de la pantalla 14

**No se guardó ningún cambio de perfil.** El diálogo de borrar cuenta se abrió solo para
medirlo y se cerró con la tecla Atrás, sin tocar ningún botón. Tamaño de letra y modo
claro/oscuro devueltos a su sitio. Emulador apagado.


---

## Pantalla 15 · Perfil ajeno (`ProfileScreen`, `isOwnProfile = false`) — 2026-12-11

Es la misma `ProfileScreen` que la 13 con la bandera al revés, así que la mayor parte del
color ya estaba arreglado. **Se comprobó en el píxel en vez de darlo por hecho**, con el
perfil de otra persona abierto desde Explorar · Personas:

| | medido en pantalla |
|---|---|
| "Seguir": texto negro sobre naranja (`onOrange`, de la 13) | 7,41 |
| cifras de Seguidores / Siguiendo | 4,66 |
| cifras de las cuatro estadísticas | 4,91 |
| número de likes de las tarjetas de la cuadrícula | 4,91 |
| icono y título "Platos públicos" | 4,66 / 16,18 |
| barra de estado sobre la cabecera | 19,64 |
| menú ⋮: texto, iconos | 15,25 / 5,86 |
| diálogo de bloquear: rojo, "Cancelar", cuerpo | 5,62 / 4,83 / 4,83 |

El diálogo de bloquear no se tocó: dice entero lo que va a pasar —incluido que deshace los
seguimientos— antes de hacerlo, y los tres colores pasan.

### Lo que se arregló

**1. Seguir a alguien podía fallar en absoluto silencio.** El `catch` de `toggleFollow`
llamaba a Crashlytics y a Logcat y **no tocaba `uiState.error`**, con el snackbar de la
pantalla enganchado a ese campo esperando. El camino de fallo es real y concreto: la regla
de `follows` prohibe crear el seguimiento si hay bloqueo de por medio
(`!bloqueoEntre(followingId)` en `firestore.rules:543`), así que si la otra persona te
bloquea mientras tienes su perfil abierto, el "Seguir" se deniega y no pasaba
absolutamente nada. Veinte líneas más arriba, `denunciarUsuario` ya hacía lo correcto:
`error = ErrorMapper.toUserMessage(e)`. Ahora las dos hacen lo mismo.

**2. El comentario de ese `catch` decía lo contrario de lo que pasa.** Afirmaba que "el
contador local ya se puede haber movido, así que un fallo aquí deja al usuario viendo un
'siguiendo' que el servidor no tiene". No: los dos `copy(...)` están **después** del
`await()`, así que si falla, el estado local no se ha tocado. El comentario justificaba el
reporte a Crashlytics con un riesgo que no existe y de paso tapaba el que sí existía.

**3. Desbloquear desde el menú no avisaba de nada si fallaba.** El menú llamaba a
`viewModel.desbloquear(userId)` **sin callback**; el botón grande de la pantalla de perfil
bloqueado llama a lo mismo **con** callback y enseña un snackbar. Dos accesos a la misma
acción en la misma pantalla y uno se callaba. Ahora los dos dan el mismo aviso.

**4. F16 — el "Cancelar" del diálogo de denuncia** (`ReportReasonDialog`, compartido con
las denuncias de plato y de comentario de la pantalla 8). Medido en pantalla: `#FF6B35`
sobre `#F8F9FA`, **2,69** con umbral 4,5. Y además dejaba la jerarquía del revés: los tres
motivos en texto plano sin relieve, y el único texto de color —el que parece EL botón del
diálogo— era el que no hace nada. Con `textSecondary`: **4,59** en claro.

⚠️ En oscuro el naranja daba **4,92** y el gris da **4,80**: el cambio baja 0,12 en ese
tema. Se hizo igual, porque los dos pasan de sobra y lo que se arregla es el 2,69 de claro
más la inversión de jerarquía, que se da en los dos temas.

**5. "Siguiendo" se partía por la mitad al 130%:** salía **"Siguie / ndo"**.

### ⚠️ El arreglo del 130% costó tres vueltas de banco, y la primera lo empeoró

Vale la pena dejarlo escrito porque el error fue de método, no de código: **calculé el
ancho disponible de cabeza en vez de medirlo.**

| intento | qué se hizo | resultado medido al 130% |
|---|---|---|
| de partida | sin `weight` en las columnas | "Seguidores" 1 línea, "Siguiendo" **2** |
| 1.º | `weight(1f)` en las dos | **las DOS a 2 líneas** — peor |
| 2.º | + hueco horizontal de 8dp a 2dp | "Siguiendo" bien, "Seguidores" **2** por una letra |
| 3.º | + pesos de la fila 0,9 (botón) / 1,1 (contadores) | **las dos a 1 línea** ✔ |

La aritmética que fallaba: di por hecho que los contadores disponían de 344px cuando en
realidad la fila gasta 16dp de margen a cada lado **y** 12dp de hueco entre el botón y los
contadores, así que son 632px a repartir y no 688. Con pesos 1/1 cada columna se queda en
158px y "Seguidores" mide 152 medidos en la captura: no caben ni con 2dp de hueco. Por eso
el botón cede peso — son dos palabras largas contra una corta.

Al 100% el botón encoge 16px y no se nota; comprobado con captura antes y después.

### Lo que NO se pudo verificar en el banco, y por qué

**El fallo de seguir (punto 1) y el aviso de desbloquear (punto 3) van verificados contra
el código y las reglas, no contra la pantalla.**

- Para ver el primero hay que pulsar "Seguir", y eso crea un seguimiento real contra una
  persona real: `onFollowCreated` (`functions/lib/index.js:1926`) le mete un "Nuevo
  seguidor" en el buzón y eso dispara un aviso al móvil. Va contra la regla de que nadie
  se entere de las pruebas.
- Para ver el segundo —y la pantalla entera de perfil bloqueado— hay que bloquear a
  alguien de verdad, y el bloqueo **deshace los seguimientos en los dos sentidos** sin
  vuelta atrás.

⚠️ Nota técnica para quien lo retome: **sin red no se reproduce.** Firestore encola la
escritura en local y el `Task` de `set()` no completa hasta que el servidor responde, así
que offline no entra por el `catch` — se queda esperando. El camino que sí entra es un
`PERMISSION_DENIED`, que además deshace la escritura local.

### Lo que se miró y NO era fallo

- **Los platos de otro perfil se filtran a solo los aprobados** (`soloPublicos()` en
  `ProfileViewModel.kt:151`). El perfil del autor no es la puerta de atrás para ver lo que
  la moderación ya quitó de los listados.
- **La barra de título con el perfil bloqueado o cargando.** Va opaca en `CabeceraOscura`
  desde el principio y los iconos son blancos: 19,31. Ya estaba resuelto y comentado.
- **El botón "Desbloquear" de la pantalla de bloqueado** no pasa `colors`, así que hereda
  `primary` de contenedor y `onPrimary` —que en este tema es **negro**— de contenido: 7,41.
  Es el mismo caso del CTA de la liga vacía, y por el mismo motivo no hay nada que tocar.
- **`toggleFollow` ya tenía guardia de doble pulsación** (`isTogglingFollow`).

### Lo que queda anotado y sin tocar

- **El botón "Seguir" no tiene estado de carga.** `isTogglingFollow` es un campo privado
  del ViewModel y no llega a `uiState`, así que durante la ida y vuelta al servidor la
  pantalla no enseña nada. No se tocó porque exige meter el campo en el estado y no se
  puede comprobar en el banco por lo dicho arriba.
- **La pantalla de perfil bloqueado no hace scroll** (`Column` con `Center`, sin
  `verticalScroll`). A 130% cabe de sobra por el cálculo del alto, pero no está vista.

### Cierre del banco de la pantalla 15

**No se siguió a nadie, no se bloqueó a nadie y no se envió ninguna denuncia.** Los dos
diálogos se abrieron solo para medirlos y se cerraron con la tecla Atrás. Tamaño de letra
y modo claro/oscuro devueltos a su sitio. Emulador apagado y `adb devices` vacío.


---

## Pantalla 16 · Seguidores / Siguiendo (`FollowListScreen`) — 2026-12-11

Pantalla corta y de las bien escritas. **Todo lo que fallaba era el mismo color**:
`OrangePrimary` usado como tinta o como icono, que pasa en tema oscuro y suspende en
claro. Los tres medidos en la captura, no calculados:

| | antes | umbral | después |
|---|---|---|---|
| "Ver perfil" de cada fila, 12sp Medium | **2,84** | 4,5 | 4,91 |
| icono Refrescar de la barra | **2,84** | 3,0 | 4,91 |
| indicador de carga | **2,69** | 3,0 | 4,66 |

En oscuro los tres quedan en 7,29 / 7,29 / 8,33.

El indicador costó cazarlo: hay que disparar el refresco y capturar en el mismo golpe,
porque Firestore sirve de caché y el estado no dura ni medio segundo.

**Y el botón de refrescar no se desactivaba.** `load()` no tiene guardia de reentrada, así
que cada toque de más era otra consulta a Firestore, y mientras carga el cuerpo se
sustituye por el indicador — el botón se quedaba ahí, pulsable, sin nada que refrescar.
Ahora lleva `enabled = !uiState.isLoading`.

⚠️ **Ese `enabled` no cambia el aspecto del icono**, y conviene saberlo: el `tint`
explícito del `Icon` pisa el color de contenido deshabilitado del `IconButton`, así que
sigue viéndose igual de naranja mientras carga. Se deja así a propósito: la carga dura una
fracción de segundo y un cambio de color solo sería un parpadeo.

### ⚠️ Trampa del banco que casi hace reportar una regresión falsa

Al abrir el perfil propio, la cabecera salía con el degradado **viejo** — el naranja
brillante que se cambió en la pantalla 13. Antes de contarlo se compararon los hashes:

```
instalada en el emulador   31c65f72…
recién construida          ea103590…
```

**El emulador había restaurado una instantánea antigua con una APK vieja dentro.** Se
arrancaba con `-no-snapshot-save` pero NO con `-no-snapshot-load`, así que al encenderlo
cargó el estado guardado de hace sesiones. Reinstalando, el degradado sale como debe
(`#A43308` medido en el borde inferior).

**Receta:** arrancar con `-no-snapshot-load`, y después de instalar comprobar que
`md5sum` de la APK construida y el de `pm path` coinciden. En esta sesión se hizo y dieron
`a2765c34` los dos.

### Una predicción mía que era falsa

Anuncié que esta pantalla arrastraría el mismo `toggleFollow` silencioso de la 15. **No lo
tiene**: las filas no llevan botón de seguir, solo "Ver perfil", y toda la fila navega al
perfil.

### Lo que se miró y está bien

`FollowListViewModel` es de los buenos del proyecto: trata el error con `ErrorMapper` y
ofrece reintentar, filtra los bloqueos en los dos sentidos, coge el id del documento y no
del campo —con su comentario explicando que un perfil antiguo podría no traerlo—, ordena
por nombre y guarda el título como id de recurso para que siga a un cambio de idioma sin
recrear nada. El nombre de la fila lleva `weight(1f)`, así que "Ver perfil" nunca se
trunca; a 130% con el nombre más largo que hay en producción todavía entra en una línea.
El botón "Reintentar" hereda `onPrimary`, que en este tema es negro: 7,41, el mismo caso
ya comprobado del CTA de la liga vacía.

### Visto y NO tocado

**Al refrescar, la lista entera desaparece.** Las filas se van y queda el indicador solo en
mitad de la pantalla. Se ve en la captura `r16_h_spin.png`. No es un fallo de color: es que
el estado de carga sustituye al contenido en vez de superponerse. Cambiarlo es diseño, no
arreglo.

**`limit(200)` en la consulta de `follows`** y sin aviso de que se ha truncado. Con el
parque actual (~15 usuarios) es hipotético.

### Cierre del banco de la pantalla 16

No se siguió ni se dejó de seguir a nadie: la pantalla es de solo lectura y no se pulsó
ninguna fila. Tamaño de letra y modo claro devueltos a su sitio. Emulador apagado y
`adb devices` vacío.


---

## Pantalla 17 · Invita amigos (`ReferralScreen`) — 2026-12-11

### Lo gordo no era color: la pantalla NO hacía scroll

El `Column` raíz llevaba `fillMaxSize()` y ningún `verticalScroll`. Comprobado en el banco
intentando deslizar: la captura antes y después era la misma salvo el reloj.

| | qué se perdía |
|---|---|
| al 100% | la tarjeta **"Cómo funciona" entera** — asomaba su borde blanco en y=1490 y ahí se acababa |
| al 130% | además el botón **"Compartir mi código" partido por la mitad**: una franja naranja sin texto |

O sea que al 130% la acción principal de la pantalla no se podía pulsar, y con cualquier
tamaño de letra los tres pasos que explican el mecanismo —incluido "tú ganas 100 XP y tu
amigo 50"— eran inalcanzables.

### La cabecera: decisión de Sergio, mismo naranja y tinta negra

Se le ofrecieron dos salidas y eligió la primera:

1. **Dejar el degradado `#FF8C00 → #FF5722` y pasar la tinta a `onOrange` (negro).**
2. Degradado oscuro `#BF3D10 → #A33308` con tinta blanca, como la cabecera del perfil.

La elegida mantiene la pantalla viva y además es el patrón que ya usan el botón
"Compartir" de esta misma pantalla y los chips de Publicar plato.

⚠️ Ojo: estos colores están escritos a pelo y **no siguen al tema**, así que el fallo se
daba en claro Y en oscuro. Ahora pasa en los dos.

### Todo medido en la captura, antes y después

| | antes | umbral | después |
|---|---|---|---|
| titular de la cabecera, 20sp Black | **2,87** | 3,0 | 7,80 |
| frase de la cabecera, 14sp al 88% | **2,69** | 4,5 | 6,51 |
| el código, 26sp Black | **2,84** | 3,0 | 4,91 |
| icono de copiar | **2,84** | 3,0 | 4,91 |
| indicador de carga | 2,84 (por cálculo) | 3,0 | 4,91 |

Los tres de la tarjeta fallaban solo en claro: en oscuro `OrangePrimary` sobre `#1C1C1E` da
6,00. En oscuro, con `orangeStrong`, el código queda en 7,29.

⚠️ El código a 26sp Black es texto grande, así que su umbral era 3,0 y fallaba por 0,16.
**No se le aplicó la excusa de "contraste-ok" que sí llevan otros 2,84 del proyecto**: el
código es exactamente lo que se viene a leer a esta pantalla.

### El ViewModel se tragaba el error

`load()` hacía `Fallos.reportar` y `isLoading = false` sin poner nada en el estado, y la
pantalla no tiene rama de error. Si fallaba, el código salía como "—", el botón de
compartir quedaba desactivado (`referralCode.isNotEmpty()`) y nadie decía por qué. Ahora
`ReferralUiState` tiene `error` y lo enseña el mismo snackbar que ya existía para el aviso
de copiado. Misma familia que el `toggleFollow` de la pantalla 15.

### Lo que se comprobó y está bien — sobre todo el XP

Lo que más importaba: **el XP lo reparte el Admin SDK, no el cliente.** `applyReferralCode`
solo escribe el documento de `referrals` y marca `referredByUserId`; `onReferralCreated`
hace el resto dentro de una transacción con marca `processed`, para que un reintento del
disparador no duplique `referralCount` ni el XP.

Y los números que enseña la pantalla **cuadran con el servidor**, comprobado uno a uno:
`referralCount * 100` contra `XP_REFERRAL_REFERRER = 100`, y el texto "tú ganas 100 XP y tu
amigo 50 XP" contra `XP_REFERRAL_REFERRED = 50`.

También hay en el código un comentario que ya corrigió un texto falso: la frase decía "y
sube posiciones en la liga", y es mentira porque invitar llama a `awardXP` y nunca a
`addLeagueXP`.

### Visto y NO tocado

- La etiqueta del segundo contador dice "XP ganados" para `referralCount * 100`, que en
  rigor son los XP ganados **por invitar**, no los totales. El contexto lo salva (va al
  lado de "Amigos invitados") y cambiarlo obliga a tocar los dos idiomas.
- `RewardManager.XP_REFERRAL = 100` existe y la pantalla escribe el 100 a mano. Da igual
  hoy, pero son dos sitios que pueden separarse.
- El `Snackbar` fija `Color(0xFF2A2A2A)` y `Color.White` a pelo: 14,35, correcto en los dos
  temas, pero es otro color escrito a mano que el comprobador no ve (F11).

### Cierre del banco de la pantalla 17

Pantalla de solo lectura salvo copiar al portapapeles y compartir: **no se pulsó ni copiar
ni compartir**, así que no salió nada de la app. El código de invitación de la cuenta del
revisor ya existía, no se creó ninguno. Tamaño de letra y modo claro devueltos. Emulador
apagado y `adb devices` vacío.

---

### Pantalla 18 · Usuarios bloqueados (`BloqueadosScreen`) — 2026-12-12

Dos ficheros: `ui/screens/profile/BloqueadosScreen.kt` y `viewmodel/BloqueadosViewModel.kt`.

#### Lo gordo: un fallo de carga se pintaba como "no has bloqueado a nadie"

El `catch` de `cargar()` hacía:

```kotlin
_uiState.value = _uiState.value.copy(cargando = false)
```

Con `usuarios` vacío y `cargando` en false, el `when` de la pantalla cae en la rama del
**estado vacío**. O sea que una consulta fallida acababa afirmando lo contrario de lo que
pasa. En una función de seguridad eso no es "quedarse callado", es mentir: quien ha
bloqueado a alguien se va creyendo que no lo hizo, y no tiene ningún motivo para volver.

Ahora hay `error: String?` en el estado, una rama de error con el mensaje de `ErrorMapper`
y un botón **Reintentar**, con la misma forma que la de `FollowListScreen`.

**Visto en el banco**, forzando el fallo con un `throw` temporal dentro del `try` (puesto,
construido, visto, y quitado antes de commitear — `grep` de comprobación incluido):

| | antes | después |
|---|---|---|
| carga fallida | 🚫 **"No has bloqueado a nadie."** | ⚠️ "Algo salió mal. Inténtalo de nuevo" + Reintentar |

Medido sobre esa captura: el mensaje **4,59** y el texto del botón **negro sobre naranja,
7,41** — otra confirmación en pantalla de que `buttonColors(containerColor = X)` no toca
`contentColor`. Pulsar Reintentar con el `throw` puesto vuelve al error sin romper nada
(`adb logcat -b crash` vacío).

`cargando = true` se pone en `recargar()` y **no** dentro de `cargar()`, a propósito:
`cargar()` corre en cada emisión del flujo, también al desbloquear, y ponerlo allí haría
que cada desbloqueo borrase la lista para enseñar una ruleta — el mismo efecto feo que ya
quedó anotado en la lista de seguidores.

#### Contraste, medido en el píxel

| | antes | umbral | después |
|---|---|---|---|
| "Desbloquear" de cada fila (14sp normal) | **2,69** | 4,5 | 4,66 |
| indicador de carga | **2,69** | 3,0 | 4,66 |
| "Desbloquear" en oscuro | 6,85 | 4,5 | 8,33 |

Las filas van **directamente sobre `background`**, sin tarjeta blanca que suba el
contraste: por eso aquí `OrangePrimary` se queda en 2,69 y no en los 2,84 habituales.

#### Cómo se llegó a ver la lista sin tocar la cuenta de nadie

La cuenta del revisor no tiene a nadie bloqueado, así que por navegación solo se alcanza el
estado vacío — y los dos colores que fallan están en la fila y en la ruleta.

La salida fue **un auto-bloqueo escrito con Admin SDK**: `users/{revisor}/bloqueados/{revisor}`.
Funciona porque `onBloqueoEscrito` arranca con

```js
if (!uid || !otroUid || uid === otroUid) return;
```

así que un auto-bloqueo **no escribe el espejo `bloqueadoPor` en nadie y no deshace ningún
seguimiento**: la función es un no-op completo. Comprobado leyendo las dos subcolecciones
después de escribir: `bloqueados: 1`, `bloqueadoPor: 0`.

De regalo, la fila sale con nombre y foto reales en vez del nombre de respaldo. **La
limpieza se hizo desde la propia app**, pulsando Desbloquear, lo que de paso verificó el
camino bueno: la fila desaparece sola (sin recargar, por el flujo del repositorio), sale el
snackbar "Desbloqueado." y la pantalla pasa al estado vacío. Confirmado luego contra
Firestore: `bloqueados: 0`, `bloqueadoPor: 0`.

#### Lo que se miró y está bien

- El ViewModel lista **solo `bloqueadosPorMi`, nunca `ocultos`**: quien te haya bloqueado a
  ti no sale. Convertir el espejo privado en un tablón de "estas personas te han bloqueado"
  sería un fallo de privacidad, y está razonado en el propio código.
- Un uid cuya cuenta ya no existe **se sigue enseñando**, con el nombre de respaldo, para
  que se pueda quitar. Sin eso quedaría una entrada fantasma imposible de borrar.
- `whereIn` troceado de 30 en 30, que es el límite real.
- El nombre de la fila lleva `weight(1f)`: a 130% se parte en dos líneas y **"Desbloquear"
  no se trunca ni se parte**. Visto, no deducido.
- No hace falta diálogo de confirmación: desbloquear es benigno y reversible, al revés que
  bloquear.
- El aviso de cabecera (4,59) y el nombre (16,18) ya pasaban.

#### Una cosa del repositorio, anotada y sin tocar

`BloqueoRepository` alimenta `bloqueadosPorMi` desde dos `addSnapshotListener` cuyas ramas
de error solo hacen `Fallos.reportar(...)` y `return@addSnapshotListener`. Si una escucha
muere, el flujo se queda con su último valor y nadie se entera. **No se tocó**: es el mismo
patrón que la campana congelada de noviembre y merece mirarse entero, no de pasada desde
esta pantalla.

Y el flujo emite `emptySet()` como primer valor. En la práctica no se ve, porque
`enganchar()` corre desde el arranque de sesión (`addAuthStateListener` dispara al
registrarse) y llegar aquí son cuatro toques; pero el estado vacío podría parpadear en un
arranque en frío que cayera directo en esta pantalla. Distinguir "aún no ha cargado" de
"está vacío" exige cambiar el repositorio, no esta pantalla.

### Cierre del banco de la pantalla 18

Se escribió **un** documento en producción con Admin SDK, el auto-bloqueo descrito arriba, y
se borró desde la app al terminar; Firestore comprobado antes y después. **Ningún usuario
real se vio afectado**: no se bloqueó ni se desbloqueó a nadie más, y la función de servidor
no llegó a hacer nada. El `adc_tmp.json` y los dos scripts temporales, borrados en el mismo
comando que los usó. El `throw` de prueba, quitado y verificado con `grep`. Tamaño de letra
y modo claro devueltos. Emulador apagado.

---

### Pantalla 19 · Idioma — 2026-12-12

**No es una pantalla.** La tabla la listaba con captura propia, pero es un `AlertDialog`
dentro de `ProfileScreen.kt` ([:1099](../app/src/main/java/com/app/foodranker/ui/screens/profile/ProfileScreen.kt#L1099)),
y solo existe en Android 13+. Antes era una fila que abría los Ajustes del sistema, y se
cambió en noviembre porque MIUI tiene esa pantalla rota.

#### 1. El punto del idioma elegido, por debajo del mínimo en claro

El `RadioButton` no llevaba colores, así que `selectedColor` salía de `colorScheme.primary`.
Medido en la captura: `FF6B35` sobre `F8F9FA`, **2,69** con umbral 3,0 de gráfico. Y el
punto es lo **único** que distingue la opción elegida.

| | antes | después |
|---|---|---|
| claro | **2,69** | 4,66 |
| oscuro | 4,92 | 5,97 |

Es el único `RadioButton` de toda la app, así que el cambio no se escapa de aquí.

#### 2. El diálogo desaparecía al girar el móvil — y el arreglo obvio NO bastaba

`mostrarDialogoIdioma` usaba `remember`. Lo primero que se hizo fue pasarlo a
`rememberSaveable`, que es lo que pide el manual. **Y no funcionó**: el diálogo seguía
desapareciendo al girar, comprobado en el banco.

La causa está dos pantallas más arriba, en [:403](../app/src/main/java/com/app/foodranker/ui/screens/profile/ProfileScreen.kt#L403):

```kotlin
// Volver al inicio al cambiar de tab para evitar posición obsoleta
LaunchedEffect(uiState.activeTab) { listState.scrollToItem(0) }
```

`LaunchedEffect` **también corre en la primera composición**. Así que tras recrearse la
Activity el efecto disparaba y tiraba a la basura la posición que `rememberLazyListState`
acababa de restaurar. El perfil volvía arriba del todo, y como el diálogo vive dentro de un
`item { }` del `LazyColumn` —`ProfileAccountDangerZone`, que queda muy abajo— ese item ni
se componía, así que el `rememberSaveable` no llegaba a restaurar nada.

Con el guardia puesto, los dos arreglos juntos sí funcionan. `remember` y no
`rememberSaveable` para el guardia, a propósito: cada instancia nueva de la composición
tiene que empezar con él bajado. Guardado valdría `true` al restaurar y el efecto volvería
a disparar.

**Comprobado en el banco, las tres cosas:**

| | resultado |
|---|---|
| girar con el diálogo abierto | sigue abierto, y el perfil mantiene su sitio ✔ |
| cambiar de tema con el diálogo abierto | sigue abierto ✔ |
| cambiar de pestaña | sigue subiendo al inicio, que es para lo que está el efecto ✔ |

⚠️ **Y una trampa del banco que costó un diagnóstico falso.** La primera prueba del cambio
de tema dio "el diálogo no sobrevive", y era mentira: el toque para abrirlo había fallado
porque el cambio de pestaña anterior movió la fila de sitio. **El diálogo nunca llegó a
abrirse.** Hay que comprobar que el estado de partida existe ANTES de medir el efecto.

#### 3. En horizontal no se podía elegir "English"

Al sobrevivir el giro salió a la luz algo anterior: el `Column` del slot `text` no tenía
scroll y en horizontal la pantalla mide 720 de alto. Las tres opciones no caben y
**"English" quedaba cortado por abajo, imposible de pulsar**. O sea que alguien con el
móvil de lado no podía poner la app en inglés.

**No es consecuencia del arreglo del giro**: se reprodujo abriendo el diálogo ya en
horizontal, con el mismo resultado. Arreglado con `verticalScroll(rememberScrollState())`,
y verificado desplazando dentro del diálogo hasta "English".

#### Lo que se miró y está bien

- **El cambio de idioma funciona de punta a punta**: la app entera pasó a inglés, el
  subtítulo de la fila pasó a decir "English" y `cmd locale` confirmó `[en]`.
- **La barra de estado aguanta la recreación: 19,43.** Importa porque cambiar el idioma
  desde esta fila es justo el caso que destapó el fallo de la pantalla 13 — el arreglo se
  sostiene en su propio disparador.
- Etiquetas y círculos sin marcar, 4,59 en claro y 4,80 en oscuro. Título 16,18.
  "Cancelar" ya coloreado a 4,59.
- A 130% en vertical el diálogo cabe: "Predeterminado del sistema" se parte en dos líneas y
  el círculo sigue centrado.
- `locales_config.xml` (en, es) y la lista de la app (sistema/es/en) coinciden.
- El icono de la fila ya estaba en `orangeStrong` desde la pantalla 13.

**Visto y no tocado:** el único botón del diálogo es el `confirmButton` y pone "Cancelar",
o sea que está en la ranura de confirmar en vez de la de descartar. Se ve y se comporta
bien; moverlo no cambiaría nada en pantalla.

### Cierre del banco de la pantalla 19

El idioma de la app se cambió a inglés para la prueba y se devolvió **exactamente** a
`es-ES`, que es como estaba (comprobado con `cmd locale get-app-locales` antes y después).
Giro, tamaño de letra, tema y rotación automática devueltos. No se tocó ningún dato de
ningún usuario: esta pantalla no escribe en Firestore. Emulador apagado y `adb devices`
vacío.

---

### Pantallas 20 y 21 · Términos y Privacidad — 2026-12-12

Van juntas porque comparten `PrivacySection`, que vive en `PrivacyPolicyScreen.kt` y la usan
**tres** pantallas: términos, privacidad y `AceptarTerminosScreen` (la 24).

#### De color no falla nada — la primera de la revisión que pasa limpia

Medido en la captura, no calculado:

| | claro | oscuro | umbral |
|---|---|---|---|
| cuerpo 14sp `textSecondary` | 4,59 | 6,69 | 4,5 |
| título de sección 16sp Bold | 16,18 | 17,42 | 3,0 |
| "Última actualización" 12sp | 4,59 | 6,69 | 4,5 |

Los separadores dan **1,17** en claro y **1,39** en oscuro y **no son un fallo**: son
decorativos y la jerarquía la lleva el título en negrita. WCAG 1.4.11 pide 3,0 a los
gráficos necesarios para entender el contenido, y una raya entre un titular en negrita y su
cuerpo no lo es. `check_contrast.py` tampoco los marca, así que el criterio ya estaba
alineado; esto se midió a mano solo para no dejarlo a suposición.

#### El hallazgo: la fecha de los Términos mentía, en el peor sitio

La pantalla decía **"Última actualización: octubre 2026"**. El cuerpo de los términos se
reescribió el **23 de noviembre de 2026** (`dd86e2c`): §8 "Publicidad" → "Publicidad: no
hay", §9 "Suscripción Premium" → "Pagos dentro de la app", y §12 retocado. Dos cláusulas
sustantivas.

Lo que lo agrava: `tos_updated` **también se pinta en la pantalla de aceptar**
([AceptarTerminosScreen.kt:139](../app/src/main/java/com/app/foodranker/ui/screens/privacy/AceptarTerminosScreen.kt#L139)).
La pantalla donde alguien acepta formalmente, y donde se guarda constancia de qué versión
aceptó, le decía que el texto era de octubre. El registro existe para responder a "quién
aceptó qué texto y cuándo", y el único identificador legible por una persona es esa fecha.

Corregida a noviembre en los dos idiomas. **La de Privacidad ya estaba bien**: dice
noviembre 2026 y su último cambio real fue el 23 de noviembre.

#### Lo que NO se hizo, y por qué

**No se subió `Terminos.VERSION_ACTUAL` de `"2026-10"` a `"2026-11"`.** Parece lo coherente
y es lo contrario de lo que conviene: `necesitaAceptar()` compara versiones, así que subirla
volvería a pedir la aceptación a quien ya la dio —según el HANDOFF, Sergio el día 6 y los
pocos que hayan llegado desde que la v30 entró en producción— **por un texto que no ha
cambiado desde que lo aceptaron**.

El identificador se queda; lo que estaba mal era la etiqueta. Sí se reescribió el comentario
de `VERSION_ACTUAL`, que afirmaba *"Coincide con `tos_updated` ('Última actualización:
octubre 2026')"* y a partir de ahora explica por qué NO coinciden y qué hacer el día que el
texto cambie de verdad.

#### El correo de contacto no se podía copiar

`foodranker.app@gmail.com` sale cinco veces en el texto legal, y una es el **punto de
contacto del apartado 0 de la privacidad para ejercer los derechos del RGPD**. Era un `Text`
normal: ni pulsable ni seleccionable. Comprobado con una pulsación larga en el banco — no
salía ningún menú. La única forma de usarlo era teclearlo a mano mirando la pantalla.

Con `SelectionContainer` dentro de `PrivacySection`:

| | antes | después |
|---|---|---|
| pulsación larga sobre el correo | nada | se selecciona el correo y sale **"Email" y "Copiar"** |

Mejor de lo esperado: la barra de selección de Android reconoce el correo y ofrece abrirlo
en Gmail de un toque, además de copiarlo. Va por dentro de la `Column` y deja fuera el
separador, así que cada apartado se selecciona solo. Al estar en `PrivacySection`, también
lo arregla en la pantalla de aceptar.

⚠️ **Detalle de banco:** la barra flotante de selección **no sale en `uiautomator dump`**
—es una ventana aparte, fuera del árbol de la app— pero sí en la captura. Buscarla en el
volcado da un falso negativo.

#### Visto y no tocado

- Queda un **separador suelto bajo la última sección**, porque `PrivacySection` siempre lo
  dibuja. En pantalla no desentona (parece una raya de cierre) y quitarlo obliga a pasar un
  parámetro a tres sitios.
- `PrivacyPolicyScreen` construye su lista **en línea dentro de `items(...)`**, mientras los
  términos la tienen izada en `SECCIONES_TOS` con un comentario explicando por qué. La de
  privacidad no la comparte nadie, así que no es un fallo; es una inconsistencia.
- A 130% el texto refluye y se desplaza sin cortar nada, en los dos temas.

### Cierre del banco de las pantallas 20 y 21

Pantallas de solo lectura: no escriben nada. Lo único que se tocó fue seleccionar el correo
para comprobar que ya se puede copiar, y **no se copió ni se envió nada**. Tamaño de letra,
tema e idioma devueltos (`es-ES`). Emulador apagado y `adb devices` vacío.

---

---

## Pantalla 22 · Onboarding (`OnboardingScreen`)

Revisada el **2026-12-12**. Es la primera pantalla que ve alguien que se instala la app, y
la unica que no la ve nadie mas: para llegar a ella hay que poner `onboarding_done` a
`false`. Se llega **sin `pm clear`**, que dejaria la cuenta del revisor fuera (no tenemos su
contrasena): `adb shell run-as com.app.foodranker sed -i ... shared_prefs/foodranker_prefs.xml`.

### Lo que se arreglo

| | antes | despues | umbral |
|---|---|---|---|
| reloj de la barra de estado, p1 / p2 / p3 | **1,07 / 1,12 / 1,07** | 19,09 / 17,82 / 19,09 | — |
| "Saltar", p1 / p2 | **2,10 / 2,98** | 6,61 / 5,66 | 4,5 |
| punto inactivo, p1 / p2 / p3 | **1,80 / 2,33 / 2,32** | 3,84 / 3,54 / 3,79 | 3,0 |
| texto del boton, los tres | **2,84** | 4,91 | 3,0 |
| hueco boton → barra de navegacion, p3 | **1 px** | 97 px | — |
| boton al 130%, p3 | segunda linea **CORTADA** | el boton crece, cohete centrado | — |

Todo medido en el pixel sobre capturas reales, antes y despues, en claro y en oscuro.

**1. Faltaba `LightStatusBarIcons()`.** Los tres degradados arrancan en casi negro
(`#1A0A00`, `#0A1628`) y los iconos oscuros del tema claro desaparecian encima: el reloj
daba **1,07**. `AuthScreen`, que viene justo despues, ya la llamaba. Comprobado tambien el
traspaso al salir: en Inicio los iconos vuelven a oscuros (5,74), o sea que el contador de
referencias de `darkStatusBarRequests` libera bien.

**2. ⚠️ El token del tema habria EMPEORADO el texto del boton.** El reflejo de las ocho
pantallas anteriores era `FoodTheme.colors.orangeStrong`. Medido antes de aplicarlo: el
contenedor del boton es un `Color.White` clavado, no una superficie del tema, asi que en
modo oscuro el token resuelve a `#FF8A50` y da **2,33** — por debajo del 2,84 que venia a
arreglar. Lo correcto aqui es la constante fija `OrangeStrongLight` (4,91), porque toda
esta pantalla ignora el tema por diseno. Confirmado en el banco: 4,91 en claro **y** en
oscuro. **Leccion: el token del tema solo es correcto si el FONDO tambien sale del tema.**

**3. "Saltar" no se podia arreglar con alfa.** Ni en blanco puro llegaba: 3,32 de 4,5 sobre
el degradado de la pagina 1. La causa era que la p1 terminaba en `OrangePrimary` crudo
mientras la 2 y la 3 terminan en tonos oscuros. Decision de Sergio: `#BF3D10`, el tono ya
validado como fondo en las cabeceras de las pantallas 13 y 17 y en la propia pagina 3. El
precio, dicho: las paginas 1 y 3 quedan con degradados casi identicos.

**4. El boton estaba pegado a la barra de navegacion, y solo en la ultima pagina.** El
`Column` de controles lleva `vertical = 48.dp`, que con `enableEdgeToEdge()` son
exactamente los 96 px que mide la barra de tres botones: se lo comia entero. En las paginas
1 y 2 el hueco lo daba el "Saltar"; en la 3, que no lo dibuja, el boton acababa en y=1542
con la barra en 1544. **1 pixel.** Igual al 100% que al 130%.

**5. Al 130% el texto del boton salia cortado.** `.height(56.dp)` clavado: el rotulo pasa a
dos lineas y la segunda quedaba partida por el borde (tinta en 1517-1543, borde en 1543).
Con `heightIn(min = 56.dp)` el boton crece a 152 px. Al verlo hizo falta un anadido que no
estaba en la propuesta: el cohete caia **solo y pegado al margen izquierdo**, asi que lleva
`textAlign = TextAlign.Center`.

### Lo que se reporta y NO se toca

- **El salto de linea forzado de los titulos.** La pagina 1 en castellano sale *"Descubre
  los / mejores / platos del mundo"*, con una palabra suelta en medio. Pero el `\n` no es
  la causa: "Descubre los mejores" ocupa 624 px y solo hay 592 disponibles. Quitandolo
  quedaria *"Descubre los / mejores platos del / mundo"* — tres lineas tambien, con otra
  palabra huerfana. Acortar la frase es decision de copy.
- **El permiso de notificaciones tapa la pagina 1.** `MainActivity.kt:102` es un
  `LaunchedEffect(Unit)` que lanza `POST_NOTIFICATIONS` sin mirar el destino, asi que en una
  instalacion nueva el dialogo del sistema cae encima del emoji y el titulo antes de que
  nadie haya leido una palabra sobre que es la app. **Reproducido en pantalla**: no salia
  porque el permiso estaba denegado con `USER_FIXED`; se limpia esa marca con
  `adb shell pm clear-permission-flags com.app.foodranker android.permission.POST_NOTIFICATIONS user-fixed user-set`.
  Cuando pedirlo es decision de producto.

### Lo que se midio y estaba bien

Los titulos (9,27 / 10,48 / 12,07) y los cuerpos (4,72 / 6,48 / 7,30) pasan. ⚠️ **El calculo
previo al banco decia que fallaban** (2,84 / 2,35) porque los medi contra el color FINAL del
degradado en vez de contra el punto donde estan: habrian sido tres fallos falsos. Sobre un
degradado hay que interpolar a la `y` del texto.

### Cierre del banco de la pantalla 22

El emulador se murio a mitad y se rearranco en frio: la geometria del banco (720x1640,
densidad 320, overlay de tres botones) sobrevive porque vive en la config del AVD.
Verificado que el md5 de la APK construida y el de la instalada coinciden (`b3198cf2`).

Estado devuelto exactamente como estaba: `onboarding_done` a `true` (se completo el
onboarding de verdad, pulsando el boton), `font_scale` 1.0, tema claro, y el permiso de
notificaciones con sus marcas originales (`granted=false`, `USER_SET|USER_FIXED`). **No se
escribio nada en Firestore**: esta pantalla solo toca una preferencia local y un evento de
analitica.

## Pantalla 24 · Aceptar términos (`AceptarTerminosScreen`) — 2026-12-12

Alcanzada **sin tocar los datos de nadie**: la aceptación vive en Firestore
(`users/{uid}.termsAcceptedVersion`), así que en vez de modificar el registro del revisor se
subió `Terminos.VERSION_ACTUAL` de `"2026-10"` a `"2026-11"` **solo en la build local**. Cero
escrituras en producción. Revertido, reconstruido, reinstalado y comprobado que el revisor
vuelve a entrar directo a Inicio.

### Lo que NO falla (medido en el píxel, claro / oscuro)

| | claro | oscuro | umbral |
|---|---|---|---|
| título de la barra | 17,06 | 15,25 | 4,5 |
| párrafo de introducción | 16,18 | 17,42 | 4,5 |
| "Última actualización: …" | 4,59 | 6,69 | 4,5 |
| títulos de sección | 16,18 | 17,42 | 4,5 |
| cuerpo de las secciones | 4,59 | 6,69 | 4,5 |
| "Acepto los términos" (negro sobre naranja) | 7,41 | 7,41 | 3,0 |

Al 130% no se corta nada; el scroll llega hasta §14 Contacto con el correo visible y
seleccionable (lo arregló el `SelectionContainer` de las pantallas 20/21). Queda el separador
suelto bajo la última sección, conocido y decidido.

### 1 · La barra inferior salía teñida de naranja, y por eso "No acepto" fallaba

`Surface(color = surface, tonalElevation = 3.dp)`. **La elevación tonal de Material 3 tiñe la
superficie con `primary`**, que en este tema es `OrangePrimary`. Medido en la captura, la
barra no era blanca: era **`#FFF3EE`** en claro y **`#2F2320`** en oscuro.

| | antes | después |
|---|---|---|
| fondo de la barra, claro | `#FFF3EE` | `#FFFFFF` |
| fondo de la barra, oscuro | `#2F2320` | `#1C1C1E` |
| "No acepto · cerrar sesión", claro | **4,44** (umbral 4,5) | **4,83** |
| "No acepto · cerrar sesión", oscuro | 5,23 | 5,86 |

**Esta pantalla era la única que dejaba el valor por defecto**: `DiscoverScreen.kt:408` (barra
inferior) y `ProfileScreen.kt:1682` (hoja del perfil) ya ponen `tonalElevation = 0.dp` a mano.

Con la elevación a cero **hace falta un separador**: la barra blanca sobre el cuerpo `#F8F9FA`
contrasta **1,04**, o sea nada. Se añadió `HorizontalDivider(color = FoodTheme.colors.divider)`,
que es el idioma ya establecido en la app (seis usos del mismo patrón). Verificado en la
captura: 2 px de `#E5E7EB` en claro (y=1290-1291) y de `#2C2C2E` en oscuro, en el borde exacto
entre el cuerpo y la barra, también al 130%.

⚠️ **Descartado `shadowElevation = 3.dp`**, que fue mi primera propuesta: no hay ni una sola
sombra en todo el proyecto, así que habría sido un idioma nuevo y sin verificar. El separador
es determinista y ya estaba en casa.

⚠️ **Corrección de una cifra mía**: dije "4,59 sobre blanco" al proponer el cambio. `textSecondary`
da 4,59 sobre el fondo `#F8F9FA` y **4,83 sobre blanco puro**; la barra es blanco puro. El
cambio pasa igual, pero la cifra que anuncié era la del par equivocado.

### 2 · El indicador de carga desaparecía en oscuro mientras guarda

El botón es `enabled = !guardando`, así que al pulsar "Acepto" pasa al contenedor deshabilitado
de Material (`onSurface` al 12% compuesto) = **`#252525` medido en oscuro**. Y el indicador va
en `onOrange`, que en este tema es **negro**: **1,37**. En claro da 16,36 y no se nota.

O sea: en oscuro pulsas "Acepto", el botón se vuelve gris y no pasa nada visible, justo
mientras escribe en Firestore.

**Mecanismo, verificado en el código:** un `color =` explícito en el hijo (`Text`,
`CircularProgressIndicator`) **pisa el `disabledContentColor`** de Material. Por eso la tinta se
queda negra cuando el contenedor se vuelve gris, en vez de atenuarse con él.

**Arreglo:** `disabledContainerColor = OrangePrimary` + `disabledContentColor = onOrange`. El
botón **se queda naranja mientras trabaja** → negro sobre naranja = **7,41 en los dos temas**, y
sigue sin poder pulsarse. Se eligió así porque **no depende de ningún cálculo**: elimina el
contenedor gris en vez de intentar leer encima de él.

Y la distinción que justifica no aplicarlo en todas partes: WCAG 1.4.3 **exime a los controles
inactivos** del requisito de contraste, pero un botón deshabilitado *por estar ocupado* no es un
control inactivo — es realimentación, y tiene que verse. Este botón solo se deshabilita por eso.

⚠️ **NO verificado en pantalla.** Ver el indicador exige pulsar "Acepto", y eso escribiría la
aceptación en la cuenta del revisor — con la versión temporal `"2026-11"`, además, que es un
dato falso. Va contra el código y el cálculo; el par negro-sobre-naranja sí está confirmado en
pantalla decenas de veces en esta misma revisión.

### 3 · Reportado y NO tocado: callejón sin salida si `users/{uid}` no existe

`aceptar()` usa `update()`, que falla con `NOT_FOUND` cuando el documento no está; y
`debeAceptar()` devuelve `true` ante un documento ausente, porque `getString` da null.
Resultado: esa persona entra aquí y no puede salir más que cerrando sesión.

**Y `set(merge)` no lo arreglaría**: la regla `allow create` de `firestore.rules:119` exige el
juego completo de 15 campos con `xp == 0`, `level == 1` y demás, así que una escritura de dos
campos también se rechazaría. Necesita una decisión de producto, no una línea.

Dato de contexto, leído en solo lectura con el Admin SDK: de los **15 usuarios, 11 no tienen
nada registrado** y 4 tienen `"2026-10"`. No es un fallo (el mecanismo es reciente y la pantalla
les saldrá la próxima vez que abran la app), pero conviene saber que la constancia que Play
pedía todavía no la tiene la mayoría.

### 4 · Visto y no tocado

El `TextButton` de "No acepto" también lleva `color = textSecondary` explícito, así que al
deshabilitarse mientras guarda **no cambia de aspecto**. No es un fallo de contraste (sigue en
4,83); es que no señala que está bloqueado. Mismo patrón que F19, y cae con él.

### Cierre del banco de la pantalla 24

- `assembleDebug` EXIT=0 y los cuatro comprobadores OK tras cada tanda.
- md5 de la APK construida e instalada iguales en las dos instalaciones: `89d6f6fc` (con la
  versión temporal) y `3dfa5924` (ya revertida).
- `Terminos.kt` revertido y comprobado con `git diff --stat`: el único fichero tocado es
  `AceptarTerminosScreen.kt`.
- Revisor de vuelta en Inicio tras reinstalar. Tema claro, `font_scale 1.0`, emulador apagado.
- **No se pulsó "Acepto" ni "No acepto · cerrar sesión".** Cero escrituras en Firestore.

### Cierre del banco

Emulador apagado. La cuenta del revisor queda **exactamente como estaba**: se cerró
sesión, se borraron los datos locales y se volvió a entrar, sin guardar ningún cambio de
perfil ni votar nada.
