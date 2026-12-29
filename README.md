# null-cart

Lista de compras y control de presupuesto con soporte multimoneda y búsqueda difusa para Android (`Cart`).

## Especificaciones

- **Application ID**: `com.nulldnx.carrito`
- **Versión**: `1.0.0` (`versionCode = 1`)
- **SDK**: `minSdk 21` / `targetSdk 34` / `compileSdk 34`
- **Lenguaje**: Kotlin

## Características

- Gestión local de artículos con SQLite (`CartDbHelper.kt`) y control de presupuesto.
- Selección de moneda por artículo y conversión con `RateRepository.kt`.
- Búsqueda en tiempo real con coincidencia por prefijo y tolerancia a errores (`FuzzySearch.kt`).
- Formateo de precios con separadores de miles.

## Compilación

```bash
./gradlew assembleDebug
```
