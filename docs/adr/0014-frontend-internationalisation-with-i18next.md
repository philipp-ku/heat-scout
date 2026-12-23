# ADR-0014: Frontend internationalisation with i18next

- **Status:** Accepted
- **Date:** 2026-12-22
- **Deciders:** Philipp
- **Related:** #85, #73, #74, #77, US-201, US-204, NFR-005, NFR-008,
  ADR-0002, ADR-0013

## Context

The address search UI (#73) adds the first user-facing texts of the web
app: labels, suggestions, and messages for "not found", "outside the
covered cities", invalid input and an unavailable search. Later tickets
add the result panel, the timeline, the liability disclaimer (NFR-005)
and map legends (#74, #77).

Constraints:

- End users are homeowners in Berlin and Hamburg, so German texts are
  needed. Other users (and later B2B users) may prefer English.
- CLAUDE.md requires every file in the repository to be in English. The
  developer decided on 2026-12-22 that the texts are written in English
  in the code base and the frontend maps them to translated texts, with
  internationalisation set up now, not later.
- Frontend: TypeScript `~7.0.2`, React 19, Vite 8, Vitest 5
  (`frontend/package.json`). ADR-0013 found that some TypeScript tools
  do not yet work with TypeScript 7, so compatibility must be checked.
- Side project of a single developer: few dependencies, little tooling.

Checked on 2026-12-22 (npm registry and a scratch package with
`typescript` 7.0.2, React 19 and strict mode):

| Package | Version | License | Notes |
|---|---|---|---|
| `i18next` | 27.2.16 | MIT | Peer dependency `typescript ^5 \|\| ^6 \|\| ^7`. |
| `react-i18next` | 18.0.4 | MIT | Peer dependencies `react >=18`, `i18next >=27.0.1`, `typescript ^5 \|\| ^6 \|\| ^7`. |
| `react-intl` | 13.0.0 | BSD-3-Clause | Peer dependency `react >=18`. |
| `@lingui/core`, `@lingui/react`, `@lingui/cli` | 6.13.0 | MIT | Needs a macro (Babel) or compiler plugin and an extraction CLI. |

- Versions, licenses and peer dependencies are from `npm view` on
  2026-12-22.
- With `i18next` and `react-i18next`, the keys of an English catalog
  declared as `CustomTypeOptions.resources` are type-checked by
  TypeScript 7.0.2: `t('search.label')` compiles, `t('search.wrong')`
  is a type error.
- A German catalog typed with the mapped type `Translation` (see
  Decision) is checked for completeness by TypeScript 7.0.2: a missing
  key and an extra key are both type errors, while the German texts
  may differ from the English ones.

## Decision drivers

1. The code base stays English; texts are translated outside the code.
2. A missing translation or a mistyped key is found by the type check,
   not by a user.
3. Placeholders and plurals work without own code (for example
   "{{count}} addresses found").
4. Few dependencies and no extra build tooling; works with TypeScript 7.
5. Simple tests: components can be rendered in a known language.

## Considered options

1. **i18next with react-i18next:** JSON-like catalogs per language,
   `useTranslation()` hook, typed keys.
2. **react-intl (FormatJS):** ICU MessageFormat catalogs,
   `<FormattedMessage>` and `useIntl()`.
3. **Lingui:** messages written in the source and extracted by a CLI
   into catalogs.
4. **Own typed catalog:** a TypeScript object per language and a small
   `t()` function, no library.

### Option 1: i18next with react-i18next

- Pro: the most widely used React solution, actively maintained (the
  latest versions of both packages were published in December 2026,
  per `npm view <package> time.modified` on 2026-12-22), MIT.
- Pro: typed keys out of the box with TypeScript 7 (checked above).
- Pro: interpolation, plurals (`Intl.PluralRules`), nesting and
  fallback language built in; no build plugin.
- Con: two runtime dependencies (about 640 kB and 490 kB unpacked size
  per `npm view <package> dist.unpackedSize`; the bundle size is
  measured in #73); its own placeholder syntax `{{name}}`, not ICU.

### Option 2: react-intl (FormatJS)

- Pro: ICU MessageFormat is a standard; strong number, date and plural
  formatting; BSD-3-Clause.
- Con: keys are plain strings; type-safe ids need an extra declaration
  or the FormatJS CLI.
- Con: no stated TypeScript peer range; not checked with TypeScript 7
  beyond compiling a call.

### Option 3: Lingui

- Pro: small runtime, messages stay readable in the source.
- Con: needs a Babel macro or compiler plugin and an extraction step in
  the build and in CI, which is more tooling than this project wants.
- Con: the source texts would live in the components, which mixes
  English text and code more than a catalog does.

### Option 4: Own typed catalog

- Pro: no dependency; about 30 lines of code; full type safety with a
  `typeof en` shape.
- Con: placeholders, plurals, language detection and fallback are own
  code that must be written, tested and maintained.

## Decision

Chosen option: "Option 1: i18next with react-i18next", because it gives
typed keys with TypeScript 7, plurals and placeholders without own code,
and needs no build tooling. The developer chose it on 2026-12-22.

**Catalogs**

- The English catalog is the source: `frontend/src/i18n/locales/en.ts`
  exports a nested object `as const` with every key and its English
  text. It is the only place that defines keys.
- Every other language has one file with the same shape, typed against
  the English catalog, so a missing or extra key is a type error. The
  type widens every text to `string`, because `as const` gives the
  English texts literal types that a translation could never match:

  ```ts
  export type Translation<T = typeof en> = {
    readonly [K in keyof T]: T[K] extends string ? string : Translation<T[K]>
  }
  ```

  The first other language is German (`de.ts`, `const de: Translation`).
- Keys are semantic and grouped by feature (`search.notFound`,
  `search.outsideCoverage`), not the English sentence.
- Catalogs are TypeScript modules bundled with the app. Loading
  catalogs over HTTP is not needed while there are two languages.

**Code**

- Components get texts only through `useTranslation()` and `t(key)`.
  User-facing strings are never written directly in components.
- `frontend/src/i18n/i18n.ts` initialises i18next once, with the
  catalogs, `fallbackLng: 'en'`, `supportedLngs: ['de', 'en']` and
  React's escaping (`interpolation.escapeValue: false`).
- A type declaration (`frontend/src/i18n/i18next.d.ts`) declares the
  English catalog as `CustomTypeOptions.resources`, so `t()` accepts
  only existing keys.
- Texts from the API (for example a formatted address) are data and are
  shown as they are; API values such as result kinds are mapped to keys
  in the frontend.

**Language choice**

- The language comes from the browser (`navigator.languages`): the
  first entry whose primary subtag is supported wins, compared without
  regard to case, so `de-DE`, `de-AT` and `de` give German, and
  `["fr-FR", "de-DE"]` gives German too. A list without a supported
  entry, an empty list and a missing `navigator.languages` give
  English. This is a small own function, not the
  `i18next-browser-languagedetector` plugin, and it stores nothing in
  the browser.
- The `lang` attribute of the `html` element follows the active
  language (screen readers, NFR-008).
- A visible language switch is not part of this decision; it can be
  added later without a new ADR.

**Tests**

- Tests initialise i18next with a fixed language (English by default),
  independent of what jsdom reports as `navigator.languages`, so
  assertions use the English texts. One test checks the language
  choice; the type check covers the completeness of the catalogs.

**Repository language rule**

- User-facing texts are English in the source catalog and translated in
  further catalogs. CLAUDE.md states this under "Language" when this ADR
  is accepted. Translations (German catalog) are the only non-English
  content of the frontend.

## Consequences

- Positive: the code base stays English, and German users get German
  texts from the first UI ticket on.
- Positive: a missing translation or a mistyped key fails
  `npm run typecheck` and CI.
- Positive: adding a language is one catalog file and one entry in
  `supportedLngs`.
- Negative: two new runtime dependencies in the frontend.
- Negative: every UI ticket must add both the English and the German
  text; the reviewer checks the German wording (added to
  `.claude/agents/reviewer.md` with the CLAUDE.md update).
- Negative: i18next's placeholder syntax is not ICU; moving to ICU later
  would mean rewriting placeholders.
- Follow-up work:
  - #73 adds `i18next` and `react-i18next`, the i18n setup, the
    language choice and the first texts.
  - CLAUDE.md lists ADR-0014 under the tech stack and the accepted ADRs
    and adds the rule for user-facing texts in the pull request that
    accepts it.
