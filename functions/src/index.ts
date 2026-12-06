import { onDocumentCreated, onDocumentUpdated, onDocumentDeleted, onDocumentWritten } from "firebase-functions/v2/firestore";
import { onCall, HttpsError } from "firebase-functions/v2/https";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { toDishSlug } from "./dishSlug";
import { setGlobalOptions } from "firebase-functions/v2";
import { defineSecret } from "firebase-functions/params";
import { logger } from "firebase-functions";
import * as admin from "firebase-admin";
import { ImageAnnotatorClient, protos } from "@google-cloud/vision";
import { createHash } from "node:crypto";

// Clave de Places de SERVIDOR. Vive en Secret Manager, nunca en el repo ni en el APK.
// Se pone con: npx firebase functions:secrets:set PLACES_SERVER_KEY
const PLACES_SERVER_KEY = defineSecret("PLACES_SERVER_KEY");

// Credenciales de Cloudinary para BORRAR imágenes (onPlateDeleted). La app solo sube,
// y lo hace con un upload preset "unsigned", así que estas nunca viajan en el APK.
// Se ponen con: npx firebase functions:secrets:set CLOUDINARY_API_KEY (etc.)
const CLOUDINARY_CLOUD_NAME = defineSecret("CLOUDINARY_CLOUD_NAME");
const CLOUDINARY_API_KEY = defineSecret("CLOUDINARY_API_KEY");
const CLOUDINARY_API_SECRET = defineSecret("CLOUDINARY_API_SECRET");

// Los datos del local se piden SIN idioma a propósito: así Places devuelve cada sitio en el
// suyo — "Toledo, España" y "Edinburgh, United Kingdom" —, que es lo natural cuando la app
// deja de ser solo española. Antes se forzaba "es" y un bar de Edimburgo habría quedado
// guardado como "Edimburgo, Reino Unido" PARA TODO EL MUNDO, porque el documento del local
// es único y compartido. Ver resolveVenue.
//
// El precio de dejar que el país venga en varios idiomas es que deja de servir para
// comparar, y por eso se guarda además `countryCode` (ISO: ES, GB), que es neutro: es lo
// que usa la lógica, y de él sale también la moneda en la que se muestra el precio.

admin.initializeApp();

// La pagina publica de un plato. Va al final del fichero en cuanto a lectura, pero el
// re-export tiene que estar aqui para que el CLI la despliegue. Su modulo NO toca
// `admin.firestore()` al cargarse, justo porque esto se evalua antes que la linea de
// arriba (ver el comentario de `db()` alli).
// `sitemap` ya NO esta aqui: el sitemap pasa a ser un fichero estatico del hosting, que
// genera functions/scripts/generaSitemap.js. Googlebot rastrea desde EE.UU., llegaba a un
// nodo de la CDN sin nada cacheado y despertaba la funcion con varios segundos de
// arranque en frio, asi que Search Console nunca consiguio leerla. Un fichero no arranca.
export { paginaPlato, paginaInicio } from "./paginaPlato";

setGlobalOptions({ region: "europe-west1", maxInstances: 10 });

let _visionClient: ImageAnnotatorClient | null = null;
function getVisionClient(): ImageAnnotatorClient {
  if (!_visionClient) {
    _visionClient = new ImageAnnotatorClient();
  }
  return _visionClient;
}

const db = admin.firestore();

// XP amounts — must mirror RewardManager.kt constants
//
// ⚠️ Publicar daba 50 y valorar 5: subir un plato valía ONCE valoraciones, justo cuando el
// problema de la app es que casi todos los platos tienen un único voto. La economía empujaba
// a llenar el ranking de platos que nadie vota. Ahora publicar sigue valiendo más (tiene más
// trabajo: foto, local, datos) pero ya no aplasta al resto: 45 contra 15, unas 3 veces.
const XP_PLATE_WITH_PHOTO = 30;
const XP_GIVE_RATING = 15;
const XP_RECEIVE_RATING = 10;
const XP_REFERRAL_REFERRER = 100;
const XP_REFERRAL_REFERRED = 50;
const XP_GIVE_COMMENT = 5;
/**
 * Premio del podio semanal. Deliberadamente del mismo orden que publicar un plato (30):
 * una semana ganada en la liga vale como un par de platos, no como una fortuna. La
 * economía ya se infló una vez y hubo que rebajarla, así que aquí se peca de corto.
 *
 * Este XP va al contador global (el del nivel), NO a la liga, que lleva su propio
 * acumulado por semana — así ganar no da ventaja en la liga siguiente.
 */
const XP_LEAGUE_PODIUM = [50, 30, 15];

// ── Valoraciones: pesos, ranking y precio ─────────────────────────────────
// Deben reflejar Rating.kt en el cliente. Ver docs/RATINGS.md.
const WEIGHT_FLAVOR = 0.50;
const WEIGHT_PRESENTATION = 0.20;
const WEIGHT_SATISFACTION = 0.30;

// Desempate del ranking por número de votos. El tope (40 × 0,001 = 0,04) se queda muy por
// debajo de los 0,1 que separan dos notas visibles, así que NUNCA puede colocar un plato por
// encima de otro con mejor nota: solo ordena entre los que muestran la misma.
const RANKING_VOTE_TIEBREAK = 0.001;
const RANKING_VOTE_TIEBREAK_CAP = 40;
// Cuántas valoraciones recientes se miran para la mediana de precio. Acota el coste por voto
// y, de paso, da más peso a lo reciente: los precios cambian.
const PRICE_SAMPLE_LIMIT = 50;

/**
 * Nota ponderada de una valoración. Espejo de `Rating.computeAverage` en el cliente.
 *
 * Sin `satisfactionScore` (valoraciones anteriores al rediseño, y clientes que aún no han
 * actualizado) se renormaliza sobre los ejes disponibles en vez de suponer un valor:
 * `valueScore` medía precio/calidad, no saciedad, y reutilizarlo falsearía el dato.
 */
function weightedAverage(
  flavorScore: number,
  presentationScore: number,
  satisfactionScore: number | null | undefined
): number {
  const weighted = WEIGHT_FLAVOR * flavorScore + WEIGHT_PRESENTATION * presentationScore;
  if (typeof satisfactionScore !== "number") {
    return weighted / (WEIGHT_FLAVOR + WEIGHT_PRESENTATION);
  }
  return weighted + WEIGHT_SATISFACTION * satisfactionScore;
}

/** Nota ponderada a partir del documento de un rating, venga en el formato que venga. */
function ratingAverage(data: admin.firestore.DocumentData): number {
  return weightedAverage(
    data.flavorScore ?? 0,
    data.presentationScore ?? 0,
    typeof data.satisfactionScore === "number" ? data.satisfactionScore : null
  );
}

/**
 * Lo que ordena el ranking. Sale de `averageScore`, que es lo que se muestra.
 *
 * Por qué se ordena por la nota REDONDEADA y no por la media exacta.
 *
 * Antes esto era una media bayesiana: ordenaba por un número que el usuario no ve nunca, y
 * el resultado era un ranking que parecía roto (platos con 10,00 en el puesto 20). Peor aún,
 * cada plato congelaba la media global del día en que se votó, así que el orden acababa
 * dependiendo de la FECHA: dos platos con 10,00 y un voto salían en los puestos 4 y 20.
 *
 * La app pinta la nota con un decimal. Si se ordena por la media exacta, dos platos que se
 * ven como 9,6 y 9,7 pueden estar separados por una diezmilésima — menos que el desempate —
 * y aparecer al revés de como se leen. Redondeando primero, eso no puede pasar: el orden es
 * exactamente el que se ve, y los votos solo deciden dentro de una misma nota.
 *
 * ⚠️ El redondeo tiene que coincidir con el de la app ("%.1f"). Si allí cambia el número de
 * decimales, hay que cambiarlo aquí.
 */
function rankingScoreFor(average: number, count: number): number {
  if (count <= 0) return 0;
  const notaVisible = Math.round(average * 10) / 10;
  return notaVisible
       + Math.min(count, RANKING_VOTE_TIEBREAK_CAP) * RANKING_VOTE_TIEBREAK;
}

/**
 * Recalcula la mediana de precio del plato a partir de las valoraciones recientes que lo
 * aportan. Mediana y no media: una errata de teclado (120 € en vez de 12 €) no la mueve.
 * Se hace fuera de la transacción del voto a propósito — el precio no necesita atomicidad y
 * así no se mete una query dentro de una transacción.
 */
async function refreshPriceAggregate(plateId: string): Promise<void> {
  try {
    const snap = await db.collection("ratings")
      .where("plateId", "==", plateId)
      .orderBy("createdAt", "desc")
      .limit(PRICE_SAMPLE_LIMIT)
      .get();

    const prices: number[] = [];
    snap.forEach((doc) => {
      const price = doc.get("pricePaidCents");
      if (typeof price === "number" && price > 0) prices.push(price);
    });

    // Se ha ido el último precio (rating borrado, o editado quitándolo): hay que limpiar el
    // agregado. Sin esto el plato seguiría enseñando el precio de una valoración que ya no
    // existe.
    if (prices.length === 0) {
      await db.collection("plates").doc(plateId).update({
        priceMedianCents: null,
        priceReportCount: 0,
        priceUpdatedAt: 0,
      });
      return;
    }

    prices.sort((a, b) => a - b);
    const mid = Math.floor(prices.length / 2);
    const median = prices.length % 2 === 0
      ? Math.round((prices[mid - 1] + prices[mid]) / 2)
      : prices[mid];

    await db.collection("plates").doc(plateId).update({
      priceMedianCents: median,
      priceReportCount: prices.length,
      priceUpdatedAt: Date.now(),
    });
  } catch (err) {
    logger.warn(`refreshPriceAggregate failed for plate ${plateId}:`, err);
  }
}

const FAIL_LIKELIHOODS = new Set(["LIKELY", "VERY_LIKELY"]);
// "racy" y "violence" dan falsos positivos frecuentes con fotos de comida reales:
// postres brillantes/con formas redondeadas disparan "racy", y salsas oscuras que
// gotean disparan "violence". Verificado con dos fotos de platos reales rechazadas
// (2026-09-09): una cayó por racy=LIKELY, la otra por violence=LIKELY, las dos con
// Food/Dessert por encima de 0.85 en las labels. "adult" no tiene este problema con
// comida, así que se queda en el umbral normal.
const FAIL_LIKELIHOODS_STRICT = new Set(["VERY_LIKELY"]);

const FOOD_KEYWORDS = [
  "food", "dish", "cuisine", "recipe", "ingredient", "meal", "cooking",
  "tableware", "dinnerware", "plate", "bowl",
  "dessert", "bakery", "pastry", "snack", "fast food", "junk food",
  "breakfast", "lunch", "brunch", "dinner", "appetizer", "salad",
  "soup", "stew", "sauce", "dip", "garnish",
  "drink", "beverage", "cocktail", "wine", "beer", "coffee", "tea", "juice",
  "meat", "beef", "pork", "chicken", "lamb", "fish", "seafood", "shellfish",
  "shrimp", "salmon", "tuna",
  "pasta", "noodle", "bread", "pizza", "sandwich", "burger", "hamburger",
  "burrito", "taco", "wrap",
  "sushi", "ramen", "paella", "tapas", "curry", "kebab", "barbecue", "tempura",
  "cake", "pie", "tart", "cookie", "biscuit", "chocolate", "ice cream",
  "pudding", "doughnut",
  "vegetable", "fruit", "rice", "egg", "cheese", "tomato", "potato",
];

interface SafeSearchResult {
  adult: string;
  violence: string;
  racy: string;
  medical: string;
  spoof: string;
}

function isImageProblematic(safeSearch: SafeSearchResult): {
  rejected: boolean;
  reasons: string[];
} {
  const reasons: string[] = [];
  if (FAIL_LIKELIHOODS.has(safeSearch.adult)) reasons.push("adult");
  if (FAIL_LIKELIHOODS_STRICT.has(safeSearch.violence)) reasons.push("violence");
  if (FAIL_LIKELIHOODS_STRICT.has(safeSearch.racy)) reasons.push("racy");
  return { rejected: reasons.length > 0, reasons };
}

function looksLikeFood(
  labels: protos.google.cloud.vision.v1.IEntityAnnotation[] | null | undefined,
  minScore: number = 0.5
): { isFood: boolean; matched: string[] } {
  if (!labels || labels.length === 0) return { isFood: false, matched: [] };
  const matched: string[] = [];
  for (const label of labels) {
    const description = (label.description ?? "").toLowerCase();
    const score = label.score ?? 0;
    if (score < minScore) continue;
    for (const keyword of FOOD_KEYWORDS) {
      if (description.includes(keyword)) {
        matched.push(`${label.description}(${score.toFixed(2)})`);
        break;
      }
    }
  }
  return { isFood: matched.length > 0, matched };
}

// ── Helpers ────────────────────────────────────────────────────────────────

function currentWeekKey(): string {
  // ISO 8601 week number — matches Calendar.WEEK_OF_YEAR with ISO locale
  const d = new Date();
  d.setHours(0, 0, 0, 0);
  d.setDate(d.getDate() + 3 - ((d.getDay() + 6) % 7)); // Thursday of current week
  const year = d.getFullYear();
  const jan4 = new Date(year, 0, 4);
  const week = 1 + Math.round(
    ((d.getTime() - jan4.getTime()) / 86400000 - 3 + ((jan4.getDay() + 6) % 7)) / 7
  );
  return `${year}-W${String(week).padStart(2, "0")}`;
}

/**
 * Clave ISO de la semana ANTERIOR, que es la que se cierra cada lunes.
 *
 * Se calcula restando 7 días y reutilizando la misma fórmula, en vez de restar 1 al
 * número de semana: en la primera semana del año eso daría "2026-W00", que no existe.
 */
function previousWeekKey(): string {
  const hace7 = new Date(Date.now() - 7 * 86400000);
  const d = new Date(hace7);
  d.setHours(0, 0, 0, 0);
  d.setDate(d.getDate() + 3 - ((d.getDay() + 6) % 7));
  const year = d.getFullYear();
  const jan4 = new Date(year, 0, 4);
  const week = 1 + Math.round(
    ((d.getTime() - jan4.getTime()) / 86400000 - 3 + ((jan4.getDay() + 6) % 7)) / 7
  );
  return `${year}-W${String(week).padStart(2, "0")}`;
}

function normalizeCity(city: string): string {
  return city.trim().toLowerCase();
}

/**
 * Ámbito de la liga semanal.
 *
 * Nació siendo por ciudad, y con el volumen actual eso la rompe: los usuarios están
 * repartidos entre Madrid, Toledo, Alcázar y Casarrubios, así que cada "liga" tiene una o dos
 * personas — compites contigo mismo. Y quien no ha puesto ciudad en su perfil **no participa
 * en absoluto** y además pierde su XP de liga en silencio (le pasa a una tester real).
 *
 * Mientras no haya masa suficiente por ciudad, una sola liga para todos. Para volver a la
 * liga local basta con cambiar esto a "city" y redesplegar: el cliente pregunta el id al
 * servidor (getLeagueId), así que no hace falta versión nueva de la app.
 */
const LEAGUE_SCOPE: "global" | "city" = "global";

/**
 * A partir de cuántas valoraciones al día una más deja de dar XP.
 *
 * Valorar exige declarar que has probado el plato, pero eso es solo una declaración: nada
 * impide pulsar "sí" en todo. Con 27 platos y 15 XP cada uno, cualquiera podía sentarse diez
 * minutos, votarlos todos y encabezar la liga sin comer nada.
 *
 * El tope es al **XP, no al voto**: la valoración se guarda y cuenta para la nota del plato
 * (valorar mucho puede ser legítimo), pero deja de dar premio. Así mentir no renta, sin
 * prohibirle opinar a nadie. Va en el servidor a propósito: un tope en el cliente se salta.
 *
 * 10 es de sobra para un día honesto — nadie come en diez sitios distintos — y permite
 * valorar entrante, principal y postre de dos comidas sin acercarse.
 */
const MAX_DAILY_XP_RATINGS = 10;

/**
 * Cuántas valoraciones lleva hoy el usuario (incluida la que acaba de crear).
 *
 * ⚠️ **Fail-open a propósito**: necesita el índice `ratings` por `userId + createdAt`, y si no
 * estuviera desplegado esta consulta lanza FAILED_PRECONDITION. Sin este try/catch, esa
 * excepción tumbaría `onRatingCreated` entera y **ningún voto actualizaría la nota del plato**
 * — muchísimo peor que el farmeo que este tope intenta frenar. Mismo criterio que el tope
 * diario de platos en AddPlateViewModel.
 */
async function ratingsTodayCount(userId: string): Promise<number> {
  try {
    const startOfDay = new Date();
    startOfDay.setHours(0, 0, 0, 0);
    const snap = await db
      .collection("ratings")
      .where("userId", "==", userId)
      .where("createdAt", ">=", startOfDay.getTime())
      .limit(MAX_DAILY_XP_RATINGS + 1)
      .get();
    return snap.size;
  } catch (err) {
    logger.warn(`ratingsTodayCount falló (¿falta el índice userId+createdAt?), no se aplica el tope:`, err);
    return 0;
  }
}

