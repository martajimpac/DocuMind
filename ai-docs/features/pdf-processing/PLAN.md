# PLAN: Procesamiento de PDFs en el backend

**SPEC de referencia:** `ai-docs/features/pdf-processing/SPEC.md`
**Versión de la spec revisada:** Aprobada el 2026-11-12 (incluye RF-10, RF-11, CA-12…CA-15)
**Estado:** Aprobado (2026-11-12; primera aprobación el 2026-11-07) <!-- Borrador | En revisión | Aprobado -->

<!-- PARA LA PERSONA
Copia esta plantilla como PLAN.md junto a la SPEC.md aprobada.
Este documento define la solución técnica. Una vez revisado, el agente puede
derivar TASKS.md con tareas, dependencias y comprobaciones.
-->

<!-- PARA EL AGENTE
- Lee la SPEC.md aprobada, las instrucciones del proyecto y MOBILE_GUIDELINES.md.
  Si falta un documento necesario o la spec no está aprobada, indícalo antes de avanzar.
- Inspecciona el repositorio. Referencia rutas verificadas y distingue las nuevas propuestas.
- Propón una solución proporcional al alcance y coherente con el proyecto.
  Reutiliza lo existente y justifica nuevas dependencias o cambios de arquitectura.
- Distingue hechos, decisiones confirmadas y propuestas. Consulta las decisiones
  no resueltas; haz pocas preguntas por vez y actualiza el plan con las respuestas.
- Referencia los requisitos y criterios por su ID, sin copiar toda la spec.
- Si una decisión cambia el comportamiento o alcance, vuelve a la spec y solicita
  confirmación. No resuelvas una duda de producto mediante una suposición técnica.
- Conserva estos comentarios. No implementes durante la planificación.
- Solicita aprobación antes de marcar el plan como Aprobado. La autorización
  para implementar debe ser explícita; no se deduce del estado de los documentos.
-->

## Contexto técnico verificado

<!-- Qué existe hoy y cómo participa en la funcionalidad. -->

| Componente o archivo existente | Ruta verificada | Responsabilidad y uso previsto |
| --- | --- | --- |
| Migración de cuadernos | `supabase/migrations/20261104180000_notebooks_documents.sql` | Tablas `notebooks` y `documents` con RLS (solo select/insert propios), bucket privado `documents` (`{user_id}/{notebook_id}/{document_id}.pdf`), funciones `create_notebook_with_document` y `add_document`. Se amplía `documents` con el estado. |
| Script de medición | `backend/scripts/memory_benchmark/` | Tokenizador `sentencepiece` con el mapeo de ids de XLM-R, `embed()` con mean pooling, Dockerfile que descarga el modelo en el build. Se reutiliza como base del servicio de embeddings. |
| Repositorio de cuadernos | `shared/src/commonMain/kotlin/com/marta/documind/data/repository/SupabaseNotebookRepository.kt` | Lee cuadernos con `NOTEBOOK_COLUMNS` y sube PDFs. Se amplía la consulta del detalle con las fuentes y su estado. |
| DTOs | `shared/.../data/remote/NotebookDtos.kt` | `NotebookRow`, `DocumentSizeRow`, `toNotebook()`. Se añade la fila de fuente. |
| Modelo de dominio | `shared/.../domain/model/Notebook.kt` | `Notebook`, `NotebookError`, `NotebookResult`. Se añade la fuente con su estado. |
| ViewModel del detalle | `shared/.../ui/screens/detail/NotebookDetailViewModel.kt` | Carga el cuaderno y añade fuentes. Se añaden aviso al backend, sondeo del estado y reintento. |
| Sección de fuentes | `shared/.../ui/screens/detail/SourcesSection.kt` | Tarjeta "N fuentes · tamaño" + "Add source" + progreso. Se añade la lista de fuentes. |
| ViewModel de Mis Cuadernos | `shared/.../ui/screens/notebooks/NotebooksViewModel.kt` | Pantalla de inicio con sesión; se crea al abrir la app. Avisará al backend al iniciarse y tras crear un cuaderno. |
| DI | `shared/.../di/AppModule.kt` | `initKoin(SupabaseConfig)`, motor HTTP por plataforma (`createHttpEngine`). Se añade la URL del backend y el nuevo repositorio. |
| Configuración Android | `app/build.gradle.kts`, `app/.../DocuMindApplication.kt` | `BuildConfig` desde `local.properties` (`supabase.url`, `supabase.publishableKey`). Se añade `backend.url`. |
| Entrada iOS | `shared/src/iosMain/kotlin/com/marta/documind/MainViewController.kt` | Llama a `initKoin(config)`. Cambia su firma (no se compila en Windows). |
| Componentes | `shared/.../ui/components/` (`DmSurfaceCard`, `DmTextButton`, `DmErrorText`, `DmInlineAction`) | Se reutilizan para la lista de fuentes y "Reintentar". |
| Firma de JWT de Supabase | `{supabase.url}/auth/v1/.well-known/jwks.json` | Comprobado: una clave EC **ES256** (P-256). El backend verifica los tokens en local con esa JWKS. |

