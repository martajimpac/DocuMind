# TASKS: Procesamiento de PDFs en el backend

SPEC: `ai-docs/features/pdf-processing/SPEC.md` (Aprobada 2026-11-12) · PLAN: `ai-docs/features/pdf-processing/PLAN.md` (Aprobado 2026-11-12)

Estados: Pendiente · En curso · Hecha · Bloqueada

| ID | Objetivo | Alcance | Depende de | RF / CA | Validación | Estado |
| --- | --- | --- | --- | --- | --- | --- |
| T1 | Esquema y funciones en Supabase | `supabase/migrations/20261107104301_pdf_processing.sql`: extensión `vector`, columnas de estado en `documents`, `document_chunks` + RLS, `claim_next_document`, `complete_document_processing`, `fail_document_processing`, `reset_interrupted_processing`, `request_document_retry` (solo `service_role`). Aplicar con MCP | — | RF-01, RF-04, RF-08 · CA-04, CA-08, CA-09 | `get_advisors` sin avisos nuevos; bloque SQL que se deshace: claim doble, intento distinto, reintento doble, RLS entre dos cuentas | Hecha |
| T1b | Intentos y motivos nuevos | `supabase/migrations/20261112105349_pdf_processing_attempts.sql`: `documents.processing_claims`, `error_reason` admite `processing_failed` y `file_missing`, nuevas versiones de `claim_next_document` (pasa a error las candidatas con 3 intentos y suma 1 al reclamar) y `request_document_retry` (contador a 0). Aplicar con MCP | T1 | RF-06, RF-11 · CA-12 | `get_advisors` sin avisos nuevos; bloque SQL que se deshace: 3 claims + reset → la siguiente fuente se reclama y la primera queda en `processing_failed`; reintento de `temporary` deja el contador en 0 | Hecha |
| T2 | Embeddings y fragmentación | `backend/app/core/config.py`, `services/embedder.py`, `services/chunker.py`, `backend/requirements.txt`, `backend/Dockerfile` (etapa de tests) | — | RF-01, RF-07 · CA-02, CA-06 | pytest en Docker: ≤ 128 tokens, orden y cobertura, sin texto, 101 páginas, vector de 384 | Hecha |
| T3 | Repositorio, worker y API | `repositories/supabase_repository.py`, `services/processing_worker.py`, `dependencies/auth.py`, `api/routers/processing.py`, `schemas/`, `main.py`; `SourceFileMissingError` → `file_missing` (reconoce `404` y `400` con `statusCode` 404 de Storage); FastAPI sin `/docs`, `/redoc` ni `/openapi.json` | T1, T1b, T2 | RF-01…RF-03, RF-06, RF-08 · CA-01, CA-04, CA-07, CA-08, CA-13, CA-15 | pytest en Docker (worker con repositorio falso, auth, endpoints, objeto inexistente con `httpx.MockTransport`, las tres rutas de documentación → 404); un PDF real procesado en local contra Supabase; respuesta real de Storage para un objeto inexistente | Hecha |
| T4 | Datos de la app | `Notebook.kt` (`NotebookSource` con los motivos `no_text`, `too_many_pages`, `processing_failed`, `file_missing`, `temporary`; desconocido → error genérico sin reintento), `NotebookDtos.kt`, `SupabaseNotebookRepository.kt`, `DocumentProcessingRepository` + implementación Ktor, `AppModule.kt`, `MainViewController.kt`, `DocuMindApplication.kt`, `app/build.gradle.kts`, red de debug | T3 | RF-02, RF-05, RF-08, RF-09 | `NotebookDtosTest`; `:shared:testAndroidHostTest`; `:app:assembleDebug` | Pendiente |
| T5 | ViewModels | `NotebookDetailViewModel` (wake tras subir, sondeo, `wake` al empezar el sondeo y cada 5 min mientras dura, reintento), `NotebooksViewModel` (wake al crear y tras crear), fake y tests | T4 | RF-02, RF-03, RF-05, RF-06, RF-10 · CA-03, CA-05, CA-07, CA-11, CA-14 | Tests de ViewModels en `:shared:testAndroidHostTest`, incluido el `wake` periódico con reloj virtual (ninguno tras `onStop` ni sin fuentes en curso) | Pendiente |
| T6 | UI de la lista de fuentes | `SourcesSection.kt`, `NotebookDetailScreen.kt` (`LifecycleStartEffect`), textos EN/ES (incluidos "no se pudo procesar" y "el archivo ya no está disponible") | T5 | RF-05, RF-06 · CA-05, CA-06, CA-12, CA-13 | `:app:assembleDebug`, lint; emulador contra backend local | Pendiente |
| T7 | Validación extremo a extremo en local | Emulador + backend en Docker con 512 MB / 0,1 CPU + Supabase | T1–T6 | CA-01…CA-09, CA-11…CA-14 | Capturas y consultas SQL registradas abajo | Pendiente |
| T8 | Despliegue en Render | `render.yaml`, instrucciones; servicio creado por la persona | T7 | RF-08, RF-09 · CA-10, CA-15 | PDF real de 100 páginas en Render; app contra la URL pública; `curl` a `/docs`, `/redoc` y `/openapi.json` → 404 | Pendiente |

