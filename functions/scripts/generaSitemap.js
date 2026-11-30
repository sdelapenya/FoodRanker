// Genera `hosting/public/sitemap.xml` como FICHERO ESTATICO.
//
// ## Por que estatico y no la funcion que ya existia
//
// El sitemap se servia desde la Cloud Function `sitemap`, y Search Console se paso mas
// de 24 horas diciendo **"No se ha podido obtener"** con la columna *Ultima lectura*
// VACIA: no es que fallara al leerlo, es que no llego a leerlo nunca.
//
// Comprobado uno por uno, y todo estaba bien: HTTP 200, `application/xml`, XML valido con
// sus 60 URLs, sin BOM ni espacios delante, sin redirecciones, y el `robots.txt` lo
// permite y lo anuncia. Medido desde aqui daba 50 ms.
//
// ⚠️ **Pero ese 50 ms era la CDN sirviendo la copia espanola.** La respuesta trae
// `X-Served-By: cache-toj` y `X-Country-Code: ES`. **Googlebot rastrea desde Estados
// Unidos**, llega a otro nodo que no tiene nada cacheado, y ahi la peticion despierta la
// funcion: con un arranque en frio de varios segundos --medido 3,9 s en una primera
// peticion-- es muy probable que abandone. Un fichero estatico no arranca nada.
//
// ## Lo que cuesta
//
// Que hay que regenerarlo. Con ~3 platos nuevos al mes no es grave, y el descubrimiento
// de verdad ya no depende de esto: desde el 2026-11-29 la portada enlaza a los 59 platos,
// que es lo que Search Console echaba en falta ("Pagina de referencia: no se ha detectado
// ninguna"). El sitemap es el refuerzo, no el camino principal.
//
// ## Uso
//
//   cd functions
//   GOOGLE_APPLICATION_CREDENTIALS=adc_tmp.json node scripts/generaSitemap.js
//   npx firebase-tools deploy --only hosting
//
// Credenciales: ADC, igual que manageUser.js.

const admin = require("firebase-admin");
const fs = require("fs");
const path = require("path");

const UMBRAL_DENUNCIAS = 3;
const BASE = "https://foodranker.web.app";
const DESTINO = path.join(__dirname, "..", "..", "hosting", "public", "sitemap.xml");

admin.initializeApp({
  credential: admin.credential.applicationDefault(),
  projectId: "foodranker-51270",
});
const db = admin.firestore();

const esc = (v) =>
  String(v == null ? "" : v)
    .replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;").replace(/'/g, "&#39;");

(async () => {
  const snap = await db.collection("plates")
    .where("status", "==", "approved")
    .orderBy("rankingScore", "desc")
    .limit(5000)
    .get();

  // Mismo filtro que la web: lo que la app no ensena, Google tampoco.
  const visibles = snap.docs.filter((d) => ((d.get("reportCount") || 0) < UMBRAL_DENUNCIAS));

  const urls = visibles.map((d) => {
    const act = d.get("priceUpdatedAt") ?? d.get("createdAt");
    const fecha = typeof act === "number" ? new Date(act).toISOString().slice(0, 10) : null;
    return `  <url>
    <loc>${esc(BASE + "/plate/" + encodeURIComponent(d.id))}</loc>${fecha ? `
    <lastmod>${fecha}</lastmod>` : ""}
  </url>`;
  });

  // La portada primero y con prioridad: es contenido propio y la unica que enlaza al resto.
  const xml = `<?xml version="1.0" encoding="UTF-8"?>
<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">
  <url>
    <loc>${BASE}/</loc>
    <lastmod>${new Date().toISOString().slice(0, 10)}</lastmod>
    <priority>1.0</priority>
  </url>
${urls.join("\n")}
</urlset>
`;

  fs.writeFileSync(DESTINO, xml, { encoding: "utf8" });
  console.log("Escrito " + DESTINO);
  console.log("  " + (urls.length + 1) + " URLs (" + urls.length + " platos + la portada)");
  console.log("  " + Buffer.byteLength(xml, "utf8") + " bytes");
  console.log("\nAhora: npx firebase-tools deploy --only hosting");
  process.exit(0);
})().catch((e) => { console.error("FALLO: " + e.message); process.exit(1); });