**Convenciones y patrón de referencia:** app en MVVM con `StateFlow` + `Channel` de eventos, repositorios de dominio con `NotebookResult`, Koin, textos en `composeResources` (EN/ES), migraciones aplicadas con el MCP de Supabase (no hay CLI en este PC), RLS en todas las tablas y funciones `security invoker` (memoria de Brain del 2026-11-05). Backend con la estructura de SPEC.md sección 2.

## Solución propuesta

<!-- Explica el enfoque y sus motivos. Describe las responsabilidades y el
recorrido de datos y eventos hasta la interfaz. Usa un diagrama si aporta claridad. -->

**Idea central:** el estado vive en la tabla `documents` de Supabase. El backend
es un único proceso con **un solo hilo de trabajo** que toma de la base de datos
la siguiente fuente pendiente, la procesa y guarda el resultado. Las peticiones
de la app solo **despiertan** ese hilo (y, de paso, a Render). La app lee el
estado directamente de Supabase, como ya hace con los cuadernos.

```text
App ──subida (igual que hoy)──────────────▶ Supabase Storage + documents (status = pending)
App ──POST /v1/processing/wake (JWT)──────▶ FastAPI ──despierta──▶ hilo de trabajo
App ──POST /v1/documents/{id}/retry (JWT)─▶ FastAPI ──error temporal → pending──▶ hilo
                                                     │
hilo: claim_next_document() → descarga PDF (Storage, clave secreta) → pypdf → fragmentos
      → embeddings ONNX → complete_document_processing() (borra + inserta + ready, atómico)
                                                     │
App ◀──sondeo cada 5 s mientras hay Pendiente/Procesando── Supabase (documents, RLS)
```

1. **Base de datos (RF-01, RF-04, RF-08):** `documents` gana `processing_status`
   (`pending|processing|ready|error`, por defecto `pending`, así las fuentes
   antiguas quedan pendientes: CA-03), `error_reason`
   (`no_text|too_many_pages|temporary`), `processing_attempt` (uuid) y
   `processing_started_at`. Nueva tabla `document_chunks` con RLS de lectura
   propia; solo el backend escribe.
2. **Funciones SQL atómicas**, ejecutables solo por `service_role`:
   - `claim_next_document()`: con `for update skip locked` toma la fuente
     `pending` más antigua (o una `processing` con más de 30 min), la pone en
     `processing` con un `processing_attempt` nuevo y la devuelve.
   - `complete_document_processing(id, attempt, chunks jsonb)`: si el intento
     coincide, borra los fragmentos anteriores, inserta los nuevos y marca
     `ready` en una transacción. Si no coincide (otro intento la tomó), no hace nada.
   - `fail_document_processing(id, attempt, reason)`.
   - `reset_interrupted_processing()`: al arrancar, devuelve a `pending` lo que
     quedó en `processing` (CA-04). El token de intento evita duplicados aunque
     dos procesos coincidieran durante un despliegue (CA-09).
   - **Límite de intentos (RF-11, CA-12)**, en una migración nueva porque la
     del 2026-11-07 ya está aplicada: `documents.processing_claims int not null
     default 0`. `claim_next_document()` primero pasa a `error /
     processing_failed` las candidatas (`pending` o `processing` caducada) con
     `processing_claims >= 3`, y después reclama la siguiente sumando 1. Solo
     cuentan los intentos cortados: un intento que termina en `ready` o en
     `error` sale de la cola y su contador ya no importa.
     `request_document_retry` lo devuelve a 0. El `CHECK` de `error_reason`
     admite `processing_failed` y `file_missing`.
