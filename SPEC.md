# Project Structure and Architecture

The project follows **Clean Architecture** principles, organizing code by layers and features (*feature-first*).

The architecture must keep presentation, business logic, and data access responsibilities separate, promoting code reuse, maintainability, and scalability.

# 1. Frontend — Kotlin Multiplatform

The frontend uses:

* Kotlin Multiplatform.
* Compose Multiplatform with Material 3.
* Clean Architecture.
* MVVM.
* Repository Pattern.
* Koin for dependency injection.
* Kotlin Coroutines and Flow.
* Ktor for networking.
* Room for local persistence, where compatible with the configured targets.
* Supabase for authentication and backend services.

## 1.1. General Structure

Shared code must be placed in `commonMain`. Platform-specific implementations must remain in their respective source sets.

```text
shared/
└── src/
    ├── commonMain/
    │   └── kotlin/
    │       └── app/
    │           ├── core/
    │           ├── data/
    │           ├── domain/
    │           ├── presentation/
    │           └── di/
    │
    ├── androidMain/
    │   └── kotlin/
    │       └── app/
    │
    ├── iosMain/
    │   └── kotlin/
    │       └── app/
    │
    └── commonTest/
```

The structure may evolve according to platform requirements, but architectural responsibilities must remain consistent.

## 1.2. core

Contains cross-cutting infrastructure and shared code that can be used by different layers without belonging exclusively to a specific feature or business responsibility.

Examples:

* General-purpose utilities.
* Kotlin extensions.
* Global constants.
* Shared base classes.
* Common technical abstractions.
* Interfaces for cross-cutting services.
* Dispatcher abstractions.

This directory must not become a generic container for code without a clearly defined responsibility.

**Restrictions:**

* Do not place repository implementations here.
* Do not place business logic here.
* Do not place UI components here.
* Do not place feature-specific code here.
* Do not introduce dependencies on `data` or `presentation`.

Platform-specific implementations must remain in their respective source sets.

## 1.3. data

Contains implementations related to data access, storage, and transformation.

It is responsible for communicating with local and external data sources and providing data to the domain layer through the corresponding interfaces.

Examples:

* Repository implementations.
* DataSources.
* APIs and network clients.
* Ktor.
* Supabase.
* Room.
* DataStore.
* DTOs.
* Persistence entities.
* Mappers between data and domain models.

### Structure

```text
data/
├── local/
│   ├── room/
│   └── datastore/
├── remote/
│   ├── api/
│   └── dto/
├── repository/
└── mapper/
```

The structure may grow according to project requirements, but duplication must be avoided and responsibilities must remain clearly separated.

### DataSources

DataSources encapsulate communication with a specific data source.

* Local DataSources handle access to databases and preferences.
* Remote DataSources handle communication with APIs and external services.
* Repositories coordinate data sources and expose models defined by the domain layer.

### DataStore

All DataStore access must be encapsulated within `data/local/datastore`.

* Do not access DataStore directly from a ViewModel.
* Do not access DataStore directly from a use case.
* Do not access DataStore directly from the presentation layer.
* Create one or more DataSources responsible for reading and writing preferences.

### Room

Room access must remain encapsulated within the data layer.

Database queries and persistence operations must be exposed through DataSources and repositories. Database entities must never be passed directly to the presentation layer.

## 1.4. domain

Contains exclusively the application's business rules and business logic.

It is the central layer of the architecture and must remain independent of implementation details.

Examples:

* Domain entities.
* Use cases.
* Repository interfaces.
* Business rules.
* Domain-specific validations.
* Shared abstractions such as `DispatchersProvider`, when needed.

**Restrictions:**

* Must not depend on `data`.
* Must not depend on `presentation`.
* Must not depend on persistence frameworks.
* Must not depend on HTTP clients.
* Must not contain DTOs or database entities.
* Must not make direct calls to APIs or external services.

Repository interfaces are defined in `domain`, while their implementations belong in `data`.

## 1.5. presentation

Contains the user interface and presentation logic.

It is organized by features (*feature-first*), grouping all elements related to each feature.

### Structure

```text
presentation/
├── features/
│   ├── home/
│   │   ├── HomeScreen.kt
│   │   ├── HomeViewModel.kt
│   │   ├── HomeUiState.kt
│   │   └── components/
│   │
│   └── profile/
│       ├── ProfileScreen.kt
│       ├── ProfileViewModel.kt
│       ├── ProfileUiState.kt
│       └── components/
│
├── components/
├── navigation/
├── theme/
└── utils/
```

Each feature must group its exclusive components:

* Screen.
* ViewModel.
* UiState.
* Feature-specific components.
* Presentation models, when needed.

### Reusable Components

Components shared across multiple features must be placed in `presentation/components`.

Before creating a new component:

