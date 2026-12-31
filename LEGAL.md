# Aviso legal y privacidad

Última actualización: 18 de diciembre de 2026.

## Qué es BalooTV

BalooTV es un proyecto gratuito y de código abierto. Este repositorio es el programa para Windows; hay también una app
para Android TV, Google TV y Fire TV ([BalooTV para la tele](https://github.com/balootvapp/balootv)) y otra para
móviles y tablets Android ([BalooTV para móvil](https://github.com/balootvapp/balootv-movil)). Es un reproductor y un
organizador: enseña fichas de películas y series, recuerda por dónde ibas y reproduce lo que conecta cada usuario.

## Qué no es

- No aloja, no guarda y no distribuye películas, series ni ningún otro contenido.
- No trae contenido ni enlaces, y ni el programa ni el repositorio recomiendan de dónde sacarlo. Recién instalado, el
  programa está vacío.
- No tiene servidores propios. Todo ocurre en el ordenador del usuario.

## Responsabilidad del usuario

El programa está pensado para contenido que es tuyo o que tienes derecho a ver. Lo que conectes es de terceros;
tú decides qué conectas y respondes del uso que hagas de ello, según la ley de tu país.

## Sin relación con terceros

BalooTV es un proyecto independiente y sin ánimo de lucro. No está afiliada a Nuvio, Trakt, SIMKL ni TMDB, ni tiene relación
con ningún servidor, addon, catálogo, fuente o proveedor de contenido, y ninguno de ellos la avala.

- Este producto usa la API de TMDB, pero no está respaldado ni certificado por TMDB.
- BalooTV usa Trakt para el historial y las listas, pero no está avalada ni certificada por Trakt. *BalooTV uses Trakt
  but is not endorsed or certified by Trakt.*
- BalooTV usa SIMKL para el historial y las listas, pero no está avalada ni certificada por SIMKL. *BalooTV uses SIMKL
  but is not endorsed or certified by SIMKL.*
- Las filas de Anime salen de AniList (anilist.co), que no respalda ni certifica BalooTV.
- Los saltos de intro y de créditos salen de IntroDB (introdb.app) y, en el anime, de AniSkip (aniskip.com), con las
  correspondencias de episodios de ARM (arm.haglund.dev) y AniList. Cuando ni AniSkip ni IntroDB tienen un episodio de
  anime, se pregunta a TheIntroDB (theintrodb.org), sin clave y gratis para aplicaciones sin ánimo de lucro. Ninguno
  respalda ni certifica BalooTV.
- La nota de IMDb, los premios y los episodios de las series llegan por Cinemeta, el catálogo público de Stremio, y los
  subtítulos de fuera, de OpenSubtitles (opensubtitles.com) por el servicio público de Stremio. Ninguno respalda ni
  certifica BalooTV.
- Las notas de Rotten Tomatoes, Metacritic, Trakt y Letterboxd de los carteles son datos de MDBList (mdblist.com) y solo
  se piden si añades tu clave. La media de varias webs la calcula BalooTV. Ni MDBList ni ninguna de esas webs respalda
  ni certifica BalooTV; sus nombres y logotipos son de sus dueños.

Los títulos, las carátulas y las marcas que aparecen en el programa pertenecen a sus dueños.

## Licencia

BalooTV está basada en [NuvioTV](https://github.com/NuvioMedia/NuvioTV) y se publica, como ella, con licencia
[GPL-3.0](LICENSE). Se ofrece tal cual, sin garantía de ningún tipo.

## Privacidad

En corto: BalooTV no recoge datos tuyos. No hay cuenta de BalooTV, ni anuncios, ni analítica, ni servidores del
proyecto a los que llegue nada.

**Qué se queda en tu ordenador.** Tus ajustes, por dónde ibas, tu lista y, cifrados para tu usuario de Windows, los
datos de acceso de lo que conectes y la sesión de Trakt o de SIMKL si la usas. Todo se guarda solo en tu ordenador, en la carpeta
`%APPDATA%\BalooTV`, y se borra al borrar esa carpeta.

**Con quién habla el programa.** Se conecta directamente, desde tu ordenador, con estos servicios. Como en cualquier conexión,
cada uno ve tu dirección IP y lo que le pides, y lo trata según su propia política:

- TMDB: carátulas y datos de las fichas.
- Cinemeta (el catálogo público de Stremio): la lista de episodios de las series, los premios y la nota de IMDb (en la ficha y, si lo activas, en los carteles).
- Trakt (opcional): solo si entras con tu cuenta. El programa lee y actualiza tu historial, tu progreso («Seguir viendo»)
  y tus listas. Puedes salir cuando quieras desde los ajustes del programa y retirar el permiso desde tu cuenta de Trakt.
- SIMKL (opcional): solo si entras con tu cuenta, en lugar de Trakt. El programa lee y actualiza tu historial, tu progreso
  («Seguir viendo») y tus listas. Puedes salir cuando quieras desde los ajustes del programa y retirar el permiso desde
  tu cuenta de SIMKL.
- MDBList (opcional): solo si añades tu clave. Se envían esa clave y los identificadores de los títulos que ves en
  pantalla, para recibir sus notas. La clave se guarda cifrada en tu ordenador y puedes quitarla cuando quieras.
- AniList: las listas de la pestaña Anime y, en series de anime, saber qué episodio es para los saltos (se envían
  los identificadores de la serie en AniList y la fecha de emisión del episodio).
- AniSkip (api.aniskip.com): en series de anime, los tramos de intro, resumen y créditos de cada episodio. Son datos que
  envían sus usuarios; no lleva clave. Se envían el identificador de MyAnimeList de la serie, el número del episodio y
  la duración del vídeo.
- ARM (arm.haglund.dev): en series de anime, relaciona el id de IMDb con los de AniList y MyAnimeList para poder pedir
  esos tramos a AniSkip. Se envía el identificador de IMDb de la serie.
- IntroDB: dónde están la intro, el resumen y los créditos de un episodio o una película, para saltarlos. Solo se
  envían el identificador de IMDb y, en una serie, los números del episodio.
- TheIntroDB (api.theintrodb.org): en series de anime, y solo si ni AniSkip ni IntroDB tienen el episodio, dónde están la
  intro, el resumen y los créditos. Se envían el identificador de IMDb, los números del episodio y la duración del vídeo.
- OpenSubtitles, por el servicio público de Stremio: subtítulos en castellano cuando el vídeo no los trae. Se envían
  el identificador de IMDb, los números del episodio y el nombre y el tamaño del fichero que suena, para encontrar
  los que casan con él.
- Lo que tú conectes: con tus propios datos de acceso; recibe la consulta de lo que quieres reproducir.
- GitHub: para comprobar si hay una versión nueva y descargarla.

Ninguno de esos datos pasa por el proyecto. Si esta política cambia, se actualiza este fichero y su fecha.

## Cómo pedir una retirada

BalooTV no aloja contenido, así que no puede retirar películas ni series: no las tiene. Lo que sí está en nuestra mano
es lo que publicamos: este repositorio y el propio programa (textos, imágenes, marcas).

Si crees que algo de eso vulnera tus derechos, abre una
[incidencia](https://github.com/balootvapp/balootv-escritorio/issues) con quién eres (y en nombre de quién actúas, si es el
caso), qué quieres que se retire y dónde está, y qué derecho tienes sobre ello. Lo revisamos y respondemos lo antes
posible. También puedes usar el [procedimiento de GitHub](https://docs.github.com/es/site-policy/content-removal-policies).

Si lo que quieres retirar lo ofrece un servicio de terceros, hay que pedírselo a quien lo aloja: BalooTV no tiene
control sobre ellos.

## Contacto

Fallos, propuestas y avisos: las [incidencias del repositorio](https://github.com/balootvapp/balootv-escritorio/issues).
