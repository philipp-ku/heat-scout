# ADR-0011: Hosting provider and environments

- **Status:** Proposed
- **Date:** 2026-12-13
- **Deciders:** Philipp
- **Related:** #28, #44, #17, NFR-001, NFR-002, NFR-004, NFR-007, ADR-0002, ADR-0006, ADR-0007, ADR-0008

ADR-0010 is reserved for the migration tool (#23) and is not written yet.

## Context

ADR-0002 decided to run MyHeatPlan as Docker containers on one EU VM and
left the provider open. Since then:

- ADR-0006 added self-hosted base map files (Protomaps PMTiles extract,
  glyphs, sprites), served as static files with HTTP range requests.
- ADR-0008 split the backend into an always-on API process and a separate
  import process that runs on a schedule, writes to the same PostGIS
  database and exits.
- `docker-compose.yml` defines the services `db` (`postgis/postgis:18-3.6`),
  `api` and `import` (profile `import`).

The developer wants three environments:

- **dev:** development and manual testing by the developer.
- **int:** integration environment, deployed from `main`, to try a
  release with real data before it goes to prod.
- **prod:** the public site.

Workload per environment (estimates, to be measured once the import is
built):

| Component | Memory | Disk | Notes |
|---|---|---|---|
| API (Spring Boot, JVM) | 0.75–1 GB | small | always on |
| Import (Spring Boot, JVM, GeoTools) | 1.5–2 GB peak | small | runs minutes, a few times a year (R-004), exits |
| PostGIS 18 | 1–2 GB (`shared_buffers` and cache) | a few GB | about 5 × 26,000 Berlin areas, about 2 × 26,000 Hamburg areas, plus the address index of ADR-0003 |
| Caddy (reverse proxy, TLS, static files) | < 100 MB | — | serves the frontend build and the PMTiles files |
| PMTiles base map | — | < 10 GB budget | extract size for the two city regions is still open (ADR-0006) |
| OS, Docker, logs | about 0.5 GB | 10 GB | |

A VM with **4 vCPU and 8 GB RAM** fits prod with headroom for an import
run next to the API. An environment with less traffic (int) fits into
**2 vCPU and 4 GB RAM** if the JVM heaps are capped (for example
`-Xmx768m` for the API and `-Xmx1536m` for the import).

Constraints: side project without revenue, so fixed cost matters most.
Personal data (addresses typed into the search, leads) must stay in the EU
and out of logs (NFR-001, NFR-002). Every component should be portable
between providers (ADR-0002, driver 5).

### Price research

Prices were researched on 2026-12-13. The providers' own price pages could
not be opened from the research environment, so all prices below come from
third-party summaries and are marked with their source. Prices are net
(excluding 19 % VAT) unless stated otherwise. Several providers raised
prices in 2026:

- **Hetzner** raised cloud prices on 1 April 2026 for all servers and again
  on 15 June 2026 for new orders and rescales. The shared CX line rose by
  about 30–38 %, the shared AMD CPX line by up to 175 %
  ([Northflank](https://northflank.com/blog/hetzner-cloud-server-price-increases),
  [webhosting.today](https://webhosting.today/2026/06/18/hetzners-price-increases-reached-209-the-30-headline-applied-to-a-different-tier/)).
  CX and CAX plans were reported as temporarily not orderable
  ([Better Stack](https://betterstack.com/community/guides/web-servers/hetzner-cloud-review/)).
- **OVHcloud** raised VPS prices on 1 April 2026, for example VPS-2 from
  €8.39 to €11.99 per month before discounts
  ([next.ink](https://next.ink/225720/ovhcloud-augmente-fortement-le-prix-de-ses-vps-2026-et-ipv4/)).

All prices must be checked on the provider's own page before ordering.

### CPU architecture

The `postgis/postgis:18-3.6` image on Docker Hub is published for
`linux/amd64` only (manifest list checked on 2026-12-13). Arm servers
(Hetzner CAX, Scaleway Arm, AWS Graviton) would need a self-built PostGIS
image. This ADR therefore considers x86 servers only.

## Decision drivers

1. Low fixed monthly cost for all three environments together.
2. EU data centre in Germany and a data processing agreement under
   Art. 28 GDPR (AVV) without extra cost.
3. Little to operate for one developer: snapshots or backups at the
   provider, simple API or Terraform support, monthly or hourly billing
   without long minimum terms.
4. Enough RAM for two JVM processes next to PostGIS on prod (ADR-0008).
5. Portability: plain Docker Compose on a Linux VM, no provider-specific
   services in the application.
6. int must not be able to affect prod.

## Considered options

### Provider

1. **Hetzner Cloud** (shared x86 CX line, Nuremberg or Falkenstein)
2. **netcup** VPS or root server (Nuremberg)
3. **IONOS** VPS
4. **OVHcloud** VPS
5. **Scaleway** instance plus managed PostgreSQL (Paris, Amsterdam)
6. **Hyperscaler** EU region with managed PostgreSQL (AWS Frankfurt as
   example)
7. **Contabo** Cloud VPS (region "European Union", German data centres;
   added on 2026-12-18 after the availability check)

### Environments

- **E-A:** dev local, int and prod on separate always-on VMs
- **E-B:** dev local, int on demand (created from a snapshot when
  needed), prod always on
- **E-C:** dev local, int and prod as two Compose projects on one larger VM
- **E-D:** dev local, no int, prod only

### Provider comparison (prod size, about 4 vCPU and 8 GB RAM)

| Provider and plan | vCPU / RAM / disk | Price per month | Billing | Backups | Source |
|---|---|---|---|---|---|
| Hetzner CX33 | 4 shared / 8 GB / 80 GB, 20 TB traffic | €8.49 + €0.50 IPv4 | hourly, capped at monthly price | automatic backups +20 % of server price; snapshots about €0.0143/GB | [cloudtally.eu](https://cloudtally.eu/hetzner-cloud-prices), [costgoat](https://costgoat.com/pricing/hetzner) (Dec 2026), [sparecores](https://sparecores.com/server/hcloud/cx33) |
| netcup VPS 1000 G12 (outdated, see the availability check below) | 4 shared / 8 GB / 256 GB | about €8.71 (€10.37 incl. VAT) | monthly, longer terms are cheaper | snapshots in the control panel (terms not checked) | [Valebyte](https://valebyte.com/es/blog/netcup-review-2026-the-price-performance-king-and-its-fine-print/) (Jul 2026) |
| Contabo Cloud VPS 4 | 4 shared / 8 GB / 100 GB, unlimited traffic (fair use) | about €6.40 (€7.62 incl. VAT) on a 1-month term, plus €2.00 setup | monthly, longer terms are cheaper | automatic backups about €1.65 (€1.96 incl. VAT) | [Contabo configurator](https://contabo.com/de/vps/) (2026-12-18), see option 7 |
| netcup RS 1000 G12 | 4 dedicated / 8 GB / 256 GB, 3 TB traffic | €14.87 (€12.37 with 12-month term), VAT treatment not stated | monthly | as above | [VPSBenchmarks](https://www.vpsbenchmarks.com/hosters/netcup/plans/rs-1000-g12) (2026) |
| IONOS VPS L+ | 4 / 8 GB / 240 GB | promotion about $8 for 3 months, regular price about $21–25, unclear | monthly, promotion needs 1-year term | not checked | [ionos.com](https://www.ionos.com/servers/vps), [VPS-Mart](https://www.vps-mart.com/blog/ionos-vps-vs-databasemart-vps) |
| OVHcloud VPS-2 | specs differ between sources | €11.99 before discounts (since 1 Apr 2026) | monthly, discount with 12-month term | not checked | [next.ink](https://next.ink/225720/ovhcloud-augmente-fortement-le-prix-de-ses-vps-2026-et-ipv4/), [VPSBenchmarks](https://www.vpsbenchmarks.com/hosters/ovhcloud/plans/vps-2) |
| Scaleway managed PostgreSQL DB-DEV-S | 2 / 2 GB, database only | about €11.40 (€0.0156/h) + €0.0993/GB storage, plus an instance for API and Caddy | hourly | backups €0.03/GB | [Scaleway pricing](https://www.scaleway.com/en/pricing/managed-databases-pricing/) (date not shown) |
| AWS RDS PostgreSQL db.t4g.medium, Frankfurt | 2 / 4 GB, database only | about $54 on demand, plus EC2, EBS storage and outbound traffic | hourly | snapshots extra | [Bytebase](https://www.bytebase.com/dbcost/rds/instance/db.t4g.medium.md) (Jul 2026) |

The Scaleway and AWS rows are not like for like: they price a managed
database only (2 vCPU, 2–4 GB), and the API and Caddy need an instance on
top. They are listed to show the order of magnitude. The Scaleway price
is undated on its page. Whether Scaleway's managed PostgreSQL offers
PostGIS was not confirmed.

### Option 1: Hetzner Cloud

- Pro: lowest checked price for 8 GB RAM with hourly billing and no
  minimum term; an int VM can be created and deleted as needed.
- Pro: snapshots, automatic backups, firewalls, a Terraform provider and
  an API; 20 TB traffic included in EU locations.
- Pro: data centres in Germany (Nuremberg, Falkenstein) and Finland.
- Con: two price rises in 2026; CX plans were at times not orderable.
  The fallback in that case is netcup (option 2).
- Con: CX is a shared-CPU line on older hardware generations; CPU-heavy
  imports may run slower.
- To verify when ordering: the AVV/DPA is offered in the account and
  covers the cloud products (not checked in this research).

### Option 2: netcup

- Pro: price for 8 GB RAM on par with Hetzner and three times the disk.
- Pro: AVV is created in the customer control panel at no extra cost
  ([s-edv.com guide](https://s-edv.com/anleitungen/netcup-av-vertrag-dsgvo-ccp-abschliessen-aenderungen)).
- Con: no hourly billing; the cheap prices come with longer terms
  ([trackvps](https://trackvps.com/netcup-vps)), so an on-demand int
  environment is not possible.
- Con: VPS line is shared CPU with fair use; no Terraform-grade API
  comparable to Hetzner's (not checked in detail).

### Option 3: IONOS

- Pro: German provider with German data centres.
- Con: promotion prices with 1-year terms; the regular price for 8 GB RAM
  is unclear and appears higher than Hetzner and netcup.

### Option 4: OVHcloud

- Pro: EU provider with data centres in Germany (Limburg) and France.
- Con: price rise of about 43 % in April 2026; specs and prices differ
  between sources; higher than Hetzner and netcup.

### Option 5: Scaleway with managed PostgreSQL

- Pro: no database operations (patches, backups).
- Con: managed database plus an instance for API and Caddy costs several
  times a single VM; PostGIS support not confirmed; database in France
  or the Netherlands, not Germany.

### Option 6: hyperscaler EU region

- Pro: managed services, wide choice of regions.
- Con: the database alone (about $54) costs about six times a whole
  Hetzner CX33 (€8.49);
  outbound traffic is billed; US parent company adds a CLOUD Act
  question to the privacy notice (NFR-007). Not suitable for this stage.

### Option 7: Contabo

Prices checked in the Contabo configurator on 2026-12-18
([Cloud VPS](https://contabo.com/de/vps/)); Contabo shows prices incl.
19 % VAT. Cloud VPS 4 (4 vCPU, 8 GB, 100 GB SSD, the smallest plan):
€7.62 per month on a 1-month term plus a €2.38 setup fee, €7.24 on a
12-month term, €6.85 on a 24-month term; automatic daily backups (ten
kept) €1.96 per month. One snapshot, a firewall, one IPv4 address and
unlimited traffic (fair use, 200 Mbit/s port) are included.

- Pro: lower price for 8 GB RAM than Hetzner CX33 (about €6.40 net
  against €8.49 net), but no hourly billing; monthly term possible.
- Pro: German company; the region "European Union" is served from its
  German data centres
  ([locations](https://contabo.com/de/locations/europe/)); a data
  processing agreement can be created in the customer control panel
  ([Contabo docs](https://docs.contabo.com/docs/products/dpa/what-is)).
- Con: no hourly billing and no smaller plan, so int costs the same as
  prod and an on-demand int (E-B) brings no saving.
- Con: shared vCPUs with a reputation for varying performance; imports
  may run slower. API and Terraform support were not checked.

### Environment options with Hetzner prices

All amounts per month, net. "Shared" costs are the off-site backup and
the domain, see below.

| Item | E-A separate VMs | E-B int on demand | E-C one VM for int and prod | E-D no int |
|---|---|---|---|---|
| dev | local, €0 | local, €0 | local, €0 | local, €0 |
| int | CX23 (2 vCPU, 4 GB, 40 GB): €5.49 + €0.50 IPv4 = **€5.99** | about 30 h per month on a CX23, a snapshot and a kept primary IPv4: **about €1** (estimate) | included in prod VM | — |
| prod | CX33: €8.49 + €0.50 IPv4 + €1.70 backups = **€10.69** | **€10.69** | CX43 (8 vCPU, 16 GB, 160 GB): €15.99 + €0.50 + €3.20 backups = **€19.69** | **€10.69** |
| Off-site database backup (Storage Box BX11, 1 TB) | about €3.20 | about €3.20 | about €3.20 | about €3.20 |
| Domain `.de` and TLS | about €1 (domain, estimate); TLS free via Let's Encrypt | about €1 | about €1 | about €1 |
| **Total net** | **about €20.90** | **about €15.90** | **about €23.90** | **about €14.90** |
| **Total incl. 19 % VAT** | **about €24.90** | **about €18.90** | **about €28.40** | **about €17.70** |

All prices as of 2026-12-13 from the sources below, except where a row
is marked as an estimate or undated.

Sources and notes for this table:

- CX23 €5.49 and CX43 €15.99:
  [Northflank](https://northflank.com/blog/hetzner-cloud-server-price-increases),
  [cloudtally.eu](https://cloudtally.eu/hetzner-cloud-prices); specs of
  CX43: [sparecores](https://sparecores.com/server/hcloud/cx43).
- Automatic backups cost 20 % of the server price and keep up to seven
  backups ([cloudtally.eu](https://cloudtally.eu/hetzner-cloud-prices)).
- Storage Box BX11: €3.20 net was listed by
  [WHTop](https://www.whtop.com/amp/plans/hetzner.com/128269) without a
  date; storage prices also rose on 1 April 2026
  ([Hetzner statement](https://www.hetzner.com/pressroom/statement-price-adjustment)),
  so the current price may be higher.
- The domain price is an estimate and was not researched.
- E-B: the int VM is created from a snapshot for a test and deleted
  afterwards. Estimate: 30 h × about €0.0075/h (monthly price divided by
  730 h, the exact hourly price was not checked) ≈ €0.23, plus a
  snapshot of 10–40 GB × €0.0143 ≈ €0.15–0.57, plus a kept primary IPv4
  €0.50, so €0.90–1.30. The saving against E-A is therefore about
  €4.70–5.10, depending on usage.

E-A and E-B in detail:

- **E-A** keeps int always available, so a deployment from `main` can run
  automatically, and int is a real copy of prod (same images, same
  Compose file, smaller VM). No provider backups on int: its data can be
  re-imported.
- **E-B** saves about €5 per month but needs a script that creates the
  VM, restores it and updates DNS, and int is not there when needed
  quickly.
- **E-C** costs more than E-A, because one VM with room for two stacks
  is larger than two small VMs, and an import on int competes with prod
  for memory (driver 6).
- **E-D** is the cheapest but every release goes to prod without a
  test on real infrastructure.

## Decision

Proposed: **Hetzner Cloud in a German location (Nuremberg or
Falkenstein), with environments as in E-A: dev local with Docker
Compose, int on a CX23, prod on a CX33 with automatic backups.** Expected
cost about **€21 net (about €25 incl. VAT) per month** for all three
environments.

Acceptance condition: before this ADR is set to `Accepted`, the
developer checks on Hetzner's own page that CX23 and CX33 are orderable
in a German location and that their prices still match this ADR. If not,
the decision switches to the netcup fallback below, or the ADR is
revised.

Availability check on 2026-12-18 (provider pages, checked in a browser):

- Hetzner: all Cost-Optimized plans (CX23, CX33, CX43, CX53 and the Arm
  CAX plans) were marked "nicht verfügbar", and all Regular Performance
  plans (CPX) "Produkt aktuell nicht bestellbar". The Storage Box BX11
  was orderable at €3.81 per month incl. VAT (€3.20 net), as assumed
  above.
- netcup ([VPS page](https://www.netcup.com/de/server/vps)), 12-month
  term: VPS 500 G12.5 (2 vCore, 4 GB, 64 GB) €8.26 net (€9.50 incl.
  VAT), VPS 1000 G12.5 (4 vCore, 8 GB, 128 GB) €14.50 net (€16.68 incl.
  VAT). The page offers 1-month terms (more expensive) and 24-month
  terms (26 % cheaper). The VPS 1000 G12 price in the comparison table
  above is outdated.
- Contabo: see option 7. Hetzner's server auction (used dedicated
  servers) started at about €104 per month incl. VAT for the offers
  shown, too expensive for this stage.
- Decision of the developer: order nothing until the deployment ticket
  is planned, then check Hetzner again. The ADR stays `Proposed` until
  then. No VM is needed before the first deployment.

Reasons: Hetzner has the lowest checked price for the RAM we need among
providers with hourly billing and no minimum term (Contabo is cheaper
but bills monthly, see option 7), bills
by the hour without a minimum term, and offers snapshots, backups,
firewalls and an API. With Hetzner prices, E-A keeps int and prod apart
for only about €5 more than no int at all, and allows an automatic
deployment to int.

If Hetzner CX plans are not orderable at the time of the first
deployment, the fallbacks are, in this order (prices of 2026-12-18,
including the Hetzner Storage Box and the domain):

1. **Contabo:** Cloud VPS 4 for prod (with automatic backups) and for
   int, about €18.70 net (about €22.20 incl. VAT) per month on a 1-month
   term, plus €4.76 incl. VAT setup fees once.
2. **netcup:** VPS 1000 G12.5 (prod) and VPS 500 G12.5 (int), about €27
   net (about €32 incl. VAT) per month on a 12-month term. Snapshots
   are included; the price of automatic backups was not checked.

The setup below does not depend on the provider.

Setup per environment (int and prod identical except size and secrets):

- **OS and access:** a current Ubuntu LTS image, SSH with keys only,
  automatic security updates (`unattended-upgrades`), provider firewall
  open for 22 (restricted where possible), 80 and 443 only.
- **Containers:** Docker Compose with the services `db`, `api`, `import`
  and a new `caddy` service. Images are built in CI and pulled from a
  registry; the details belong to the deployment ticket.
- **Reverse proxy and TLS:** Caddy terminates TLS with automatic
  Let's Encrypt certificates, serves the frontend build and the PMTiles,
  glyph and sprite files (ADR-0006) as static files with range requests,
  and proxies `/api` to the API. Database and API ports stay bound to the
  Docker network or `127.0.0.1`.
- **Import schedule:** a systemd timer on the host runs
  `docker compose --profile import run --rm import`. systemd is preferred
  over cron because it logs to the journal, shows the last result with
  `systemctl status` and can catch up a missed run (`Persistent=true`).
  The interval is decided in the deployment ticket; data change a few
  times a year (R-004), so weekly is enough.
- **Backups:** provider backups of the prod VM (daily, seven kept) plus a
  nightly `pg_dump` of the prod database to the Storage Box, so a copy
  exists outside the VM and its snapshots. The address and area data
  can be re-imported; the dump matters most for leads (E4), which are
  personal data. Dumps are encrypted before they leave the VM (for
  example with `age`), kept for a limited time (for example 30 days), and
  the Storage Box credentials are kept only on the VM. Tool, key handling
  and retention period are decided in the deployment ticket.
- **Monitoring basics:** an external uptime check on the public health
  endpoint, Docker log rotation, and an alert when the import timer
  fails. Logs must not contain addresses (NFR-002). An uptime service
  only sees our own health endpoint, not user data.
- **GDPR:** sign Hetzner's AVV before personal data is stored; servers
  only in German locations; list the hoster in the privacy notice
  (NFR-007).

## Consequences

- Positive: all three environments for about €25 per month incl. VAT.
- Positive: int and prod run the same images and Compose file, so a
  release is tested on the same setup as prod.
- Positive: no provider-specific service in the application; moving to
  another provider means a new VM and a restore.
- Negative: the developer runs two VMs (updates, TLS, backups,
  monitoring).
- Negative: prices rose twice in 2026 at Hetzner; a further rise or a
  sold-out plan would mean resizing or moving to the fallback provider.
- Negative: shared CPUs; import runs may be slower than on dedicated
  cores. Moving prod to a dedicated-core plan is a resize, not a
  re-architecture.
- Follow-up work:
  - Deployment ticket: Caddy service and production Compose file, image
    registry and CI deployment to int (automatic) and prod (manual),
    systemd timer for the import, backups, uptime check and log rotation.
  - #17: the health endpoint shows only the overall status to every
    caller (`show-components: never`), so it can serve the public uptime
    check. The deployment ticket verifies this through Caddy.
  - Measure memory use of API, import and PostGIS on int and adjust VM
    sizes.
  - Check the AVV on the provider page when ordering.
  - If int runs out of memory during an import, resize it to a CX33
    (about €3 more per month).
  - After acceptance: add this ADR to the accepted ADRs in CLAUDE.md and
    replace "provider not chosen yet" under Status.
