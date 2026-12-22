# Locked In — Android (Kotlin + Jetpack Compose)

Port nativo de la app Expo (rama `feature-perfiles-publicos`). Los datos viven en **Appwrite Cloud**
(proyecto "Locked-In"): cuentas, tablas, fotos (bucket `fotos`) y tiempo real.

> **Capa de datos (`db/remote/`):** habla con Appwrite por REST y WebSocket con OkHttp, sin SDK. Sus
> clases conservan la forma de las de Firebase (`Db.firestore.collection(...)`, `Timestamp`,
> `FieldValue`...), así que los models no cambiaron. `Tables.kt` traduce cada ruta tipo Firestore a una
> tabla de Appwrite. Los contadores (likes, comentarios, participantes) los mantiene la función
> `contadores` del servidor.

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
| `main.go`             | `LockedInApp.kt`, `MainActivity.kt` | Arranque: conecta Appwrite y la sesión |
| `db/db.go`            | `db/Firebase.kt`                  | Conexión global (`Db.firestore`, `Db.auth`, `Db.storage`) y helpers para leer documentos |
| `auth/session.go`     | `auth/Session.kt`                 | Sesión: usuario, perfil, seguidos, bloqueados, notificaciones sin leer |
| `models/*.go`         | `models/*.kt`                     | Entidades y acceso a datos (`Users`, `Posts`, `Challenges`, `Goals`, `Notifications`, `Moderation`, `Account`, `Communities`) |
| `storage/`            | `storage/Storage.kt`              | Fotos de logros en Appwrite Storage (bucket `fotos`) |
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

1. Corre una vez `setup_appwrite.py` (carpeta `appwrite-setup`): crea la base `lockedin`, las tablas,
   el bucket `fotos` y la función `contadores`. Se puede volver a correr sin problema.
2. Copia `local.properties.example` a `local.properties` y pon tu `sdk.dir`. El endpoint y el ID del
   proyecto ya vienen por defecto; solo cámbialos si usas otro proyecto.
3. Abre la carpeta en Android Studio (Ladybug o más nuevo, JDK 17) y corre `app`.

## Diferencias con la versión Expo

- **Recorte de foto 4:3**: el selector de Android no recorta; la foto se reduce a 1600 px, se corrige
  la orientación EXIF y se sube como JPEG calidad 70.
- **Splash animado**: se usa el fondo negro del tema en lugar de la animación de `animated-icon`.
- **Invitaciones a retos**: el enlace es `lockedin://reto/{id}` y abre directo el detalle del reto.
- Versión web: no aplica.

## Permisos

- `POST_NOTIFICATIONS` (Android 13+): se pide al activar el recordatorio en Ajustes.
- `RECEIVE_BOOT_COMPLETED`: para volver a programar el aviso después de reiniciar el teléfono.
