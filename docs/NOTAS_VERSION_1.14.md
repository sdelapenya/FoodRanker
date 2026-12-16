# Notas de la versión 1.14 (`versionCode 31`)

Redactadas para **quien instala la app desde Google Play**, no para el repo: van en la
ficha de Play, en los dos idiomas, y por eso hablan de lo que se nota al usarla y no de
commits ni de ficheros.

Límite de Play: **500 caracteres por idioma.**

---

## Castellano (`es-ES`)

```
Una repasada a fondo a todas las pantallas.

• Arreglado: al volver atrás en el paso 2 se perdía el plato sin preguntar.
• Arreglado: "Borrar todas" las notificaciones ya pide confirmación.
• Arreglado: pantallas que no se podían leer enteras ni usar con la letra grande.
• Arreglado: seguir a alguien podía fallar en silencio.
• Mejor contraste y modo oscuro.
• La búsqueda de personas ya encuentra por apellido y sin distinguir mayúsculas.
• Tu web o red social ya se ve en tu perfil.
```

(486 caracteres, límite 500)

---

## Inglés (`en-GB` / `en-US`)

```
A thorough pass over every screen.

• Fixed: going back on step 2 discarded your dish without asking.
• Fixed: "Clear all" notifications now asks for confirmation.
• Fixed: screens you could not read in full or use at larger text sizes.
• Fixed: following someone could fail silently.
• Better contrast and dark mode throughout.
• People search now finds by surname and ignores capitals.
• Your website or social link now shows on your profile.
```

(444 caracteres, límite 500)

---

## Lo que NO se menciona a propósito

- **El índice de Firestore y las reglas**: ya llegaron a los usuarios de la 1.13 el 13 de
  diciembre, porque son de servidor. No son novedad de esta versión.
- **El límite de 20 platos al día**: nunca estuvo activo en producción por el índice que
  faltaba, y ahora sí lo está. Es un cambio de comportamiento real, pero anunciar un
  límite que casi nadie puede rozar sólo invita a probarlo.
- **La pantalla de tendencias borrada**: llevaba desde junio sin puerta de entrada, así que
  ningún usuario la ha visto nunca. Anunciar que se quita algo que nadie podía abrir
  confunde más que informa.
