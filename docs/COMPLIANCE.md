# Cumplimiento y estándares — Lavandería El Cobre (CobreWash App)

Mapeo del proyecto móvil a estándares internacionales de **calidad** y **seguridad**.

> **Aviso honesto:** este documento es un mapeo técnico de controles implementados, no un certificado formal.
> Una certificación (p. ej. ISO/IEC 27001) requiere auditoría externa continua.

**Estado actual (Android):** integrado en producción con **Firebase Authentication** y **Firebase Data Connect (PostgreSQL)** del proyecto `lavanderia-el-cobre-16fd5`, compartiendo esquema, reglas de rol y auditoría con `CobreWash-web`. El objetivo iOS permanece en modo stub.

---

## 1. ISO/IEC 25010 — Calidad del producto de software

| Característica | Estado actual | Controles implementados |
|---|---|---|
| **Adecuación funcional** | ✅ Implementada | Flujos reales de login, seguimiento por etapas, QR, incidencias, conteos de inventario, avisos y bitácora de vehículos |
| **Eficiencia de desempeño** | ✅ Adecuada | Compose Multiplatform con estado inmutable, paginación remota de 50 registros y caché local de lectura |
| **Compatibilidad** | ✅ Android 8.0+ | `minSdk = 26` (supera Android 9 / API 28), `compileSdk = 36`, `targetSdk = 36` |
| **Usabilidad** | ✅ Alta | Layout adaptativo móvil/tablet (10"+), targets `>= 52 dp`, alto contraste y manejo de errores legible |
| **Fiabilidad** | ✅ Verificada | Cola offline atómica (`.tmp` → `renameTo`), idempotencia por UUID en servidor, `WorkManager` y 170 pruebas unitarias |
| **Seguridad** | ✅ Aplicada | Firebase Auth, `@auth`/`@check` en Data Connect, `FLAG_SECURE`, `allowBackup=false`, `usesCleartextTraffic=false`, R8 en release |
| **Mantenibilidad** | ✅ Alta | Arquitectura modular (`:androidApp`, `:shared`), MVVM, KDoc y `detekt` con 0 alertas como *quality gate* |
| **Portabilidad** | 🟡 Android activo | Lógica compartida en `commonMain`; adaptadores iOS en stub pendientes de SDK Firebase nativo |

## 2. OWASP MASVS v2 — Seguridad de app móvil

| Grupo MASVS | Estado actual | Implementación verificada |
|---|---|---|
| **MASVS-STORAGE** | ✅ Aplicado | No persiste contraseñas; `allowBackup="false"`; caché de lectura (`CacheLectura`) y evidencias temporales se limpian al cerrar sesión |
| **MASVS-CRYPTO** | ✅ Aplicado | Sin criptografía casera; sesiones, firmas JWT y transporte delegados a Firebase Auth y TLS |
| **MASVS-AUTH** | ✅ Aplicado | Firebase Auth real (`signInWithEmailAndPassword`), verificación de correo, bloqueo progresivo tras 5 fallos, y revalidación de perfil (`GetMiPerfil`, `VigilanciaCuenta`) |
| **MASVS-NETWORK** | ✅ Aplicado | `usesCleartextTraffic="false"`; todas las llamadas a Data Connect y evidencias usan HTTPS con token `Bearer` |
| **MASVS-PLATFORM** | ✅ Aplicado | `FLAG_SECURE` en pantallas protegidas (`PantallaProtegida.android.kt`); permisos acotados a cámara, red y notificaciones |
| **MASVS-CODE** | ✅ Aplicado | `validateFirebaseConfiguration` bloquea builds sin `google-services.json` real; R8 activado en release; dependencias fijadas en `libs.versions.toml` |
| **MASVS-RESILIENCE** | 🟡 Básico | Ofuscación R8 en release; idempotencia y validación de reloj monotónico para operaciones offline |

## 3. Reglas de seguridad en servidor (Firebase Data Connect / PostgreSQL)

La app móvil comparte exactamente el mismo conector PostgreSQL que `CobreWash-web`. Ninguna autorización crítica depende solo de la UI:

- **Autenticación obligatoria:** operaciones operativas declaradas con `@auth(level: USER)`.
- **Autorización por rol en BD:** cada consulta y mutación valida `usuario.activo == true` y `rol.nombre` mediante `@check` contra PostgreSQL (`operario`, `admin`, `recepcionista`, `repartidor`).
- **Transiciones atómicas e idempotentes:** `CompletarEtapaComandaMovil`, `RegistrarConteoInventarioMovil`, `RegistrarSalidaFlotaMovil` y `RegistrarRetornoFlotaMovil` usan `@transaction`, `idOperacion` UUID único y validación de ventana temporal.
- **Evidencias fotográficas:** `storage.rules` bloquea todo acceso directo del cliente; subida y descarga pasan por `/api/inspecciones/[id]/fotos/[fotoId]` con verificación de ID token y pertenencia de rol.

## 4. Documentación técnica relacionada

- [Trabajo sin conexión y sincronización](sin-conexion.md)
- [Conteos de inventario y QR](inventario.md)
- [Comunicación interna y avisos](avisos.md)
- [Control de vehículos y evidencias](vehiculos.md)
- [Prácticas de seguridad](../SECURITY.md)