1. Search for an existing equivalent.
2. Check whether it can be reused.
3. If variations are needed, prefer parameters or explicit variants.
4. Avoid duplicating components with the same purpose and visual behavior.

Visual components must follow the centralized design system in `presentation/theme`.

### State Management

* Use `StateFlow` to expose UI state.
* Use `collectAsStateWithLifecycle()` when available for the corresponding platform.
* Maintain a `UiState` for each screen or feature when appropriate.
* ViewModels must coordinate use cases and transform their results into presentation states.
* Do not implement business logic directly inside screens.

### Navigation

* Use type-safe navigation.
* Define routes using `@Serializable` classes or objects.
* Keep navigation configuration centralized.
* Avoid coupling ViewModels to concrete navigation implementations.

## 1.6. di

Contains the dependency injection configuration using Koin.

All dependency injection configuration must be centralized in this directory. Avoid scattering DI modules across different layers.

Example:

```text
di/
├── AppModule.kt
├── DataModule.kt
├── DomainModule.kt
└── PresentationModule.kt
```

Modules must register dependencies according to their responsibilities.

**Restrictions:**

* Use Koin as the only dependency injection solution.
* Do not introduce Hilt or Dagger.
* Do not create additional `di` directories inside individual layers.
* Keep dependencies explicit and properly organized.
* Platform-specific dependencies must be configured in their respective source sets when necessary.

---

# 2. Backend — Python + FastAPI

The backend uses a modular architecture that separates request handling, business logic, and data access responsibilities.

### General Structure

```text
backend/
└── app/
    ├── api/
    │   └── routers/
    ├── core/
    ├── models/
    ├── schemas/
    ├── services/
    ├── repositories/
    ├── dependencies/
    └── main.py
```

### Responsibilities

