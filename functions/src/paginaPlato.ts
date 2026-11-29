import { onRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions";
import * as admin from "firebase-admin";

/**
 * Sirve la pagina publica de un plato, ya montada en el servidor.
 *
 * ## Por que existe
 *
 * Hasta el 2026-11-29 TODAS las rutas del hosting (`/plate/**`, `/user/**`, `/invite/**`
 * y `**`) devolvian el mismo `open.html`, cuyo `<title>` y cuyos `og:` son **estaticos**.
 * El fichero si personaliza el texto, pero con JavaScript, y **los rastreadores no
 * ejecutan JavaScript para leer los `og:`**. Comprobado pidiendo la URL de un plato real:
 * devolvia `og:title = "FoodRanker"`, la descripcion generica y **ningun `og:image`**.
 *
 * Eso rompia dos cosas a la vez:
 *
 *   1. **Compartir.** La app tiene boton de compartir desde siempre. Quien recibia el
 *      enlace por WhatsApp veia "FoodRanker" sin foto y sin nombre del plato. Nadie pulsa
 *      eso. Es el unico canal gratuito que ya estaba montado, y no vendia nada.
 *   2. **Google.** 59 platos con foto propia, nota y local, y para el buscador **una sola
 *      pagina**. Nadie busca "FoodRanker"; si buscan "mejores nachos en Alcazar de San
 *      Juan".
 *
 * ## Lo que NO publica, a proposito
 *
 * **El nombre de quien subio el plato no sale.** El mismo dia se cerro la lectura publica
 * de Firestore justo por eso: el contenido es publico, las personas no. Aqui se sirve el
 * plato, el local y la nota; `addedByUserName` se queda fuera.
 *
 * Y solo se publican los platos que la app ensenaria: `approved` y por debajo del umbral
 * de denuncias, el mismo criterio que `soloPublicos()` en el cliente. Un plato rechazado
 * o denunciado no debe acabar indexado en Google.
 *
 * ## Cuidado con el escapado
 *
 * `name` y `restaurantName` los escribe un usuario. Van a parar a HTML y a atributos, asi
 * que pasan por `esc()` **siempre**. Sin eso, un plato llamado `"><script>` seria
 * inyeccion de codigo en una pagina publica.
 */

/**
 * Perezoso a proposito. Los `import` se evaluan ANTES del cuerpo de `index.ts`, donde
 * esta el `admin.initializeApp()`, asi que un `admin.firestore()` a nivel de modulo
 * correria sin app inicializada y reventaria al desplegar.
 */
const db = () => admin.firestore();

/** Mismo umbral que `UMBRAL_DENUNCIAS` en el cliente. */
const UMBRAL_DENUNCIAS = 3;

const PLAY = "https://play.google.com/store/apps/details?id=com.app.foodranker";

/**
 * Serializa un objeto para meterlo dentro de `<script type="application/ld+json">`.
 *
 * ⚠️ **`JSON.stringify` NO basta.** Escapa comillas, pero deja `</script>` tal cual, asi
 * que un plato llamado `</script><script>alert(1)</script>` cerraba la etiqueta antes de
 * tiempo y ejecutaba codigo en una pagina publica. Era inyeccion de verdad, y el nombre
 * del plato lo escribe cualquier usuario. Lo encontro una revision el 2026-11-29, el
 * mismo dia que se escribio esto.
 *
 * La defensa es escapar `<`, `>` y `&` como secuencias unicode: dentro de una cadena
 * JSON significan exactamente lo mismo, asi que el dato no cambia, pero el analizador de
 * HTML ya no ve ninguna etiqueta que cerrar.
 */
function jsonParaScript(o: unknown): string {
  // ⚠ La barra va DOBLADA. Con una sola, "\u003c" ES el caracter "<" para
  // JavaScript y el reemplazo no hace nada: el agujero sigue abierto y el codigo parece
  // correcto. Paso exactamente eso al escribir este arreglo, y solo se vio probando la
  // salida en vez de leerla.
  return JSON.stringify(o)
    .replace(/</g, "\\u003c")
    .replace(/>/g, "\\u003e")
    .replace(/&/g, "\\u0026");
}

/** Escapa para HTML y para atributos entre comillas dobles. */
function esc(v: unknown): string {
  return String(v ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

/** Coma decimal en castellano, punto en ingles: "9,5" frente a "9.5". */
function nota(n: unknown, es: boolean): string {
  const x = typeof n === "number" ? n : 0;
  const t = x.toFixed(1);
  return es ? t.replace(".", ",") : t;
}

function pagina(o: {
  lang: string; titulo: string; descripcion: string; imagen: string;
  url: string; cuerpo: string; jsonLd?: string; tipo?: string; ancho?: boolean;
}): string {
  return `<!doctype html>
<html lang="${esc(o.lang)}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${esc(o.titulo)}</title>
<meta name="description" content="${esc(o.descripcion)}">
<link rel="canonical" href="${esc(o.url)}">
<link rel="icon" type="image/png" href="/logo.png">
<link rel="apple-touch-icon" href="/logo.png">
<meta name="theme-color" content="#FF6B35">
<meta property="og:site_name" content="FoodRanker">
<meta property="og:locale" content="${o.lang === "es" ? "es_ES" : "en_GB"}">
<meta property="og:title" content="${esc(o.titulo)}">
<meta property="og:description" content="${esc(o.descripcion)}">
<meta property="og:type" content="${o.tipo ?? "article"}">
<meta property="og:url" content="${esc(o.url)}">
${o.imagen ? `<meta property="og:image" content="${esc(o.imagen)}">
<meta name="twitter:card" content="summary_large_image">
<meta name="twitter:image" content="${esc(o.imagen)}">` : `<meta property="og:image" content="https://foodranker.web.app/logo.png">
<meta name="twitter:card" content="summary">
<meta name="twitter:image" content="https://foodranker.web.app/logo.png">`}
<meta name="twitter:title" content="${esc(o.titulo)}">
<meta name="twitter:description" content="${esc(o.descripcion)}">
${o.jsonLd ? `<script type="application/ld+json">${o.jsonLd}</script>` : ""}
<link rel="preconnect" href="https://fonts.googleapis.com">
<link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
<link href="https://fonts.googleapis.com/css2?family=Fraunces:opsz,wght@9..144,600;9..144,700&family=Inter:wght@400;500;600;700&display=swap" rel="stylesheet">
<style>
  /* TIPOGRAFIA. Fraunces (serif de display, calida) para los titulares y los nombres de
     plato; Inter para todo lo demas. Es una pareja elegida, no la de por defecto: el
     aspecto "plantilla generica" viene casi siempre de resolverlo todo con la fuente del
     sistema y centrarlo todo. Aqui manda la tipografia y la composicion va alineada a la
     izquierda, como una revista.

     COLOR. El marino del propio logo (#11122E) para el texto y un hueso calido de fondo,
     en vez de blanco puro: da menos aspecto de plantilla y sienta mejor a las fotos de
     comida. El naranja de marca NO se usa nunca para texto sobre claro -- 2,84 de
     contraste --, para eso esta --acento-texto. */
  :root{
    --naranja:#FF6B35; --naranja-oscuro:#E85520; --acento-texto:#B4380B;
    --tinta:#11122E; --tinta-suave:#5A5B6E;
    --fondo:#FBF9F6; --superficie:#FFFFFF; --borde:#E7E3DC;
  }
  @media (prefers-color-scheme: dark){
    :root:not([data-theme="light"]){
      --acento-texto:#FF9163;
      --tinta:#F4F2EF; --tinta-suave:#A2A1AE;
      --fondo:#0D0E16; --superficie:#161721; --borde:#262736;
    }
  }
  *{box-sizing:border-box}
  html{-webkit-text-size-adjust:100%}
  body{
    margin:0; background:var(--fondo); color:var(--tinta);
    font-family:Inter,-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,sans-serif;
    font-size:16px; line-height:1.6; -webkit-font-smoothing:antialiased;
  }
  a{color:var(--acento-texto)}
  h1,h2,h3{font-family:Fraunces,Georgia,"Times New Roman",serif; font-weight:700}

  /* Cabecera. Una linea fina, sin sombra ni fondo flotante: la sombra en todo es otro de
     los tics que hacen que una pagina parezca salida de una plantilla. */
  .cabecera{border-bottom:1px solid var(--borde)}
  .cabecera .dentro{
    max-width:1020px; margin:0 auto; padding:14px 22px;
    display:flex; align-items:center; justify-content:space-between; gap:14px;
  }
  .marca{display:flex; align-items:center; gap:9px; text-decoration:none; color:var(--tinta)}
  .marca img{width:30px; height:30px; border-radius:7px; display:block}
  .marca span{font-family:Fraunces,Georgia,serif; font-weight:700; font-size:18px; letter-spacing:-.01em}
  .cabecera .cta{
    font-size:14px; font-weight:600; text-decoration:none; color:var(--tinta);
    border:1px solid var(--borde); padding:7px 14px; border-radius:8px;
  }
  .cabecera .cta:hover{border-color:var(--acento-texto); color:var(--acento-texto)}

  .envoltorio{max-width:1020px; margin:0 auto; padding:0 22px 72px}
  .estrecho{max-width:620px}

  /* Portada: titular a la izquierda y grande, no un bloque centrado. */
  .hero{padding:64px 0 10px; max-width:760px}
  .hero h1{
    font-size:clamp(38px,7vw,68px); line-height:1.02; letter-spacing:-.035em;
    margin:0 0 20px; text-wrap:balance;
  }
  .hero h1 em{font-style:italic; color:var(--acento-texto)}
  .hero .about{
    color:var(--tinta-suave); font-size:clamp(16px,2.1vw,19px); margin:0 0 26px; max-width:580px;
  }
  /* Cifras de verdad, sacadas de los mismos platos que se listan debajo. Dan la medida
     del catalogo sin prometer nada que no haya. */
  .cifras{
    display:flex; flex-wrap:wrap; gap:0 26px; list-style:none; padding:0;
    margin:0 0 30px; font-size:14px; color:var(--tinta-suave);
  }
  .cifras b{
    display:block; font-family:Fraunces,Georgia,serif; font-size:25px;
    color:var(--tinta); font-weight:700; font-variant-numeric:tabular-nums; line-height:1.2;
  }
  .btn{
    display:inline-block; padding:14px 26px; border-radius:10px; text-decoration:none;
    font-weight:600; font-size:16px; background:var(--tinta); color:var(--fondo);
  }
  /* El hover NO invierte a blanco sobre naranja: en tema oscuro --acento-texto es un
     naranja claro y el blanco encima se queda en 2,21 de contraste. Se oscurece el fondo
     manteniendo el texto del color del papel, que es lo que ya cumple en reposo. */
  .btn:hover{background:var(--acento-texto); color:var(--fondo)}
  @media (prefers-color-scheme: dark){
    :root:not([data-theme="light"]) .btn:hover{background:#FFB38C; color:#11122E}
  }

  .titular-seccion{
    display:flex; align-items:baseline; justify-content:space-between; gap:16px;
    border-top:1px solid var(--borde); margin-top:56px; padding-top:22px; flex-wrap:wrap;
  }
  .titular-seccion h2{font-size:clamp(23px,3.4vw,31px); letter-spacing:-.025em; margin:0}
  .titular-seccion .sub{color:var(--tinta-suave); font-size:14px; margin:0}

  /* La rejilla tiene jerarquia pero NO deja huecos: 6 columnas, los DOS primeros ocupan
     media fila (3+3) y el resto un tercio (2+2+2). Con tres destacados de 3 columnas la
     tercera fila se quedaba coja --3+2 de 6-- y la cuadricula salia descuadrada, que es
     justo lo que se veia en la primera version. */
  .rejilla{display:grid; grid-template-columns:repeat(6,1fr); gap:30px 22px; margin-top:28px}
  .plato{grid-column:span 2; display:flex; flex-direction:column; text-decoration:none; color:inherit}
  .plato.destacado{grid-column:span 3}
  .marco{overflow:hidden; border-radius:5px; background:var(--borde)}
  .plato img{width:100%; aspect-ratio:1/1; object-fit:cover; display:block; transition:transform .55s cubic-bezier(.2,.6,.2,1)}
  .plato.destacado img{aspect-ratio:3/2}
  .plato:hover img{transform:scale(1.04)}

  /* El numero va en la linea del titulo, NO encima de la foto. Superpuesto recortaba la
     esquina de la imagen y parecia un fallo de maquetacion; aqui se lee como un ranking
     de revista. */
  /* El titulo se corta a dos lineas (tres en los destacados). Sin esto, un nombre de seis
     lineas --"torrija de brioche a las tres leches con helado de banana y chocolate"--
     empujaba su tarjeta hacia abajo, dejaba las notas de la misma fila a alturas
     distintas y descuadraba la siguiente. Con altura previsible, la rejilla se lee. */
  .plato h3{
    font-size:17px; line-height:1.3; letter-spacing:-.015em; margin:13px 0 4px;
    display:-webkit-box; -webkit-line-clamp:2; -webkit-box-orient:vertical;
    overflow:hidden; min-height:2.6em;
  }
  .plato.destacado h3{font-size:21px; -webkit-line-clamp:3; min-height:0}
  .plato .local{
    display:-webkit-box; -webkit-line-clamp:1; -webkit-box-orient:vertical; overflow:hidden;
  }
  .puesto{
    color:var(--acento-texto); font-weight:600; font-variant-numeric:tabular-nums;
    font-size:.82em; margin-right:7px;
  }
  .plato .local{font-size:13.5px; color:var(--tinta-suave); margin:0; min-height:1.4em}
  .plato .puntos{
    font-size:13px; font-weight:600; color:var(--tinta); margin-top:7px;
    font-variant-numeric:tabular-nums;
  }
  .plato .puntos b{font-weight:700}
  .plato .puntos i{font-style:normal; color:var(--tinta-suave); font-weight:400}

  /* Ficha de plato */
  .ficha{padding:34px 0 0}
  .ficha .foto{
    width:100%; aspect-ratio:4/3; object-fit:cover; border-radius:6px;
    display:block; margin-bottom:26px; background:var(--borde);
  }
  .ficha h1{font-size:clamp(27px,4.6vw,38px); line-height:1.08; letter-spacing:-.03em; margin:0 0 12px}
  .donde{color:var(--tinta-suave); font-size:16px; margin:0 0 18px}
  .nota{
    display:inline-block; border:1px solid var(--acento-texto); color:var(--acento-texto);
    font-weight:600; font-size:15px; padding:7px 15px; border-radius:999px;
    margin-bottom:24px; font-variant-numeric:tabular-nums;
  }
  .ficha p.texto{color:var(--tinta-suave); font-size:16px; margin:0 0 28px; max-width:520px}
  .acciones{display:flex; flex-wrap:wrap; gap:12px}
  .btn-sec{
    display:inline-block; padding:14px 22px; border-radius:10px; text-decoration:none;
    font-weight:600; font-size:15px; color:var(--tinta); border:1px solid var(--borde);
  }
  .btn-sec:hover{border-color:var(--acento-texto); color:var(--acento-texto)}

  .links{
    border-top:1px solid var(--borde); margin-top:60px; padding-top:22px;
    display:flex; flex-wrap:wrap; gap:8px 22px;
  }
  .links a{color:var(--tinta-suave); text-decoration:none; font-size:14px}
  .links a:hover{color:var(--acento-texto)}
  footer{margin-top:14px; font-size:13px; color:var(--tinta-suave)}
  footer a{color:var(--tinta-suave)}

  /* En movil la rejilla baja a dos columnas y el destacado ocupa la fila entera. */
  /* En tablet, 2 por fila; en movil tambien 2, con los destacados a fila entera. En los
     tres casos las filas quedan completas. */
  @media (max-width:860px){
    .rejilla{grid-template-columns:repeat(4,1fr); gap:26px 18px}
    .plato{grid-column:span 2}
    .plato.destacado{grid-column:span 4}
    .plato.destacado img{aspect-ratio:16/9}
  }
  @media (max-width:560px){
    .hero{padding:42px 0 6px}
    .rejilla{gap:24px 14px}
    .plato h3{font-size:16px}
    .plato.destacado h3{font-size:18px}
  }
</style>
</head>
<body>
<header class="cabecera">
  <div class="dentro">
    <a class="marca" href="/">
      <img src="/logo.png" alt="" width="30" height="30">
      <span>FoodRanker</span>
    </a>
    <a class="cta" href="${PLAY}">${o.lang === "es" ? "Descargar" : "Get the app"}</a>
  </div>
</header>
<div class="envoltorio${o.ancho ? "" : " estrecho"}">
${o.cuerpo}
</div>
</body>
</html>`;
}

export const paginaPlato = onRequest(
  { region: "europe-west1", invoker: "public" },
  async (req, res) => {
    // El hosting reescribe /plate/** aqui, asi que el id es lo que va detras.
    //
    // ⚠️ `decodeURIComponent` LANZA con una ruta mal formada (un `%ZZ` suelto basta), y
    // esto corre FUERA del try de abajo: una URL cualquiera devolvia un 500 en vez de la
    // pagina generica. Se captura aqui mismo.
    const partes = req.path.split("/").filter(Boolean);
    let id = "";
    try {
      id = partes.length > 1 ? decodeURIComponent(partes.slice(1).join("/")) : "";
    } catch {
      id = "";
    }
    const es = /^es/i.test(req.get("accept-language") || "es");
    const url = `https://foodranker.web.app/plate/${encodeURIComponent(id)}`;

    const generica = () => {
      // Sin plato que ensenar no se inventa nada: la pagina de siempre, y `noindex`
      // para no llenar Google de paginas vacias que ademas competirian con la ficha.
      res.set("Cache-Control", "public, max-age=300");
      res.set("Vary", "Accept-Language");
      res.set("X-Robots-Tag", "noindex");
      res.status(200).send(pagina({
        lang: es ? "es" : "en",
        titulo: "FoodRanker",
        descripcion: es
          ? "Rankings de platos hechos por quien se los come."
          : "Dish rankings made by the people who eat them.",
        imagen: "",
        url,
        cuerpo: `  <section class="hero">
    <img class="sello" src="/logo.png" alt="FoodRanker" width="96" height="96">
    <h1>${es ? "Ábrelo en FoodRanker" : "Open it in FoodRanker"}</h1>
    <p class="about">${es
      ? "Este enlace lleva a un contenido de FoodRanker. Instala la app para verlo."
      : "This link points to FoodRanker content. Install the app to see it."}</p>
    <a class="btn" href="${PLAY}">${es ? "Descargar en Google Play" : "Get it on Google Play"}</a>
  </section>`,
      }));
    };

    if (!id) return generica();

    try {
      const snap = await db().collection("plates").doc(id).get();
      if (!snap.exists) return generica();

      // Mismo criterio que `soloPublicos()`: lo que la app no ensena, Google tampoco.
      const estado = snap.get("status");
      const denuncias = (snap.get("reportCount") as number) || 0;
      if (estado !== "approved" || denuncias >= UMBRAL_DENUNCIAS) return generica();

      const nombre = String(snap.get("name") || "");
      const local = String(snap.get("restaurantName") || "");
      const ciudad = String(snap.get("city") || "");
      const imagen = String(snap.get("imageUrl") || "");
      const media = snap.get("averageScore");
      const votos = (snap.get("totalRatings") as number) || 0;

      const donde = [local, ciudad].filter(Boolean).join(" · ");
      const titulo = donde ? `${nombre} — ${donde}` : nombre;
      const vot = es
        ? `${votos} ${votos === 1 ? "voto" : "votos"}`
        : `${votos} ${votos === 1 ? "rating" : "ratings"}`;
      const descripcion = es
        ? `${nota(media, true)}/10 con ${vot} en FoodRanker${donde ? `. ${donde}` : ""}.`
        : `${nota(media, false)}/10 from ${vot} on FoodRanker${donde ? `. ${donde}` : ""}.`;

      // Datos estructurados: es lo que deja a Google ensenar la nota en el resultado.
      // `ratingCount` solo si hay votos -- declarar 0 valoraciones es invalido.
      const jsonLd = votos > 0 ? jsonParaScript({
        "@context": "https://schema.org",
        "@type": "Review",
        itemReviewed: {
          "@type": "MenuItem",
          name: nombre,
          ...(local ? { offeredBy: { "@type": "Restaurant", name: local } } : {}),
        },
        reviewRating: {
          "@type": "Rating",
          ratingValue: typeof media === "number" ? Number(media.toFixed(1)) : 0,
          bestRating: 10, worstRating: 1,
        },
        author: { "@type": "Organization", name: "FoodRanker" },
      }) : undefined;

      // ⚠️ `Vary` no es opcional aqui: la pagina se sirve en castellano o en ingles segun
      // `Accept-Language`, y sin esto una cache compartida le daria a un ingles la copia
      // en castellano que guardo del anterior.
      //
      // `s-maxage` baja de 3600 a 600: lo que estaba en juego era cuanto sigue visible un
      // plato retirado por moderacion. Una hora era demasiado para contenido que se quita
      // justamente por ser problematico.
      res.set("Cache-Control", "public, max-age=600, s-maxage=600");
      res.set("Vary", "Accept-Language");
      res.status(200).send(pagina({
        lang: es ? "es" : "en", titulo, descripcion, imagen, url, jsonLd,
        cuerpo: `  <article class="ficha">
${imagen ? `    <img class="foto" src="${esc(imagen)}" alt="${esc(nombre)}">` : ""}
    <h1>${esc(nombre)}</h1>
${donde ? `    <p class="donde">${esc(donde)}</p>` : ""}
${votos > 0 ? `    <div class="nota">&#9733; ${esc(nota(media, es))} · ${esc(vot)}</div>` : ""}
    <p class="texto">${es
      ? "Esta puntuación la han puesto las personas que se lo han comido. En FoodRanker se puntúan platos concretos, no locales."
      : "This score comes from the people who actually ate it. FoodRanker rates individual dishes, not venues."}</p>
    <div class="acciones">
      <a class="btn" href="${PLAY}">${es ? "Ver en FoodRanker" : "See it on FoodRanker"}</a>
      <a class="btn-sec" href="foodranker://plate/${esc(encodeURIComponent(id))}">${es ? "Ya tengo la app" : "I already have the app"}</a>
    </div>
  </article>
  <nav class="links">
    <a href="/">${es ? "Ver más platos" : "See more dishes"}</a>
    <a href="https://sdelapenya.github.io/FoodRanker/${es ? "privacy.html" : "privacy-en.html"}">${es ? "Privacidad" : "Privacy"}</a>
    <a href="https://sdelapenya.github.io/FoodRanker/${es ? "terms.html" : "terms-en.html"}">${es ? "Términos" : "Terms"}</a>
  </nav>`,
      }));
    } catch (err) {
      logger.warn(`paginaPlato: no se pudo servir "${id}":`, err);
      return generica();
    }
  }
);

/**
 * `sitemap.xml`: la lista de platos, para que Google sepa que existen.
 *
 * Sin esto la pagina de cada plato arregla **compartir**, pero no el buscador: nadie
 * enlaza a foodranker.web.app desde fuera, asi que un rastreador no tiene por donde
 * descubrir las URLs. El sitemap es ese "por donde".
 *
 * Se genera al vuelo en vez de dejarlo escrito en el hosting porque un fichero estatico
 * se queda viejo en cuanto alguien publica un plato, y nadie se acuerda de regenerarlo.
 * Google lo pide de tarde en tarde, asi que la lectura no pesa.
 *
 * Lleva el mismo filtro que la pagina: solo `approved` y por debajo del umbral de
 * denuncias. Un plato que la app no ensena no se le ofrece al buscador.
 */
export const sitemap = onRequest(
  { region: "europe-west1", invoker: "public" },
  async (_req, res) => {
    try {
      const snap = await db().collection("plates")
        .where("status", "==", "approved")
        .orderBy("rankingScore", "desc")
        .limit(5000)
        .get();

      const urls = snap.docs
        .filter((d) => ((d.get("reportCount") as number) || 0) < UMBRAL_DENUNCIAS)
        .map((d) => {
          const act = d.get("priceUpdatedAt") ?? d.get("createdAt");
          const fecha = typeof act === "number" ? new Date(act).toISOString().slice(0, 10) : null;
          return `  <url>
    <loc>https://foodranker.web.app/plate/${esc(encodeURIComponent(d.id))}</loc>${
      fecha ? `
    <lastmod>${fecha}</lastmod>` : ""}
  </url>`;
        })
        .join("\n");

      // La portada va la primera y con prioridad: desde el 2026-11-29 es el indice de
      // platos, o sea contenido propio, y ademas es la unica pagina que enlaza a las
      // demas. Si Google solo rastrea una, que sea esta.
      const inicio = `  <url>
    <loc>https://foodranker.web.app/</loc>
    <priority>1.0</priority>
  </url>`;

      res.set("Content-Type", "application/xml; charset=utf-8");
      res.set("Cache-Control", "public, max-age=3600, s-maxage=21600");
      res.status(200).send(`<?xml version="1.0" encoding="UTF-8"?>
<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">
${inicio}
${urls}
</urlset>`);
    } catch (err) {
      logger.warn("sitemap: no se pudo generar:", err);
      res.set("Content-Type", "application/xml; charset=utf-8");
      res.status(200).send(
        '<?xml version="1.0" encoding="UTF-8"?>\n' +
        '<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9"></urlset>');
    }
  }
);

/**
 * La portada, con los platos mejor valorados y un enlace a cada uno.
 *
 * ## Por que dejo de ser un fichero estatico
 *
 * El 2026-11-29 la Inspeccion de URL de Search Console lo dijo con todas las letras
 * sobre una pagina de plato:
 *
 *     Pagina de referencia   No se ha detectado ninguna
 *     Ultimo rastreo         N/D
 *
 * Las 59 paginas eran **huerfanas**: el sitemap era lo unico que las mencionaba y
 * **ningun enlace apuntaba a ellas**. El `index.html` de antes solo tenia el logo, la
 * frase y los enlaces legales, y sus unicos `<a>` salian del dominio. Google rastrea
 * tarde y posiciona poco una pagina a la que nadie enlaza, por mucho sitemap que haya:
 * el sitemap dice que existe, los enlaces dicen que importa.
 *
 * Asi que la portada pasa a ser el indice: da a cada plato una pagina de referencia de
 * verdad y de paso ofrece contenido propio en vez de una pagina de aterrizaje vacia.
 *
 * Mantiene **todo** lo que tenia la anterior (titulo, descripcion, boton de Play,
 * enlaces legales y contacto) y cambia el idioma en el servidor en vez de con
 * JavaScript, que para un rastreador es mas fiable.
 */
export const paginaInicio = onRequest(
  { region: "europe-west1", invoker: "public" },
  async (req, res) => {
    const es = /^es/i.test(req.get("accept-language") || "es");
    const url = "https://foodranker.web.app/";

    const T = es ? {
      titulo: "FoodRanker: qué pedir en cada restaurante",
      desc: "Rankings de platos concretos, puntuados por quien se los ha comido. Mira los mejor valorados y descubre qué pedir.",
      titular: "No preguntes si el sitio es bueno.<br><em>Pregunta qué pedir.</em>",
      sobre: "Google Maps ya te dice si un restaurante es bueno. FoodRanker responde la otra pregunta: qué pedir cuando ya estás sentado. Cada plato se puntúa por separado, con su foto y el sitio donde te lo sirvieron.",
      mejores: "Los platos mejor valorados",
      subMejores: "Puntuados por quien se los ha comido, plato a plato.",
      cPlatos: "platos", cLocales: "locales", cCiudades: "ciudades",
      boton: "Descargar en Google Play",
      privacidad: "Privacidad", terminos: "Términos",
      borrar: "Eliminar cuenta", contacto: "Contacto",
      voto: "voto", votos: "votos",
      sinPlatos: "Todavía no hay platos publicados.",
    } : {
      titulo: "FoodRanker: what to order at any restaurant",
      desc: "Rankings of individual dishes, rated by the people who ate them. See the best rated ones and find out what to order.",
      titular: "Don't ask if the place is good.<br><em>Ask what to order.</em>",
      sobre: "Google Maps already tells you whether a restaurant is good. FoodRanker answers the other question: what to order once you are sitting down. Every dish is rated on its own, with its photo and the place that served it.",
      mejores: "Best rated dishes",
      subMejores: "Rated by the people who actually ate them, dish by dish.",
      cPlatos: "dishes", cLocales: "venues", cCiudades: "towns",
      boton: "Get it on Google Play",
      privacidad: "Privacy", terminos: "Terms",
      borrar: "Delete account", contacto: "Contact",
      voto: "rating", votos: "ratings",
      sinPlatos: "No dishes published yet.",
    };

    const sufijo = es ? "" : "-en";
    const pie = `  <nav class="links">
    <a href="https://sdelapenya.github.io/FoodRanker/privacy${sufijo}.html">${T.privacidad}</a>
    <a href="https://sdelapenya.github.io/FoodRanker/terms${sufijo}.html">${T.terminos}</a>
    <a href="https://sdelapenya.github.io/FoodRanker/delete-account.html">${T.borrar}</a>
    <a href="mailto:foodranker.app@gmail.com">${T.contacto}</a>
  </nav>
  <footer>FoodRanker · <a href="mailto:foodranker.app@gmail.com">foodranker.app@gmail.com</a></footer>`;

    let listado = "";
    let cifras = "";
    let falloAlLeer = false;
    try {
      const snap = await db().collection("plates")
        .where("status", "==", "approved")
        .orderBy("rankingScore", "desc")
        // Todos, no una muestra. Con 24 los otros 35 no se podian alcanzar desde ningun
        // sitio: ni una ficha enlaza a otra, asi que quedaban tan huerfanos como antes de
        // que existiera esta pagina. Cuando el catalogo crezca habra que paginar; el tope
        // esta por seguridad, no por diseño.
        .limit(120)
        .get();

      const visibles = snap.docs
        .filter((d) => ((d.get("reportCount") as number) || 0) < UMBRAL_DENUNCIAS);

      // Las cifras salen de los MISMOS platos que se listan debajo, no de una consulta
      // aparte: asi no pueden contradecir a lo que el visitante tiene delante.
      const locales = new Set(visibles.map((d) => String(d.get("venueId") || d.get("restaurantName") || "")).filter(Boolean));
      const ciudades = new Set(visibles.map((d) => String(d.get("city") || "")).filter(Boolean));

      const filas = visibles
        .map((d, i) => {
          const nombre = String(d.get("name") || "");
          const local = String(d.get("restaurantName") || "");
          const ciudad = String(d.get("city") || "");
          const img = String(d.get("imageUrl") || "");
          const votos = (d.get("totalRatings") as number) || 0;
          const donde = [local, ciudad].filter(Boolean).join(" · ");
          const etqVotos = votos === 1 ? T.voto : T.votos;
          // Sin `addedByUserName`: lo publico es el plato, no quien lo subio.
          return `    <a class="plato${i < 2 ? " destacado" : ""}" href="/plate/${esc(encodeURIComponent(d.id))}">
      <div class="marco">
${img ? `        <img src="${esc(img)}" alt="${esc(nombre)}" loading="lazy">` : ""}
      </div>
      <h3><span class="puesto">${i + 1}</span>${esc(nombre)}</h3>
${donde ? `      <p class="local">${esc(donde)}</p>` : ""}
      <span class="puntos"><b>${esc(nota(d.get("averageScore"), es))}</b> <i>· ${votos} ${etqVotos}</i></span>
    </a>`;
        });

      cifras = filas.length > 0 ? `  <ul class="cifras">
    <li><b>${visibles.length}</b>${T.cPlatos}</li>
    <li><b>${locales.size}</b>${T.cLocales}</li>
    <li><b>${ciudades.size}</b>${T.cCiudades}</li>
  </ul>` : "";

      listado = filas.length > 0
        ? `  <div class="titular-seccion">
    <h2>${T.mejores}</h2>
    <p class="sub">${T.subMejores}</p>
  </div>
  <div class="rejilla">
${filas.join("\n")}
  </div>`
        : `  <p class="about">${T.sinPlatos}</p>`;
    } catch (err) {
      // La portada tiene que salir aunque Firestore falle: sin listado, pero entera.
      falloAlLeer = true;
      logger.warn("paginaInicio: no se pudo traer el listado:", err);
    }

    // No cachear una portada rota. Un fallo momentaneo de Firestore devolvia un 200 con
    // CERO platos y permiso para guardarlo diez minutos: un parpadeo de la base de datos
    // dejaba la portada vacia para todo el que entrase en ese rato, y para el rastreador.
    res.set("Cache-Control", falloAlLeer
      ? "no-store"
      : "public, max-age=600, s-maxage=600");
    res.set("Vary", "Accept-Language");
    res.status(200).send(pagina({
      lang: es ? "es" : "en",
      titulo: T.titulo,
      descripcion: T.desc,
      imagen: "",
      url,
      ancho: true,
      tipo: "website",
      cuerpo: `  <section class="hero">
    <!-- Sin esc(): el titular es texto nuestro, fijo en este fichero, y lleva un <br> y
         un <em> a proposito. No viene de ningun usuario. -->
    <h1>${T.titular}</h1>
    <p class="about">${T.sobre}</p>
${cifras}
    <a class="btn" href="${PLAY}">${T.boton}</a>
  </section>
${listado}
${pie}`,
    }));
  }
);
