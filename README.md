# Locked In — Android (Kotlin + Jetpack Compose)

Port nativo de la app Expo (rama `feature-perfiles-publicos`). Usa el **mismo proyecto de Firebase**
(Auth email/contraseña, Firestore y Storage) y las **mismas reglas** (`firestore.rules` y
`storage.rules` no cambian), así que la versión Expo y esta conviven sobre los mismos datos.

> **Modo local (por ahora):** la app no usa Firebase. Cuentas, perfiles, logros, retos, metas y fotos
> se guardan en el teléfono (`db/local/`): las cuentas en SharedPreferences con la contraseña cifrada
> (SHA-256 con sal), los datos en `files/lockedin-db.json` y las fotos en `files/posts/`. Las clases de
> `db/local` imitan a las de Firebase, así que los models no cambiaron. Como es local, cada teléfono
> ve solo las cuentas creadas en él. Para volver a Firebase: descomenta las dependencias en
> `app/build.gradle.kts`, cambia los imports `com.lockedin.app.db.local.*` por los de `com.google.firebase`
> y restaura `Db.connect()`.

La interfaz usa el **diseño nuevo** aprobado en el canvas, igual al de la versión iOS: dock flotante
redondeado con el candado LiN al centro, perfil con la rueda de los 6 ejes, tarjetas de logro con
reacciones en pastilla y botón Retar, y esquinas redondeadas en todo. Los íconos son de
Material Icons (`material-icons-extended`) en lugar de emojis.

> ⚠️ Esta versión no se ha compilado (el entorno donde se escribió no tiene acceso a Gradle/Maven).
> Se revisó la sintaxis de todos los archivos; si Android Studio marca algún error, mándamelo.

## Arquitectura (la misma de Avante)

La estructura sigue los paquetes de `Website-Avante`, adaptados a una app móvil:

| Avante (Go)           | Locked In Android                 | Qué hace |
|-----------------------|-----------------------------------|----------|
| `main.go`             | `LockedInApp.kt`, `MainActivity.kt` | Arranque: conecta Firebase y la sesión |
| `db/db.go`            | `db/Firebase.kt`                  | Conexión global (`Db.firestore`, `Db.auth`, `Db.storage`) y helpers para leer documentos |
| `auth/session.go`     | `auth/Session.kt`                 | Sesión: usuario, perfil, seguidos, bloqueados, notificaciones sin leer |
| `models/*.go`         | `models/*.kt`                     | Entidades y acceso a datos (`Users`, `Posts`, `Challenges`, `Goals`, `Notifications`, `Moderation`, `Account`, `Communities`) |
| `storage/`            | `storage/Storage.kt`              | Fotos de logros en Firebase Storage |
| `reminders/scheduler.go` | `reminders/`                   | Recordatorio diario (AlarmManager + notificación) |
| `handlers/*.go`       | `handlers/*Handler.kt`            | ViewModels: conectan models con las pantallas |
| `templates/` + `static/` | `templates/`                   | Pantallas Compose (`screens/`), componentes (`components/`), tema (`theme/`) y navegación con dock |

Equivalencias con el código Expo:

- `context/AuthContext.tsx` → `auth/Session.kt` (estado) + `models/Users.kt` (escrituras).
- `lib/*.ts` → `models/*.kt` con los mismos nombres de funciones y la misma lógica de transacciones.
- `hooks/use-moderation.tsx`, `use-liked-posts.ts`, `useCheckIn` → `handlers/SharedHandlers.kt` y `handlers/ChallengesHandler.kt`.
- `src/app/*` (Expo Router) → `templates/Navigation.kt` (`Routes`, `Nav`, dock flotante) + `templates/screens/`.
- `constants/brand.ts` → `templates/theme/Theme.kt` (colores `C`, radios `R`, tipografía `T`, color e ícono de cada eje) + `models/Axes.kt` (ejes, niveles, frases).

## Pantallas

| Archivo | Pantallas |
|---------|-----------|
| `AuthScreens.kt` | Login, Registro, Bienvenida (propósito, ejes, comunidades) |
| `HomeScreens.kt` | Inicio, Detalle de logro, Notificaciones |
| `ExploreScreens.kt` | Explorar (Comunidades, Personas, Trending) y Feed de comunidad |
| `PublicarScreen.kt` | Publicar logro |
| `AvancesScreens.kt` | Avances (Metas, Retos, 6 Ejes), Nueva meta, Crear reto, Registrar avance, Detalle de reto |
| `PerfilScreens.kt` | Mi perfil (con edición), Perfil público, Ajustes |

## Configuración

1. En Firebase Console → Configuración del proyecto → **Agregar app Android** con el paquete
   `com.lockedin.app`.
2. Copia `local.properties.example` a `local.properties` y llena los valores de esa app Android
   (API key, App ID, sender ID, project ID y bucket). Es el equivalente al `.env` de Expo; no se sube a Git.
3. Abre la carpeta en Android Studio (Ladybug o más nuevo, JDK 17) y corre `app`.

No hace falta `google-services.json`: Firebase se inicializa a mano en `db/Firebase.kt` con esos valores.

## Diferencias con la versión Expo

- **Recorte de foto 4:3**: el selector de Android no recorta; la foto se reduce a 1600 px, se corrige
  la orientación EXIF y se sube como JPEG calidad 70.
- **Splash animado**: se usa el fondo negro del tema en lugar de la animación de `animated-icon`.
- **Invitaciones a retos**: el enlace es `lockedin://reto/{id}` y abre directo el detalle del reto.
- Versión web: no aplica.

## Permisos

- `POST_NOTIFICATIONS` (Android 13+): se pide al activar el recordatorio en Ajustes.
- `RECEIVE_BOOT_COMPLETED`: para volver a programar el aviso después de reiniciar el teléfono.