/** Prefijo del doc de liga, o null si este usuario no puede participar. */
function leagueScopeKey(city: string): string | null {
  if (LEAGUE_SCOPE === "global") return "global";
  return city || null;
}

/**
 * Adds xpDelta to the caller's weekly league entry (creating it if needed).
 * Looks up the user's city fresh each time so league placement always
 * reflects the current profile city. No-op if the user has no city set.
 *
 * If sourceRatingRef is given, the city/weekKey actually used are stamped onto that
 * rating doc as leagueCity/leagueWeekKey/leagueXpAmount. This lets a future clawback
 * (e.g. if the plate this rating belongs to is later rejected by moderation) reverse
 * the exact league entry/amount, even if the user's city changes meanwhile or the
 * clawback happens to fall on a different ISO week.
 *
 * Ese sello es además la marca de idempotencia: se escribe en una transacción ANTES
 * del incremento y, si ya estaba, no se concede nada. Ver el comentario de dentro —
 * hasta el 2026-11-18 se escribía después y en best-effort, y un reintento del
 * trigger pagaba el XP de liga dos veces.
 */
async function addLeagueXP(
  userId: string,
  userName: string,
  userPhotoUrl: string,
  xpDelta: number,
  sourceRatingRef?: admin.firestore.DocumentReference
): Promise<void> {
  try {
    const userSnap = await db.collection("users").doc(userId).get();
    const city = normalizeCity((userSnap.get("city") as string) || "");
    const scope = leagueScopeKey(city);
    if (!scope) return;

    const wk = currentWeekKey();
    const leagueEntryRef = db
      .collection("leagues")
      .doc(`${scope}_${wk}`)
      .collection("entries")
      .doc(userId);

    // El sello va ANTES del incremento, y es lo que hace esto idempotente.
    //
    // Los triggers de Firestore son at-least-once: el mismo onRatingCreated puede
    // ejecutarse dos veces por la misma valoración (reintento tras un fallo, un
    // redespliegue a medias...). Hasta el 2026-11-18 el incremento era un
    // FieldValue.increment() sin ninguna guarda y corría ADEMÁS antes de la
    // comprobación de `processed` que protege al resto de la función, así que un
    // reintento pagaba el XP de liga dos veces. En una clasificación semanal eso no
    // es un redondeo: es la diferencia entre ganar y no ganar.
    //
    // La reclamación es una transacción sobre el propio rating: si ya lleva
    // `leagueXpAmount`, este XP ya se concedió y no se vuelve a conceder. Funciona
    // porque cada valoración recibe XP de liga por un solo camino — la del autor
    // desde approveplate, las demás desde onRatingCreated, que descarta la del autor
    // con `raterId === ownerId` antes de llegar aquí. Si eso dejara de ser cierto,
    // esta guarda se tragaría la segunda concesión y haría falta una clave por motivo.
    if (sourceRatingRef) {
      const reclamado = await db.runTransaction(async (tx) => {
        const ratingSnap = await tx.get(sourceRatingRef);
        // Sin rating no hay nada que sellar ni clawback posible para él. Antes aquí se
        // concedía el XP igual; ahora no. Es deliberado: un XP que nadie puede revertir
        // es peor que un XP que no se da, y el rating solo desaparece si lo borró
        // deleteRejectedPlate o deleteUserAccount, que es justo cuando no se merece.
        if (!ratingSnap.exists) return false;
        if (ratingSnap.get("leagueXpAmount") !== undefined) return false;
        tx.update(sourceRatingRef, {
          // Se estampa el PREFIJO de la liga donde realmente se escribió, no la ciudad del
          // perfil: con LEAGUE_SCOPE="global" son cosas distintas, y los clawbacks
          // (deleteRejectedPlate, revertAuthorXP) reconstruyen el id con este valor. Los
          // ratings antiguos llevan aquí la ciudad, que entonces era el prefijo — así que
          // siguen revirtiéndose bien sin tocar nada.
          leagueCity: scope,
          leagueWeekKey: wk,
          leagueXpAmount: xpDelta,
        });
        return true;
      });
      if (!reclamado) {
        logger.info(`addLeagueXP: ${userId} ya tenía sellado el XP de liga de esta valoración (o ya no existe), no se repite`);
        return;
      }
    }

    try {
      await leagueEntryRef.set(
        {
          userId,
          userName,
          userPhotoUrl,
          city,
          weekKey: wk,
          xp: admin.firestore.FieldValue.increment(xpDelta),
          updatedAt: Date.now(),
        },
        { merge: true }
      );
    } catch (err) {
      // El sello ya está puesto y el XP no ha llegado a darse. Si se queda así, un
      // clawback posterior restaría un XP que nunca se concedió, que es peor que el
      // problema original. Se borra el sello para que el reintento del trigger pueda
      // volver a reclamarlo limpiamente.
      if (sourceRatingRef) {
        try {
          await sourceRatingRef.update({
            leagueCity: admin.firestore.FieldValue.delete(),
            leagueWeekKey: admin.firestore.FieldValue.delete(),
            leagueXpAmount: admin.firestore.FieldValue.delete(),
          });
        } catch (err2) {
          logger.error(`addLeagueXP: falló el incremento y además no se pudo quitar el sello de ${userId} — puede quedar un clawback de más:`, err2);
        }
      }
      throw err;
    }
  } catch (err) {
    logger.warn(`addLeagueXP failed for ${userId}:`, err);
  }
}

// Umbrales deben coincidir con RewardManager.LEVELS (app/src/main/java/com/app/foodranker/utils/RewardManager.kt).
// El cliente recalcula el nivel a partir de xp para mostrarlo (no lee este campo), pero si los
// umbrales divergen, el campo `level` guardado aquí dejaría de ser coherente con lo que ve el usuario.
/**
 * Nombres de nivel y de logro, solo para redactar el aviso.
 *
 * Están duplicados en RewardManager.kt, igual que ya lo están los umbrales de XP. Si se
 * cambia un nombre aquí hay que cambiarlo allí: el servidor escribe el texto del push y la
 * app escribe el de su propia lista, así que si divergen, el mismo logro se llamaría de dos
 * formas según dónde lo leas.
 */
const NOMBRE_NIVEL: Record<number, string> = {
  1: "🥄 Novato Foodie",
  2: "🍴 Explorador",
  3: "👨‍🍳 Crítico Gastronómico",
  4: "🌟 Gourmand",
  5: "🏆 Top Chef",
  6: "💎 Leyenda Foodie",
};

const NOMBRE_LOGRO: Record<string, string> = {
  first_plate: "📸 Primera foto",
  globetrotter: "🌍 Globetrotter",
  popular: "❤️ Popular",
  critic: "⭐ Crítico",
  top10: "🏆 Top 10",
  league_winner: "🥇 Campeón semanal",
};

function getLevel(xp: number): number {
  if (xp >= 10000) return 6;
  if (xp >= 4000) return 5;
  if (xp >= 1500) return 4;
  if (xp >= 600) return 3;
  if (xp >= 200) return 2;
  return 1;
}

// `export` solo para poder probarla: no es una Cloud Function y el CLI la ignora,
// porque solo despliega los exports con `__endpoint`.
export async function awardXP(userId: string, amount: number): Promise<void> {
  if (!userId || userId.startsWith("seed")) return;
  const ref = db.collection("users").doc(userId);
  try {
    const { existia, subioA } = await db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      // Sin documento no hay a quien sumarle nada. Se devuelve el dato en vez de
      // releerlo despues: la transaccion ya ha mirado, y este camino corre en cada voto.
      if (!snap.exists) return { existia: false, subioA: null as number | null };
      const current = (snap.get("xp") as number) || 0;
      // amount puede ser negativo (revertAuthorXP al borrar un plato). El suelo en 0
      // evita que un usuario acabe con XP negativo si el historial no cuadra.
      const updated = Math.max(0, current + amount);
      const antes = getLevel(current);
      const despues = getLevel(updated);
      tx.update(ref, { xp: updated, level: despues });
      // Solo interesa SUBIR: amount puede ser negativo y bajar de nivel no se anuncia.
      return { existia: true, subioA: despues > antes ? despues : null };
    });
    // Este log estaba FUERA de la transaccion y se escribia siempre, tambien cuando no
    // se habia concedido nada por no existir el usuario: decia "XP +15" justo cuando lo
    // contrario era cierto. Un log que miente sobre lo unico que mirarias para
    // diagnosticar una perdida de XP es peor que no tener log.
    // El signo se escribe a mano porque `amount` es negativo en revertAuthorXP y
    // "+-500" no se lee: el mismo tipo de log confuso que esta funcion ya tuvo.
    const cuanto = (amount >= 0 ? "+" : "") + amount;
    if (!existia) {
      logger.warn(`XP ${cuanto} NO concedido: users/${userId} no existe`);
    } else {
      logger.debug(`XP ${cuanto} → ${userId}`);
    }

    if (subioA) {
      // Id determinista por nivel: si el XP baja y vuelve a subir, se reescribe el mismo
      // aviso en vez de acumular otro, y al no ser un documento nuevo tampoco repite push.
      try {
        const ref2 = db.collection("notifications").doc(userId).collection("items").doc(`level_${subioA}`);
        await ref2.set({
          id: `level_${subioA}`,
          type: "level_up",
          fromUserId: "",
          fromUserName: "FoodRanker",
          plateId: "",
          plateName: NOMBRE_NIVEL[subioA] ?? `Nivel ${subioA}`,
          level: subioA,
          isRead: false,
          createdAt: Date.now(),
        });
      } catch (err) {
        logger.warn(`no se pudo avisar de la subida a nivel ${subioA} a ${userId}:`, err);
      }
    }
  } catch (err) {
    logger.warn(`awardXP failed for ${userId}:`, err);
  }
}

async function checkAndAwardBadges(userId: string): Promise<void> {
  if (!userId || userId.startsWith("seed")) return;
  try {
    const userRef = db.collection("users").doc(userId);
    const userDoc = await userRef.get();
    if (!userDoc.exists) return;

    const current: string[] = (userDoc.get("badges") as string[]) || [];
    const earned = new Set(current);

    // All badge checks run in parallel — none depend on each other
    const [firstPlateSnap, platesSnap, ratingsSnap, top10Snap] = await Promise.all([
      earned.has("first_plate") ? null :
        db.collection("plates").where("addedByUserId", "==", userId).limit(1).get(),
      (earned.has("globetrotter") && earned.has("popular")) ? null :
        db.collection("plates").where("addedByUserId", "==", userId).limit(200).get(),
      earned.has("critic") ? null :
        db.collection("ratings").where("userId", "==", userId).limit(10).get(),
      earned.has("top10") ? null :
        db.collection("plates").orderBy("averageScore", "desc").limit(10).get(),
    ]);

    if (firstPlateSnap && firstPlateSnap.size >= 1) earned.add("first_plate");

    if (platesSnap) {
      if (!earned.has("globetrotter")) {
        // Se cuenta por código ISO, no por el nombre: el nombre del país viene en el idioma
        // en que se dio de alta el local, así que "España" y "Spain" habrían contado como
        // dos países distintos en cuanto entrara el primer local extranjero. El respaldo al
        // nombre es para documentos antiguos, aunque ya se rellenaron todos.
        const countries = new Set(
          platesSnap.docs
            .map((d) => ((d.get("countryCode") as string) || (d.get("country") as string) || "").toUpperCase())
            .filter(Boolean)
        );
        if (countries.size >= 3) earned.add("globetrotter");
      }
      if (!earned.has("popular")) {
        const totalLikes = platesSnap.docs.reduce((s, d) => s + ((d.get("likes") as number) || 0), 0);
        if (totalLikes >= 50) earned.add("popular");
      }
    }

    if (ratingsSnap && ratingsSnap.size >= 10) earned.add("critic");

    if (top10Snap && top10Snap.docs.some((d) => d.get("addedByUserId") === userId)) earned.add("top10");

    const newBadges = [...earned].filter((b) => !current.includes(b));
    if (newBadges.length > 0) {
      await userRef.update({ badges: admin.firestore.FieldValue.arrayUnion(...newBadges) });
      logger.info(`New badges for ${userId}: ${newBadges.join(", ")}`);

      // Un logro que se concede en silencio es como no concederlo. El id del aviso es el
      // del propio logro, así que aunque esta comprobación se repita no duplica nada.
      for (const badgeId of newBadges) {
        try {
          const ref = db.collection("notifications").doc(userId).collection("items").doc(`badge_${badgeId}`);
          await ref.set({
            id: `badge_${badgeId}`,
            type: "badge",
            fromUserId: "",
            fromUserName: "FoodRanker",
            plateId: "",
            plateName: NOMBRE_LOGRO[badgeId] ?? badgeId,
            badgeId,
            isRead: false,
            createdAt: Date.now(),
          });
        } catch (err) {
          logger.warn(`no se pudo avisar del logro ${badgeId} a ${userId}:`, err);
        }
      }
    }
  } catch (err) {
    logger.warn(`checkAndAwardBadges failed for ${userId}:`, err);
  }
}

// ── moderatePlateImage ─────────────────────────────────────────────────────

/**
 * Fires on new plate creation.
 * - Runs Vision SafeSearch + Label Detection.
 * - On rejection: deletes plate + initial rating, notifies author.
 * - On approval: sets status="approved", updates averageScore from the
 *   author's initial rating, awards XP, checks badges.
 */
export const moderatePlateImage = onDocumentCreated(
  "plates/{plateId}",
  async (event) => {
    const snap = event.data;
    if (!snap) {
      logger.warn("No snapshot in event");
      return;
    }

    const plate = snap.data();
    const plateId = event.params.plateId;
    const imageUrl: string | undefined = plate.imageUrl;
    const authorId: string | undefined = plate.addedByUserId;
    const plateName: string = plate.name ?? "tu plato";

    if (!imageUrl) {
      logger.warn(`Plate ${plateId} has no imageUrl, rejecting`);
      await deleteRejectedPlate(snap.ref, authorId, plateId, plateName, ["no_image"]);
      return;
    }

    try {
      const [result] = await getVisionClient().annotateImage({
        image: { source: { imageUri: imageUrl } },
        features: [
          { type: "SAFE_SEARCH_DETECTION" },
          { type: "LABEL_DETECTION", maxResults: 15 },
        ],
      });

      const safeSearch = result.safeSearchAnnotation as SafeSearchResult | null;
      const labels = result.labelAnnotations;

      if (safeSearch) {
        const inappropriate = isImageProblematic(safeSearch);
        if (inappropriate.rejected) {
          logger.info(`Plate ${plateId} rejected (inappropriate): ${inappropriate.reasons.join(", ")}`);
          await deleteRejectedPlate(snap.ref, authorId, plateId, plateName, inappropriate.reasons);
          return;
        }
      }

      const { isFood, matched } = looksLikeFood(labels);
      if (!isFood) {
        const topLabels = (labels ?? [])
          .slice(0, 5)
          .map((l) => `${l.description}(${(l.score ?? 0).toFixed(2)})`)
          .join(", ");
        logger.info(`Plate ${plateId} rejected (not food). Top labels: ${topLabels}`);
        await deleteRejectedPlate(snap.ref, authorId, plateId, plateName, ["not_food"]);
        return;
      }

      logger.info(`Plate ${plateId} approved. Match: ${matched.join(", ")}`);
      await approveplate(snap.ref, plateId, authorId, plateName);
    } catch (err) {
      // Fail-closed: si Vision falla (URL inválida, recurso no-imagen, timeout...),
      // NO aprobar sin moderar — imageUrl es enteramente controlado por el cliente,
      // así que un fallo de Vision sería una vía trivial para publicar contenido sin
      // pasar SafeSearch/food-check. Se rechaza igual que "not_food"/"no_image"; el
      // autor puede volver a subir la foto si fue un fallo transitorio de red.
      logger.error(`Error moderating ${plateId}, rejecting (fail-closed):`, err);
      await deleteRejectedPlate(snap.ref, authorId, plateId, plateName, ["api_error"]);
    }
  }
);

/**
 * validateFoodImage — callable
 *
 * Pre-filtro de UX para AddPlate: valida la foto elegida ANTES de subirla, para
 * dar feedback inmediato al usuario. Existe para que la API key de Vision no
 * tenga que viajar en el APK (antes el cliente llamaba a Vision directamente con
 * una key en BuildConfig, extraíble descompilando el bundle y facturable a este
 * proyecto). Aquí las credenciales son las del service account.
 *
 * NO es la autoridad de moderación: eso es `moderatePlateImage`, que corre al
 * crear el plato y es fail-closed. Por eso esta función es deliberadamente
 * fail-open — un fallo de Vision aquí no debe impedir al usuario continuar, ya
 * que el plato pasará igualmente por la moderación real al publicarse.
 *
 * Reutiliza isImageProblematic/looksLikeFood, los mismos que usa
 * moderatePlateImage, para que los umbrales no puedan divergir.
 */