3. **Backend FastAPI:** valida el JWT de Supabase (ES256 con la JWKS, audiencia
   `authenticated`), expone `wake`, `retry` y `health`, y ejecuta el hilo de
   trabajo. Se crea con `docs_url=None, redoc_url=None, openapi_url=None`
   siempre, no solo en producción: la app no los necesita y así no hace falta
   otra variable de entorno (RF-08, CA-15). Habla con Supabase por HTTP (PostgREST y Storage) con la **clave
   secreta** (`SUPABASE_SECRET_KEY`), que solo existe en Render. El reintento
   comprueba que la fuente es del usuario del token y que su error es
   `temporary`; si no, responde 404/409 sin revelar fuentes ajenas.
4. **Procesamiento:** descarga el PDF a un archivo temporal, abre con `pypdf`.
   Si Storage responde que el objeto no existe, el repositorio lanza
   `SourceFileMissingError` y el worker marca `file_missing` (RF-06, CA-13);
   cualquier otro error de descarga sigue siendo `temporary`.
   Más de 100 páginas → `too_many_pages` (RF-07). Texto por página; si no hay
   texto en ninguna → `no_text`. Cada página se divide en fragmentos de como
   máximo 126 piezas de `sentencepiece` (+2 especiales = 128), cortando en
   inicio de palabra cuando es posible, sin solapamiento y sin cruzar páginas
   (CA-02). Embeddings en lotes de 16 con la configuración de poca memoria y
   `malloc_trim(0)` tras cada lote. Cualquier otro fallo → `temporary`.
5. **App:**
   - Nuevo `DocumentProcessingRepository` (dominio) con `wake()` y
     `retry(documentId)`; implementación Ktor con el token de la sesión.
   - Avisos (RF-02, RF-03): `NotebooksViewModel` llama a `wake()` al crearse
     (abrir la app con sesión) y tras crear un cuaderno; el detalle llama a
     `wake()` tras añadir una fuente. Si falla, no se muestra nada: la fuente
     sigue Pendiente y se vuelve a avisar al abrir la app (SPEC, tabla mobile).
   - Lista y sondeo (RF-05): `getNotebook` trae las fuentes con su estado. Con
     la pantalla visible (`LifecycleStartEffect`) y alguna fuente Pendiente o
     Procesando, el ViewModel recarga cada 5 s; los fallos del sondeo se ignoran
     y se mantiene el último estado.
   - Mantener activo el servidor (RF-10, CA-14): mientras ese sondeo está
     activo, el ViewModel llama a `wake()` al empezar y después cada 5 min
     (`KEEP_ALIVE_INTERVAL`, por debajo de los 15 min de reposo de Render). Se
     detiene con el sondeo (`onStop` o sin fuentes en curso) y sus fallos se
     ignoran. `wake` es idempotente, así que repetirlo no crea trabajo.
   - Reintento (RF-06): botón en las fuentes con error `temporary`; si la
     petición falla se muestra un mensaje de error de red bajo la fuente.

**Alternativas descartadas:** Supabase Realtime para el estado (nueva
dependencia y websockets; el sondeo basta y solo ocurre con la pantalla
abierta); conexión directa a Postgres desde el backend (la conexión directa de
Supabase es IPv6 y obliga a usar el pooler y la contraseña de la base de datos;
PostgREST con la clave secreta evita otra credencial y otra librería);
procesar con el JWT del usuario (caduca en 1 h y no sirve para las fuentes
antiguas que se procesan sin petición de ese usuario).

## Módulos y componentes afectados

<!-- Si el proyecto está modularizado, identifica los módulos afectados, sus
responsabilidades y la dirección de sus dependencias. Respeta los límites
existentes y justifica cualquier módulo o dependencia nueva. Si no está
modularizado, describe las carpetas o componentes afectados sin introducir
modularización fuera del alcance; marca la tabla de módulos como No aplica. -->

