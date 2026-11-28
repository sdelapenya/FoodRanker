/**
 * Ejercita `awardXP`, que no tenia ninguna prueba y es por donde pasa TODO el XP.
 *
 * ## Por que hacia falta
 *
 * El 2026-11-28, investigando 13 cuentas de Auth sin documento en Firestore, se vio que
 * `awardXP` se sale en silencio cuando el usuario no existe (`if (!snap.exists) return`).
 * Eso esta bien --no hay a quien sumarle nada-- pero el log de exito estaba FUERA de la
 * transaccion y se escribia igual: dejaba un `XP +15 -> uid` cuando no se habia concedido
 * nada. **El unico log que mirarias para diagnosticar una perdida de XP decia lo
 * contrario de lo que pasaba.**
 *
 * Al arreglarlo hubo que cambiar lo que devuelve la transaccion, y ahi se vio lo otro:
 * las tres pruebas del emulador pasaban igual, porque **ninguna comprobaba que el XP se
 * concediera**. Pasar no era senal de nada. Esta cubre el camino.
 *
 * ## Como se usa
 *
 *   export JAVA_HOME=/c/Users/User/.jdks/ms-21.0.9   # firebase-tools ya NO admite Java < 21
 *   npx firebase-tools emulators:start --only firestore --project demo-foodranker
 *   cd functions && npm run build && node scripts/pruebaXp.js
 */
"use strict";

const HOST = process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8080";
if (!/^(127\.0\.0\.1|\[::1\]|localhost):\d+$/.test(HOST)) {
  console.error('FIRESTORE_EMULATOR_HOST apunta a "' + HOST + '", que no es loopback.');
  console.error("Abortado: esto solo corre contra un emulador local.");
  process.exit(2);
}
process.env.FIRESTORE_EMULATOR_HOST = HOST;
process.env.GCLOUD_PROJECT = process.env.GCLOUD_PROJECT || "demo-foodranker";
if (!/^demo-/.test(process.env.GCLOUD_PROJECT)) {
  console.error('GCLOUD_PROJECT es "' + process.env.GCLOUD_PROJECT + '", sin prefijo demo-.');
  console.error("Abortado: usa un proyecto demo-* para que no pueda tocar nada real.");
  process.exit(2);
}

const fns = require("../lib/index.js");
const admin = require("firebase-admin");
const db = admin.firestore();

const QUIEN = "pruebaXpUsuario";
const NADIE = "pruebaXpFantasma";
const SEMILLA = "seedLoQueSea";

let fallos = 0;
function anota(nombre, ok, detalle) {
  if (!ok) fallos++;
  console.log("  " + (ok ? "OK " : "MAL") + "  " + nombre + (detalle ? "  -- " + detalle : ""));
}

const usuario = (uid) => db.collection("users").doc(uid);
const avisos = (uid) => db.collection("notifications").doc(uid).collection("items");

async function limpia() {
  for (const uid of [QUIEN, NADIE, SEMILLA]) {
    await usuario(uid).delete();
    const s = await avisos(uid).get();
    for (const d of s.docs) await d.ref.delete();
  }
}

async function xpDe(uid) {
  const d = await usuario(uid).get();
  return d.exists ? (d.get("xp") || 0) : null;
}

async function main() {
  console.log("\nEmulador " + HOST + ", proyecto " + process.env.GCLOUD_PROJECT + "\n");
  await limpia();

  // 1. El camino feliz, que es el que ninguna prueba cubria.
  await usuario(QUIEN).set({ name: "Quien", xp: 100, level: 1 });
  await fns.awardXP(QUIEN, 15);
  anota("suma el XP a un usuario que existe", (await xpDe(QUIEN)) === 115,
    "xp = " + (await xpDe(QUIEN)));

  // 2. Y lo acumula, no lo pisa.
  await fns.awardXP(QUIEN, 10);
  anota("acumula en llamadas sucesivas", (await xpDe(QUIEN)) === 125,
    "xp = " + (await xpDe(QUIEN)));

  // 3. Negativo: lo usa revertAuthorXP al borrar un plato. Con suelo en 0.
  await fns.awardXP(QUIEN, -1000);
  anota("un negativo grande deja el XP en 0, nunca por debajo", (await xpDe(QUIEN)) === 0,
    "xp = " + (await xpDe(QUIEN)));

  // 4. Sin documento NO se crea nada y no revienta. Es el caso que destapo todo esto:
  //    una cuenta de Auth sin perfil en Firestore.
  await fns.awardXP(NADIE, 50);
  anota("a un usuario sin documento no le crea uno ni falla",
    (await usuario(NADIE).get()).exists === false);

  // 5. Los usuarios sembrados estan excluidos a proposito.
  await usuario(SEMILLA).set({ name: "Semilla", xp: 0, level: 1 });
  await fns.awardXP(SEMILLA, 99);
  anota("no da XP a los usuarios 'seed*'", (await xpDe(SEMILLA)) === 0,
    "xp = " + (await xpDe(SEMILLA)));

  // 6. Al subir de nivel deja aviso, con id determinista para no acumular duplicados.
  await usuario(QUIEN).set({ name: "Quien", xp: 0, level: 1 });
  await fns.awardXP(QUIEN, 5000);
  const subida = await avisos(QUIEN).where("type", "==", "level_up").get();
  anota("al subir de nivel deja un aviso", subida.size === 1, "avisos = " + subida.size);

  await limpia();
  console.log("\n  " + (fallos === 0 ? "TODO BIEN" : fallos + " FALLO(S)") + "\n");
  process.exit(fallos ? 1 : 0);
}

main().catch(function (e) { console.error(e); process.exit(1); });
