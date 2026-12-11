# SPEC: Procesamiento de PDFs en el backend

**Estado:** Aprobada (2026-11-12; primera aprobación el 2026-11-07) <!-- Borrador | En revisión | Aprobada -->

<!-- PARA LA PERSONA
Copia esta plantilla como SPEC.md en una carpeta de la funcionalidad.
Pide al agente que la complete contigo usando MOBILE_GUIDELINES.md.
SPEC.md define qué debe cumplirse; PLAN.md desarrolla cómo implementarlo;
TASKS.md organiza los pasos de ejecución.
-->

<!-- PARA EL AGENTE
- Lee las instrucciones del proyecto y MOBILE_GUIDELINES.md. Inspecciona el
  repositorio para comprobar el comportamiento actual. Si falta la guía, pide su ubicación.
- Completa esta spec con la persona: investiga lo comprobable y consulta las
  decisiones pendientes. Haz pocas preguntas por vez y actualiza las respuestas.
- No inventes requisitos ni exclusiones. Distingue propuestas de decisiones
  confirmadas y marca como PENDIENTE lo que aún no esté resuelto.
- Aplica las consideraciones mobile relevantes sin ampliar el alcance automáticamente.
- No incluyas diseño de clases, tablas, componentes, archivos o algoritmos:
  esos detalles pertenecen a PLAN.md. Sí registra restricciones explícitas del pedido.
- Mantén el documento breve y proporcional a la funcionalidad. Conserva los comentarios.
- Un documento completo no está aprobado automáticamente. Solicita aprobación
  antes de marcarlo como Aprobada. No implementes durante esta etapa.
-->

## Qué construimos y para quién

<!-- Qué necesidad resolvemos, quién tiene esa necesidad y qué podrá hacer.
Describe el objetivo en lenguaje de producto. -->

Cada PDF que la persona añade a un cuaderno se procesa en el servidor: se
extrae su texto, se divide en fragmentos y se guarda de forma que después se
pueda buscar por significado. La persona ve en el detalle del cuaderno si cada
fuente está pendiente, en proceso, lista o con error. Es el paso previo para
que el chat responda con el contenido real de los documentos, que llegará en
una funcionalidad posterior.

## Situación actual

<!-- Comportamiento actual relevante, limitación que queremos resolver y
comportamientos existentes que deben conservarse. No describas la arquitectura. -->

- La persona crea cuadernos y añade PDFs (máximo 20 fuentes, 20 MB cada una).
  Los archivos se guardan en Supabase, pero su contenido no se lee.
- No existe el backend FastAPI: solo hay un script de medición de memoria
  (`backend/scripts/memory_benchmark`).
- La pestaña Document muestra una tarjeta con el número de fuentes y el tamaño
  total, el botón "Add source" y el progreso de una subida. No hay una lista
  con cada fuente.
- El chat, el lector y Lab muestran contenido de ejemplo.
- Ya hay PDFs subidos antes de esta funcionalidad.
- Se conserva: crear cuadernos, añadir fuentes con sus límites y mensajes,
  cancelar una subida, la privacidad entre cuentas y el aspecto del diseño.

## Dentro del alcance

<!-- Requisitos concretos, con identificadores estables para vincularlos a
criterios, decisiones del plan y tareas. -->

- **RF-01:** Existe un backend FastAPI que procesa los PDFs: extrae el texto,
  lo divide en fragmentos y guarda cada fragmento con su representación para
  búsqueda semántica en Supabase, asociado a la fuente y a su dueño.
- **RF-02:** Al terminar de subir un PDF, la app pide al backend que lo
  procese. El procesamiento ocurre en segundo plano: la persona puede seguir
  usando la app mientras tanto.
- **RF-03:** Cada vez que la persona abre la app con sesión iniciada, la app
  pide al backend que procese todas sus fuentes que sigan pendientes. Esto
  incluye los PDFs subidos antes de esta funcionalidad y los procesamientos
  que se cortaron.
- **RF-04:** Cada fuente tiene un estado: Pendiente, Procesando, Lista o Error.
- **RF-05:** La pestaña Document muestra la lista de fuentes del cuaderno, con
  el nombre de cada archivo y su estado. El estado se actualiza solo mientras
  la pantalla está abierta, sin que la persona tenga que refrescar. La lista
  de Mis Cuadernos no cambia. El Figma no incluye esta lista: se construye con
  los componentes existentes del sistema de diseño.
