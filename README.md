# CobreWash App

Aplicación móvil (Android/iOS) de **Lavandería El Cobre** para el seguimiento operativo de pedidos de ropa a lo largo del proceso de lavandería: recepción, lavado, secado, planchado y entrega (en tienda o a domicilio), con alertas de incidencias/retrasos y reporte de insumos. Comparte lógica de negocio con la app web mediante un módulo Kotlin Multiplatform.

> **Estado actual:** aplicación Android operativa e integrada con **Firebase Authentication** y **Firebase Data Connect (PostgreSQL)** del proyecto `lavanderia-el-cobre-16fd5`, compartiendo esquema y permisos con `CobreWash-web`, con soporte de trabajo sin conexión y sincronización automática ([`docs/sin-conexion.md`](docs/sin-conexion.md)). El objetivo iOS permanece en modo stub sin conexión a Firebase. Ver [`docs/COMPLIANCE.md`](docs/COMPLIANCE.md) para el mapeo de calidad y seguridad.

## Stack

- **Kotlin Multiplatform (KMP)** — lógica, modelos y UI compartidas (`commonMain` + `androidMain`)
- **Compose Multiplatform** — UI declarativa adaptada a móvil y tablet (10"+)
- **Firebase Auth + Firebase Data Connect** — autenticación, control de acceso por rol en servidor y sincronización con PostgreSQL
- **CameraX + ML Kit** — escaneo de QR de comandas/insumos y captura guiada de evidencia fotográfica de vehículos
- **MVVM + cola offline persistente** — `ViewModel`s con estado inmutable, caché de lectura y `WorkManager`
- **detekt** — análisis estático estricto (`config/detekt/detekt.yml`)

## Estructura del proyecto

```
androidApp/   # Punto de entrada Android (minSdk 26 / targetSdk 36)
iosApp/       # Punto de entrada iOS (stub)
shared/       # Código compartido (commonMain, androidMain, iosMain)
  ├─ data/         # Modelos, auth, repositorios Firebase Data Connect y cola offline
  └─ ui/           # Pantallas, componentes y tema
    ├─ screens/    # login, dashboard, detalle, produccion, vehiculos, reparto, insumos, avisos, escaner, configuracion
    └─ components/ # Componentes reutilizables (barra, hojas de vidrio, tarjetas, estado de sincronización)
docs/         # Documentación técnica: sin-conexion.md, inventario.md, avisos.md, vehiculos.md, COMPLIANCE.md
config/       # Configuración de herramientas (detekt y google-services CI)
```

## Requisitos

- JDK 17+
- Android Studio (Koala o superior) con plugin de Kotlin Multiplatform
- Para iOS: Xcode + macOS

## Cómo correr la app

- **Firebase Android:** descargar `google-services.json` desde la app Android con paquete `com.elcobre.lavanderiaelcobre` del proyecto `lavanderia-el-cobre-16fd5` y guardarlo en `androidApp/`. El archivo está excluido de Git. La configuración de `config/google-services.ci.json` solo permite comprobar la compilación en CI con `-PallowDemoFirebase=true`; no permite iniciar sesión.
- **Android:** `./gradlew :androidApp:assembleDebug` o usar el run widget del IDE
- **iOS:** abrir [`/iosApp`](./iosApp) en Xcode y ejecutar desde ahí

## Tests

- **Android:** `./gradlew :shared:testAndroidHostTest`
- **iOS:** `./gradlew :shared:iosSimulatorArm64Test`

## Flujo de trabajo / contribución

Este proyecto sigue un flujo de ramas `main` (producción) → `test` (integración) → `feature/xxx` / `fix/xxx` (trabajo diario), con commits en formato [Conventional Commits](https://www.conventionalcommits.org/). Nunca se hace push directo a `main`.

## Seguridad

Ver [`SECURITY.md`](SECURITY.md) para la política de reporte de vulnerabilidades.