export const validateFoodImage = onCall(
  { region: "europe-west1" },
  async (request) => {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Must be authenticated");

    const imageBase64 = request.data?.imageBase64;
    if (typeof imageBase64 !== "string" || imageBase64.length === 0) {
      throw new HttpsError("invalid-argument", "imageBase64 is required");
    }
    // El cliente reescala a 800px/JPEG 80 antes de codificar, así que ~7MB de
    // base64 es holgado; por encima de eso no es una foto de plato razonable.
    if (imageBase64.length > 7_000_000) {
      throw new HttpsError("invalid-argument", "Image too large");
    }

    try {
      const [result] = await getVisionClient().annotateImage({
        image: { content: imageBase64 },
        features: [
          { type: "SAFE_SEARCH_DETECTION" },
          { type: "LABEL_DETECTION", maxResults: 15 },
        ],
      });

      const safeSearch = result.safeSearchAnnotation as SafeSearchResult | null;
      if (safeSearch) {
        const inappropriate = isImageProblematic(safeSearch);
        if (inappropriate.rejected) {
          return { ok: false, reason: "inappropriate" };
        }
      }

      const { isFood } = looksLikeFood(result.labelAnnotations);
      if (!isFood) return { ok: false, reason: "not_food" };

      return { ok: true };
    } catch (err) {
      // Fail-open a propósito (ver doc arriba): moderatePlateImage modera de verdad.
      logger.warn(`validateFoodImage: Vision falló para ${uid}, se permite continuar:`, err);
      return { ok: true, reason: "check_skipped" };
    }
  }
);

async function approveplate(
  plateRef: admin.firestore.DocumentReference,
  plateId: string,
  authorId: string | undefined,
  plateName: string
): Promise<void> {
  if (!authorId) {
    await plateRef.update({ status: "approved" });
    return;
  }

  const initialRatingRef = db.collection("ratings").doc(`${plateId}_${authorId}`);

  // Update plate status + apply initial rating score atomically.
  // Returns the rating author info only when this invocation actually set
  // processed=true, so XP/league are awarded exactly once even on retries.
  let awarded: { userName: string; userPhotoUrl: string } | null = null;
  try {
    awarded = await db.runTransaction(async (tx) => {
      const ratingSnap = await tx.get(initialRatingRef);

      if (!ratingSnap.exists || ratingSnap.get("processed") === true) {
        // Idempotent: mark approved if not already set, but skip XP.
        const plateSnap = await tx.get(plateRef);
        if (plateSnap.get("status") !== "approved") {
          tx.update(plateRef, { status: "approved" });
        }
        return null;
      }

      const ratingAvg = ratingAverage(ratingSnap.data()!);
      const price = ratingSnap.get("pricePaidCents");
      tx.update(plateRef, {
        status: "approved",
        averageScore: ratingAvg,
        totalRatings: 1,
        wouldOrderAgainCount: ratingSnap.get("wouldOrderAgain") === true ? 1 : 0,
        wouldOrderAgainResponses: typeof ratingSnap.get("wouldOrderAgain") === "boolean" ? 1 : 0,
        rankingScore: rankingScoreFor(ratingAvg, 1),
        ...(typeof price === "number" && price > 0
          ? { priceMedianCents: price, priceReportCount: 1, priceUpdatedAt: Date.now() }
          : {}),
      });
      // Igual que en onRatingCreated: la nota del rating se reescribe con la fórmula del
      // servidor para que no discrepe de la que aporta al plato.
      // Mismo sello que en onRatingCreated: el plato queda sembrado con esta
      // valoración, así que se anota qué se incorporó para que las ediciones futuras
      // reconcilien contra un valor conocido y no contra el `before` del evento.
      tx.update(initialRatingRef, {
        processed: true,
        averageScore: ratingAvg,
        appliedAvg: ratingAvg,
        appliedWouldOrderAgain:
          typeof ratingSnap.get("wouldOrderAgain") === "boolean"
            ? (ratingSnap.get("wouldOrderAgain") as boolean)
            : null,
      });
      return {
        userName: (ratingSnap.get("userName") as string) ?? "Usuario",
        userPhotoUrl: (ratingSnap.get("userPhotoUrl") as string) ?? "",
      };
    });
  } catch (err) {
    logger.error(`Error approving plate ${plateId}:`, err);
    return;
  }

  // Award XP + league points only when this invocation performed the
  // first-time approval. This is also the user's only rating activity for
  // their own plate, so it must count towards the weekly league — otherwise
  // a user who only ever rates their own plates never appears in the league.
  if (awarded) {
    const xpEarned = XP_PLATE_WITH_PHOTO + XP_GIVE_RATING;
    // El ref del rating propio del autor se pasa a addLeagueXP para que estampe en él
    // leagueCity/leagueWeekKey/leagueXpAmount. Sin ese sello, el XP de liga de la
    // publicación es irreversible: addLeagueXP usa currentWeekKey(), así que
    // onPlateDeleted no tendría forma de saber de qué semana descontar.
    const authorRatingRef = db.collection("ratings").doc(`${plateId}_${authorId}`);
    // Las 3 operaciones tocan documentos independientes (users/{authorId}.xp,
    // users/{authorId}.badges, leagues/{id}/entries/{authorId}) y cada una ya
    // tiene su propio try/catch interno — no hay dependencia de orden entre ellas.
    await Promise.all([
      awardXP(authorId, xpEarned),
      checkAndAwardBadges(authorId),
      addLeagueXP(authorId, awarded.userName, awarded.userPhotoUrl, xpEarned, authorRatingRef),
    ]);

    // Avisar al autor de que su plato salió. Hasta ahora solo se le avisaba del
    // rechazo, así que publicar y que todo fuera bien era indistinguible de que se
    // hubiera perdido. Va dentro de `awarded` porque ese es el flag de "primera
    // aprobación real": en un reintento vale null y no se vuelve a notificar.
    try {
      const notifRef = db.collection("notifications").doc(authorId).collection("items").doc();
      await notifRef.set({
        id: notifRef.id,
        type: "moderation_approved",
        fromUserId: "",
        fromUserName: "FoodRanker",
        plateId,
        plateName,
        isRead: false,
        createdAt: Date.now(),
      });
    } catch (err) {
      logger.warn(`Plate ${plateId}: error sending approval notification:`, err);
    }

    await avisarASeguidores(authorId, plateId, plateName);
  }
}

/**
 * Avisa a quienes siguen al autor de que ha publicado algo.
 *
 * Va AGRUPADO por autor y día, no un aviso por plato: una sola persona lleva publicados 31
 * platos, y quien la siguiera se habría comido 31 avisos seguidos.
 *
 * El id del documento es `newplate_<autor>_<día>`, así que el primer plato del día lo CREA
 * —y eso dispara el push— y los siguientes solo incrementan el contador, que es una
 * actualización y no vuelve a sonar. Resultado: como mucho un aviso por persona seguida y
 * día, y la campana enseña "ha publicado 3 platos" cuando se mira.
 */
// `export` solo para poder probarla: no es una Cloud Function y el CLI la ignora, porque
// solo despliega los exports que traen `__endpoint`. Comprobado, no supuesto.
export async function avisarASeguidores(authorId: string, plateId: string, plateName: string) {
  try {
    const autor = await db.collection("users").doc(authorId).get();
    const nombre = (autor.get("name") as string) || "Alguien";
    const dia = new Date().toISOString().slice(0, 10);

    // Tope defensivo: hoy no hay nadie con tantos seguidores, pero esto escribe un
    // documento por seguidor y no debe convertirse en una tormenta si algún día los hay.
    const seguidores = await db.collection("follows")
      .where("followingId", "==", authorId)
      .limit(500)
      .get();
    if (seguidores.empty) return;

    // Seguidores con bloqueo de por medio, fuera.
    //
    // Las reglas impiden CREAR un seguimiento nuevo cuando hay bloqueo, pero no deshacen
    // los que ya existían: si A seguía a B y luego se bloquean, el seguimiento sigue ahí.
    // Y este aviso lo escribe el Admin SDK, que no pasa por las reglas, así que B le
    // seguiría apareciendo a A en la campana cada vez que publicase. La app borra el
    // seguimiento al bloquear; esto es la segunda cerradura, para los seguimientos que
    // quedaran de antes y para cuando el borrado del cliente no llegue a completarse.
    const ids = [...new Set(seguidores.docs
      .map((f) => f.get("followerId") as string | undefined)
      .filter((id): id is string => !!id && id !== authorId))];
    if (ids.length === 0) return;

    // Una consulta para la lista del autor y un solo `getAll` para el sentido contrario,
    // en vez de dos lecturas por seguidor.
    const [bloqueadosPorAutor, listasDeLosSeguidores] = await Promise.all([
      db.collection("users").doc(authorId).collection("bloqueados").limit(500).get(),
      db.getAll(...ids.map((id) =>
        db.collection("users").doc(id).collection("bloqueados").doc(authorId))),
    ]);
    const bloqueaElAutor = new Set(bloqueadosPorAutor.docs.map((d) => d.id));
    const meBloquean = new Set(
      listasDeLosSeguidores.filter((d) => d.exists).map((d) => d.ref.parent.parent!.id));
    const destinatarios = ids.filter((id) => !bloqueaElAutor.has(id) && !meBloquean.has(id));
    if (destinatarios.length === 0) return;

    await Promise.all(destinatarios.map(async (followerId) => {
      const ref = db.collection("notifications").doc(followerId)
        .collection("items").doc(`newplate_${authorId}_${dia}`);
      await ref.set({
        id: `newplate_${authorId}_${dia}`,
        type: "new_plate",
        fromUserId: authorId,
        fromUserName: nombre,
        plateId,
        plateName,
        plateCount: admin.firestore.FieldValue.increment(1),
        isRead: false,
        createdAt: Date.now(),
      }, { merge: true });
    }));
    const omitidos = ids.length - destinatarios.length;
    logger.info(`Plato ${plateId}: avisados ${destinatarios.length} seguidores de ${authorId}` +
      (omitidos > 0 ? ` (${omitidos} omitidos por bloqueo)` : ""));
  } catch (err) {
    logger.warn(`Plato ${plateId}: no se pudo avisar a los seguidores:`, err);
  }
}

async function deleteRejectedPlate(
  plateRef: admin.firestore.DocumentReference,
  authorId: string | undefined,
  plateId: string,
  plateName: string,
  reasons: string[]
) {
  // Idempotent against retries of the whole moderatePlateImage invocation: if the
  // plate doc is already gone, this rejection (clawback included) was already
  // processed — nothing left to do.
  const stillExists = (await plateRef.get()).exists;
  if (!stillExists) return;

  // Claw back league XP from anyone who voted on this plate while it was still
  // pending (see addLeagueXP/onRatingCreated) — the plate turned out to be
  // invalid, so those votes shouldn't have counted. Read+decrement BEFORE
  // deleting anything below, so this can't race with onPlateDeleted's async
  // cascade delete of the very rating docs read here.
  try {
    const ratingsSnap = await db.collection("ratings").where("plateId", "==", plateId).get();
    const clawbackBatch = db.batch();
    let hasClawback = false;
    for (const doc of ratingsSnap.docs) {
      const r = doc.data();
      if (r.userId === authorId) continue;
      const leagueCity = r.leagueCity as string | undefined;
      const leagueWeekKey = r.leagueWeekKey as string | undefined;
      const leagueXpAmount = r.leagueXpAmount as number | undefined;
      if (!leagueCity || !leagueWeekKey || !leagueXpAmount) continue;
      const leagueEntryRef = db
        .collection("leagues")
        .doc(`${leagueCity}_${leagueWeekKey}`)
        .collection("entries")
        .doc(r.userId as string);
      clawbackBatch.set(
        leagueEntryRef,
        { xp: admin.firestore.FieldValue.increment(-leagueXpAmount), updatedAt: Date.now() },
        { merge: true }
      );
      hasClawback = true;
    }
    if (hasClawback) await clawbackBatch.commit();
  } catch (err) {
    logger.warn(`League XP clawback failed for rejected plate ${plateId}:`, err);
  }

  if (authorId) {
    const initialRatingRef = db.collection("ratings").doc(`${plateId}_${authorId}`);
    const batch = db.batch();
    batch.delete(initialRatingRef);
    batch.delete(plateRef);
    await batch.commit();

    const notifRef = db
      .collection("notifications")
      .doc(authorId)
      .collection("items")
      .doc();
    await notifRef.set({
      id: notifRef.id,
      type: "moderation_rejected",
      plateId,
      plateName,
      reasons,
      isRead: false,
      createdAt: Date.now(),
    });
  } else {
    await plateRef.delete();
  }
}

// ── onRatingCreated ────────────────────────────────────────────────────────

/**
 * Fires on every new rating.
 * - Skips the author's own initial rating (handled by moderatePlateImage).
 * - Idempotent: checks + sets rating.processed inside a transaction.
 * - Updates plate averageScore + totalRatings.
 * - Awards XP to rater and plate owner.
 * - Sends "rating" notification to plate owner.
 * - Checks badges for rater.
 */