| Módulo | Existe / nuevo | Responsabilidad y cambios | Dependencias afectadas |
| --- | --- | --- | --- |
| `:shared` | Existente | Dominio, datos, ViewModels y UI de la lista de fuentes y del aviso al backend. | Declara `ktor-client-core` (ya llega por supabase-kt, misma versión 3.3.1). |
| `:app` | Existente | `BACKEND_URL` en `BuildConfig`; configuración de red de debug para `10.0.2.2`. | Ninguna nueva. |
| `backend/` | Nuevo (servicio) | Servicio FastAPI con la estructura de SPEC.md sección 2. | Independiente de la app; solo comparte el contrato HTTP. |
| `supabase/migrations` | Existente | Nueva migración del procesamiento. | — |

<!-- Distingue lo que se reutiliza, modifica o crea. Las rutas nuevas son propuestas.
Señala impacto sobre modelos, contratos o componentes compartidos. -->

| Componente o ruta | Acción | Cambio y responsabilidad | Requisito relacionado |
| --- | --- | --- | --- |
| `supabase/migrations/<fecha>_pdf_processing.sql` | Crear | Extensión `vector`, columnas de estado, `document_chunks` + RLS, funciones SQL. | RF-01, RF-04, RF-08 |
| `supabase/migrations/<fecha>_pdf_processing_attempts.sql` | Crear | `processing_claims`, motivos `processing_failed` y `file_missing`, nuevas versiones de `claim_next_document` y `request_document_retry`. | RF-06, RF-11 |
| `backend/app/main.py` | Crear | App FastAPI sin `/docs`, `/redoc` ni `/openapi.json`; al arrancar, `reset_interrupted_processing` y arranque del hilo. | RF-01, RF-03, RF-08 |
| `backend/app/core/config.py` | Crear | Variables de entorno: `SUPABASE_URL`, `SUPABASE_SECRET_KEY`, `MODEL_DIR`, límites. | RF-09 |
| `backend/app/dependencies/auth.py` | Crear | Verifica el JWT (JWKS en caché) y devuelve el `user_id`. | RF-08 |
| `backend/app/api/routers/processing.py` | Crear | `POST /v1/processing/wake`, `POST /v1/documents/{id}/retry`, `GET /health`. | RF-02, RF-03, RF-06 |
| `backend/app/schemas/` | Crear | Respuestas Pydantic de los endpoints. | RF-02 |
| `backend/app/repositories/supabase_repository.py` | Crear | PostgREST (RPC y updates) y descarga de Storage con `httpx`; `SourceFileMissingError` si el objeto no existe. | RF-01, RF-06 |
| `backend/app/services/embedder.py` | Crear | Tokenizador `sentencepiece` + ONNX (a partir del script de medición). | RF-01 |
| `backend/app/services/chunker.py` | Crear | PDF → páginas → fragmentos ≤ 128 tokens. | RF-01, RF-07 |
| `backend/app/services/processing_worker.py` | Crear | Hilo único: reclamar, procesar, completar o fallar (`file_missing` incluido). | RF-01, RF-03, RF-06 |
| `backend/tests/` | Crear | Tests con pytest. | Todos |
| `backend/Dockerfile`, `backend/requirements.txt` | Crear | Imagen Python 3.12 con el modelo descargado en el build. | RF-09 |
| `render.yaml` | Crear | Blueprint de Render (Docker, plan free, `healthCheckPath`, secretos `sync: false`). | RF-09 |
| `domain/model/Notebook.kt` | Modificar | `NotebookSource` (id, nombre, fecha, estado, motivo) y `Notebook.sources`. | RF-04, RF-05 |
| `domain/repository/DocumentProcessingRepository.kt` | Crear | `wake()`, `retry(id)`. | RF-02, RF-03, RF-06 |
| `data/repository/BackendDocumentProcessingRepository.kt` | Crear | Ktor + token de `auth`. | RF-02, RF-06, RF-08 |
| `data/remote/NotebookDtos.kt` | Modificar | Columnas del detalle con las fuentes. | RF-05 |
| `data/repository/SupabaseNotebookRepository.kt` | Modificar | `getNotebook` usa las columnas del detalle. | RF-05 |
| `ui/screens/detail/NotebookDetailViewModel.kt` | Modificar | `wake` tras subir, sondeo, `wake` cada 5 min durante el sondeo, reintento. | RF-02, RF-05, RF-06, RF-10 |
| `ui/screens/detail/NotebookDetailScreen.kt` | Modificar | `LifecycleStartEffect` para iniciar/parar el sondeo. | RF-05 |
| `ui/screens/detail/SourcesSection.kt` | Modificar | Lista de fuentes con estado, motivo y "Reintentar". | RF-05, RF-06 |
| `ui/screens/notebooks/NotebooksViewModel.kt` | Modificar | `wake` al crearse y tras crear un cuaderno. | RF-02, RF-03 |
| `di/AppModule.kt`, `MainViewController.kt`, `DocuMindApplication.kt`, `app/build.gradle.kts` | Modificar | URL del backend y nuevo repositorio. | RF-09 |
| `composeResources/values*/strings.xml` | Modificar | Estados, motivos (incluidos "no se pudo procesar" y "el archivo ya no está disponible") y error de reintento en EN/ES. | RF-05, RF-06 |
| Tests `commonTest` | Crear/modificar | `FakeDocumentProcessingRepository`, tests de ViewModels y DTOs. | RF-02–RF-06 |

