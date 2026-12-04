// SOLO LECTURA. Responde a una pregunta de producto concreta:
//
//   51 de 59 platos tienen un solo voto. ¿Es porque la gente NO COINCIDE en los mismos
//   locales (problema geografico), o porque SI coincide y aun asi no valora el plato del
//   otro (problema de producto, que si se arregla con codigo)?
//
// La diferencia decide en que se trabaja despues, asi que no se supone: se mide.
//
// Uso:  GOOGLE_APPLICATION_CREDENTIALS=adc_tmp.json node scripts/analizaCoincidencias.js

const admin = require("firebase-admin");
admin.initializeApp({
  credential: admin.credential.applicationDefault(),
  projectId: "foodranker-51270",
});
const db = admin.firestore();

(async () => {
  const [platesSnap, ratingsSnap, venuesSnap] = await Promise.all([
    db.collection("plates").get(),
    db.collection("ratings").get(),
    db.collection("venues").get(),
  ]);

  const venues = new Map();
  venuesSnap.docs.forEach((d) => venues.set(d.id, d.data()));

  // Por venue: quien publico ahi, quien valoro ahi, y los platos con su recuento.
  const porVenue = new Map();
  const dameVenue = (id) => {
    if (!porVenue.has(id)) {
      porVenue.set(id, { publican: new Set(), valoran: new Set(), platos: [] });
    }
    return porVenue.get(id);
  };

  const platePorId = new Map();
  platesSnap.docs.forEach((d) => {
    const p = d.data();
    platePorId.set(d.id, p);
    const vid = p.venueId;
    if (!vid) return;
    const v = dameVenue(vid);
    v.platos.push({ id: d.id, nombre: p.name, votos: p.totalRatings || 0 });
    // OJO: el autor del plato es `addedByUserId`, NO `userId` -- ese campo no existe en
    // `plates`. La primera version leia `userId` y contaba CERO autores siempre. El error
    // pasaba desapercibido porque al publicar se crea tambien la valoracion del autor, asi
    // que casi todos reaparecian por la otra via; solo se notaba en un autor cuya
    // valoracion ya no existe. Lo encontro Codex. Ver el modelo Plate.kt.
    if (p.addedByUserId) v.publican.add(p.addedByUserId);
  });

  let verificados = 0;
  ratingsSnap.docs.forEach((d) => {
    const r = d.data();
    if (r.verifiedAtVenue) verificados++;
    const p = platePorId.get(r.plateId);
    if (!p || !p.venueId) return;
    if (r.userId) dameVenue(p.venueId).valoran.add(r.userId);
  });

  // Red de seguridad: si el campo del autor vuelve a cambiar de nombre, que se vea.
  const sinAutor = platesSnap.docs.filter((d) => !d.get("addedByUserId")).length;
  if (sinAutor === platesSnap.size && platesSnap.size > 0) {
    console.error("AVISO: NINGUN plato tiene `addedByUserId`. ¿Ha cambiado el campo?");
  }

  console.log("== GLOBAL ==");
  console.log("  platos: " + platesSnap.size + "   valoraciones: " + ratingsSnap.size +
              "   locales: " + venuesSnap.size);
  console.log("  valoraciones marcadas 'verificadas en el local': " + verificados +
              " de " + ratingsSnap.size);

  // La pregunta del millon.
  let venuesConVariosUsuarios = 0;
  let platosHuerfanosEnVenueCompartido = 0;
  const compartidos = [];

  for (const [vid, v] of porVenue) {
    const gente = new Set([...v.publican, ...v.valoran]);
    if (gente.size >= 2) {
      venuesConVariosUsuarios++;
      const unVoto = v.platos.filter((p) => p.votos <= 1);
      platosHuerfanosEnVenueCompartido += unVoto.length;
      compartidos.push({
        nombre: (venues.get(vid) || {}).name || vid,
        ciudad: (venues.get(vid) || {}).city || "?",
        personas: gente.size,
        platos: v.platos.length,
        conUnVoto: unVoto.length,
      });
    }
  }

  console.log("\n== LA PREGUNTA ==");
  console.log("  locales con 2+ personas distintas (publicando o valorando): " +
              venuesConVariosUsuarios + " de " + porVenue.size);
  console.log("  platos con 0-1 votos EN ESOS locales compartidos: " +
              platosHuerfanosEnVenueCompartido);
  if (compartidos.length) {
    console.log("\n  Detalle:");
    compartidos
      .sort((a, b) => b.personas - a.personas)
      .forEach((c) => console.log("   - " + c.nombre + " (" + c.ciudad + "): " +
        c.personas + " personas, " + c.platos + " platos, " + c.conUnVoto + " con 0-1 votos"));
  }

  // Reparto por ciudad: cuantas personas distintas hay en cada una.
  const porCiudad = new Map();
  for (const [vid, v] of porVenue) {
    const ciudad = ((venues.get(vid) || {}).city || "?").trim();
    if (!porCiudad.has(ciudad)) {
      porCiudad.set(ciudad, { locales: 0, platos: 0, gente: new Set() });
    }
    const c = porCiudad.get(ciudad);
    c.locales++;
    c.platos += v.platos.length;
    [...v.publican, ...v.valoran].forEach((u) => c.gente.add(u));
  }

  console.log("\n== POR CIUDAD ==");
  [...porCiudad.entries()]
    .sort((a, b) => b[1].platos - a[1].platos)
    .forEach(([ciudad, c]) => console.log("  " + ciudad + ": " + c.locales + " locales, " +
      c.platos + " platos, " + c.gente.size + " personas distintas"));

  process.exit(0);
})().catch((e) => { console.error("FALLO: " + e.message); process.exit(1); });
