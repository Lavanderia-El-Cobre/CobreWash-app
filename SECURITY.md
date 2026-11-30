# Seguridad — Lavandería El Cobre (CobreWash App)

Este documento resume las prácticas de **secure coding**, **gestión de secretos** y **endurecimiento** aplicadas en la app Android/KMP. Complementa [`docs/COMPLIANCE.md`](docs/COMPLIANCE.md).

> **Estado actual:** app Android conectada a **Firebase Authentication**, **Firebase Data Connect (PostgreSQL)** y la API autenticada de evidencias de `https://www.lavanderiaelcobrespa.com`.

---

## 1. Gestión de secretos

Ningún secreto o credencial productiva se almacena en el repositorio. `.gitignore` excluye:

- `local.properties`, `keystore.properties`, `secrets.properties`
- `androidApp/google-services.json`, `GoogleService-Info.plist`
- `*.keystore`, `*.jks`, `*.p12`

La tarea Gradle `validateFirebaseConfiguration` (en `androidApp/build.gradle.kts`) detiene la compilación si `androidApp/google-services.json` no corresponde al proyecto `lavanderia-el-cobre-16fd5` (salvo en CI explícito con `-PallowDemoFirebase=true`).

## 2. Autenticación y autorización

- **Firebase Auth real:** no se almacenan contraseñas en texto plano ni en `SharedPreferences`.
- **Control de intentos:** bloqueo progresivo local tras 5 intentos fallidos (`IntentosIngreso.kt`) y mensajes genéricos sin enumeración de cuentas.
- **Revalidación de sesión:** `VigilanciaCuenta` consulta periódicamente `GetMiPerfil` (`SERVER_ONLY`) y cierra sesión inmediatamente si la cuenta fue desactivada o cambió de rol.
- **Autorización en servidor:** todas las operaciones Data Connect validan `auth.uid`, `activo == true` y rol mediante `@check` en PostgreSQL. Las fotos de vehículos se envían con encabezado `Authorization: Bearer <ID Token>` hacia `/api/inspecciones/[id]/fotos/[fotoId]`.

## 3. Endurecimiento Android

- `android:allowBackup="false"` — impide respaldo automático de caché y cola local.
- `android:usesCleartextTraffic="false"` — exige HTTPS/TLS en todo el tráfico de red.
- `FLAG_SECURE` en vistas protegidas (`PantallaProtegida.android.kt`) — bloquea capturas/miniaturas de pantalla en tareas recientes.
- `isMinifyEnabled = true` (R8) en builds `release`.
- Limpieza de `SesionPersistente`, `CacheLectura` y archivos temporales de evidencia al cerrar sesión.
- Persistencia atómica (`.tmp` → `renameTo`) e idempotencia por UUID (`OperacionMovil`) para evitar pérdida o duplicación de registros sin conexión.

## 4. Reporte de vulnerabilidades

Reportar cualquier hallazgo de seguridad de forma privada al equipo responsable (**CobreTech**) sin abrir issues públicos con detalles explotables.