export const onRatingCreated = onDocumentCreated(
  "ratings/{ratingId}",
  async (event) => {
    const snap = event.data;
    if (!snap) return;

    const rating = snap.data();
    const ratingId = event.params.ratingId;

    if (rating.processed === true) return;

    const plateId: string = rating.plateId;
    const raterId: string = rating.userId;
    // Recompute average server-side — never trust client-supplied averageScore
    const avgScore: number = ratingAverage(rating);

    if (!plateId || !raterId) {
      logger.warn(`Rating ${ratingId}: missing plateId or userId`);
      return;
    }

    const plateRef = db.collection("plates").doc(plateId);
    const plateSnap = await plateRef.get();
    if (!plateSnap.exists) {
      logger.warn(`Rating ${ratingId}: plate ${plateId} not found`);
      return;
    }
    const plateData = plateSnap.data()!;
    const ownerId: string = plateData.addedByUserId ?? "";

    // Author's own initial rating is processed by moderatePlateImage
    if (raterId === ownerId) {
      logger.info(`Rating ${ratingId}: author's own rating, skipping`);
      return;
    }

    // Tope antifarmeo: pasadas MAX_DAILY_XP_RATINGS valoraciones en el día, esta sigue
    // contando para la nota del plato pero ya no da XP (ni global ni de liga). Solo afecta a
    // quien vota — el autor cobra su XP igual, que él no tiene culpa de nada.
    const votedToday = await ratingsTodayCount(raterId);
    const beyondDailyXpLimit = votedToday > MAX_DAILY_XP_RATINGS;
    if (beyondDailyXpLimit) {
      logger.info(`Rating ${ratingId}: ${raterId} lleva ${votedToday} valoraciones hoy, sin XP`);
    }

    // League XP reflects voting activity regardless of moderation status —
    // otherwise votes cast while the plate is still pending are silently lost.
    // Pass snap.ref so the league city/weekKey actually used get stamped onto this
    // rating doc — needed for clawback if the plate is later rejected (see deleteRejectedPlate).
    if (!beyondDailyXpLimit) {
      await addLeagueXP(raterId, rating.userName ?? "Usuario", rating.userPhotoUrl ?? "", XP_GIVE_RATING, snap.ref);
    }

    // Plate score, rater/owner XP, notifications and badges only apply once approved
    if (plateData.status !== "approved") {
      logger.info(`Rating ${ratingId}: plate ${plateId} is not approved (status: ${plateData.status}), skipping`);
      return;
    }

    // Update plate score + mark processed (idempotent)
    let processed = false;
    // La nota que de verdad se ha incorporado al plato. Puede no ser la del evento de
    // alta: ver el comentario de dentro de la transacción. El aviso al autor tiene que
    // enseñar esta, no la del evento, o le llegaría un "te han puesto un 5" cuando el
    // voto que ha entrado es un 8.
    let avgIncorporado: number = avgScore;
    try {
      await db.runTransaction(async (tx) => {
        const ratingDoc = await tx.get(snap.ref);
        if (ratingDoc.get("processed") === true) return;

        // ⚠️ SE INCORPORA LA NOTA VIVA, NO LA DEL EVENTO DE ALTA.
        //
        // `rating` es la foto del documento en el momento del alta, y puede estar vieja:
        // alta y edición seguidas generan dos eventos y la entrega no respeta el orden.
        // Si la edición llega primero, `onRatingUpdated` se sale sin tocar nada —todavía
        // no hay nada que reconciliar, ver su comentario— y llega aquí el alta con la
        // nota ANTIGUA.
        //
        // Y esto no se arreglaba solo. Al escribir aquí el sello se dispara otro evento de
        // edición, pero ese evento muere en la primera guarda de `onRatingUpdated`, que
        // solo sigue adelante si cambió una nota, `wouldOrderAgain` o el precio — y este
        // sello no toca ninguno de los tres. Resultado: el plato se quedaba con la nota
        // vieja para siempre, y encima el propio rating acababa con un `averageScore` que
        // no cuadraba con sus notas.
        //
        // Leyendo `ratingDoc` —el documento vivo, dentro de la transacción— da igual en
        // qué orden lleguen los eventos: lo que se incorpora y lo que se sella es lo que
        // de verdad hay escrito. Es el mismo principio que ya aplica `onRatingUpdated`:
        // el evento solo dice "algo pasó", el valor bueno se lee del documento.
        const vivo = ratingDoc.data()!;
        const avgVivo = ratingAverage(vivo);
        const repiteVivo: boolean | null =
          typeof vivo.wouldOrderAgain === "boolean" ? (vivo.wouldOrderAgain as boolean) : null;

        const plateDoc = await tx.get(plateRef);
        const oldAvg = (plateDoc.get("averageScore") as number) || 0;
        const oldCount = (plateDoc.get("totalRatings") as number) || 0;
        const count = oldCount + 1;
        const avg = (oldAvg * oldCount + avgVivo) / count;
        const oldRepeats = (plateDoc.get("wouldOrderAgainCount") as number) || 0;
        const oldResponses = (plateDoc.get("wouldOrderAgainResponses") as number) || 0;

        tx.update(plateRef, {
          averageScore: avg,
          totalRatings: count,
          wouldOrderAgainCount: repiteVivo === true ? oldRepeats + 1 : oldRepeats,
          wouldOrderAgainResponses: repiteVivo !== null ? oldResponses + 1 : oldResponses,
          rankingScore: rankingScoreFor(avg, count),
        });
        // Se reescribe también la nota del propio rating: el cliente manda la suya, y un
        // cliente antiguo la calcula con la fórmula vieja. Sin esto, la lista de valoraciones
        // enseñaría un número distinto del que ese voto aporta al plato.
        // Y se sella lo que el plato acaba de incorporar de esta valoración:
        // `appliedAvg` es la referencia contra la que onRatingUpdated reconcilia cada
        // edición posterior. Sin sellar aquí, la primera edición tendría que fiarse del
        // `before` del evento, que es justo lo que no aguanta un desorden de entrega.
        tx.update(snap.ref, {
          processed: true,
          averageScore: avgVivo,
          appliedAvg: avgVivo,
          appliedWouldOrderAgain: repiteVivo,
        });
        avgIncorporado = avgVivo;
        processed = true;
      });
    } catch (err) {
      logger.error(`Rating ${ratingId}: error updating plate score:`, err);
      return;
    }

    if (!processed) {
      logger.info(`Rating ${ratingId}: already processed, skipping`);
      return;
    }

    // Solo si este voto aporta precio: si no, la mediana del plato no puede haber cambiado.
    if (typeof rating.pricePaidCents === "number") {
      await refreshPriceAggregate(plateId);
    }

    // Award XP — al votante solo si no ha pasado el tope diario (ver arriba)
    const xpTasks: Promise<void>[] = [];
    if (!beyondDailyXpLimit) xpTasks.push(awardXP(raterId, XP_GIVE_RATING));
    if (ownerId && ownerId !== raterId) {
      xpTasks.push(awardXP(ownerId, XP_RECEIVE_RATING));
    }
    await Promise.allSettled(xpTasks);

    // Notify plate owner
    if (ownerId && ownerId !== raterId) {
      try {
        const notifRef = db.collection("notifications").doc(ownerId).collection("items").doc();
        await notifRef.set({
          id: notifRef.id,
          type: "rating",
          fromUserId: raterId,
          fromUserName: rating.userName ?? "Alguien",
          plateId,
          plateName: plateData.name ?? "",
          score: avgIncorporado,
          isRead: false,
          createdAt: Date.now(),
        });
      } catch (err) {
        logger.warn(`Rating ${ratingId}: error sending notification:`, err);
      }
    }

    // Check badges for rater
    await checkAndAwardBadges(raterId);
  }
);

// ── onNotificationCreated ─────────────────────────────────────────────────


/**
 * Textos de los avisos, por idioma.
 *
 * Los push los redacta el servidor, así que aquí hace falta saber en qué idioma habla cada
 * persona: la app guarda `language` en su perfil al entrar. Sin ese campo se cae al
 * castellano, que es lo que tenían todos hasta ahora.
 *
 * Solo se traduce lo que ve el usuario. Los nombres de nivel y de logro NO se mandan desde
 * aquí: la app los resuelve con su propia lista al pintar la notificación, para que un mismo
 * logro no acabe con dos nombres distintos según dónde se lea.
 */
type Idioma = "es" | "en";

const TEXTOS: Record<Idioma, Record<string, string>> = {
  es: {
    like_t: "❤️ Nuevo me gusta",
    like_b: '{from} le ha dado like a "{plate}"',
    rating_t: "⭐ Nueva valoración",
    rating_b: '{from} ha valorado "{plate}" con {score}',
    rejected_t: "Plato no aprobado",
    rejected_b: '"{plate}" no cumple las normas de la comunidad.',
    approved_t: "✅ Tu plato ya está publicado",
    approved_b: '"{plate}" ya aparece en el ranking.',
    comment_t: "💬 Nuevo comentario",
    comment_b: '{from} en "{plate}": {text}',
    comment_b_plain: '{from} ha comentado "{plate}"',
    follow_t: "✨ Nuevo seguidor",
    follow_b: "{from} ha empezado a seguirte",
    newplate_t: "🍽️ Plato nuevo",
    newplate_b: '{from} ha publicado "{plate}"',
    level_t: "🎉 Has subido de nivel",
    level_b: "Ya eres {level}",
    badge_t: "🏅 Logro desbloqueado",
    badge_b: "Has conseguido {badge}",
    league_t: "{medal} Has quedado {pos}º en la liga",
    league_b_win: "Ganaste la liga semanal. Nueva semana, a defender el puesto.",
    league_b_other: "Terminaste {pos}º esta semana. La liga vuelve a empezar hoy.",
  },
  en: {
    like_t: "❤️ New like",
    like_b: '{from} liked "{plate}"',
    rating_t: "⭐ New rating",
    rating_b: '{from} rated "{plate}" {score}',
    rejected_t: "Dish not approved",
    rejected_b: '"{plate}" does not meet the community rules.',
    approved_t: "✅ Your dish is live",
    approved_b: '"{plate}" is now in the ranking.',
    comment_t: "💬 New comment",
    comment_b: '{from} on "{plate}": {text}',
    comment_b_plain: '{from} commented on "{plate}"',
    follow_t: "✨ New follower",
    follow_b: "{from} started following you",
    newplate_t: "🍽️ New dish",
    newplate_b: '{from} posted "{plate}"',
    level_t: "🎉 You levelled up",
    level_b: "You are now {level}",
    badge_t: "🏅 Achievement unlocked",
    badge_b: "You earned {badge}",
    league_t: "{medal} You finished {pos} in the league",
    league_b_win: "You won the weekly league. New week, time to defend it.",
    league_b_other: "You finished {pos} this week. The league starts again today.",
  },
};

/** Nombres de nivel y logro por idioma, solo para el texto del push. */
const NOMBRES_I18N: Record<Idioma, { niveles: Record<number, string>; logros: Record<string, string> }> = {
  es: { niveles: NOMBRE_NIVEL, logros: NOMBRE_LOGRO },
  en: {
    niveles: {
      1: "🥄 Rookie Foodie", 2: "🍴 Explorer", 3: "👨‍🍳 Food Critic",
      4: "🌟 Gourmand", 5: "🏆 Top Chef", 6: "💎 Foodie Legend",
    },
    logros: {
      first_plate: "📸 First photo", globetrotter: "🌍 Globetrotter",
      popular: "❤️ Popular", critic: "⭐ Critic", top10: "🏆 Top 10",
      league_winner: "🥇 Weekly champion",
    },
  },
};

/** Sustituye {marcas} por sus valores. */
function texto(idioma: Idioma, clave: string, vars: Record<string, string | number> = {}): string {
  let t = TEXTOS[idioma][clave] ?? TEXTOS.es[clave] ?? "";
  for (const [k, v] of Object.entries(vars)) t = t.split(`{${k}}`).join(String(v));
  return t;
}

/** Un móvil al que mandarle el aviso, y cómo olvidarlo si su token ya no vale. */
type DestinoDeAviso = { token: string; olvidar: () => Promise<void> };

/**
 * A qué móviles hay que mandarle el aviso.
 *
 * La fuente buena es `users/{uid}/dispositivos`, con **un documento por instalación**.
 * Antes solo existía el campo `fcmToken` del perfil, que traía dos problemas: al ser uno
 * solo, el segundo móvil **pisaba** el token del primero —quien usara dos teléfonos solo
 * recibía avisos en uno—, y vivía en el documento de perfil, que puede leer cualquier
 * cuenta con sesión. La subcolección es privada del dueño.
 *
 * ⚠️ **El campo viejo se queda como reserva, y NO se puede quitar todavía.** Un token
 * solo lo conoce el móvil: el servidor no puede rellenarlo. Si alguien se quedase en una
 * versión que no escribe la subcolección, quitar la reserva lo dejaría sin avisos y sin
 * manera de recuperarlos hasta actualizar. Se quita cuando no queden instalaciones sin
 * documento de dispositivo, y entonces también sale del `hasOnly` de `firestore.rules`.
 *
 * ⚠️ **Los tokens se deduplican.** Desde la v22 el cliente escribe el MISMO token en los
 * dos sitios, así que sin esto cada aviso llegaría **por duplicado** al mismo móvil.
 *
 * Cada destino sabe borrarse solo porque limpiar un token caducado no es igual según de
 * dónde venga: en la subcolección se borra su documento; en el perfil, el campo.
 */
async function destinosDeAviso(
  userId: string,
  userSnap: FirebaseFirestore.DocumentSnapshot
): Promise<DestinoDeAviso[]> {
  const userRef = db.collection("users").doc(userId);
  const destinos: DestinoDeAviso[] = [];
  const vistos = new Set<string>();

  const dispositivos = await userRef.collection("dispositivos").get();
  dispositivos.forEach((doc) => {
    const token = doc.get("token") as string | undefined;
    if (!token || vistos.has(token)) return;
    vistos.add(token);
    destinos.push({ token, olvidar: async () => { await doc.ref.delete(); } });
  });

  const legado = userSnap.get("fcmToken") as string | undefined;
  if (legado && !vistos.has(legado)) {
    vistos.add(legado);
    destinos.push({
      token: legado,
      olvidar: async () => {
        await userRef.update({ fcmToken: admin.firestore.FieldValue.delete() });
      },
    });
  }

  return destinos;
}

/**
 * Fires when a notification item is created in notifications/{userId}/items/{itemId}.
 * Sends a real FCM push to the recipient's device.
 * Cleans up stale tokens automatically.
 */
export const onNotificationCreated = onDocumentCreated(
  "notifications/{userId}/items/{itemId}",
  async (event) => {
    const userId = event.params.userId;
    const notif = event.data?.data();
    if (!notif) return;

    const userSnap = await db.collection("users").doc(userId).get();
    const destinos = await destinosDeAviso(userId, userSnap);
    if (destinos.length === 0) {
      logger.warn(`push: ${userId} no tiene ningún dispositivo, no se envía nada`);
      return;
    }

    const type: string = notif.type ?? "";
    const plateName: string = notif.plateName ?? "tu plato";
    const fromUserName: string = notif.fromUserName ?? "Alguien";

    // Idioma de quien RECIBE el aviso, no de quien lo provoca.
    const lang: Idioma = ((userSnap.get("language") as string) || "es").startsWith("en") ? "en" : "es";
    const t = (clave: string, vars?: Record<string, string | number>) => texto(lang, clave, vars);

    let title: string;
    let body: string;
    // Canal por defecto: interacciones (like, rating, comment, follow). Los que salen de
    // aqui lo dicen en su propio `case`.
    //
    // ⚠️ Este reparto tiene que coincidir con `NotificationHelper.canalDe` del cliente: el
    // mismo aviso lo pinta el servidor si la app esta cerrada y el cliente si esta abierta,
    // y si no coinciden acaba en un canal distinto segun por donde haya entrado.
    //
    // ⚠️ Y no desplegar esto antes de que la v22 este repartida: "foodranker_following" y
    // "foodranker_achievements" no existen en la v21 ni anteriores, y en esos moviles FCM
    // los manda a su canal inventado ("fcm_fallback_notification_channel"), con un nombre
    // generico. No se pierde ningun aviso, pero se ve peor que ahora.
    let channelId = "foodranker_social";

    switch (type) {
      case "like":
        title = t("like_t");
        body = t("like_b", { from: fromUserName, plate: plateName });
        break;
      case "rating": {
        const score: number = notif.score ?? 0;
        title = t("rating_t");
        body = t("rating_b", { from: fromUserName, plate: plateName, score: score.toFixed(1) });
        break;
      }
      case "moderation_rejected":
        title = t("rejected_t");
        body = t("rejected_b", { plate: plateName });
        channelId = "foodranker_moderation";
        break;
      case "moderation_approved":
        title = t("approved_t");
        body = t("approved_b", { plate: plateName });
        channelId = "foodranker_moderation";
        break;
      case "comment": {
        // El texto va en el cuerpo: una notificación de comentario sin el comentario
        // obliga a abrir la app solo para saber si merece la pena mirarlo.
        const comentario: string = (notif.commentText as string) ?? "";
        title = t("comment_t");
        body = comentario
          ? t("comment_b", { from: fromUserName, plate: plateName, text: comentario })
          : t("comment_b_plain", { from: fromUserName, plate: plateName });
        break;
      }
      case "follow":
        title = t("follow_t");
        body = t("follow_b", { from: fromUserName });
        break;
      case "new_plate":
        // Solo suena el primero del día de cada autor (los siguientes son updates, y
        // onDocumentCreated no salta), así que aquí el contador siempre vale 1.
        title = t("newplate_t");
        body = t("newplate_b", { from: fromUserName, plate: plateName });
        channelId = "foodranker_following";
        break;
      case "level_up": {
        const nivel: number = (notif.level as number) ?? 0;
        title = t("level_t");
        body = t("level_b", { level: NOMBRES_I18N[lang].niveles[nivel] ?? String(nivel) });
        channelId = "foodranker_achievements";
        break;
      }
      case "badge": {
        const id = (notif.badgeId as string) ?? "";
        title = t("badge_t");
        body = t("badge_b", { badge: NOMBRES_I18N[lang].logros[id] ?? id });
        channelId = "foodranker_achievements";
        break;
      }
      case "league_result": {
        const puesto: number = (notif.position as number) ?? 0;
        const medalla = puesto === 1 ? "🥇" : puesto === 2 ? "🥈" : "🥉";
        title = t("league_t", { medal: medalla, pos: puesto });
        body = puesto === 1 ? t("league_b_win") : t("league_b_other", { pos: puesto });
        channelId = "foodranker_achievements";
        break;
      }
      default:
        // Un tipo que esta versión no sabe anunciar: se registra, porque si no el
        // aviso aparece en la campana de la app y el push no llega nunca, sin rastro.
        logger.warn(`push: tipo "${type}" sin caso en el switch, no se envía push a ${userId}`);
        return;
    }

    try {
      const respuesta = await admin.messaging().sendEachForMulticast({
        tokens: destinos.map((d) => d.token),
        notification: { title, body },
        data: {
          // ⚠️ `plateId` SOLO si hay uno de verdad. Mandarlo vacío tumbaba la app.
          //
          // Con la app en segundo plano o cerrada el push no pasa por
          // FoodRankerMessagingService: lo pinta Play Services, y al tocar la tarjeta
          // lanza MainActivity con este `data` como extras del intent. Allí
          // `getStringExtra("plateId")` devolvía "" —que NO es null, así que el guard
          // de MainActivity no saltaba—, se navegaba a la ruta "plate/" y Navigation
          // lanzaba IllegalArgumentException: "Navigation destination that matches
          // request NavDeepLinkRequest... cannot be found".
          //
          // Afectaba a los cuatro tipos que no cuelgan de un plato: level_up, badge,
          // follow y league_result. Es decir: subir de nivel, ganar un logro, que te
          // sigan o terminar la liga y tocar el aviso = la app se cierra. Visto en
          // Crashlytics el 2026-11-16, presente desde la 1.2.
          //
          // Se arregla aquí ADEMÁS de en el cliente a propósito: así deja de pasar en
          // todas las versiones ya instaladas, sin esperar a que nadie actualice.
          // Omitir la clave es seguro para cualquier versión: todo el que la lee lo
          // hace tolerando null (`message.data["plateId"]`, `as? String`,
          // `getStringExtra`).
          ...(notif.plateId ? { plateId: notif.plateId as string } : {}),
          type,
          notifId: event.params.itemId,
        },
        android: {
          notification: { channelId, priority: "high" },
        },
        apns: {
          payload: { aps: { sound: "default", badge: 1 } },
        },
      });

      // Un token que ya no vale no es un fallo del aviso: es un móvil que desinstaló,
      // borró los datos o dejó rotar el token. Se olvida ahora o se reintentaría en
      // cada aviso de por vida. Ojo con ampliar esta lista de códigos: `invalid-argument`
      // también se da cuando el mensaje está mal formado, y ahí el token es inocente —
      // borrarlo dejaría sin avisos a un móvil que funciona por un error nuestro.
      await Promise.all(respuesta.responses.map(async (r, i) => {
        if (r.success) return;
        const codigo = (r.error as { code?: string } | undefined)?.code;
        if (codigo === "messaging/registration-token-not-registered" ||
            codigo === "messaging/invalid-registration-token") {
          await destinos[i].olvidar();
          logger.info(`push: token caducado olvidado de ${userId}`);
        } else {
          logger.warn(`push: falló un dispositivo de ${userId}:`, r.error);
        }
      }));

      logger.info(
        `push enviado: tipo=${type} a=${userId} canal=${channelId} ` +
        `dispositivos=${respuesta.successCount}/${destinos.length}`
      );
    } catch (err: any) {
      // Aquí ya no llegan los fallos de un token suelto —esos vienen dentro de
      // `responses`—, solo que la llamada entera no saliera.
      logger.warn(`FCM send failed for ${userId}:`, err);
    }
  }
);

