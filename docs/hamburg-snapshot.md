# Snapshot of the Hamburg data

Cloud sessions cannot read the Hamburg WFS: `geodienste.hamburg.de` resets
the connection (seen on 2026-12-23, the reason is unknown). A snapshot holds
the responses of the service as files. It is created once on a computer that
can reach the service. A local nginx container then replays it, so that the
unchanged Hamburg imports `hamburg`, `hamburg-addresses` and
`hamburg-solar-potential` can run in a cloud session. The heat pump potential
(DS-HH-03) is not part of the snapshot.

The snapshot is only for development and tests. Without the Compose override
described below, the imports read the live WFS.

## Content

| Files | Layer | Source |
|---|---|---|
| `zielszenario.hits.xml.gz`, `zielszenario.features.xml.gz` | `de.hh.up:zielszenario` | DS-HH-04 |
| `hauskoordinaten.hits.xml.gz`, `hauskoordinaten.features.xml.gz` | `dog:Hauskoordinaten`, only the properties that the import requests | DS-HH-05 |
| `regierungsbezirke.hits.xml.gz`, `regierungsbezirke.features.xml.gz` | `dog:Regierungsbezirke`, only the properties that the import requests | DS-HH-05 |
| `gebaeude.hits.xml.gz`, `gebaeude.features.xml.gz` | `de.hh.up:gebaeude` (solar potential), only the properties that the import requests | DS-HH-06 |
| `dachseiten.hits.xml.gz`, `dachseiten.features.xml.gz` | `de.hh.up:dachseiten` (roof sides of the solar potential), only the properties that the import requests, without the geometry | DS-HH-06 |
| `manifest.json` | Origin and checksums of the files | |

The `hits` file is the response with the number of features, the `features`
file the response with all features. The XML is unchanged and compressed with
gzip.

`manifest.json` contains:

- `downloadedAt`: start of the download in UTC
- per source: ID in [data-sources.md](data-sources.md), license with link and
  the attribution text
- per file: name, request URL, number of features of the layer, size in bytes
  and SHA-256 of the compressed file

All three sources are under dl-de/by-2-0, which requires the attribution.
Always keep `manifest.json` together with the files.

## Create the snapshot

On the Mac, with access to `geodienste.hamburg.de`:

```bash
mkdir -p ~/hamburg-snapshot
./scripts/create-hamburg-snapshot.sh ~/hamburg-snapshot/YYYY-MM-DD
```

Use the current date as the name. The script needs `curl`, `gzip` and Bash 4
or later (macOS ships Bash 3.2). The responses are stored next to the
target until they are compressed. They are about 500 MB uncompressed for
DS-HH-04 and DS-HH-05, plus about 450 MB for the buildings of DS-HH-06. The
compressed snapshot of 2026-12-26 with these layers has 68 MB. The size of
the roof sides of DS-HH-06, added with #192, is not known yet. One request may
take up to 5 minutes for DS-HH-04 and up to 20 minutes for DS-HH-05 and
DS-HH-06, like in the imports.

The script fails with exit status 1 and names the layer if a download fails,
a response is incomplete, a layer is empty or its number of features differs
from the hits response. It then leaves no files behind. An existing target is
never overwritten.

## Store the snapshot

Copy the whole directory to the project files as
`hamburg-snapshot/YYYY-MM-DD/`. Never commit it to git; keep it outside the
repository.

## Use the snapshot in a cloud session

Run all commands in the repository root and in the same shell, because the
steps share variables. A Claude session starts a new shell for every command
call, so it must repeat the `export` and the `snapshot_compose` line in each
call. The project files are in `/mnt/project-files`.

1. Set the snapshot directory and check the files against the manifest:

   ```bash
   export HAMBURG_SNAPSHOT_DIR=/mnt/project-files/hamburg-snapshot/YYYY-MM-DD
   (cd "$HAMBURG_SNAPSHOT_DIR" &&
     jq -r '.sources[].files[] | "\(.sha256)  \(.name)"' manifest.json | sha256sum --check)
   ```

2. Start the database and the API, then run the three imports. The replay
   starts with the first import:

   ```bash
   snapshot_compose=(docker compose -f docker-compose.yml -f scripts/hamburg-snapshot/compose.yml --profile import)
   "${snapshot_compose[@]}" build api import
   "${snapshot_compose[@]}" up -d --wait db api
   "${snapshot_compose[@]}" run --rm import --source=hamburg
   "${snapshot_compose[@]}" run --rm import --source=hamburg-addresses
   "${snapshot_compose[@]}" run --rm import --source=hamburg-solar-potential
   ```

   A snapshot without the `gebaeude` or `dachseiten` files cannot serve the
   last import. Snapshots from before #192 have no `dachseiten` files.
   On 2026-12-24 the first two imports succeeded in a cloud session (41
   seconds and about 2 minutes), on 2026-12-27 the last one (under 6 minutes,
   without the roof sides).
   The `build` step needs direct access to the
   Maven repositories. In a Claude cloud session, containers cannot use the proxy of
   the session without extra settings; build the images `myheatplan-api` and
   `myheatplan-import` with `hamburg-snapshot/build-cloud-images.sh` from the
   project files instead.

3. Stop the containers; the database keeps its data:

   ```bash
   "${snapshot_compose[@]}" down
   ```

The replay answers only the ten requests of the snapshot. Everything else
gets status 404 with the text "not part of the snapshot". If an import later
requests other layers or properties, change the requests in
`scripts/create-hamburg-snapshot.sh` and `scripts/hamburg-snapshot/nginx.conf`
and create a new snapshot.

If Compose reports `hamburg-snapshot` as unhealthy, `HAMBURG_SNAPSHOT_DIR`
does not contain a readable snapshot.

## Refresh the snapshot

There is no automatic refresh. Create a new snapshot with the current date,
copy it to the project files and set `HAMBURG_SNAPSHOT_DIR` to the new
directory. Delete the old one when it is no longer needed.

## Limits

- An import from the snapshot stores the day of the import as the data date,
  not the day of the download. The download time is only in `manifest.json`.
- `scripts/refresh-all-sources.sh` always uses the live services. With a
  snapshot, start the three Hamburg imports one by one as shown above.
