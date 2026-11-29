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
  url: string; cuerpo: string; jsonLd?: string;
}): string {
  return `<!doctype html>
<html lang="${esc(o.lang)}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${esc(o.titulo)}</title>
<meta name="description" content="${esc(o.descripcion)}">
<link rel="canonical" href="${esc(o.url)}">
<meta property="og:site_name" content="FoodRanker">
<meta property="og:title" content="${esc(o.titulo)}">
<meta property="og:description" content="${esc(o.descripcion)}">
<meta property="og:type" content="article">
<meta property="og:url" content="${esc(o.url)}">
${o.imagen ? `<meta property="og:image" content="${esc(o.imagen)}">
<meta name="twitter:card" content="summary_large_image">
<meta name="twitter:image" content="${esc(o.imagen)}">` : `<meta name="twitter:card" content="summary">`}
<meta name="twitter:title" content="${esc(o.titulo)}">
<meta name="twitter:description" content="${esc(o.descripcion)}">
${o.jsonLd ? `<script type="application/ld+json">${o.jsonLd}</script>` : ""}
<style>
  :root{
    --orange:#FF6B35; --orange-dark:#E85520;
    --bg:#FFFFFF; --text:#1A1A2E; --muted:#6B6B7B; --border:#ECECF1;
  }
  @media (prefers-color-scheme: dark){
    :root:not([data-theme="light"]){
      --bg:#121218; --text:#F2F2F7; --muted:#9A9AA8; --border:#2A2A36;
    }
  }
  *{box-sizing:border-box}
  body{
    margin:0; background:var(--bg); color:var(--text);
    font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,sans-serif;
    display:flex; align-items:center; justify-content:center;
    min-height:100vh; padding:32px 16px;
  }
  .card{width:100%; max-width:460px}
  body:has(.rejilla) .card{max-width:760px}
  .foto{
    width:100%; aspect-ratio:4/3; object-fit:cover; border-radius:18px;
    display:block; margin-bottom:20px; background:var(--border);
  }
  .mark{
    width:72px; height:72px; margin:0 auto 20px; border-radius:20px;
    background:linear-gradient(160deg,var(--orange),var(--orange-dark));
    display:flex; align-items:center; justify-content:center; font-size:36px;
  }
  h1{font-size:25px; margin:0 0 10px; letter-spacing:-.02em; line-height:1.25}
  .donde{color:var(--muted); font-size:15px; margin:0 0 16px; line-height:1.5}
  .nota{
    display:inline-block; background:var(--orange); color:#fff; font-weight:800;
    font-size:17px; padding:7px 15px; border-radius:999px; margin-bottom:22px;
  }
  p{color:var(--muted); font-size:15px; line-height:1.55; margin:0 0 26px}
  .btn{
    display:block; padding:15px 20px; border-radius:14px; text-decoration:none;
    font-weight:700; font-size:15px; margin-bottom:12px; text-align:center;
  }
  .btn-primary{background:var(--orange); color:#fff}
  .btn-secondary{background:transparent; color:var(--orange); border:1.5px solid var(--border)}
  footer{margin-top:30px; font-size:12px; color:var(--muted); text-align:center}
  footer a{color:var(--muted)}
  /* Portada: el indice de platos. La rejilla se adapta sola, sin consultas de medios. */
  .lema{color:var(--text); font-weight:600; font-size:17px; text-align:center; margin:0 0 20px}
  .about{text-align:center}
  h2{font-size:19px; margin:36px 0 16px; letter-spacing:-.01em}
  .rejilla{display:grid; grid-template-columns:repeat(auto-fill,minmax(150px,1fr)); gap:14px}
  .plato{
    display:block; text-decoration:none; color:inherit;
    border:1px solid var(--border); border-radius:14px; overflow:hidden; background:var(--bg);
  }
  .plato img{width:100%; aspect-ratio:1/1; object-fit:cover; display:block; background:var(--border)}
  .plato .info{padding:10px 12px 12px}
  .plato h3{font-size:14px; margin:0 0 4px; line-height:1.3}
  .plato p{font-size:12px; color:var(--muted); margin:0 0 7px; line-height:1.35}
  .plato .nota{font-size:12px; font-weight:700; color:var(--orange)}
  .links{
    border-top:1px solid var(--border); margin-top:34px; padding-top:22px;
    display:flex; flex-wrap:wrap; gap:8px 20px; justify-content:center;
  }
  .links a{color:var(--muted); text-decoration:none; font-size:14px}
</style>
</head>
<body>
<main class="card">
${o.cuerpo}
</main>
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
        cuerpo: `  <div class="mark">&#127869;</div>
  <h1>${es ? "Ábrelo en FoodRanker" : "Open it in FoodRanker"}</h1>
  <p>${es
    ? "Este enlace lleva a un contenido de FoodRanker. Instala la app para verlo."
    : "This link points to FoodRanker content. Install the app to see it."}</p>
  <a class="btn btn-primary" href="${PLAY}">${es ? "Descargar en Google Play" : "Get it on Google Play"}</a>`,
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
        cuerpo: `${imagen ? `  <img class="foto" src="${esc(imagen)}" alt="${esc(nombre)}">` : `  <div class="mark">&#127869;</div>`}
  <h1>${esc(nombre)}</h1>
${donde ? `  <p class="donde">${esc(donde)}</p>` : ""}
${votos > 0 ? `  <div class="nota">&#9733; ${esc(nota(media, es))} · ${esc(vot)}</div>` : ""}
  <p>${es
    ? "Esta puntuación la han puesto las personas que se lo han comido. En FoodRanker se puntúan platos concretos, no locales."
    : "This score comes from the people who actually ate it. FoodRanker rates individual dishes, not venues."}</p>
  <a class="btn btn-primary" href="${PLAY}">${es ? "Ver en FoodRanker" : "See it on FoodRanker"}</a>
  <a class="btn btn-secondary" href="foodranker://plate/${esc(encodeURIComponent(id))}">${es ? "Ya tengo la app" : "I already have the app"}</a>
  <footer>
    <a href="https://sdelapenya.github.io/FoodRanker/${es ? "privacy.html" : "privacy-en.html"}">${es ? "Privacidad" : "Privacy"}</a> ·
    <a href="https://sdelapenya.github.io/FoodRanker/${es ? "terms.html" : "terms-en.html"}">${es ? "Términos" : "Terms"}</a>
  </footer>`,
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
      lema: "Rankings de platos hechos por quien se los come.",
      sobre: "Google Maps ya te dice si un restaurante es bueno. FoodRanker responde la otra pregunta: qué pedir cuando ya estás sentado. Cada plato se puntúa por separado, con su foto y el sitio donde te lo sirvieron.",
      mejores: "Los platos mejor valorados",
      boton: "Descargar en Google Play",
      privacidad: "Privacidad", terminos: "Términos",
      borrar: "Eliminar cuenta", contacto: "Contacto",
      voto: "voto", votos: "votos",
      sinPlatos: "Todavía no hay platos publicados.",
    } : {
      titulo: "FoodRanker: what to order at any restaurant",
      desc: "Rankings of individual dishes, rated by the people who ate them. See the best rated ones and find out what to order.",
      lema: "Dish rankings made by the people who eat them.",
      sobre: "Google Maps already tells you whether a restaurant is good. FoodRanker answers the other question: what to order once you are sitting down. Every dish is rated on its own, with its photo and the place that served it.",
      mejores: "Best rated dishes",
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
    try {
      const snap = await db().collection("plates")
        .where("status", "==", "approved")
        .orderBy("rankingScore", "desc")
        .limit(24)
        .get();

      const filas = snap.docs
        .filter((d) => ((d.get("reportCount") as number) || 0) < UMBRAL_DENUNCIAS)
        .map((d) => {
          const nombre = String(d.get("name") || "");
          const local = String(d.get("restaurantName") || "");
          const ciudad = String(d.get("city") || "");
          const img = String(d.get("imageUrl") || "");
          const votos = (d.get("totalRatings") as number) || 0;
          const donde = [local, ciudad].filter(Boolean).join(" · ");
          const etqVotos = votos === 1 ? T.voto : T.votos;
          // Sin `addedByUserName`: lo publico es el plato, no quien lo subio.
          return `    <a class="plato" href="/plate/${esc(encodeURIComponent(d.id))}">
${img ? `      <img src="${esc(img)}" alt="${esc(nombre)}" loading="lazy">` : ""}
      <div class="info">
        <h3>${esc(nombre)}</h3>
${donde ? `        <p>${esc(donde)}</p>` : ""}
        <span class="nota">&#9733; ${esc(nota(d.get("averageScore"), es))} · ${votos} ${etqVotos}</span>
      </div>
    </a>`;
        });

      listado = filas.length > 0
        ? `  <h2>${T.mejores}</h2>
  <div class="rejilla">
${filas.join("\n")}
  </div>`
        : `  <p class="about">${T.sinPlatos}</p>`;
    } catch (err) {
      // La portada tiene que salir aunque Firestore falle: sin listado, pero entera.
      logger.warn("paginaInicio: no se pudo traer el listado:", err);
    }

    res.set("Cache-Control", "public, max-age=600, s-maxage=600");
    res.set("Vary", "Accept-Language");
    res.status(200).send(pagina({
      lang: es ? "es" : "en",
      titulo: T.titulo,
      descripcion: T.desc,
      imagen: "",
      url,
      cuerpo: `  <div class="mark">&#127869;</div>
  <h1>FoodRanker</h1>
  <p class="lema">${T.lema}</p>
  <p class="about">${T.sobre}</p>
  <a class="btn btn-primary" href="${PLAY}">${T.boton}</a>
${listado}
${pie}`,
    }));
  }
);