## Registro de validación

### T1 · Supabase (2026-11-07)

- Migración `20261107104301_pdf_processing.sql` aplicada con MCP (`pdf_processing`). `vector` 0.8.2 en el esquema `extensions`.
- `get_advisors` de seguridad: ningún aviso nuevo (siguen `rls_auto_enable` y la protección de contraseñas filtradas, previos). Rendimiento: solo índices aún sin usar.
- Las 25 fuentes existentes (2 cuentas) quedan en `pending`.
- Bloque SQL con dos cuentas que termina en `RAISE EXCEPTION` (todo se deshace; después: 25 pendientes, 0 fragmentos):

| # | Escenario | Resultado |
| --- | --- | --- |
| 1 | Dos `claim_next_document` seguidos | Fuentes distintas |
| 2 | `complete` con un intento ajeno | `false`, nada cambia |
| 3 | `complete` con su intento (2 fragmentos) | `true`, 2 fragmentos, `ready` |
| 4 | Repetir `complete` | `false`, siguen 2 fragmentos |
| 5 | Dimensión del vector | 384 |
| 6–7 | `fail` temporal; reintento con otro usuario | `true`; `not_found` |
| 8–9 | Reintento del dueño dos veces | `accepted`; queda una vez en `pending` |
| 10 | Reintento de una fuente `ready` | `not_retryable` |
| 11 | `reset_interrupted_processing` con una en `processing` | 1, vuelve a `pending` |
| 12 | B lee los fragmentos de A | 0 |
| 13–15 | B ejecuta `claim`, `request_document_retry`, inserta fragmentos | Denegado |
| 16 | A lee sus fragmentos | 2 |
| 17–18 | A hace `update` del estado o inserta una fuente con estado | Denegado |

### T1b · Intentos y motivos nuevos (2026-11-12)

- Migración `20261112105349_pdf_processing_attempts.sql` aplicada con MCP (`pdf_processing_attempts`). `claim_next_document` pasa de `sql` a `plpgsql` (dos sentencias); firma y permisos sin cambios.
- `get_advisors` de seguridad: ningún aviso nuevo (siguen `rls_auto_enable` y la protección de contraseñas filtradas, previos).
- Bloque SQL que termina en `RAISE EXCEPTION` (todo se deshace). Para aislarlo, dentro del bloque las fuentes reales en cola pasan a `ready`:

| # | Escenario | Resultado |
| --- | --- | --- |
| 1 | 3 × (`claim` + `reset_interrupted_processing`) sobre X, con Y pendiente detrás | Siempre X; X queda `pending` con `processing_claims = 3` |
| 2 | Cuarto `claim` | Devuelve Y; X pasa a `error / processing_failed` (CA-12) |
| 3 | Reintento de X por su dueño y por otra cuenta | `not_retryable`; `not_found` |
| 4 | Y en `error / temporary` con 1 intento; reintento del dueño | `accepted`, `pending`, contador 0; al reclamarla otra vez, 1 |
| 5 | `fail_document_processing(..., 'file_missing')` y reintento | `true`, motivo `file_missing`; `not_retryable` (CA-13, parte SQL) |
| 6 | X en `processing` caducada (31 min) con 3 intentos; `claim` | No devuelve nada; X pasa a `error / processing_failed` |
| 7 | Motivo desconocido | Rechazado por el `CHECK` |
| 8 | Permisos | `authenticated` sin `INSERT`/`UPDATE` en `processing_claims` ni `EXECUTE` en `claim`/`retry`; `service_role` sí |

Nota: el escenario 4 se repitió con sentencias separadas porque dentro de un mismo `format()` todas las subconsultas usan la misma instantánea y no ven el cambio de `request_document_retry`.

### T2 · Embeddings y fragmentación (2026-11-07)

- `docker build --target test -t documind-backend-test backend` y `docker run --rm documind-backend-test`: **33 tests pasan** (chunker, embedder, worker, API).
- Hallazgo: con el modelo int8, calcular varios fragmentos en un mismo lote cambia ligeramente su vector (coseno 0,995 frente al texto solo), porque la cuantización dinámica tiene en cuenta el relleno. Medido con `--cpus=0.1 --memory=512m`: 11 fragmentos tardan 8,1 s de uno en uno frente a 12,5 s en lotes de 16. Decisión: `EMBED_BATCH_SIZE = 1` (vectores deterministas y más rápido). Test: `test_a_pdf_becomes_chunks_embedded_one_at_a_time`.
- Imagen de producción `documind-backend`: 704 MB, modelo incluido en el build (revisión `e8f8c211…`).

### T3 · Repositorio, worker y API (2026-11-12)

- Cambios en el repositorio `backend/` (`documind_api`, en staging): `SourceFileMissingError` en `supabase_repository.py`, motivo `file_missing` en `processing_worker.py`, FastAPI sin `/docs`, `/redoc` ni `/openapi.json` en `main.py`. Tests nuevos en `test_supabase_repository.py`, `test_processing_worker.py` y `test_api.py`.
- `docker build --target test -t documind-backend-test .` y `docker run --rm documind-backend-test`: **47 tests pasan** (33 antes).
- Respuesta real de Storage para un objeto inexistente: `400` con `{"statusCode":"404","error":"not_found","code":"NoSuchKey"}`; el repositorio lanza `SourceFileMissingError` (CA-13, parte backend).
- Imagen de producción con `--memory=512m --memory-swap=512m --cpus=0.1` contra Supabase:
  - Al arrancar, `reset_interrupted_processing` devolvió a `pending` 1 fuente que llevaba en `processing` desde el 2026-11-09 (CA-04).
  - Fuente de 100 páginas (403 KB): 701 fragmentos en 9 min 16 s (≈ 1,3 fragmentos/s), índices sin repetir, páginas 1–100, vectores de 384, `ready` con `processing_claims = 1` (CA-01 parte backend).
  - Fuente de 1 KB: 2 fragmentos, `ready`.
  - Pico de memoria del contenedor (`memory.peak`): 316 MiB; sin OOM ni reinicios.
  - `/health` → 200; `/docs`, `/redoc`, `/openapi.json` → 404; `wake` sin token → 401 (CA-15 en local, CA-08).
- Las 26 fuentes en `error / no_text` son archivos sintéticos (cabecera `%PDF-1.4` y relleno, sin `xref`; `pypdf` no los abre) y un PDF de 3 páginas sin texto: el motivo es correcto.