## Datos y contratos

<!-- Completa solo lo aplicable. Si un punto no aplica, indica el motivo. -->

- **Modelos y contratos de entrada y salida:**
  - `POST /v1/processing/wake` → `202 {"status":"accepted"}`. Sin cuerpo.
  - `POST /v1/documents/{id}/retry` → `202` si pasa a `pending`; `404` si no
    existe o no es del usuario; `409` si no está en error `temporary`.
  - `GET /health` → `200` (Render; no carga trabajo).
  - Todos salvo `/health` exigen `Authorization: Bearer <access token de Supabase>`; sin token o inválido → `401`.
- **Identificadores, relaciones y restricciones:** `document_chunks(id bigint identity,
  document_id uuid → documents on delete cascade, user_id uuid → auth.users,
  chunk_index int, page_number int, content text, embedding vector(384))`,
  `unique (document_id, chunk_index)`, índice por `document_id`. `CHECK` en
  `processing_status` y `error_reason` (motivo solo con `error`).
- **Origen de los datos mostrados y transformaciones:** la app lee
  `documents(id,file_name,size_bytes,created_at,processing_status,error_reason)`
  embebido en el cuaderno, ordenado por `created_at` ascendente, y lo mapea a
  `NotebookSource`. Un estado desconocido se trata como Pendiente. Motivos de
  error: `no_text`, `too_many_pages`, `processing_failed`, `file_missing`
  (sin reintento) y `temporary` (con reintento). Un motivo desconocido se
  muestra como error genérico sin "Reintentar".
- **Persistencia, consultas y actualizaciones:** solo el backend modifica el
  estado y los fragmentos (`service_role`). `authenticated` sigue sin `update`
  ni `delete` en `documents`, y solo `select` propio en `document_chunks`.
- **Convivencia entre datos locales y remotos:** no aplica; la app no guarda nada en el dispositivo.
- **Compatibilidad y migraciones de datos existentes:** las columnas nuevas
  tienen valor por defecto `pending`, así las fuentes existentes se procesan
  (CA-03). Sin índice vectorial todavía: no hay búsqueda en esta feature; se
  creará con el RAG (YAGNI).

## Estado, operaciones y errores

<!-- Cómo se implementan los comportamientos aprobados en la spec.
Referencia RF/CA y aplica las consideraciones relevantes de MOBILE_GUIDELINES.md. -->

- **Gestión del estado de interfaz y navegación:** `NotebookDetailUiState`
  gana el estado por fuente del reintento (en curso / error de red). Sin
  navegación nueva.
