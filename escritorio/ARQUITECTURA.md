# Arquitectura del programa de Windows

`:escritorio` es Compose Desktop sobre JDK 21, paquete `app.balootv.escritorio`. Usa `:cerebro` (Kotlin/JVM puro, el motor
que comparte con la app del móvil) **sin cambios**. Sin inyección de dependencias: se montan a mano en `Aplicacion.kt`.

Paquetes:

- `datos/`: dónde guarda y cómo. `FicheroJson` (escritura por fichero temporal), `AlmacenCifrado` con DPAPI de Windows
  (`Cifrador`: solo este usuario de este PC puede descifrar), `Carpetas`, `Ajustes`, `Puntos` (por dónde ibas).
- `reproductor/`: mpv (`libmpv-2.dll`) cargado con JNA (`Mpv`, `MotorMpv`), el vídeo en su ventana (`VentanaVideo`) y los
  controles de Compose encima (`PantallaReproductor`), pistas (`PistasMpv`) y `SeguimientoLocal`. `Controlador` lleva
  la reproducción; sus avisos a la cuenta (empezar, pausar, parar) pasan por `AvisosEnOrden`, una sola cola para todo
  el programa, de uno en uno y por orden de llegada.
- `inicio/`: portado de la tele. Inicio (`FilasInicio`, `RepositorioInicio`), Seguir viendo, Mi lista y el historial
  local. Las filas de Películas, Series y Anime (`Catalogo`, `ConfigCatalogo`, `OpcionesAvanzadas`) viven desde la
  1.0.6 en `:cerebro` (`catalogo/`), compartidas con el móvil. `OpcionesAvanzadas` son las opciones de Catálogo en
  Ajustes, siempre a la vista (ya no hay interruptor de modo avanzado); quien lo tenía apagado vuelve a lo de siempre
  una sola vez con `Ajustes.sinModoAvanzado`, al leer `ajustes.json`. Los resúmenes de la lista de Ajustes salen de
  `cerebro/.../ajustes/ResumenAjustes.kt` (`SeccionAjustes`, `ResumenAjustes`) y los créditos de `CreditosBalooTV`.
- `trakt/`: cliente, vinculación por código, repositorio y `SeguimientoTrakt` (avisos al ver).
- `simkl/`: la otra cuenta, en lugar de Trakt (una a la vez), sobre el cliente de `:cerebro` (`simkl/`): vinculación,
  almacén, repositorio, `SeguimientoSimkl` y `HistorialSimkl` (lo visto, en `simkl-historial.json`, bajado solo si
  cambian las actividades), con el que el Inicio saca «Seguir viendo», «Para ti» y «Porque viste» con la lógica
  común de `cerebro/inicio/`.
- `episodios/`: Cinemeta, la numeración de las fuentes. `tmdb/`: notas y datos para el motor de fuentes.
- `ficha/` (y `ui/ficha/`): película y serie (Reproducir, Cambiar fuente, Mi lista, episodios, saga, Más como esta y
  «Dirección y reparto», con la pantalla de cada persona). La lista de
  «Cambiar fuente» (`ui/componentes/ListaDeFuentes.kt`, en la ficha y en el reproductor) se arma en `:cerebro`. Windows
  usa el mismo tope de 80 Mbps que el móvil. `desarrollo/MedirFuentes.kt` es la herramienta `medirFuentes`.
- `actualizador/`: mira `releases/latest` de `balootvapp/balootv-escritorio` y baja `BalooTV-escritorio.msi`.
- `ui/`: barra de pestañas, pantallas, bienvenida, Ajustes, tema y componentes. Modelo de UI propio: `modelo/Tarjeta`.

Dónde guarda: `%APPDATA%\BalooTV` el programa instalado y `%APPDATA%\BalooTV-dev` el de desarrollo (nunca se mezclan).
Ficheros: `puntos.json` (por dónde vas), `vistos.json` (historial local), `mi-lista.json` (Mi lista y cambios sin subir),
`inicio.json` (el Inicio de hoy), `trakt-pendientes.json` (vistos sin subir a Trakt), `historial-por-quitar.json` (lo quitado del Historial que Trakt aún no sabe), `ajustes.json`, y los secretos
(servicio y su clave, fuentes, sesión de Trakt o de SIMKL) cifrados, uno por fichero `.dat`. Con SIMKL, además,
`simkl-historial.json`.

El `.msi` lo hace jpackage a través del plugin de Compose (`packageMsi`); la versión sale de `versionEscritorio` en
`escritorio/build.gradle.kts`.