- **RF-06:** Una fuente con Error muestra el motivo. Si el fallo es temporal
  (servidor o red), ofrece "Reintentar". Si el fallo es del archivo (sin texto
  extraíble, más de 100 páginas, no se pudo procesar tras varios intentos o el
  archivo ya no está disponible), no ofrece reintentar.
- **RF-07:** Solo se procesan PDFs de 100 páginas como máximo. Un PDF más
  largo termina en Error con ese motivo.
- **RF-08:** Solo el dueño de una fuente puede pedir su procesamiento y leer
  sus fragmentos. El backend comprueba la sesión de la persona en cada petición
  y no publica la documentación ni la descripción de su API.
- **RF-09:** El backend se despliega en Render Free con su configuración en el
  repositorio. La app usa la URL pública del backend, configurada fuera del
  código fuente.
- **RF-10:** Mientras la persona tiene visible el detalle de un cuaderno con
  alguna fuente Pendiente o Procesando, la app mantiene activo el servidor para
  que el procesamiento no se corte porque el servidor entre en reposo.
- **RF-11:** Una fuente cuyo procesamiento se corta varias veces seguidas
  (por ejemplo, porque el servidor se queda sin memoria con ese archivo)
  termina en Error y deja de bloquear al resto de fuentes.

## Fuera de alcance

<!-- Exclusiones acordadas, no deducidas por el agente. Si no hay exclusiones
adicionales, indícalo tras revisarlo con la persona. -->

- Chat real, recuperación de fragmentos para responder (RAG) y llamadas a Groq
  (decisión de la persona, 2026-11-06).
- Parámetros de Lab que afecten al backend.
- Ver el PDF real en la pestaña Document.
- Reconocimiento de texto en PDFs escaneados (OCR).
- Borrar o renombrar cuadernos y fuentes.
- Mostrar el estado del procesamiento en Mis Cuadernos.
- Procesar fuentes sin que la persona abra la app.
- Avisar con notificaciones cuando termina el procesamiento.

## Flujo de usuario

<!-- Cómo se inicia, qué hace el usuario y qué resultado obtiene.
Incluye pantallas afectadas, navegación y alternativas relevantes. -->

1. La persona sube un PDF (al crear un cuaderno o con "Add source"), como hasta ahora.
2. En la pestaña Document, la nueva fuente aparece en la lista como Pendiente
   y pasa a Procesando cuando el servidor empieza con ella.
3. La persona puede salir del detalle o usar otras pantallas; el procesamiento continúa.
4. Al terminar, la fuente pasa a Lista. Si falla, pasa a Error con el motivo.
   - Si el fallo es temporal, la persona toca "Reintentar" y la fuente vuelve a Pendiente.
5. Al abrir la app otro día, las fuentes que seguían pendientes o se cortaron
   se vuelven a procesar sin que la persona haga nada.

## Datos y reglas de negocio

<!-- Información que necesita el usuario, campos obligatorios, validaciones,
límites y reglas como duplicados u orden de presentación. Describe significado
y comportamiento, sin diseñar tablas, DTO, DAO ni almacenamiento. -->

- **Estado de la fuente:** Pendiente (esperando turno), Procesando, Lista o
  Error. Una fuente nueva o antigua sin procesar está Pendiente.
- **Motivo del error:** sin texto extraíble, más de 100 páginas, no se pudo
  procesar tras 3 intentos cortados, el archivo ya no está disponible, o error
  temporal del servidor. Solo el error temporal admite reintento.
- **Intentos:** cada vez que el servidor empieza a procesar una fuente cuenta
  como un intento. Si una fuente acumula 3 intentos que se cortaron sin
  terminar, pasa a Error "no se pudo procesar" en lugar de volver a la cola.
  "Reintentar" sobre un error temporal empieza la cuenta de nuevo.
- **Fragmento:** parte del texto de una fuente, con su orden dentro del
  documento y la página de la que procede, para poder citarla en el futuro.
  Pertenece a una sola fuente y a su dueño.