- **Conservación y restauración del estado:** la lista sale del servidor y vive
  en el ViewModel, que sobrevive a la rotación (CA de recrear pantalla). Tras la
  muerte del proceso se recarga del servidor.
- **Ejecución, concurrencia y cancelación de operaciones:**
  - Backend: un único hilo de trabajo (un PDF a la vez, SPEC "Datos y reglas").
    `wake` solo activa un `threading.Event`; el trabajo pesado nunca bloquea el
    bucle de FastAPI. ONNX con 1 hilo, sin memory arena.
  - App: `wake()` se lanza sin esperar en el `viewModelScope`; si el ViewModel
    se destruye, la petición se cancela, pero el backend al arrancar procesa
    igualmente lo pendiente. Tiempo máximo de la petición: 90 s (arranque en
    frío de 30–60 s). El sondeo solo corre entre `onStart` y `onStop`.
- **Errores, reintentos y prevención de duplicados:** archivo (`no_text`,
  `too_many_pages`, `processing_failed`, `file_missing`) sin reintento; resto `temporary` con reintento. El
  reintento solo cambia `error/temporary → pending` con una actualización
  condicional, así varios toques no crean varios trabajos (CA-09). La
  sustitución de fragmentos es atómica y ligada al intento (CA-04, CA-09). En
  la app, el botón se desactiva mientras su petición está en curso.
- **Otras consideraciones mobile aplicables y su solución:** los estados se
  muestran con texto (no solo color); cada fila se anuncia como "nombre,
  estado"; los cambios de estado usan `liveRegion` educado; nombres largos con
  dos líneas y elipsis sin ocultar el estado; textos traducidos EN/ES.
  Privacidad: el backend no registra texto de los documentos ni tokens.

## Dependencias y configuración

<!-- Librerías, servicios, permisos o configuración afectados. Verifica compatibilidad
con el proyecto y justifica las incorporaciones. No agregues dependencias por defecto. -->

- **Backend (nuevas, versiones fijadas):** `fastapi`, `uvicorn`, `onnxruntime`
  1.20.1, `sentencepiece` 0.2.0, `numpy`, `pypdf` 5.1.0 (las medidas en el
  benchmark); `httpx` (PostgREST y Storage); `PyJWT[crypto]` (verificar ES256
  con la JWKS); `huggingface_hub` solo en el build para descargar el modelo;
  `pytest` solo en la imagen de tests. Sin `tokenizers`, PyTorch ni `supabase-py`.
- **App:** declarar `ktor-client-core` (misma versión 3.3.1 que ya trae
  supabase-kt) para llamar al backend. Ninguna librería nueva en el grafo.
- **Configuración:** `local.properties` → `backend.url` (Render en release;
  `http://10.0.2.2:8000` para probar en emulador). Configuración de red de
  **debug** que permite HTTP solo hacia `10.0.2.2`.
- **Render:** servicio Docker en plan free creado con `render.yaml`. Variables
  `SUPABASE_URL` y `SUPABASE_SECRET_KEY` con `sync: false`: las introduces tú en
  el panel de Render. El modelo se descarga en el build con una revisión fijada
  del repositorio de Hugging Face.
- **Supabase:** extensión `vector` en el esquema `extensions`. Migración aplicada
  con el MCP de Supabase y revisada con `get_advisors`.

## Estrategia de validación

<!-- Una fila por criterio de la spec. Selecciona el método capaz de demostrarlo:
test unitario, integración, UI o prueba manual. No todos requieren todos los métodos.
Identifica tests existentes y separa los nuevos propuestos. Incluye regresiones relevantes.
Una captura aislada no demuestra persistencia ni ausencia de peticiones de red. -->