// ── onRatingUpdated ───────────────────────────────────────────────────────

/**
 * Fires when a rating is updated (edit flow).
 *
 * Reconcilia los agregados del plato contra el estado VIVO de la valoración, no contra el
 * delta del evento: al plato se le aplica `avgVivo - appliedAvg`, donde `appliedAvg` es lo
 * que esta valoración ya tiene incorporado. Es idempotente y no depende del orden de
 * entrega, que Firestore no garantiza. El porqué, con el caso que tumba la alternativa
 * obvia, está en el comentario largo de dentro de la transacción.
 */
export const onRatingUpdated = onDocumentUpdated(
  "ratings/{ratingId}",
  async (event) => {
    const before = event.data?.before.data();
    const after  = event.data?.after.data();
    if (!before || !after) return;

    // Only process when something that feeds an aggregate actually changed
    const scoreFields = ["flavorScore", "presentationScore", "satisfactionScore", "valueScore"];
    const scoresChanged = scoreFields.some((f) => before[f] !== after[f]);
    const repeatChanged = before.wouldOrderAgain !== after.wouldOrderAgain;
    const priceChanged = before.pricePaidCents !== after.pricePaidCents;
    if (!scoresChanged && !repeatChanged && !priceChanged) return;

    const plateId: string = after.plateId;
    const plateRef = db.collection("plates").doc(plateId);

    try {
      await db.runTransaction(async (tx) => {
        const plateDoc = await tx.get(plateRef);
        // Las dos lecturas van juntas y antes de cualquier escritura: una transacción de
        // Firestore no admite leer después de escribir.
        const ratingSnap = await tx.get(event.data!.after.ref);
        if (!plateDoc.exists || !ratingSnap.exists) return;

        // ⚠️ ESTA VALORACIÓN AÚN NO CUENTA EN EL PLATO.
        //
        // `onRatingCreated` es quien la incorpora, y marca `processed` en la misma
        // transacción que la escritura del plato. Si todavía no está marcada, su
        // contribución no está dentro del agregado.
        //
        // Pasa de verdad: alta y edición seguidas generan dos eventos, y la entrega no
        // respeta el orden. Si la edición llega primero sobre un plato que YA tiene otros
        // votos, el `totalRatings === 0` de más abajo no la frena —el plato sí tiene
        // votos, solo que no el suyo—, la valoración no tiene `appliedAvg`, se cae a
        // `ratingAverage(before)` y se le aplica al plato un delta por un voto que no
        // cuenta. Después `onRatingCreated` la incorpora bien, y ese delta inventado se
        // queda dentro para siempre.
        //
        // No hay nada que reconciliar contra cero: se sale sin tocar el plato y sin
        // sellar. Sellar aquí sería peor, porque dejaría escrito que esta valoración ya
        // aportó algo. `onRatingCreated` sellará con lo que de verdad aplique.
        if (ratingSnap.get("processed") !== true) {
          logger.info(
            `onRatingUpdated: ${event.params.ratingId} aún sin incorporar, se deja a onRatingCreated`
          );
          return;
        }

        // ⚠️ POR QUÉ ESTO NO APLICA EL DELTA DEL EVENTO.
        //
        // Los triggers de Firestore son **at-least-once** y **sin orden garantizado**:
        // el mismo evento puede llegar dos veces, y dos eventos distintos pueden llegar
        // del revés. `RETRY_POLICY_DO_NOT_RETRY` baja la probabilidad pero no la quita.
        //
        // La versión anterior sumaba al plato el delta del propio evento
        // (`after - before`). Eso aguanta el desorden —los deltas conmutan, así que
        // aplicados todos en cualquier orden la suma sale igual— pero no el duplicado:
        // una reentrega volvía a sumar lo mismo y el promedio del plato quedaba corrupto
        // sin forma de notarlo. Es lo que pagaba el XP de liga dos veces hasta el
        // 2026-11-18.
        //
        // Y ojo con el arreglo que PARECE evidente: descartar los eventos más antiguos
        // que el último agregado. No vale. Una reentrega tardía y una entrega
        // desordenada dejan el documento en el mismo estado observable —un sello más
        // nuevo que la marca del evento que llega— y no se distinguen mirando el tiempo,
        // así que descartarlos arregla el duplicado y rompe el desorden: con 5 → 7 → 8,
        // si llega antes la segunda edición se suma su +1 sobre la contribución de 5 y
        // la primera se tira por antigua, dejando 6 en vez de 8 para siempre.
        //
        // La salida es no fiarse del evento. El evento solo dice "algo cambió"; el valor
        // bueno se lee del documento DENTRO de la transacción (`ratingSnap`), y al plato
        // se le aplica la diferencia contra `appliedAvg`, que es lo que esta valoración
        // ya tiene incorporado al agregado. Así:
        //   • duplicado    → lo vivo ya coincide con lo aplicado, la diferencia es 0;
        //   • desordenado  → cada entrega reconcilia contra el estado real, y la última
        //                     que corra deja el agregado en su sitio;
        //   • reentrega de un evento ya superado → igual, converge.
        // El sello y la escritura del plato van en la MISMA transacción: o entran los dos
        // o no entra ninguno.
        if (ratingSnap.get("aggregatedEventId") === event.id) {
          logger.info(`onRatingUpdated: evento ${event.id} ya agregado, se ignora`);
          return;
        }

        const vivo = ratingSnap.data()!;
        const avgVivo = ratingAverage(vivo);
        const repVivo: boolean | null =
          typeof vivo.wouldOrderAgain === "boolean" ? vivo.wouldOrderAgain : null;

        // Valoraciones anteriores a este cambio no tienen `appliedAvg`. Para esas, lo que
        // hay incorporado al plato es el `before` del evento, que es la mejor estimación
        // disponible; es exactamente el comportamiento de antes. A partir de la primera
        // edición ya queda sellada y el cálculo pasa a ser exacto.
        const sellada = typeof ratingSnap.get("appliedAvg") === "number";
        const avgAplicado: number = sellada
          ? (ratingSnap.get("appliedAvg") as number)
          : ratingAverage(before);
        const aplicadoRaw = ratingSnap.get("appliedWouldOrderAgain");
        const repAplicado: boolean | null = sellada
          ? (typeof aplicadoRaw === "boolean" ? aplicadoRaw : null)
          : (typeof before.wouldOrderAgain === "boolean" ? before.wouldOrderAgain : null);

        const deltaAvg = avgVivo - avgAplicado;
        // El contador de "lo volvería a pedir" cuenta los sí; el denominador cuenta las
        // respuestas, contestadas o no. Los dos salen de comparar lo vivo con lo aplicado,
        // no de mirar el paso before→after del evento.
        const repeatDelta = (repVivo === true ? 1 : 0) - (repAplicado === true ? 1 : 0);
        const responseDelta = (repVivo !== null ? 1 : 0) - (repAplicado !== null ? 1 : 0);

        const sello = {
          averageScore: avgVivo,
          appliedAvg: avgVivo,
          appliedWouldOrderAgain: repVivo,
          aggregatedEventId: event.id,
        };

        const totalRatings: number = plateDoc.get("totalRatings") ?? 0;
        if (totalRatings === 0) {
          // Los agregados del plato aún no están sembrados (approveplate no ha corrido):
          // los leerá de este documento cuando lo haga, y dividir aquí sería dividir por
          // cero. Se refresca el averageScore de la propia valoración y se sella.
          tx.update(event.data!.after.ref, sello);
          return;
        }

        if (deltaAvg === 0 && repeatDelta === 0 && responseDelta === 0) {
          // Nada que incorporar: o es una reentrega, o la edición no movió la media
          // (subir sabor y bajar presentación, por ejemplo). Se sella igual para que la
          // valoración deje de depender del `before` de los eventos.
          tx.update(event.data!.after.ref, sello);
          return;
        }

        const currentAvg: number = plateDoc.get("averageScore") ?? 0;
        const recalculated = currentAvg + deltaAvg / totalRatings;
        const repeats = Math.max(
          0,
          ((plateDoc.get("wouldOrderAgainCount") as number) || 0) + repeatDelta
        );
        const responses = Math.max(
          0,
          ((plateDoc.get("wouldOrderAgainResponses") as number) || 0) + responseDelta
        );

        tx.update(plateRef, {
          averageScore: recalculated,
          wouldOrderAgainCount: repeats,
          wouldOrderAgainResponses: responses,
          rankingScore: rankingScoreFor(recalculated, totalRatings),
        });
        tx.update(event.data!.after.ref, sello);
      });
    } catch (err) {
      logger.error(`onRatingUpdated error for rating ${event.params.ratingId}:`, err);
    }

    if (priceChanged) {
      await refreshPriceAggregate(plateId);
    }
  }
);

// ── onRatingDeleted ───────────────────────────────────────────────────────

/**
 * Fires when a rating is deleted. The client can never delete one (firestore.rules:
 * `allow delete: if false`), so this only runs for Admin SDK cascades — borrar un plato,
 * borrar una cuenta o `manageUser.js wipe-content`.
 *
 * ⚠️ Cascada NO significa "el plato ya no existe". Al borrar una cuenta,
 * `deleteUserAccount` elimina todas las valoraciones de esa persona, y están casi todas
 * en platos de OTROS, que siguen vivos y hay que recalcular bien. Solo en el borrado de
 * un plato propio se sale por el `!plateDoc.exists`.
 *
 * Sin esto, cada borrado dejaba `averageScore`/`totalRatings` inflados para siempre: el
 * hueco que ya estaba documentado como limitación conocida de `wipe-content`. Con más
 * agregados que mantener (ranking, repeticiones, precio) tocaba cerrarlo.
 */
export const onRatingDeleted = onDocumentDeleted(
  "ratings/{ratingId}",
  async (event) => {
    const rating = event.data?.data();
    if (!rating) return;

    // Un rating que nunca se procesó no llegó a sumar en el plato: no hay nada que restar.
    if (rating.processed !== true) return;

    const plateId: string = rating.plateId;
    if (!plateId) return;

    // Se resta EL SELLO, no la nota viva.
    //
    // ⚠️ Corrige una afirmación que estaba escrita aquí y en el handoff: que esta función
    // solo corre en cascadas donde el plato ya no existe. Es falso. `deleteUserAccount`
    // hace `deleteQueryBatch(ratings where userId == uid)`, y esas valoraciones están casi
    // todas en platos DE OTROS, que siguen vivos.
    //
    // Si hay una edición pendiente de agregar, la nota viva ya cambió pero el plato aún
    // tiene dentro la anterior. Restar la viva dejaría el promedio desviado en esa
    // diferencia. `appliedAvg` es justo lo que el plato incorporó, así que es lo que hay
    // que quitarle. Lo mismo para los contadores con `appliedWouldOrderAgain`.
    //
    // La reserva es para valoraciones anteriores al sello; tras el relleno del 22 de
    // noviembre no queda ninguna, pero una creada y borrada antes de que corriera
    // `onRatingCreated` tampoco llega hasta aquí (la frena el `processed !== true`).
    const sellada = typeof rating.appliedAvg === "number";
    const deletedAvg: number = sellada
      ? (rating.appliedAvg as number)
      : ratingAverage(rating);
    const repAplicado: boolean | null = sellada
      ? (typeof rating.appliedWouldOrderAgain === "boolean"
        ? (rating.appliedWouldOrderAgain as boolean)
        : null)
      : (typeof rating.wouldOrderAgain === "boolean"
        ? (rating.wouldOrderAgain as boolean)
        : null);

    const plateRef = db.collection("plates").doc(plateId);

    // ⚠️ ACTA DE IDEMPOTENCIA, porque aquí no hay dónde sellar.
    //
    // Los triggers de Firestore son **at-least-once**: el mismo borrado puede entregarse
    // dos veces. `onRatingCreated` y `onRatingUpdated` se defienden sellando el propio
    // documento del rating, pero en un borrado ese documento ya no existe, así que no hay
    // sitio donde dejar la marca.
    //
    // El `oldCount <= 0` de abajo solo salva el caso de que fuera el único voto. Con el
    // plato teniendo otros, una segunda entrega volvía a restar: el contador bajaba de más
    // y la media quedaba desviada, sin forma de notarlo después.
    //
    // La marca va en una subcolección del plato, escrita en la MISMA transacción que la
    // resta: o entran las dos o no entra ninguna. Los clientes no pueden ni leerla —
    // `firestore.rules` no declara subcolecciones bajo `plates` y lo no declarado se
    // deniega—, y se va con el plato cuando `onPlateDeleted` lo borra.
    const actaRef = plateRef.collection("eventosAplicados").doc(event.id);

    try {
      await db.runTransaction(async (tx) => {
        const plateDoc = await tx.get(plateRef);
        // Las lecturas, todas juntas y antes de escribir: Firestore no deja leer después.
        const actaDoc = await tx.get(actaRef);
        // Cascada de onPlateDeleted: el plato ya no está y no hay nada que recalcular.
        if (!plateDoc.exists) return;
        if (actaDoc.exists) {
          logger.info(`onRatingDeleted: evento ${event.id} ya aplicado, se ignora`);
          return;
        }

        const oldCount = (plateDoc.get("totalRatings") as number) || 0;
        if (oldCount <= 0) return;

        const oldAvg = (plateDoc.get("averageScore") as number) || 0;
        const count = oldCount - 1;
        const avg = count > 0 ? (oldAvg * oldCount - deletedAvg) / count : 0;
        const repeats = Math.max(
          0,
          ((plateDoc.get("wouldOrderAgainCount") as number) || 0) -
            (repAplicado === true ? 1 : 0)
        );
        const responses = Math.max(
          0,
          ((plateDoc.get("wouldOrderAgainResponses") as number) || 0) -
            (repAplicado !== null ? 1 : 0)
        );

        tx.update(plateRef, {
          averageScore: avg,
          totalRatings: count,
          wouldOrderAgainCount: repeats,
          wouldOrderAgainResponses: responses,
          rankingScore: rankingScoreFor(avg, count),
        });
        tx.set(actaRef, {
          ratingId: event.params.ratingId,
          aplicadoEn: Date.now(),
        });
      });
    } catch (err) {
      logger.error(`onRatingDeleted error for rating ${event.params.ratingId}:`, err);
      return;
    }

    if (typeof rating.pricePaidCents === "number") {
      await refreshPriceAggregate(plateId);
    }
  }
);

// ── refreshGlobalStats ────────────────────────────────────────────────────

/**
 * Red de seguridad del ranking: reescribe el `rankingScore` de todos los platos con la
 * fórmula actual, y de paso deja en `stats/global` la media de las notas (solo informativa
 * desde que el ranking dejó de usar una media bayesiana — nadie la lee).
 *
 * Con la fórmula de ahora el `rankingScore` sale solo de `averageScore` y `totalRatings`,
 * que se actualizan en la misma transacción que el voto, así que no puede desajustarse solo.
 * Esto sigue aquí por dos motivos: aplica de una pasada cualquier cambio futuro de la
 * fórmula, y repara a mano lo que algún fallo haya dejado torcido.
 *
 * ⚠️ Antes NO reescribía nada, confiando en que cada plato se pondría al día con su siguiente
 * voto. Con los datos reales eso no pasa: 47 de 53 platos tienen UN voto y no van a recibir
 * otro. Con la media bayesiana, cada uno congelaba la media global del día en que lo votaron
 * y el ranking acababa ordenado por FECHA: dos platos con 10,00 y un voto tenían 9,0573 y
 * 8,8397, y salían en los puestos 4 y 20.
 */
