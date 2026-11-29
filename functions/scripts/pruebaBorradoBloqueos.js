/**
 * Ejercita `limpiarBloqueosDeUsuario`, el paso que le faltaba a `deleteUserAccount`.
 *
 * ## Por que hace falta
 *
 * `deleteUserAccount` borraba `users/{uid}` y la cuenta de Auth, pero **en Firestore
 * borrar un documento NO borra sus subcolecciones**. Quedaban vivas `bloqueados`,
 * `bloqueadoPor` y `dispositivos` colgando de un documento inexistente.
 *
 * Y el bloqueo tiene DOS puntas. La que de verdad se nota no es la del que se va, que
 * queda invisible, sino **la del que se queda**: si B bloqueo a A y A se da de baja, a B
 * le queda en su lista de "Usuarios bloqueados" una entrada de una cuenta que ya no
 * existe, y no la puede quitar nadie -- su propio cliente no sabe de quien es.
 *
 * Por eso la prueba mira SIEMPRE los dos perfiles. Comprobar solo el del borrado habria
 * dado verde con el fallo dentro.
 *
 * ## Que NO cubre
 *
 * Ejercita las dos piezas de limpieza (`limpiarBloqueosDeUsuario` y
 * `borrarDispositivosDeUsuario`), **no el callable `deleteUserAccount` entero**: eso
 * pediria tambien el emulador de Functions y de Auth, y el borrado de la cuenta de Auth
 * no se prueba aqui. Que los pasos del callable y los del script de reintentos sigan
 * cuadrando lo vigila `tools/rules/check_pasos_borrado.py`.
 *
 * ## Como se usa
 *
 *   export JAVA_HOME='C:\\Users\\User\\.jdks\\ms-21.0.9'   # ruta Windows, no POSIX
 *   npx firebase-tools emulators:start --only firestore --project demo-foodranker
 *   cd functions && npm run build && node scripts/pruebaBorradoBloqueos.js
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

const QUE_SE_VA = "pruebaBajaA";
const QUE_SE_QUEDA = "pruebaQuedaB";
const TERCERO = "pruebaQuedaC";
const TODOS = [QUE_SE_VA, QUE_SE_QUEDA, TERCERO];

let fallos = 0;
function anota(nombre, ok, detalle) {
  if (!ok) fallos++;
  console.log("  " + (ok ? "OK " : "MAL") + "  " + nombre + (detalle ? "  -- " + detalle : ""));
}

const usuario = (uid) => db.collection("users").doc(uid);
const hay = async (uid, sub, id) => (await usuario(uid).collection(sub).doc(id).get()).exists;

async function bloquea(quien, aQuien) {
  // Las dos puntas, igual que las deja `onBloqueoEscrito` en produccion.
  await usuario(quien).collection("bloqueados").doc(aQuien).set({ creadoEn: Date.now() });
  await usuario(aQuien).collection("bloqueadoPor").doc(quien).set({ creadoEn: Date.now() });
}

async function limpia() {
  for (const uid of TODOS) {
    for (const sub of ["bloqueados", "bloqueadoPor", "dispositivos"]) {
      const s = await usuario(uid).collection(sub).get();
      for (const d of s.docs) await d.ref.delete();
    }
    await usuario(uid).delete();
  }
}

async function main() {
  console.log("\nEmulador " + HOST + ", proyecto " + process.env.GCLOUD_PROJECT + "\n");
  await limpia();

  for (const uid of TODOS) await usuario(uid).set({ name: uid });

  // A bloqueo a B. C bloqueo a A. Asi se cubren los dos sentidos en la misma pasada.
  await bloquea(QUE_SE_VA, QUE_SE_QUEDA);
  await bloquea(TERCERO, QUE_SE_VA);
  await usuario(QUE_SE_VA).collection("dispositivos").doc("instalacion1")
    .set({ token: "tok-abc", plataforma: "android" });
  await usuario(QUE_SE_QUEDA).collection("dispositivos").doc("instalacion2")
    .set({ token: "tok-def", plataforma: "android" });

  // Antes de nada, que el montaje sea el que creemos. Sin esto, un verde podria venir
  // de que no habia nada que borrar.
  anota("montaje: A tiene a B en bloqueados", await hay(QUE_SE_VA, "bloqueados", QUE_SE_QUEDA));
  anota("montaje: C tiene a A en bloqueados", await hay(TERCERO, "bloqueados", QUE_SE_VA));

  await fns.limpiarBloqueosDeUsuario(QUE_SE_VA);

  // Lo del que se va.
  anota("A se queda sin lista de bloqueados",
    (await usuario(QUE_SE_VA).collection("bloqueados").get()).empty);
  anota("A se queda sin lista de bloqueadoPor",
    (await usuario(QUE_SE_VA).collection("bloqueadoPor").get()).empty);

  // Lo que de verdad importa: los perfiles que SIGUEN existiendo.
  anota("a B no le queda el espejo de A  (el que no se ve)",
    !(await hay(QUE_SE_QUEDA, "bloqueadoPor", QUE_SE_VA)));
  anota("a C no le queda A en SU lista de bloqueados  (el que SI se ve)",
    !(await hay(TERCERO, "bloqueados", QUE_SE_VA)));

  // Y que no se haya llevado por delante lo de los demas.
  anota("el dispositivo de B sigue intacto", await hay(QUE_SE_QUEDA, "dispositivos", "instalacion2"));
  anota("el perfil de C sigue existiendo", (await usuario(TERCERO).get()).exists);

  // Los tokens, que son la parte de DATO PERSONAL. Van en su propio paso de
  // `deleteUserAccount`, asi que hay que ejercitarlos aparte: probar solo el helper de
  // bloqueos dejaba el token sin cubrir, y es lo que el borrado promete eliminar.
  anota("montaje: A tenia un token guardado", await hay(QUE_SE_VA, "dispositivos", "instalacion1"));
  await fns.borrarDispositivosDeUsuario(QUE_SE_VA);
  anota("a A se le borra el token FCM", !(await hay(QUE_SE_VA, "dispositivos", "instalacion1")));
  anota("y el de B sigue sin tocarse", await hay(QUE_SE_QUEDA, "dispositivos", "instalacion2"));

  // Un usuario sin bloqueos no debe reventar.
  await fns.limpiarBloqueosDeUsuario(TERCERO);
  anota("un usuario sin bloqueos no falla", true);

  await limpia();
  console.log("\n  " + (fallos === 0 ? "TODO BIEN" : fallos + " FALLO(S)") + "\n");
  process.exit(fallos ? 1 : 0);
}

main().catch(function (e) { console.error(e); process.exit(1); });