- El servidor procesa una sola fuente a la vez; las demás esperan en Pendiente.
- Procesar de nuevo una fuente (reintento o trabajo cortado) sustituye sus
  fragmentos anteriores: nunca quedan fragmentos duplicados ni a medias en una
  fuente Lista.
- Una fuente no se procesa dos veces a la vez, aunque se pida varias veces.
- Una fuente que quedó en Procesando porque el servidor se reinició se vuelve
  a procesar la próxima vez que se pida, dentro del límite de 3 intentos; no
  queda atascada ni bloquea la cola.
- Orden de la lista de fuentes: por fecha de subida, de la más antigua a la más reciente.
- Los textos de estado y motivo están traducidos a inglés y español.

## Comportamiento mobile y casos alternativos

<!-- Adapta la tabla usando MOBILE_GUIDELINES.md. Añade escenarios relevantes.
Marca No aplica con su motivo cuando corresponda. No presupongas soporte offline
ni conservación de todo el estado. Expresa resultados, no mecanismos técnicos. -->

| Situación | Comportamiento esperado |
| --- | --- |
| Carga o acción en curso | Las fuentes en Pendiente o Procesando lo indican con texto, no solo con color o animación. La app sigue respondiendo. |
| Sin datos | No aplica: un cuaderno siempre tiene al menos una fuente. |
| Entrada inválida | PDF sin texto, con más de 100 páginas, que corta el procesamiento 3 veces o cuyo archivo ya no existe: la fuente pasa a Error con el motivo y sin "Reintentar". Las validaciones de subida actuales no cambian. |
| Error o espera excesiva | Error temporal: motivo y "Reintentar". El primer aviso tras un reposo del servidor puede tardar hasta un minuto; mientras, la fuente sigue en Pendiente sin bloquear la pantalla. |
| Sin conexión o conexión interrumpida | Si la app no puede avisar al servidor, la fuente sigue en Pendiente y se vuelve a pedir al abrir la app. Si la lista no se puede actualizar, se mantiene el último estado mostrado y se reintenta sola. |
| Cancelar o volver atrás | Salir del detalle no detiene el procesamiento en el servidor. Cancelar una subida sigue funcionando como hasta ahora y no deja nada pendiente. |
| Pasar a segundo plano y regresar | El procesamiento sigue en el servidor. La app deja de mantenerlo activo mientras el detalle no está visible, así que una cola larga puede cortarse por reposo y se reanuda al volver. Al volver, la lista muestra el estado actual. |
| Recrear la pantalla | Al girar la pantalla se conserva la lista y su estado. |
| Reabrir después de terminarse el proceso | Al reabrir la app, lo pendiente o cortado se vuelve a pedir y la lista muestra el estado guardado en el servidor. |
| Cerrar sesión e iniciar con otra cuenta | Solo se ven y se procesan las fuentes de la cuenta actual. |
| Accesibilidad | Cada fuente se anuncia con su nombre y su estado. Los cambios de estado y los errores se anuncian con el lector de pantalla. "Reintentar" tiene etiqueta y área táctil adecuada. |
| Tamaños de pantalla y texto | Los nombres largos de archivo y los motivos de error no se cortan de forma que se pierda el estado, también con textos grandes. |

**Puntos de la guía no aplicables y motivo:** Permisos: no se usan
capacidades nuevas del dispositivo. Persistencia local: el estado viene del
servidor; no se guarda en el dispositivo. Trabajo en segundo plano en el
dispositivo: el procesamiento ocurre en el servidor, no en el móvil.

## Restricciones del pedido

<!-- Condiciones ya impuestas: compatibilidad, límites de alcance, requisitos
de accesibilidad o rendimiento medibles, o una tecnología expresamente exigida.
Ejemplo: Usar Room puede ser una restricción; el diseño de entidades va en PLAN.md.
No conviertas una preferencia del agente en una restricción. -->

- Todo debe ser gratuito (SPEC.md raíz, "Cost Principle").
- Backend en Python con FastAPI, con la estructura y reglas de SPEC.md sección 2.
- Embeddings locales con `paraphrase-multilingual-MiniLM-L12-v2` en ONNX int8,
  `onnxruntime` y `sentencepiece`, sin PyTorch ni `sentence-transformers`.
  Configuración de poca memoria: sin memory arena, un hilo y `malloc_trim`
  (SPEC.md raíz, medición del 2026-11-05).
