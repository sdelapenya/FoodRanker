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

      res.set("Content-Type", "application/xml; charset=utf-8");
      res.set("Cache-Control", "public, max-age=3600, s-maxage=21600");
      res.status(200).send(`<?xml version="1.0" encoding="UTF-8"?>
<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">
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