| Criterio | Método y test existente o propuesto | Entorno y datos necesarios | Evidencia prevista |
| --- | --- | --- | --- |
| CA-01 | Nuevo test del worker con repositorio falso; prueba manual extremo a extremo. | Docker local + emulador + Supabase; PDF de texto ≤ 100 páginas. | Salida de pytest; capturas Pendiente → Lista; consulta SQL de fragmentos (página, `vector_dims = 384`). |
| CA-02 | Nuevo test del chunker con el modelo real (≤ 128 tokens, orden y cobertura del texto). | Imagen Docker de tests; PDF real del CA-01. | Salida de pytest; recuento de tokens de los fragmentos guardados del CA-01. |
| CA-03 | Manual: fuentes existentes pasan a Lista tras abrir la app. Test del ViewModel: `wake` al crearse. | Supabase con fuentes previas. | Consulta SQL antes/después; salida de tests. |
| CA-04 | Manual: parar el contenedor a mitad, arrancarlo, reabrir la app. Test SQL de `complete_document_processing` con intento distinto. | Docker local + Supabase. | Consulta SQL: un solo juego de fragmentos. |
| CA-05 | Tests del ViewModel (sondeo activo solo con fuentes en curso y pantalla visible). Manual en EN y ES. | Emulador. | Salida de tests; capturas en ambos idiomas. |
| CA-06 | Tests del chunker/worker con PDF sin texto y de 101 páginas generados en el test. Manual con esos PDFs. | Docker + emulador. | Salida de pytest; captura de Error sin "Reintentar". |
| CA-07 | Test del endpoint `retry` y del ViewModel. Manual forzando un fallo temporal (secreto inválido temporalmente o backend sin red). | Docker + emulador. | Salida de tests; capturas. |
| CA-08 | Tests de `auth` (sin token, token caducado, otra firma) y de `retry` sobre fuente ajena → 404. Test RLS en SQL con bloque `DO` y `RAISE EXCEPTION` (patrón de Brain). | Docker; Supabase MCP. | Salida de pytest; resultado del bloque SQL. |
| CA-09 | Test SQL: dos `claim` seguidos no devuelven la misma fuente; reintento doble deja una sola. | Supabase MCP. | Resultado de las consultas. |
| CA-10 | Manual en Render Free con un PDF real de 100 páginas; además, en local `docker run --memory=512m --cpus=0.1`. | Cuenta de Render (tú creas el servicio). | Logs y métricas de memoria de Render; pico de memoria local. |
| CA-11 | Test del ViewModel con `wake` que falla; manual con el backend parado. | Emulador. | Salida de tests; captura de fuente Pendiente sin bloqueo. |
| CA-12 | Test SQL que se deshace: una fuente con 3 `claim` + `reset_interrupted_processing` y otra pendiente detrás; el siguiente `claim` devuelve la segunda y la primera queda en `error / processing_failed`. `request_document_retry` sobre `temporary` deja el contador en 0. | Supabase MCP. | Resultado de las consultas. |
| CA-13 | Test del worker con un repositorio falso que lanza `SourceFileMissingError`; test del repositorio con la respuesta real de Storage para un objeto inexistente (`httpx.MockTransport`). Manual: borrar el objeto de una fuente pendiente. | Docker; Supabase. | Salida de pytest; captura de Error sin "Reintentar". |
| CA-14 | Test del ViewModel con reloj virtual: `wake` al empezar el sondeo y cada 5 min; ninguno tras `onStop` ni sin fuentes en curso. | `runTest` en `commonTest`. | Salida de tests. |
| CA-15 | Test de la API: `/docs`, `/redoc` y `/openapi.json` → 404. Manual con `curl` contra Render. | Docker; Render. | Salida de pytest; salida de `curl`. |

**Comprobaciones de regresión:** tests existentes de `:shared`
(`NotebookDetailViewModelTest`, `NotebookDtosTest`, `PdfValidatorTest`, auth);
crear cuaderno, añadir fuente, cancelar subida y límite de 20 en el emulador;
`DocumentTabBarTest` instrumentado.

**Comandos verificados para compilar y ejecutar tests:** `./gradlew
:shared:testAndroidHostTest` y `./gradlew :app:assembleDebug` (Brain,
kmp-conversion). Backend: `docker build` y tests dentro de la imagen (comandos
exactos se fijan en TASKS.md tras crearlos).

**Pruebas en dispositivo, emulador o simulador:** emulador Android contra el
backend local (`10.0.2.2`) y, después, contra Render. No hace falta hardware real.