- Cada fragmento cabe en 128 tokens del modelo, incluidos los dos especiales.
- Vectores y búsqueda en Supabase Postgres con `pgvector`, búsqueda por
  distancia coseno.
- Despliegue en Render Free (512 MB de RAM, 0,1 CPU, reposo tras 15 min). El
  modelo se descarga en el build, no al arrancar.
- Secretos solo en variables de entorno del backend; la app solo conoce la URL
  del backend y la clave publicable de Supabase.
- Se comprueba con un PDF real procesado con `pypdf` que la memoria sigue por
  debajo del límite (pendiente según SPEC.md raíz).
- Se mantiene la arquitectura KMP actual (código compartido en `:shared`).

## Criterios de aceptación

<!-- Resultados observables que permitan decidir si se cumple cada requisito.
Incluye los casos alternativos acordados. No uses Funciona correctamente.
Repite el formato según sea necesario. -->

- **CA-01 · RF-01, RF-02, RF-04:** Dado un PDF con texto de 100 páginas o
  menos, cuando la persona lo sube, entonces la fuente aparece como Pendiente,
  pasa a Procesando y termina en Lista, y en Supabase hay fragmentos de esa
  fuente con su página y su vector de 384 dimensiones.
- **CA-02 · RF-01:** Dada una fuente Lista, cuando se revisan sus fragmentos,
  entonces ninguno supera 128 tokens del modelo y juntos cubren el texto del PDF en orden.
- **CA-03 · RF-03:** Dadas fuentes subidas antes de esta funcionalidad, cuando
  su dueño abre la app, entonces se procesan y terminan en Lista sin que la
  persona haga nada.
- **CA-04 · RF-03:** Dada una fuente que quedó en Procesando porque el
  servidor se detuvo, cuando su dueño vuelve a abrir la app, entonces se
  procesa de nuevo y termina en Lista sin fragmentos duplicados.
- **CA-05 · RF-05:** Dado el detalle de un cuaderno abierto, cuando una fuente
  cambia de estado en el servidor, entonces la lista lo muestra sin que la
  persona refresque, en inglés o español según el idioma de la app.
- **CA-06 · RF-06, RF-07:** Dado un PDF escaneado sin texto o de más de 100
  páginas, cuando se procesa, entonces la fuente termina en Error con el
  motivo correspondiente y sin "Reintentar".
- **CA-07 · RF-06:** Dada una fuente en Error por un fallo temporal, cuando la
  persona toca "Reintentar", entonces la fuente vuelve a Pendiente y termina
  en Lista si el fallo ya no se repite.
- **CA-08 · RF-08:** Dada una petición al backend sin sesión válida o sobre
  una fuente de otra cuenta, cuando llega, entonces se rechaza y no se procesa
  nada. Dadas dos cuentas, ninguna puede leer los fragmentos de la otra.
- **CA-09 · RF-02, RF-03:** Dada la misma fuente pedida varias veces (varios
  toques o varios dispositivos), cuando se procesa, entonces se procesa una
  sola vez a la vez y no quedan fragmentos duplicados.
- **CA-10 · RF-09:** Dado el backend desplegado en Render Free, cuando procesa
  un PDF real de 100 páginas, entonces termina sin quedarse sin memoria y la
  app instalada lo usa a través de su URL pública.
- **CA-11 · RF-02:** Dado el servidor en reposo o sin conexión, cuando la
  persona sube un PDF, entonces la subida termina como hasta ahora, la fuente
  queda Pendiente y la pantalla sigue respondiendo.
- **CA-12 · RF-11, RF-06:** Dada una fuente cuyo procesamiento se corta 3
  veces seguidas, cuando el servidor vuelve a buscar trabajo, entonces esa
  fuente termina en Error "no se pudo procesar", sin "Reintentar", y las
  fuentes pendientes posteriores se procesan.
- **CA-13 · RF-06:** Dada una fuente cuyo archivo ya no está en el
  almacenamiento, cuando se procesa, entonces termina en Error "el archivo ya
  no está disponible" y sin "Reintentar".
