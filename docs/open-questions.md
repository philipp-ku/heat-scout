# Open questions

Anything unclear is recorded here instead of being assumed. IDs are never
reused. Status is `open` or `answered`.

| ID | Question | Context | Owner | Status | Answer |
|---|---|---|---|---|---|
| Q-001 | Does Hamburg provide the target areas of its heat plan (planned network expansion) as a WFS? | DS-HH-01 only shows the current heat supply. Needed for US-203. | developer | open | |
| Q-002 | Which tech stack (frontend, backend, hosting)? | Not decided yet; requires ADRs (see CLAUDE.md). | developer | open | |
| Q-003 | Which geocoding service (license, cost, GDPR)? | Needed for US-201. A new external service must be added to data-sources.md first. | developer | open | |
| Q-004 | How often are the heat plan data in Berlin and Hamburg updated? | Needed for US-106 and NFR-011. Not stated in the service capabilities. | developer | open | |
| Q-005 | What exactly is the granularity of the Berlin areas (block segment?) and what do we show for addresses on area boundaries? | DS-BER-01; affects US-202. | developer | open | |
| Q-006 | What are the legal requirements for forwarding leads to installers (consent, contract)? | US-401, US-402, NFR-001. | developer | open | |
| Q-007 | How do we map the different area categories of Berlin and Hamburg to a common model? | US-103. | developer | open | |
| Q-008 | Do we credit sources under dl-de/zero-2-0 in the UI voluntarily, and with which text? | dl-de/zero-2-0 does not require attribution; only DS-HH-03 (dl-de/by-2-0) does. Affects US-502 and the README. | developer | open | |
| Q-009 | Which attributes and which spatial granularity does the Hamburg layer `aktuelle_waermeversorgung_kwp` have? | DS-HH-01. Only GetCapabilities was checked; DescribeFeatureType and sample features still need to be analysed. Needed for US-102 and US-103. | developer | open | |
| Q-010 | Do we use DS-HH-02 (deep and medium-deep geothermal potential) in the prototype, and for which story? | The layer describes deep geothermal potential, which is relevant for heat networks rather than for single buildings. No story uses it yet. | developer | open | |
| Q-011 | Which Hamburg heat pump potential layers do we show: ground-source, air-source or both? | DS-HH-03 offers `erdwaermepumpenpotenzial` and `luftwaermepumpenpotenzial`. US-301. | developer | open | |
| Q-012 | Is 2 seconds the right target for the address search result, and how is it measured (percentile, network conditions)? | NFR-003. | developer | open | |
| Q-013 | Which rules define the simple heat pump suitability hint, and which data feed it in Berlin, where no heat pump potential layer is listed? | US-303. | developer | open | |
| Q-014 | Where do the installers for the referral come from (own partner network, existing directory, utilities)? | US-401; affects the business model. | developer | open | |
| Q-015 | Who is the legal operator named in the imprint (private person, company)? | US-503, NFR-007. | developer | open | |
| Q-016 | How long are contact requests (address and personal data) retained, and who deletes them? | NFR-001, US-402; GDPR storage limitation. | developer | open | |