export const refreshGlobalStats = onSchedule("every day 04:00", async () => {
  try {
    const snap = await db.collection("plates")
      .where("status", "==", "approved")
      .where("totalRatings", ">", 0)
      .get();

    if (snap.empty) {
      logger.info("refreshGlobalStats: no approved plates yet, skipping");
      return;
    }

    let sum = 0;
    let count = 0;
    snap.forEach((doc) => {
      const avg = doc.get("averageScore");
      if (typeof avg === "number" && avg > 0) {
        sum += avg;
        count++;
      }
    });
    if (count === 0) return;

    const average = sum / count;
    await db.collection("stats").doc("global").set({
      averageScore: average,
      plateCount: count,
      updatedAt: Date.now(),
    }, { merge: true });

    // Todos los platos con la MISMA C, para que el ranking no dependa de la fecha.
    let escritos = 0;
    let lote = db.batch();
    let enLote = 0;
    for (const doc of snap.docs) {
      const avg = doc.get("averageScore");
      const n = doc.get("totalRatings");
      if (typeof avg !== "number" || typeof n !== "number" || n <= 0) continue;
      const nuevo = rankingScoreFor(avg, n);
      const previo = doc.get("rankingScore");
      if (typeof previo === "number" && Math.abs(previo - nuevo) < 1e-9) continue;
      lote.update(doc.ref, { rankingScore: nuevo });
      enLote++;
      escritos++;
      // 500 es el máximo de operaciones por lote en Firestore.
      if (enLote === 450) {
        await lote.commit();
        lote = db.batch();
        enLote = 0;
      }
    }
    if (enLote > 0) await lote.commit();

    logger.info(
      `refreshGlobalStats: averageScore=${average.toFixed(3)} over ${count} plates, ` +
      `rankingScore reescrito en ${escritos}`
    );
  } catch (err) {
    logger.error("refreshGlobalStats failed:", err);
  }
});

// ── onReferralCreated ──────────────────────────────────────────────────────

/**
 * Fires when a referral document is created by the client.
 * Awards XP to both parties and increments referralCount on the referrer.
 * The client no longer increments referralCount directly (security fix).
 */
export const onReferralCreated = onDocumentCreated(
  "referrals/{referralId}",
  async (event) => {
    const snap = event.data;
    if (!snap) return;

    const referral = snap.data();
    const referrerId: string = referral.referrerId;
    const referredId: string = referral.referredId;

    if (!referrerId || !referredId) {
      logger.warn(`Referral ${event.params.referralId}: missing referrerId or referredId`);
      return;
    }

    try {
      // Idempotent: mark the referral processed inside a transaction so
      // retries of this trigger don't double-count referralCount/XP.
      const shouldProcess = await db.runTransaction(async (tx) => {
        const referralSnap = await tx.get(snap.ref);
        if (referralSnap.get("processed") === true) return false;
        tx.update(snap.ref, { processed: true });
        tx.update(db.collection("users").doc(referrerId), {
          referralCount: admin.firestore.FieldValue.increment(1),
        });
        return true;
      });

      if (!shouldProcess) {
        logger.info(`Referral ${event.params.referralId} already processed, skipping`);
        return;
      }

      await Promise.all([
        awardXP(referrerId, XP_REFERRAL_REFERRER),
        awardXP(referredId, XP_REFERRAL_REFERRED),
      ]);
      logger.info(`Referral processed: ${referrerId} → ${referredId}`);
    } catch (err) {
      logger.error(`onReferralCreated error for ${event.params.referralId}:`, err);
    }
  }
);

// ── onCommentCreated ────────────────────────────────────────────────────────

/**
 * Fires when a user posts a comment. Awards XP to the commenter.
 * xp/level are Admin-SDK-only fields (see firestore.rules), so this can't
 * be done client-side — it has to happen here.
 */
export const onCommentCreated = onDocumentCreated(
  "comments/{commentId}",
  async (event) => {
    const snap = event.data;
    if (!snap) return;

    const comment = snap.data();
    const userId: string = comment.userId;
    const plateId: string | undefined = comment.plateId;
    if (!userId) {
      logger.warn(`Comment ${event.params.commentId}: missing userId`);
      return;
    }

    try {
      // Idempotent: mark the comment processed inside a transaction so
      // retries of this trigger don't double-award XP.
      const shouldProcess = await db.runTransaction(async (tx) => {
        const commentSnap = await tx.get(snap.ref);
        if (commentSnap.get("processed") === true) return false;
        tx.update(snap.ref, { processed: true });
        return true;
      });

      if (!shouldProcess) {
        logger.info(`Comment ${event.params.commentId} already processed, skipping`);
        return;
      }

      // El XP de comentarios solo se concede UNA VEZ por usuario y plato (igual que
      // las valoraciones, que usan un ID determinista plateId_userId) — a diferencia
      // de los ratings, los comentarios no tienen ID determinista (un usuario puede
      // comentar varias veces), así que sin este límite se podría minar XP ilimitado
      // comentando en bucle sobre el mismo plato. También se valida que el plato exista.
      if (!plateId) {
        logger.warn(`Comment ${event.params.commentId}: missing plateId, skipping XP`);
        return;
      }
      const plateSnap = await db.collection("plates").doc(plateId).get();
      if (!plateSnap.exists) {
        logger.warn(`Comment ${event.params.commentId}: plate ${plateId} not found, skipping XP`);
        return;
      }

      // Avisar al dueño del plato. Va ANTES del corte por XP a propósito: el XP de
      // comentario solo se da una vez por usuario y plato, pero el dueño tiene que
      // enterarse de TODOS los comentarios, no solo del primero de cada persona.
      const ownerId: string | undefined = plateSnap.get("addedByUserId");
      if (ownerId && ownerId !== userId) {
        try {
          const notifRef = db.collection("notifications").doc(ownerId).collection("items").doc();
          await notifRef.set({
            id: notifRef.id,
            type: "comment",
            fromUserId: userId,
            fromUserName: (comment.userName as string) || "Alguien",
            plateId,
            plateName: (plateSnap.get("name") as string) ?? "tu plato",
            commentText: String(comment.text ?? "").slice(0, 120),
            isRead: false,
            createdAt: Date.now(),
          });
        } catch (err) {
          // Que no se pueda avisar no debe impedir el XP de quien comentó.
          logger.warn(`Comment ${event.params.commentId}: error sending notification:`, err);
        }
      }

      const markerRef = db.collection("plates").doc(plateId).collection("commentXpAwarded").doc(userId);
      const shouldAward = await db.runTransaction(async (tx) => {
        const markerSnap = await tx.get(markerRef);
        if (markerSnap.exists) return false;
        tx.set(markerRef, { awardedAt: Date.now() });
        return true;
      });
      if (!shouldAward) {
        logger.info(`Comment ${event.params.commentId}: user ${userId} already earned comment XP on plate ${plateId}, skipping`);
        return;
      }

      await awardXP(userId, XP_GIVE_COMMENT);
    } catch (err) {
      logger.error(`onCommentCreated error for ${event.params.commentId}:`, err);
    }
  }
);

/**
 * Avisa a alguien de que tiene un seguidor nuevo.
 *
 * El id de la notificación es determinista (`follow_<seguidor>`), no autogenerado: así,
 * seguir y dejar de seguir en bucle reescribe siempre el mismo documento en vez de acumular
 * avisos. Como onDocumentCreated no se dispara al sobrescribir, tampoco se repite el push.
 */
export const onFollowCreated = onDocumentCreated(
  "follows/{followId}",
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const followerId: string | undefined = snap.get("followerId");
    const followingId: string | undefined = snap.get("followingId");
    if (!followerId || !followingId || followerId === followingId) return;

    try {
      const followerSnap = await db.collection("users").doc(followerId).get();
      await db.collection("notifications").doc(followingId)
        .collection("items").doc(`follow_${followerId}`)
        .set({
          id: `follow_${followerId}`,
          type: "follow",
          fromUserId: followerId,
          fromUserName: (followerSnap.get("name") as string) || "Alguien",
          plateId: "",
          // No va sobre un plato, pero las versiones que aún no conocen este tipo enseñan
          // el nombre como respaldo: con la cadena vacía se leía Nueva notificación sobre "".
          plateName: "Nuevo seguidor",
          isRead: false,
          createdAt: Date.now(),
        });
    } catch (err) {
      logger.warn(`onFollowCreated: no se pudo avisar a ${followingId}:`, err);
    }
  }
);

/**
 * Lo que el cliente NO puede hacer al bloquear a alguien.
 *
 * Dispara con cualquier escritura en `users/{uid}/bloqueados/{otroUid}` y hace dos cosas
 * que, por construcción, solo puede hacer el servidor:
 *
 * ## 1. El espejo `bloqueadoPor`
 *
 * El bloqueo oculta en los DOS sentidos: si B bloquea a A, A tampoco debe ver a B. Pero
 * el movil de A no puede saberlo, porque las reglas le prohiben leer `users/B/bloqueados`
 * -- y eso es deliberado: la lista de a quien has bloqueado es tuya y nadie debe poder
 * enumerarla. Asi que el servidor escribe el reverso en `users/A/bloqueadoPor/B`, que
 * solo A puede leer.
 *
 * Lo que A aprende con eso es "B me bloqueo", no la lista de B. Y eso es inevitable en
 * cuanto el contenido se oculta: es lo que pasa en cualquier app con bloqueo.
 *
 * ## 2. Deshacer los seguimientos
 *
 * Las reglas impiden CREAR un seguimiento nuevo con bloqueo de por medio, pero los que ya
 * existian siguen ahi. A puede borrar el suyo desde la app; el de B hacia A, no: la regla
 * de borrado exige ser el seguidor. Aqui se borran los dos.
 *
 * ## 3. Por que decide leyendo, y no por el evento
 *
 * La primera version miraba `event.data.after.exists` y se apoyaba en que todo son
 * `set`/`delete` de ids deterministas: repetir la entrega deja el mismo resultado. Eso
 * es cierto y no basta. **At-least-once no es lo mismo que en orden**: dos eventos
 * DISTINTOS pueden llegar invertidos, y un bloqueo rezagado resucitaba el espejo de un
 * bloqueo ya deshecho -- un bloqueo fantasma que nadie podia quitar, porque sin
 * documento en `bloqueados` no hay escritura que vuelva a disparar esta funcion.
 *
 * Asi que el evento solo avisa de que hay que mirar; quien manda es el documento vigente,
 * leido en transaccion. Dos eventos en cualquier orden convergen al mismo sitio. Lo cubre
 * `pruebaBloqueoTrigger.js`, y la prueba se vio fallar antes de arreglarlo.
 */
export const onBloqueoEscrito = onDocumentWritten(
  "users/{uid}/bloqueados/{otroUid}",
  async (event) => {
    const { uid, otroUid } = event.params;
    if (!uid || !otroUid || uid === otroUid) return;
    const fuente = db.collection("users").doc(uid).collection("bloqueados").doc(otroUid);
    const espejo = db.collection("users").doc(otroUid).collection("bloqueadoPor").doc(uid);

    try {
      // ⚠️ NO se mira `event.data.after.exists`. Los triggers garantizan que cada evento
      // llega al menos una vez, pero NO en orden. Si alguien bloquea y desbloquea
      // seguido, el evento de bloqueo puede procesarse el ultimo, y decidir por el
      // payload resucitaria el espejo de un bloqueo que ya no existe.
      //
      // Eso no es un desajuste cualquiera: ese espejo no lo puede quitar nadie. La lista
      // de `bloqueados` de uid esta vacia, asi que no queda ninguna escritura que vuelva
      // a disparar esta funcion. otroUid dejaria de ver a uid para siempre, sin que nadie
      // le haya bloqueado y sin forma de averiguar por que.
      //
      // Asi que el evento solo sirve de aviso de "mira esto"; quien manda es el documento
      // VIGENTE, leido en transaccion. Dos eventos en cualquier orden convergen al mismo
      // sitio, que es lo unico que hace falta.
      const bloqueado = await db.runTransaction(async (tx) => {
        const actual = await tx.get(fuente);
        if (actual.exists) tx.set(espejo, { creadoEn: Date.now() });
        else tx.delete(espejo);
        return actual.exists;
      });

      if (!bloqueado) {
        logger.info(`Bloqueo deshecho: ${uid} -> ${otroUid}`);
        return;
      }
      // Los dos sentidos. `delete` sobre lo que no existe no falla.
      await Promise.all([
        db.collection("follows").doc(`${uid}_${otroUid}`).delete(),
        db.collection("follows").doc(`${otroUid}_${uid}`).delete(),
      ]);
      logger.info(`Bloqueo: ${uid} -> ${otroUid}, espejo escrito y seguimientos deshechos`);
    } catch (err) {
      logger.error(`onBloqueoEscrito ${uid} -> ${otroUid}:`, err);
    }
  }
);

/**
 * Cierra la liga de la semana que acaba de terminar y premia al podio.
 *
 * Hasta ahora la liga no se cerraba nunca: el documento cambiaba solo al cambiar la clave
 * de la semana, así que nadie ganaba nada y a nadie se le avisaba — un tester jugó una
 * semana entera creyendo que había ganado algo que no existía.
 *
 * Corre los lunes de madrugada, cuando `currentWeekKey()` ya apunta a la semana nueva y la
 * anterior está cerrada del todo. La idempotencia va en el propio documento de la liga
 * (`closedAt`) dentro de una transacción: si el planificador reintenta, no se premia dos veces.
 */
export const closeWeeklyLeague = onSchedule(
  { schedule: "every monday 03:00", timeZone: "Europe/Madrid", region: "europe-west1" },
  async () => {
    const wk = previousWeekKey();
    const leagueRef = db.collection("leagues").doc(`${LEAGUE_SCOPE}_${wk}`);

    const entries = await leagueRef.collection("entries").get();
    if (entries.size < 2) {
      logger.info(`liga ${wk}: ${entries.size} participante(s), no se cierra`);
      return;
    }

    // Marca de cierre ANTES de repartir: si algo falla a mitad, el reintento no duplica
    // premios. Se prefiere un premio perdido a un premio doble.
    const primeraVez = await db.runTransaction(async (tx) => {
      const snap = await tx.get(leagueRef);
      if (snap.exists && snap.get("closedAt")) return false;
      tx.set(leagueRef, { closedAt: Date.now(), weekKey: wk, participants: entries.size }, { merge: true });
      return true;
    });
    if (!primeraVez) {
      logger.info(`liga ${wk} ya estaba cerrada, no se repite`);
      return;
    }

    // Desempate por updatedAt ascendente: con el mismo XP gana quien llegó antes, que es
    // estable y explicable. Sin esto el orden dependería del capricho de Firestore.
    const orden = entries.docs
      .map((d) => ({ id: d.id, xp: (d.get("xp") as number) ?? 0, cuando: (d.get("updatedAt") as number) ?? 0 }))
      .sort((a, b) => (b.xp - a.xp) || (a.cuando - b.cuando));

    const podio = orden.slice(0, 3);
    for (let i = 0; i < podio.length; i++) {
      const { id: userId } = podio[i];
      const puesto = i + 1;
      try {
        await awardXP(userId, XP_LEAGUE_PODIUM[i]);
        if (puesto === 1) {
          // El contador va aparte del badge a propósito: los badges son un array de ids
          // sin repetición, así que ganar cinco veces daría exactamente el mismo icono.
          //
          // Y va FUERA del data class User de la app a propósito también: la regla de
          // creación de usuarios usa hasOnly() con la lista de campos del modelo, así que
          // añadirlo allí sin tocar firestore.rules rompería el alta de CUALQUIER usuario
          // nuevo. El perfil lo lee suelto del documento.
          await db.collection("users").doc(userId).update({
            badges: admin.firestore.FieldValue.arrayUnion("league_winner"),
            leagueWins: admin.firestore.FieldValue.increment(1),
          });
        }
        const notifRef = db.collection("notifications").doc(userId).collection("items").doc(`league_${wk}`);
        await notifRef.set({
          id: `league_${wk}`,
          type: "league_result",
          fromUserId: "",
          fromUserName: "FoodRanker",
          plateId: "",
          // Las versiones que aún no conocen este tipo enseñan el nombre como respaldo,
          // así que aquí va algo legible en vez de una cadena vacía.
          plateName: `Liga semanal ${wk}`,
          position: puesto,
          isRead: false,
          createdAt: Date.now(),
        });
      } catch (err) {
        logger.warn(`liga ${wk}: fallo premiando al puesto ${puesto} (${userId}):`, err);
      }
    }
    logger.info(`liga ${wk} cerrada: ${entries.size} participantes, podio ${podio.map((p) => p.id).join(", ")}`);
  }
);

// ── getLeagueId ──────────────────────────────────────────────────────────

/**
 * Callable function that returns the canonical leagues/{leagueId} document
 * id for a given city, computed the same way addLeagueXP computes it
 * server-side. The client calls this instead of reimplementing
 * normalizeCity()/currentWeekKey() locally, so there's a single source of
 * truth for the id and the two sides can never drift apart.
 */