- **CA-14 · RF-10:** Dado el detalle de un cuaderno visible con fuentes en
  curso durante más de 15 minutos, cuando pasa ese tiempo, entonces el
  servidor no entra en reposo y el procesamiento continúa. Con el detalle no
  visible o sin fuentes en curso, la app no hace esos avisos.
- **CA-15 · RF-08:** Dado el backend desplegado, cuando alguien pide su
  documentación o la descripción de su API, entonces la respuesta es "no encontrado".

## Cómo se comprueba el comportamiento

<!-- Una fila por criterio: escenario y resultado que debemos comprobar.
La selección de tests, herramientas, comandos y evidencias se desarrolla en PLAN.md.
No marques los criterios como superados durante la especificación. -->

| Criterio | Condiciones y pasos | Resultado esperado |
| --- | --- | --- |
| CA-01 | Subir un PDF de texto en la app y esperar en la pestaña Document. | Pendiente → Procesando → Lista; fragmentos con página y vector de 384 en Supabase. |
| CA-02 | Revisar los fragmentos de una fuente Lista frente al texto del PDF. | Todos caben en 128 tokens y siguen el orden del documento. |
| CA-03 | Con fuentes antiguas sin procesar, abrir la app con su cuenta. | Terminan en Lista sin acción de la persona. |
| CA-04 | Detener el backend durante un procesamiento, arrancarlo y reabrir la app. | La fuente termina en Lista; sin fragmentos duplicados. |
| CA-05 | Tener abierto el detalle mientras una fuente se procesa, en inglés y en español. | El estado cambia solo y en el idioma de la app. |
| CA-06 | Subir un PDF escaneado sin texto y otro de más de 100 páginas. | Error con su motivo y sin "Reintentar". |
| CA-07 | Provocar un fallo temporal, quitarlo y tocar "Reintentar". | Pendiente y después Lista. |
| CA-08 | Llamar al backend sin sesión y con la sesión de otra cuenta; leer fragmentos ajenos con otra cuenta. | Peticiones rechazadas; ningún fragmento ajeno visible. |
| CA-09 | Pedir varias veces seguidas el procesamiento de la misma fuente. | Un solo procesamiento; sin duplicados. |
| CA-10 | Procesar un PDF real de 100 páginas en Render Free y usarlo desde la app. | Termina en Lista sin reinicios por memoria. |
| CA-11 | Con el backend parado o sin red, subir un PDF. | Subida correcta, fuente Pendiente, app sin bloqueos. |
| CA-12 | Simular 3 cortes seguidos de la misma fuente con otra fuente pendiente detrás. | Primera en Error "no se pudo procesar" sin "Reintentar"; la segunda termina en Lista. |
| CA-13 | Procesar una fuente cuyo PDF se ha borrado del almacenamiento. | Error "el archivo ya no está disponible" sin "Reintentar". |
| CA-14 | Dejar visible el detalle con una cola de más de 15 minutos; después, salir del detalle. | El servidor sigue activo mientras está visible; al salir, la app deja de avisar. |
| CA-15 | Pedir `/docs`, `/redoc` y `/openapi.json` al backend desplegado. | "No encontrado" en las tres. |

## Decisiones pendientes

<!-- Al resolverlas, actualiza las secciones afectadas. Escribe Ninguna cuando
no queden pendientes funcionales ni restricciones por decidir. -->

Ninguna. Decisiones de la persona (2026-11-06): alcance solo procesamiento,
máximo 100 páginas, error con motivo y reintento solo en fallos temporales,
procesar también los PDFs ya subidos, estado en la lista de fuentes con
actualización automática, despliegue en Render incluido, y la app avisa al
backend tras subir y al abrirse.

Cambios de la revisión del 2026-11-12 (decisiones de la persona): límite de 3
intentos cortados con Error sin reintento (RF-11, CA-12); archivo borrado del
almacenamiento como Error sin reintento (CA-13); mantener el servidor activo
con el detalle visible (RF-10, CA-14); no publicar la documentación de la API
(RF-08, CA-15).

<!-- ANTES DE SOLICITAR APROBACIÓN
Comprueba que el alcance está acordado, los flujos son coherentes, los puntos
mobile relevantes están cubiertos y cada requisito tiene criterios comprobables.
Resuelve las dudas y los marcadores pendientes. Mantén el diseño técnico en PLAN.md.
-->
