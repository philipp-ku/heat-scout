# Non-functional requirements

Priorities follow MoSCoW (Must, Should, Could, Won't), see
[requirements/README.md](requirements/README.md).

| ID | Category | Requirement | Priority |
|---|---|---|---|
| NFR-001 | Privacy | Addresses are not stored permanently, unless the user submits a contact request with explicit consent (GDPR). | Must |
| NFR-002 | Privacy | Addresses and other personal data never appear in logs. | Must |
| NFR-003 | Performance | The result of an address search is shown in under 2 seconds (target value, to be confirmed, see [Q-012](open-questions.md)). | Should |
| NFR-004 | Availability | The outage of a data source does not block the app; the last imported data is shown together with its data date. | Must |
| NFR-005 | Legal | The liability disclaimer "orientation, not advice" is visible in the UI. | Must |
| NFR-006 | Legal | Data sources are credited according to their licenses (see [data-sources.md](data-sources.md)). | Must |
| NFR-007 | Legal | An imprint (*Impressum*) and a privacy notice (*Datenschutzerklärung*) are available. | Must |
| NFR-008 | Accessibility | The UI targets WCAG 2.1 level AA. | Should |
| NFR-009 | Maintainability | The code follows Clean Architecture as described in CLAUDE.md. | Must |
| NFR-010 | Maintainability | Domain and use cases are covered by automated tests. | Must |
| NFR-011 | Data freshness | The data date of each source is visible to the user. | Must |
| NFR-012 | Privacy | Requests for map tiles reveal which area a user views. Neither the API nor the reverse proxy logs tile paths or tile coordinates. | Must |