export const getLeagueId = onCall(
  { region: "europe-west1" },
  async (request) => {
    if (!request.auth?.uid) throw new HttpsError("unauthenticated", "Must be authenticated");

    const rawCity = (request.data?.city as string) ?? "";
    const city = normalizeCity(rawCity);
    // Con LEAGUE_SCOPE="global" la ciudad deja de hacer falta: participa todo el mundo,
    // incluido quien no la tenga puesta en el perfil. Ver leagueScopeKey.
    const scope = leagueScopeKey(city);
    if (!scope) throw new HttpsError("invalid-argument", "city is required");

    const weekKey = currentWeekKey();
    return { leagueId: `${scope}_${weekKey}`, city, weekKey, scope: LEAGUE_SCOPE };
  }
);

// ── onPlateDeleted ────────────────────────────────────────────────────────

/**
 * Deletes every doc matched by `query`, paginating in batches of 500
 * (Firestore's batch-write limit) and recursing until the query is exhausted.
 */
async function deleteQueryBatch(query: admin.firestore.Query): Promise<void> {
  const snap = await query.limit(500).get();
  if (snap.empty) return;
  const batch = db.batch();
  snap.docs.forEach((doc) => batch.delete(doc.ref));
  await batch.commit();
  if (snap.size >= 500) await deleteQueryBatch(query);
}

/**
 * Deshace TODOS los bloqueos de un usuario, por los dos lados, y vacia sus dos listas.
 *
 * Esta separada de `deleteUserAccount` para poder probarla: no es una Cloud Function y el
 * CLI la ignora, porque solo despliega los exports que traen `__endpoint`.
 *
 * Lo que la hace distinta de "borrar mis subcolecciones" es el espejo: cada bloqueo vive
 * en DOS sitios, y el de enfrente cuelga de un perfil que sigue existiendo. Si solo se
 * limpia el propio, a la otra persona le queda en su lista de bloqueados una entrada de
 * una cuenta que ya no existe y que nadie puede quitar.
 */
export async function limpiarBloqueosDeUsuario(uid: string): Promise<void> {
  const mios = db.collection("users").doc(uid);

  // Lo que YO bloquee: el espejo vive en users/{otro}/bloqueadoPor/{uid}.
  const bloqueados = await mios.collection("bloqueados").get();
  for (const d of bloqueados.docs) {
    await db.collection("users").doc(d.id).collection("bloqueadoPor").doc(uid).delete();
  }
  // Quien me bloqueo A MI: su lista viva es users/{otro}/bloqueados/{uid}. Esta es la que
  // se le queda a la vista si no se limpia.
  const bloqueadoPor = await mios.collection("bloqueadoPor").get();
  for (const d of bloqueadoPor.docs) {
    await db.collection("users").doc(d.id).collection("bloqueados").doc(uid).delete();
  }

  await deleteQueryBatch(mios.collection("bloqueados"));
  await deleteQueryBatch(mios.collection("bloqueadoPor"));
}

/**
 * Borra los tokens FCM de un usuario: `users/{uid}/dispositivos`.
 *
 * Una linea, pero va aparte por lo mismo que `limpiarBloqueosDeUsuario`: **para poder
 * probarla**. Es la parte de datos personales del borrado de cuenta, y era justo la que
 * no cubria ninguna prueba. No es Cloud Function; el CLI solo despliega los exports con
 * `__endpoint`.
 */
export async function borrarDispositivosDeUsuario(uid: string): Promise<void> {
  await deleteQueryBatch(db.collection("users").doc(uid).collection("dispositivos"));
}

/**
 * Devuelve al autor el XP que se le concedió por un plato que acaba de borrarse.
 *
 * Sin esto, publicar y borrar en bucle era farming de XP: los 50 por publicar y los 5
 * por la valoración propia se quedaban para siempre en un plato que ya no existe.
 *
 * Se revierte solo lo del autor. A quien valoró el plato NO se le quita nada, ni XP
 * global ni de liga, y es deliberado: valoró de buena fe, y si el borrado le restara
 * puntos el dueño de un plato podría sabotear la liga de otros borrándolo. Es la
 * diferencia con el clawback de `deleteRejectedPlate`, donde el plato resultó inválido.
 *
 * Los badges tampoco se revocan: varios (`first_plate`, `top10`) premian un hito ya
 * alcanzado y quitarlos al borrar un plato sería peor experiencia que dejarlos.
 *
 * PRECONDICIÓN: el plato estaba `approved`. El XP de publicación lo concede
 * `approveplate`, así que un plato que nunca llegó a aprobarse no dio nada que
 * devolver. Lo comprueba quien llama (ver `onPlateDeleted`).
 */
async function revertAuthorXP(plateId: string, authorId: string): Promise<void> {
  // Hay que leer los ratings ANTES de la cascada: el rating propio del autor lleva
  // estampados leagueCity/leagueWeekKey/leagueXpAmount (los pone addLeagueXP) y son
  // la única forma de saber de qué semana de liga descontar.
  const ratingsSnap = await db.collection("ratings").where("plateId", "==", plateId).get();

  let othersRatings = 0;
  let leagueCity: string | undefined;
  let leagueWeekKey: string | undefined;
  let leagueXpAmount: number | undefined;

  for (const doc of ratingsSnap.docs) {
    if ((doc.get("userId") as string) === authorId) {
      leagueCity = doc.get("leagueCity") as string | undefined;
      leagueWeekKey = doc.get("leagueWeekKey") as string | undefined;
      leagueXpAmount = doc.get("leagueXpAmount") as number | undefined;
    } else if (doc.get("processed") === true) {
      // Solo cuentan las procesadas: onRatingCreated concede los 10 al autor DESPUÉS
      // de marcar `processed`, y se sale antes si el plato aún no estaba aprobado.
      // Una valoración recibida mientras el plato estaba pendiente no dio XP, así que
      // restarla aquí cobraría de más.
      othersRatings += 1;
    }
  }

  // 50 por publicar + 5 por la valoración propia + 10 por cada valoración recibida.
  const xpToRevert =
    XP_PLATE_WITH_PHOTO + XP_GIVE_RATING + othersRatings * XP_RECEIVE_RATING;
  await awardXP(authorId, -xpToRevert);

  if (leagueCity && leagueWeekKey && leagueXpAmount) {
    const leagueEntryRef = db
      .collection("leagues")
      .doc(`${leagueCity}_${leagueWeekKey}`)
      .collection("entries")
      .doc(authorId);
    await leagueEntryRef.set(
      {
        xp: admin.firestore.FieldValue.increment(-leagueXpAmount),
        updatedAt: Date.now(),
      },
      { merge: true }
    );
  } else {
    // Platos aprobados antes de que la aprobación estampara el sello de liga: el XP
    // global sí se revierte, el de liga no se puede localizar. La liga se resetea cada
    // semana, así que el desajuste se corrige solo.
    logger.warn(
      `Plato ${plateId} sin sello de liga en el rating del autor: XP global revertido, liga no`
    );
  }

  logger.info(`XP revertido al borrar ${plateId}: -${xpToRevert} a ${authorId}`);
}

/**
 * Saca el `public_id` de Cloudinary de una URL de entrega.
 *
 * Formato que devuelve la subida (`secure_url`):
 *   https://res.cloudinary.com/<cloud>/image/upload/v1712345678/foodranker/plates/abc.jpg
 * y el public_id es `foodranker/plates/abc` — sin el segmento de versión y sin extensión.
 *
 * Devuelve `null` si la URL no es de Cloudinary o no tiene la forma esperada, para que
 * quien llama no intente firmar un destroy contra algo que no controlamos.
 */
export function cloudinaryPublicIdFromUrl(url: string): string | null {
  if (!url.startsWith("https://res.cloudinary.com/")) return null;
  const marker = "/image/upload/";
  const at = url.indexOf(marker);
  if (at === -1) return null;

  let path = url.slice(at + marker.length);
  // Quita la query (?_a=..., que a veces añade el SDK) y el fragmento.
  path = path.split("?")[0].split("#")[0];
  // Quita el segmento de versión `v1712345678/` si está.
  path = path.replace(/^v\d+\//, "");
  if (!path) return null;

  // Quita la extensión solo del último segmento (las carpetas pueden llevar puntos).
  const lastSlash = path.lastIndexOf("/");
  const dir = lastSlash === -1 ? "" : path.slice(0, lastSlash + 1);
  const file = path.slice(lastSlash + 1);
  const dot = file.lastIndexOf(".");
  const base = dot > 0 ? file.slice(0, dot) : file;
  if (!base) return null;

  return dir + base;
}

/**
 * Borra de Cloudinary la imagen de un plato que acaba de eliminarse.
 *
 * Hasta ahora el documento se iba y la imagen se quedaba para siempre: cada plato
 * borrado dejaba un fichero pagando almacenamiento y, peor, una foto subida por un
 * usuario seguía siendo accesible por URL después de que él la borrara.
 *
 * ANTES de borrar se comprueba que ningún otro plato apunte a la misma URL. Es una
 * protección real, no defensiva: `imageUrl` lo escribe el cliente, así que alguien
 * podría publicar un plato apuntando a la foto de otro y borrarlo para destruirle la
 * imagen. Si queda alguna referencia, no se toca nada.
 */
async function deletePlateImage(plateId: string, imageUrl: string | undefined): Promise<void> {
  if (!imageUrl) return;

  const publicId = cloudinaryPublicIdFromUrl(imageUrl);
  if (!publicId) {
    logger.info(`Plato ${plateId}: imageUrl no es una URL de Cloudinary reconocible, no se borra nada`);
    return;
  }

  const stillReferenced = await db
    .collection("plates")
    .where("imageUrl", "==", imageUrl)
    .limit(1)
    .get();
  if (!stillReferenced.empty) {
    logger.info(`Plato ${plateId}: la imagen ${publicId} la sigue usando otro plato, no se borra`);
    return;
  }

  const cloudName = CLOUDINARY_CLOUD_NAME.value().trim();
  const apiKey = CLOUDINARY_API_KEY.value().trim();
  const apiSecret = CLOUDINARY_API_SECRET.value().trim();
  if (!cloudName || !apiKey || !apiSecret) {
    logger.error("Cloudinary sin configurar (CLOUDINARY_CLOUD_NAME/API_KEY/API_SECRET): imagen huérfana");
    return;
  }
  // La URL manda de qué cloud es la imagen; si no es la nuestra, el destroy no puede
  // funcionar y firmarlo solo filtraría una firma válida a otro sitio.
  if (!imageUrl.startsWith(`https://res.cloudinary.com/${cloudName}/`)) {
    logger.warn(`Plato ${plateId}: la imagen no es del cloud ${cloudName}, no se borra`);
    return;
  }

  // Firma de Cloudinary: sha1 de los parámetros ordenados alfabéticamente
  // (api_key y file quedan fuera) concatenados con el api_secret.
  const timestamp = Math.floor(Date.now() / 1000);
  const signature = createHash("sha1")
    .update(`public_id=${publicId}&timestamp=${timestamp}${apiSecret}`)
    .digest("hex");

  const body = new URLSearchParams({
    public_id: publicId,
    api_key: apiKey,
    timestamp: String(timestamp),
    signature,
  });

  const res = await fetch(`https://api.cloudinary.com/v1_1/${cloudName}/image/destroy`, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body,
  });

  const payload = (await res.json().catch(() => null)) as { result?: string } | null;
  if (!res.ok) {
    logger.error(`Cloudinary destroy falló para ${publicId} (HTTP ${res.status})`);
    return;
  }
  // "not found" es un final aceptable: la imagen ya no estaba (reintento de la función,
  // o borrada a mano). "ok" es el caso normal; cualquier otra cosa sí es un fallo.
  if (payload?.result === "ok" || payload?.result === "not found") {
    logger.info(`Imagen ${publicId} borrada de Cloudinary (${payload.result}) al eliminar ${plateId}`);
  } else {
    logger.error(`Cloudinary destroy devolvió un resultado inesperado para ${publicId}: ${payload?.result}`);
  }
}

/**
 * Fires when a plate document is deleted by the owner (client-side, via rules).
 * Cascades deletion of all ratings and comments for that plate so they don't
 * remain as orphaned documents. The Admin SDK bypasses the
 * "allow delete: if false" rule on ratings.
 */
export const onPlateDeleted = onDocumentDeleted(
  {
    document: "plates/{plateId}",
    secrets: [CLOUDINARY_CLOUD_NAME, CLOUDINARY_API_KEY, CLOUDINARY_API_SECRET],
  },
  async (event) => {
    const plateId = event.params.plateId;
    const authorId = event.data?.get("addedByUserId") as string | undefined;
    const wasApproved = (event.data?.get("status") as string | undefined) === "approved";

    // El XP se revierte ANTES de la cascada porque necesita leer los ratings que la
    // cascada va a borrar. Va en su propio try/catch: si falla, la cascada debe correr
    // igualmente y no dejar documentos huérfanos.
    //
    // Solo si el plato estaba aprobado: `deleteRejectedPlate` borra platos que la
    // moderación tumbó estando en `pending`, y a esos el autor nunca llegó a cobrarlos
    // (el XP lo da `approveplate`). Revertirlos le quitaría 55 XP que jamás recibió.
    if (authorId && wasApproved) {
      try {
        await revertAuthorXP(plateId, authorId);
      } catch (err) {
        logger.error(`No se pudo revertir el XP del plato ${plateId}:`, err);
      }
    }

    try {
      await Promise.all([
        deleteQueryBatch(db.collection("ratings").where("plateId", "==", plateId)),
        deleteQueryBatch(db.collection("comments").where("plateId", "==", plateId)),
        deleteQueryBatch(db.collection("saves").where("plateId", "==", plateId)),
        // Firestore NO borra las subcolecciones al borrar el documento padre, así que el
        // acta de idempotencia de `onRatingDeleted` se quedaría huérfana. No molesta a
        // nadie, pero es basura que se acumula y nadie volvería a mirar.
        deleteQueryBatch(db.collection("plates").doc(plateId).collection("eventosAplicados")),
      ]);
      logger.info(`Cascade delete complete for plate ${plateId}`);
    } catch (err) {
      logger.error(`onPlateDeleted error for ${plateId}:`, err);
    }

    // Al final y aparte: si esto falla, lo que se pierde es un fichero en Cloudinary,
    // no la coherencia de Firestore.
    try {
      await deletePlateImage(plateId, event.data?.get("imageUrl") as string | undefined);
    } catch (err) {
      logger.error(`No se pudo borrar la imagen del plato ${plateId}:`, err);
    }
  }
);

/**
 * resolveVenue — callable
 *
 * Da de alta (o refresca) el local canónico `venues/{placeId}` a partir de un
 * place_id de Google Places.
 *
 * El cliente NO escribe `venues` directamente: ese documento es la identidad del
 * local que ven todos los usuarios, así que si fuera escribible desde la app
 * cualquiera podría renombrar un sitio para todo el mundo. Aquí el nombre y la
 * dirección vienen siempre de Places, consultados con una clave de servidor que no
 * viaja en el APK.
 *
 * Se llama una vez por local NUEVO, no por plato: si el venue ya existe se devuelve
 * tal cual sin gastar una consulta a Places.
 */