**Limitaciones del entorno:** iOS no se compila en Windows (cambio de firma de
`MainViewController` sin verificar). Python local es 3.14 y `onnxruntime`
1.20.1 no tiene versión para él: los tests del backend corren en Docker. CA-10
depende de que crees el servicio en Render y pongas los secretos.

## Orden de implementación

<!-- Etapas y dependencias principales. El desglose ejecutable se escribe en TASKS.md.
Incluye puntos de comprobación para avanzar con cambios pequeños. -->

1. **Base de datos:** migración, advisors y tests SQL (RLS, claim, complete). Comprobación: CA-08 (parte SQL), CA-09. Después, la migración de intentos y motivos nuevos. Comprobación: CA-12.
2. **Backend núcleo:** config, embedder, chunker con tests en Docker. Comprobación: CA-02, CA-06 (unidad).
3. **Backend worker y API:** repositorio Supabase (`file_missing` incluido), worker, auth y endpoints sin documentación pública, con tests. Comprobación: pytest; proceso de un PDF real en local contra Supabase (CA-01 parte backend, CA-04, CA-13, CA-15).
4. **App datos:** modelo, DTOs, repositorio de procesamiento, configuración y DI. Comprobación: tests de DTOs, `assembleDebug`.
5. **App UI:** lista de fuentes, sondeo con `wake` periódico, avisos y reintento con textos EN/ES. Comprobación: tests de ViewModels, emulador contra backend local (CA-01, 03, 05, 06, 07, 11, 14).
6. **Despliegue:** Dockerfile final, `render.yaml`, prueba de memoria local y en Render. Comprobación: CA-10.

## Riesgos y decisiones pendientes

<!-- Riesgos concretos de esta solución y cómo se resolverán, sin listas genéricas.
Escribe Ninguna en las decisiones pendientes cuando estén resueltas. -->

- **Riesgos y medidas acordadas:**
  - *Memoria con PDFs reales:* `pypdf` sobre un PDF de 20 MB puede superar lo
    medido con texto de ejemplo. Medida: PDF a archivo temporal, página a
    página, y prueba con `--memory=512m` antes de desplegar; si no cabe, se
    aplica la alternativa de SPEC.md raíz y se consulta antes.
  - *Render se duerme a los 15 min sin peticiones entrantes:* el sondeo va a
    Supabase, no a Render. Medida: `wake` cada 5 min mientras el detalle está
    visible (RF-10). Con el detalle cerrado, una cola larga aún puede cortarse;
    el trabajo vuelve a `pending` al arrancar y se procesa al siguiente `wake`.
  - *Un corte por reposo o despliegue también cuenta como intento:* tres
    cortes ajenos al archivo podrían marcar como `processing_failed` un PDF
    válido. Medida: el `wake` periódico reduce los cortes por reposo, y 3
    intentos dejan margen. Se acepta para este alcance.
  - *Respuesta de Storage para un objeto inexistente:* puede ser `404` o `400`
    con `"statusCode": "404"` en el cuerpo, según la versión. Medida: se
    comprueba contra Supabase en T3 y el repositorio reconoce las dos formas.
  - *Cuerpo de `complete_document_processing`:* 100 páginas ≈ 300 fragmentos ×
    384 números ≈ 1–2 MB de JSON. Medida: se comprueba con el PDF de 100
    páginas; si PostgREST lo rechaza, se envía en lotes a una tabla de staging del mismo intento.
  - *Clave secreta de Supabase:* da acceso total. Medida: solo en variables de
    Render y en un `.env` local ignorado por git; nunca en logs.
  - *Arranque en frío:* el primer `wake` tarda hasta un minuto; no bloquea la
    UI porque no se espera su resultado.
- **Decisiones pendientes:** Ninguna.

<!-- ANTES DE SOLICITAR APROBACIÓN
Comprueba que el plan cubre los requisitos, respeta las exclusiones, reutiliza
componentes verificados y permite demostrar todos los criterios de aceptación.
Resuelve dudas y marcadores pendientes. Si la spec cambió, revisa su impacto.
Tras aprobar el plan, deriva TASKS.md con IDs, dependencias, referencias a RF/CA
y comprobaciones. No marques una tarea terminada sin realizar su validación;
si está bloqueada, registra el motivo.
-->