**api/routers/**

* Define API endpoints.
* Handle incoming requests.
* Validate input data using the appropriate schemas.
* Delegate processing to services.

**core/**

* General configuration.
* Environment variables.
* Security.
* Constants.
* Cross-cutting configuration.

**models/**

* Persistence models and entities used by the backend.

**schemas/**

* Pydantic schemas.
* Request and response validation.
* API communication contracts.

**services/**

* Implement backend business logic.
* Coordinate repositories and external services.
* Handle asynchronous operations when appropriate.

**repositories/**

* Encapsulate access to databases and external data sources.
* Prevent services from depending directly on persistence implementation details.

**dependencies/**

* Define shared FastAPI dependencies.
* Handle authentication, authorization, and shared resources.

### Backend Rules

* Keep routers, services, and repositories separated.
* Use asynchronous operations when supported by the underlying dependencies.
* Validate inputs and outputs using Pydantic where appropriate.
* Do not place complex business logic inside endpoints.
* Handle errors consistently.
* Store credentials and secrets in environment variables.
* Validate authentication and authorization on protected endpoints.
* Verify resource ownership before allowing access or modifications.

### AI Provider

* The AI provider is **Groq**, used for text generation (chat answers and LAB outputs).
* Only the FastAPI backend calls Groq. The app never calls Groq directly.
* The Groq API key is stored in the `GROQ_API_KEY` environment variable on the backend. It must never be added to the app or committed to the repository.
* The Groq client must be wrapped in a backend service so the provider and model can be changed through configuration without touching routers.
### Cost Principle

* The architecture must be **completely free**. Free alternatives must be evaluated before any paid service is introduced.

### RAG Stack

* **Embeddings:** generated locally in FastAPI with the model `paraphrase-multilingual-MiniLM-L12-v2` (multilingual, 384-dimensional vectors), **exported to ONNX and quantized to int8** (`onnx/model_quint8_avx2.onnx` from the official repository), run with `onnxruntime`. Text is tokenized with `sentencepiece` (`sentencepiece.bpe.model`), not with `tokenizers`, to save memory (see the measurement below). PyTorch and the `sentence-transformers` package are not installed in the backend. The pipeline must reproduce the model's mean pooling; the model does not normalize its vectors, so searches use cosine distance. Groq does not offer an embeddings API.
* **Vector storage and semantic search:** Supabase Postgres with the `pgvector` extension.
* **Answer generation:** Groq.
* Out of scope for now: Qdrant or any other vector database, and external embeddings providers.
* The model's maximum input is **128 tokens** (confirmed in `sentence_bert_config.json`). Longer text is truncated, so each chunk must fit within this limit, including the two special tokens.

### Free Plan Limits (checked 2026-11-05 from third-party sources; confirm on the official pricing pages)

| Service | Limit | Impact |
| --- | --- | --- |
| Render Free web service | 512 MB RAM, 0.1 CPU | The model fits with the low-memory setup (see the measurement below). CPU is the bottleneck. |
| Render Free web service | Spins down after 15 min with no inbound traffic; cold start of about 30–60 s; local filesystem is lost | The model must be included in the build, not downloaded at startup. The first request after idle is slow. |
| Render Free | 750 instance hours per month per workspace; no free background workers | Enough for one service. PDF processing runs inside the web service. |
| Supabase Free | 500 MB database | Holds the chunk text, the 384-dimensional vectors (about 1.5 KB each) and the vector index: roughly 100,000 chunks or more. |
| Supabase Free | 1 GB file storage | Stricter than the database limit: about 50 PDFs of 20 MB. |
| Supabase Free | Egress: 2–5 GB per month (sources disagree); 2 active projects | Enough for development. |
| Supabase Free | Project paused after 7 days of inactivity; manual reactivation | Acceptable for development. |

### Resource Estimate for the Embeddings Model on Render Free

* Model: about 118M parameters, about 0.44 GB of weights in fp32.
* Python + PyTorch + Sentence Transformers + FastAPI + PDF parsing: estimated **0.8–1 GB of RAM** at runtime.
* **Conclusion: with PyTorch the model is not expected to fit in 512 MB.** CPU is also very limited (0.1 CPU): embedding a long PDF can take minutes.
* **Decision (2026-11-05): use the same model in ONNX, quantized to int8** (about 120 MB), without PyTorch. Estimated RAM was 250–350 MB; the measurement below confirms 314 MB with the low-memory setup. There is a small loss of quality compared with the original model.
### Measurement on Render Free Limits (2026-11-05)

Measured with `backend/scripts/memory_benchmark` in Docker with `--memory=512m --memory-swap=512m --cpus=0.1`, Python 3.12, onnxruntime 1.20.1, FastAPI and pypdf imported, one onnxruntime thread, Spanish sample text.

| Setup | Peak RAM (container) | Result |
| --- | --- | --- |
| Default: `tokenizers` + onnxruntime memory arena | Killed for lack of memory (over 512 MB) with 100 pages | **Does not fit** |
| Low memory: `sentencepiece` + no memory arena + `malloc_trim` | **314 MB** with 30 and with 100 pages | **Fits**, about 200 MB of margin |

Where the memory goes (low-memory setup): Python + libraries 74 MB, `sentencepiece` 45 MB (the `tokenizers` version takes about 240 MB for this 250,000-token vocabulary), model 127 MB, embedding about 70 MB. Memory does not grow with the document length.

Speed on 0.1 CPU: model load about 17 s; embedding about **0.9 chunks per second** (100 pages = 303 chunks in about 5.5 min). The paraphrase check gives 0.89 similarity between a Spanish and an English question, against 0.00 for an unrelated sentence.

`sentencepiece` gives the same token ids as `tokenizers` for normal text; the only difference found was the order of pieces in an artificial string of 50 repeated letters.

Requirements that follow from the measurement:

* The backend must use the low-memory setup: `sentencepiece`, `enable_cpu_mem_arena = False`, one onnxruntime thread, and `malloc_trim(0)` after loading the model and after each batch.
* PDF processing takes minutes, so it must run in the background after the upload responds, and the app must show that a source is being processed.
* Render spins down after 15 min without inbound requests. Processing must not depend on staying awake for longer than that; how to handle it is decided in the feature's plan.
* Only one PDF is processed at a time, so the memory peak stays at one document.
* Measured with sample text; a real PDF parsed with `pypdf` should be checked when the pipeline is built.

### Fallback Alternatives if the ONNX int8 Model Stops Fitting (in order of preference)

1. **A smaller multilingual model in ONNX.** The vector size in pgvector must change to match.
2. **Another free host with more RAM** for the backend (to be evaluated), keeping Groq and Supabase.

Paid services (for example Render Starter) are considered only if none of these alternatives works.

### Deployment

* The backend runs on **Render** (Free plan) as a web service.
* Secrets and configuration (Groq API key, Supabase settings) are set as environment variables in Render, never in code.
* The app reaches the backend through its public Render URL, configured outside the source code like the Supabase settings.
* The embeddings model is downloaded during the build, not on each cold start.
* The app must handle the cold start (a long first request) with a clear loading state.

---

# 3. General Architecture Rules

The following rules apply throughout the project:

1. Keep presentation, domain, and data responsibilities separated.
2. The domain layer must not depend on external implementations.
3. Dependencies must point toward the domain, never in the opposite direction.
4. Avoid circular dependencies between modules and layers.
5. Avoid unnecessary abstractions and overengineering.
6. Reuse existing code before creating new implementations.
7. Keep platform-specific implementations outside shared code when appropriate.
8. Do not introduce new technologies or dependencies without justifying their necessity.
9. Follow the project's established patterns and conventions.
10. Prioritize readable, maintainable, testable, and scalable code.

**Fundamental principle:** Each layer must only know about the abstractions it needs to fulfill its responsibilities. Implementation details must remain encapsulated within the appropriate layer.