export const resolveVenue = onCall(
  { region: "europe-west1", secrets: [PLACES_SERVER_KEY] },
  async (request) => {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Must be authenticated");

    const placeId = request.data?.placeId;
    if (typeof placeId !== "string" || placeId.length === 0 || placeId.length > 512) {
      throw new HttpsError("invalid-argument", "placeId is required");
    }

    // Idioma en el que se dará de alta el local. Lo manda la app (el de su móvil) porque
    // quien publica un sitio casi siempre es de allí, y así cada local acaba en su idioma:
    // un bar de Toledo en castellano y uno de Edimburgo en inglés. No se puede deducir del
    // propio sitio sin consultarlo antes, y Places sin idioma responde siempre en inglés.
    //
    // Por defecto "es" para los clientes que todavía no lo mandan: los usuarios de hoy son
    // españoles, así que seguir dándoles de alta en castellano es lo correcto.
    const idiomaPedido = typeof request.data?.languageCode === "string"
      ? request.data.languageCode.slice(0, 8)
      : "";
    const languageCode = /^[a-zA-Z]{2}(-[a-zA-Z0-9]{2,8})?$/.test(idiomaPedido)
      ? idiomaPedido
      : "es";

    const venueRef = db.collection("venues").doc(placeId);
    const existing = await venueRef.get();
    if (existing.exists) {
      return { venue: { id: existing.id, ...existing.data() }, cached: true };
    }

    let place: PlaceDetails;
    try {
      // El documento del local es único y compartido: lo que se guarde aquí lo ve todo el
      // mundo. Por eso el idioma se decide al darlo de alta y no se traduce después.
      const res = await fetch(
        `https://places.googleapis.com/v1/places/${encodeURIComponent(placeId)}` +
          `?languageCode=${encodeURIComponent(languageCode)}`,
        {
          headers: {
            "X-Goog-Api-Key": PLACES_SERVER_KEY.value(),
            "X-Goog-FieldMask":
              "id,displayName,formattedAddress,location,addressComponents",
          },
        }
      );
      if (!res.ok) {
        const body = await res.text();
        logger.error(`Places Details ${res.status} para ${placeId}: ${body}`);
        throw new HttpsError("not-found", "No se pudo resolver el local");
      }
      place = (await res.json()) as PlaceDetails;
    } catch (err) {
      if (err instanceof HttpsError) throw err;
      logger.error(`Error consultando Places para ${placeId}:`, err);
      throw new HttpsError("internal", "No se pudo resolver el local");
    }

    const city = pickAddressComponent(place, ["locality", "postal_town"]) ||
      pickAddressComponent(place, ["administrative_area_level_2"]) || "";
    const country = pickAddressComponent(place, ["country"]) || "";
    // Código ISO del país (ES, GB...). Es el campo NEUTRO: el nombre del país viene en el
    // idioma de alta, así que "España" y "Spain" serían dos países distintos para cualquier
    // lógica que compare cadenas — el logro Globetrotter cuenta países así. Y de este código
    // sale además la moneda en la que se enseña el precio.
    const countryCode = (pickAddressComponentShort(place, ["country"]) || "").toUpperCase();

    const venue = {
      id: placeId,
      name: place.displayName?.text ?? "",
      address: place.formattedAddress ?? "",
      city,
      cityNormalized: normalizeCity(city),
      countryCode,
      country,
      lat: place.location?.latitude ?? 0,
      lng: place.location?.longitude ?? 0,
      plateCount: 0,
      createdAt: Date.now(),
    };

    await venueRef.set(venue, { merge: true });
    logger.info(`Venue dado de alta: ${placeId} — ${venue.name} (${venue.city})`);
    return { venue, cached: false };
  }
);

interface PlaceDetails {
  id?: string;
  displayName?: { text?: string };
  formattedAddress?: string;
  location?: { latitude?: number; longitude?: number };
  addressComponents?: Array<{
    longText?: string;
    shortText?: string;
    types?: string[];
  }>;
}

/** Primer componente de dirección cuyo tipo esté en `types`. */
function pickAddressComponent(place: PlaceDetails, types: string[]): string {
  const comp = (place.addressComponents ?? []).find((c) =>
    (c.types ?? []).some((t) => types.includes(t))
  );
  return comp?.longText ?? "";
}

/** Igual que el anterior pero con la forma corta: para el país es el código ISO (ES, GB). */
function pickAddressComponentShort(place: PlaceDetails, types: string[]): string {
  const comp = (place.addressComponents ?? []).find((c) =>
    (c.types ?? []).some((t) => types.includes(t))
  );
  return comp?.shortText ?? "";
}

/**
 * deleteUserAccount — callable
 * Deletes all Firestore data for the calling user (including ratings, which
 * have allow delete: if false in rules) and removes the Firebase Auth account.
 * Required by Google Play for account deletion compliance.
 */
export const deleteUserAccount = onCall(
  { region: "europe-west1" },
  async (request) => {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Must be authenticated");

    // Pasos 1-6 son limpieza de datos asociados: cada uno corre best-effort (loguea y
    // sigue) para que un fallo puntual en una colección no impida borrar el perfil y
    // la cuenta de Auth (pasos 7-8, los críticos para el derecho al olvido). El peor
    // caso pasa de "cuenta a medio borrar que sigue activa" a "algún dato huérfano de
    // bajo impacto" — ya documentado como limitación conocida de Firestore.
    // Los pasos que fallen se apuntan aquí. Antes solo se logueaban: la función seguía,
    // borraba la cuenta y devolvía `{ success: true }` igual, así que un borrado a medias
    // era indistinguible de uno completo salvo que a alguien se le ocurriera leer los logs
    // de Cloud Functions en ese momento. Quedaban valoraciones y comentarios públicos de
    // una cuenta ya inexistente y nadie se enteraba.
    const fallidos: string[] = [];
    const step = async (label: string, fn: () => Promise<void>) => {
      try {
        await fn();
      } catch (err) {
        logger.warn(`deleteUserAccount step "${label}" failed for ${uid}:`, err);
        fallidos.push(label);
      }
    };

    // 1. Ratings by user
    await step("ratings by user", () => deleteQueryBatch(db.collection("ratings").where("userId", "==", uid)));

    // 2. User's plates — also cascade delete their ratings and comments
    await step("user's plates", async () => {
      const platesSnap = await db.collection("plates").where("addedByUserId", "==", uid).get();
      for (const plateDoc of platesSnap.docs) {
        await deleteQueryBatch(db.collection("ratings").where("plateId", "==", plateDoc.id));
        await deleteQueryBatch(db.collection("comments").where("plateId", "==", plateDoc.id));
        await plateDoc.ref.delete();
      }
    });

    // 3. Comments, follows, saves, collections, reports
    await step("comments", () => deleteQueryBatch(db.collection("comments").where("userId", "==", uid)));
    await step("follows (follower)", () => deleteQueryBatch(db.collection("follows").where("followerId", "==", uid)));
    await step("follows (following)", () => deleteQueryBatch(db.collection("follows").where("followingId", "==", uid)));
    await step("saves", () => deleteQueryBatch(db.collection("saves").where("userId", "==", uid)));
    await step("collections", () => deleteQueryBatch(db.collection("collections").where("userId", "==", uid)));
    await step("reports", () => deleteQueryBatch(db.collection("reports").where("reportedByUserId", "==", uid)));
    // Y las denuncias CONTRA el, mas su recuento. Sin esto, borrar la cuenta dejaba
    // registrado para siempre a quien la habia denunciado y por que -- datos de una
    // persona que ya no existe en la app, que es justo lo que el borrado viene a quitar.
    await step("denuncias recibidas", () => deleteQueryBatch(db.collection("reports").where("reportedUserId", "==", uid)));
    await step("moderacion", async () => { await db.collection("moderacion").doc(uid).delete(); });

    // 4. League entries across all weeks (collection group query)
    await step("league entries", async () => {
      const leagueEntries = await db.collectionGroup("entries").where("userId", "==", uid).get();
      if (!leagueEntries.empty) {
        const lb = db.batch();
        leagueEntries.docs.forEach((doc) => lb.delete(doc.ref));
        await lb.commit();
      }
    });

    // 5. Notifications subcollection + parent document
    await step("notifications", async () => {
      const notifItems = await db.collection("notifications").doc(uid).collection("items").get();
      if (!notifItems.empty) {
        const nb = db.batch();
        notifItems.docs.forEach((doc) => nb.delete(doc.ref));
        await nb.commit();
      }
      await db.collection("notifications").doc(uid).delete();
    });

    // 6. Subcolecciones de users/{uid} Y SUS ESPEJOS EN OTROS PERFILES.
    //
    // Borrar `users/{uid}` NO borra sus subcolecciones: en Firestore un documento y sus
    // subcolecciones son independientes, asi que el paso 7 dejaba vivas `bloqueados`,
    // `bloqueadoPor` y `dispositivos` colgando de un documento que ya no existe.
    //
    // Importa por dos motivos, y el segundo no es invisible:
    //
    //   a) `dispositivos` guarda TOKENS FCM, que identifican el movil. Es un dato
    //      personal sobreviviendo al borrado de la cuenta -- justo lo que el borrado
    //      promete que no pasa, y lo que exigen Play y el RGPD.
    //
    //   b) El bloqueo tiene espejo en el OTRO perfil, que sigue existiendo. Si A se da
    //      de baja habiendo bloqueado a B, o B a A, a B le queda en su lista de
    //      "Usuarios bloqueados" una entrada de una cuenta que ya no existe, y no la
    //      puede quitar nadie. Por eso no basta con vaciar lo de uno: hay que deshacer
    //      las dos puntas de cada bloqueo.
    //
    // Va ANTES del paso 7 a proposito: necesita leer las subcolecciones, y para eso el
    // uid todavia tiene que ser localizable.
    await step("bloqueos y sus espejos", () => limpiarBloqueosDeUsuario(uid));

    // 6-bis. Los tokens de este usuario. Aparte del paso anterior para que un fallo al
    // reconciliar bloqueos no deje los tokens sin borrar, que es la parte de datos
    // personales.
    await step("dispositivos", () => borrarDispositivosDeUsuario(uid));

    // Antes de tocar la cuenta de Auth, dejar constancia de lo que no se pudo limpiar.
    // Va primero porque después del paso 7 ya no hay a quién preguntarle: el uid deja de
    // existir y los datos huérfanos no tienen nada que los enlace de vuelta.
    //
    // Es una colección aparte y no un campo del perfil porque el perfil se borra justo
    // debajo. Nadie la lee desde la app (ver firestore.rules): la vacía
    // `functions/scripts/retryDeletions.js`, al estilo de manageUser.js — mecanismo a
    // mano, que es el que hay hoy para todo lo administrativo.
    if (fallidos.length > 0) {
      try {
        await db.collection("borradosIncompletos").doc(uid).set({
          uid,
          pasosFallidos: fallidos,
          creadoEn: Date.now(),
          intentos: admin.firestore.FieldValue.increment(1),
        }, { merge: true });
      } catch (err) {
        // Si ni esto se puede escribir, al menos que el log lo diga con todas las letras.
        logger.error(`deleteUserAccount: ${uid} queda con datos huérfanos (${fallidos.join(", ")}) y NO se ha podido registrar para reintento:`, err);
      }
    }

    try {
      // 7. User document
      await db.collection("users").doc(uid).delete();

      // 8. Delete Firebase Auth account (Admin SDK bypasses rules)
      await admin.auth().deleteUser(uid);

      if (fallidos.length > 0) {
        logger.warn(`Account deleted with leftovers: ${uid} — pendiente: ${fallidos.join(", ")}`);
      } else {
        logger.info(`Account deleted: ${uid}`);
      }
      // `success` sigue siendo true: la cuenta SÍ se ha borrado, que es lo que la app le
      // promete al usuario y lo que exige Play. `pendiente` es para quien llame a esto
      // desde un script y quiera saber la verdad completa; la app no lo mira.
      return { success: true, pendiente: fallidos };
    } catch (err) {
      logger.error(`deleteUserAccount error for ${uid}:`, err);
      throw new HttpsError("internal", "Failed to delete account");
    }
  }
);

// ── renamePlate ──────────────────────────────────────────────────────────

/**
 * renamePlate — callable
 *
 * Deja al autor de un plato corregir CÓMO SE ESCRIBE su nombre: tildes, mayúsculas,
 * puntuación. "noquis" → "Ñoquis", "PIZZA 4 quesos" → "Pizza 4 Quesos".
 *
 * NO es un renombrado de verdad. El id del documento es `{venueId}__{dishSlug}` y los ids
 * de Firestore son inmutables, así que un nombre que normalice a otro slug exigiría crear
 * otro documento y mover ratings, comments y saves. Eso es otro trabajo (ver docs/VENUES.md).
 * Aquí se rechaza y punto: el campo `dishSlug` NUNCA se toca, y por eso el deduplicado no
 * puede romperse pase lo que pase.
 *
 * Esa restricción además hace la operación resistente a abusos sin esfuerzo: no se puede
 * convertir "Paella" en cualquier otra cosa para secuestrar un plato que ya acumuló
 * valoraciones, porque cambiaría el slug. Solo caben variantes que normalizan igual.
 *
 * Por qué una función y no las reglas de Firestore: las reglas no tienen normalización
 * Unicode. No pueden saber que "Ñoquis" colapsa con "noquis", así que rechazarían
 * precisamente las correcciones útiles. Abrir `name` en las reglas sin poder verificar
 * nada sería dejar que un cliente manipulado reescriba el nombre de cualquier plato suyo.
 */
export const renamePlate = onCall(
  { region: "europe-west1" },
  async (request) => {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Must be authenticated");

    const plateId = (request.data?.plateId as string | undefined)?.trim();
    const rawName = request.data?.name as string | undefined;
    if (!plateId || typeof rawName !== "string") {
      throw new HttpsError("invalid-argument", "plateId and name are required");
    }

    // Mismo saneado que el cliente (InputLimits.PLATE_NAME = 80) para que el límite no
    // dependa de quién llame.
    const name = rawName.trim().slice(0, 80);
    if (name.length === 0) {
      throw new HttpsError("invalid-argument", "empty-name");
    }

    const plateRef = db.collection("plates").doc(plateId);
    const snap = await plateRef.get();
    if (!snap.exists) throw new HttpsError("not-found", "Plate not found");

    if ((snap.get("addedByUserId") as string | undefined) !== uid) {
      throw new HttpsError("permission-denied", "Not the author");
    }
    // Mismo criterio que la edición de descripción en firestore.rules: nada se toca
    // mientras la moderación no haya aprobado el plato.
    if ((snap.get("status") as string | undefined) !== "approved") {
      throw new HttpsError("failed-precondition", "Plate not approved");
    }

    const slugActual = snap.get("dishSlug") as string | undefined;
    const slugNuevo = toDishSlug(name);
    if (!slugActual || slugNuevo !== slugActual) {
      // El cliente distingue este código para enseñar el mensaje bueno: "solo puedes
      // corregir tildes y mayúsculas". Cualquier otro error es un fallo de verdad.
      throw new HttpsError("failed-precondition", "slug-changed");
    }

    // Solo `name`. `dishSlug` ni se menciona: si un día alguien añade más campos aquí,
    // que tenga que pensárselo.
    await plateRef.update({ name });
    logger.info(`renamePlate ${plateId} por ${uid}: "${name}"`);
    return { renamed: true, name };
  }
);

/* ────────────────────────────────────────────────────────────────────────────
 * onReportCreated — cuenta las denuncias CONTRA UNA CUENTA
 *
 * ## Por qué hace falta un disparador, si las otras denuncias no lo necesitan
 *
 * Las de plato, valoración y comentario suben un `reportCount` en el propio documento,
 * desde el cliente y dentro de la misma transacción. Con una cuenta no se puede: ese
 * contador viviría en `users`, donde las reglas solo dejan al cliente tocar una lista
 * blanca de campos de perfil. Nada de moderación, igual que `banned` o `xp`.
 *
 * ## Por qué el recuento NO se guarda en `users`
 *
 * Porque añadir un campo al modelo `User` obliga a añadirlo también a la lista `hasOnly`
 * del `allow create`, y olvidarlo **tumba toda creación de cuentas**. Ya pasó en este
 * proyecto. Aquí no hace falta correr ese riesgo: el recuento se deja en `moderacion`,
 * una colección que el cliente no puede ni leer.
 *
 * ## Qué hace, y qué NO hace
 *
 * Cuenta y deja constancia. **No desactiva cuentas solo.** Con ~15 usuarios, un umbral
 * automático es sobre todo un arma: bastarían dos personas de acuerdo para echar a una
 * tercera. Desactivar sigue siendo manual, con `manageUser.js ban`.
 * ──────────────────────────────────────────────────────────────────────────── */
export const onReportCreated = onDocumentCreated(
  "reports/{reportId}",
  async (event) => {
    const snap = event.data;
    if (!snap) return;

    // Las denuncias de plato/valoración/comentario pasan por aquí también. Se distinguen
    // por el campo: solo las de cuenta traen `reportedUserId`.
    const denunciado: string | undefined = snap.get("reportedUserId");
    if (!denunciado) return;

    const denunciante: string | undefined = snap.get("reportedByUserId");
    if (!denunciante || denunciante === denunciado) {
      logger.warn(`onReportCreated ${event.params.reportId}: denunciante invalido`);
      return;
    }

    try {
      // Se cuenta consultando, no acumulando: así el número es siempre el real aunque
      // este disparador se reintente o se borre una denuncia con el Admin SDK. El id es
      // `{denunciante}_{denunciado}`, de modo que las denuncias ya son una por persona.
      const previas = await db.collection("reports")
        .where("reportedUserId", "==", denunciado)
        .limit(100)
        .get();
      const total = previas.size;

      await db.collection("moderacion").doc(denunciado).set({
        userId: denunciado,
        reportCount: total,
        lastReportAt: Date.now(),
        lastReportReason: String(snap.get("reason") || "").slice(0, 200),
      }, { merge: true });

      // El aviso va al log a propósito: con este parque, mirar los registros es más
      // rápido que montar un panel, y no hay que mantenerlo.
      logger.warn(
        `DENUNCIA DE CUENTA: ${denunciado} acumula ${total}. ` +
        `Ultima de ${denunciante}: "${String(snap.get("reason") || "").slice(0, 120)}". ` +
        `Revisar y, si procede: node scripts/manageUser.js ban ${denunciado}`
      );
    } catch (e) {
      logger.error(`onReportCreated ${event.params.reportId} fallo`, e);
    }
  }
);
