# AGENTS.md — DocuMind

## General Rules

* Read `SPEC.md` before implementing features.
* Follow Figma designs as the source of truth for UI.
* Do not invent functionality outside the specification.
* Prioritize clean, reusable, maintainable code.
* Implement incrementally, never everything at once.
* Ask before making major architectural changes.

## Architecture

* Language: Kotlin
* UI: Jetpack Compose
* Backend: FastAPI
* Authentication and database: Supabase
* AI integration: See `SPEC.md` for the configured provider and implementation details.

## AI & RAG

* All AI requests must go through FastAPI.
* Never expose API keys or secrets in the frontend.
* Keep the RAG pipeline modular and configurable.
* Ensure LAB parameters affect actual backend execution.
* Prioritize retrieved document context in AI responses.
* Never fabricate document citations.

## Security

* Validate Supabase JWTs on protected endpoints.
* Enforce resource ownership and Supabase RLS.
* Never expose service-role keys or secrets.
* Store credentials in environment variables.
* Validate uploaded files, types, and sizes.

## UI Consistency

* Search for existing Compose components before creating new ones.
* Reuse shared components for recurring UI patterns.
* Centralize styles through the design system.
* Prefer configurable variants over duplicated components.
* Check all affected screens when modifying shared components.
* Validate UI changes for regressions.

## Strings

* Always put every user-visible text in the strings files (`shared/src/commonMain/composeResources/values/strings.xml` and `values-es/strings.xml`). Never write it directly in Kotlin code.
* This includes labels, messages, errors, content descriptions, placeholders, units, and the sample texts used in `@Preview` functions.
* Reuse an existing string before adding a new one. Add every new string in English and in Spanish.
* Use format arguments (`%1$s`, `%1$d`) and `plurals` instead of joining texts or numbers in code.
* Mark texts that must not be translated (brand names, symbols) with `translatable="false"`.
* Technical values that the user never sees (keys, routes, table and column names, file paths) stay in code as constants.