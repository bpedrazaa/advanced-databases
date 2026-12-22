# YCSB Document Database Benchmark

Benchmark of **MongoDB 7.0.43**, **CouchDB 3.5.2** and **PostgreSQL 17** for
INFO-H-415 Advanced Databases. PostgreSQL is the relational baseline required by
the brief, not a third document database. One command, `uv run bench`, runs the
setup, the loads, the measurements, the analysis and the report.

- **Part A, YCSB**: synthetic key-value workloads through a customized
  YCSB 0.17.0. PostgreSQL stores each record in a JSONB column.
- **Part B, DBLP**: the DBLP bibliography as JSON documents in all three
  databases. PostgreSQL is a hybrid table with the filtered columns and the
  document in a JSONB column.

The same infrastructure, resources and parameters are used for all three
systems, one database at a time.

## Requirements

- **Docker** with Compose v2. On Windows and macOS use Docker Desktop; prefer a
  clone inside WSL, because files read from a Windows drive are slower in the
  containers.
- **uv**, which installs Python 3.12 and the pinned packages from `uv.lock`:
  Linux and macOS: `curl -LsSf https://astral.sh/uv/install.sh | sh`;
  Windows PowerShell: `powershell -ExecutionPolicy ByPass -c "irm https://astral.sh/uv/install.ps1 | iex"`.
- About **40 GB** of free disk for the DBLP data, MongoDB, CouchDB and
  PostgreSQL.
- For measurements: AC power and the performance power profile. On Linux:
  `powerprofilesctl set performance`. On Windows: the High performance plan.

All commands are run from the repository root.

## Quick start

1. Download [`dblp.xml.gz`](https://dblp.org/xml/dblp.xml.gz) (1.1 GB) and
   [`dblp.dtd`](https://dblp.org/xml/dblp.dtd) into the parent directory of the
   repository. `DBLP_DIR` can point somewhere else; see [Data](#data).
2. Run setup and the first data load:

   ```bash
   uv run bench setup        # Docker, docker/.env, client image, YCSB, databases
   uv run bench data         # dblp.xml.gz -> dblp.jsonl, about 10 min
   uv run bench load         # all three databases, verified, about 40 min
   uv run bench run test     # whole chain on reduced data, about 18 min
   ```

3. For a measurement, close other applications, connect the AC adapter and set
   the performance profile. Then run the point you need:

   ```bash
   uv run bench run normal      # complete benchmark, about 11 h 20 min
   uv run bench run custom      # your settings in custom.toml
   uv run bench scaling --run   # four-size series, then the analysis
   ```

   `bench run` shows the plan and estimated duration, then the progress live.
   `uv run bench status` shows the progress from another terminal.

4. The report is written at the end of the run. To write it again or analyse a
   previous run:

   ```bash
   uv run bench analyze         # asks which run; Enter selects the latest
   uv run bench analyze 1       # the latest run directly
   uv run bench analyze --open  # the same, and opens the report in a browser
   ```

The final scaling series generates its four samples from the full DBLP JSON
Lines. Run `uv run bench data` first; after `uv run bench setup` and
`uv run bench data`, the series can run directly.

`uv run bench test` runs the **unit tests**, without Docker.
`uv run bench run test` runs the **benchmark test mode**, on reduced data.

## Commands and modes

```bash
uv run bench setup                    # once, and after a change of uv.lock or the client image
uv run bench data                     # convert the DBLP dump to JSON Lines
uv run bench load [--sample [N]]      # load all three databases if missing, then verify
uv run bench run test|normal|custom   # one benchmark point
uv run bench scaling [--run]          # four-size series and its analysis
uv run bench status                   # progress of the run in progress
uv run bench analyze [RUN] [--open]   # report of a run, with Excel and CSV
uv run bench test                     # unit tests
```

`bench run` measures one point. The selection of parts, databases, workloads,
queries and steps stays in the preset or in `custom.toml`; there are no extra
selection flags. `bench load` is optional because a run loads any missing data
before measuring. `--plan` shows the plan without running and `--yes` skips the
confirmation prompt. The runner starts only the database being measured and
records the machine, containers, versions and power state in `meta.txt`.

| Mode | What it does | Duration |
|---|---|---:|
| `test` | Both parts on reduced data: YCSB 1,000 records and operations, one repetition; DBLP on a 100,000-document sample, one repetition. | ~18 min |
| `normal` | YCSB A-F with 100,000 records, 100,000 operations, one thread and 3 repetitions; full DBLP with 10 repetitions, index builds, writes, cold cache and compaction. | ~11 h 20 min |
| `custom` | Your settings. Copy `custom.example.toml` to `custom.toml`; missing keys come from `normal`. | yours |

The test mode writes under `results/dev-*`; those are not measurements. The
normal mode is in `bench/presets/normal.toml`; the test mode inherits and reduces
it.

## Data

Download `dblp.xml.gz` (1.1 GB, 5.3 GB uncompressed) and `dblp.dtd` (13 kB) into
the parent directory of the repository, or into `DBLP_DIR`:

```text
Advanced Database/          # any name
├── advanced-databases/     # this repository
├── dblp.xml.gz
└── dblp.dtd
```

`uv run bench data` decompresses the archive, keeps it, and writes `dblp.jsonl`
and its manifest next to the downloaded files. A file of a few kB instead of
1.1 GB is the page dblp.org shows to check that the visitor is not a robot;
download it again with a browser. The manifest records the counts and the
SHA-256 of the XML and the JSON Lines.

The manifest of the full dump used for the final series is kept at
`results/boris_mongo_couch_postgres/dblp.manifest.json`.

`uv run bench load` loads MongoDB `dblp.publications`, CouchDB `dblp` and
PostgreSQL `dblp.publications`, only where the target is missing or incomplete.
It verifies total and per-type counts, the year type, and a sample of 1,000
documents against the JSON Lines. The sample target is `dblp_sample`; a sample
is replaced without `--force`. `bench run` uses the same load and verification
path before measuring.

PostgreSQL keeps a hybrid `publications` table with `id`, `type`, `year`, `venue`
and the `doc` JSONB column. The JSON Lines schema is produced by
`dblp/dblp_to_jsonl.py`, the table by `dblp/load_postgres.py`, and
`dblp/verify_load.py` checks the loaded fields.

## What is measured

YCSB runs workloads A-F (read/update, read-only, latest reads/inserts, short
scans and read-modify-write) with one client thread and the official bindings.
PostgreSQL uses the `postgrenosql` binding. Each workload starts from a freshly
loaded database; the load is recorded too.

DBLP runs seven queries with the same meaning in all three databases:
`point_read`, `author_search`, `year_type_filter`, `per_year`, `top_venues`,
`top_authors` and `coauthors`. Parameters are drawn from the JSON Lines with a
fixed seed (415), and every query is checked against the expected result before
and after each measured execution. The steps are `prepare`, `noindex`, `build`,
`index` and `cold`, with the query variants and write costs recorded in the run.
The definitions are in `bench/dblp_queries.py` and `bench/dblp_indexes.py`; the
parameters and expected results are in `bench/dblp_params.py`.

## Scaling series

The series has one point per size:

| Preset | YCSB records | DBLP documents |
|---|---:|---:|
| `bench/presets/sizes/1k.toml` | 1,000 | 1,000 |
| `bench/presets/sizes/10k.toml` | 10,000 | 10,000 |
| `bench/presets/sizes/100k.toml` | 100,000 | 100,000 |
| `bench/presets/sizes/1m.toml` | 1,000,000 | 1,000,000 |

```bash
uv run bench scaling --run   # 1K, 10K, 100K and 1M, then the analysis
uv run bench scaling         # series.csv, fits.csv, points.csv and scaling.png
```

Every size uses one repetition, the sample of its size and the DBLP steps
`prepare`, `build` and `index`. Run the sizes in order: each point replaces the
`dblp_sample` database. The command sets the final resource profile
(`DB_CPUSET=4-5`, `CLIENT_CPUSET=6-7`, `DB_MEMORY=4096m`,
`CLIENT_MEMORY=2048m`, `MONGO_CACHE_GB=1.5`); the metadata of each point records
the effective values.

The four samples are generated from the full `dblp.jsonl` with seed 415 when
they are missing; the first point creates the sample and its parameters. The
included series used a dump with `dblp.jsonl` SHA-256
`49d3f028523c241f816827a34874562a2aaae7a07c325f3a9b142b45137cbc05`.
A fresh DBLP download is a different corpus, so it produces different samples
and numbers.

The runs are filed under `results/<machine>/`; `--machine` selects the name. The
analysis reads only that directory, keeps the latest run of each size and part,
and writes its files into a timestamped `_scaling/` directory. The included
series is under `results/boris_mongo_couch_postgres/`.

## Results

The final series is included under `results/boris_mongo_couch_postgres/`. It has
one run per size and the analysis:

| Size | Run prefix |
|---|---|
| 1K | `2026-12-18_18-15-46_` |
| 10K | `2026-12-18_18-48-18_` |
| 100K | `2026-12-18_19-24-23_` |
| 1M | `2026-12-18_20-43-28_` |

The four prefixes are the input of
`2026-12-19_06-36-51_scaling/points.csv`. The 1M run is the official report:
[report.html](results/boris_mongo_couch_postgres/2026-12-18_20-43-28_report/report.html).
Earlier exploratory runs from other machines are not included.

These directories are outputs, not inputs: the benchmark can be rerun without
them. They let you inspect the measurements and rebuild the reports. The
included run has one repetition and a 1M DBLP sample, so its verdict is "yes,
with reservations". The scaling points are single measurements.

A run started by hand writes `results/<date>_ycsb/`, `results/<date>_dblp/` and
its report `results/<date>_report/`; the scaling command files its points under
`results/<machine>/`. The report contains `report.html`, `report.md`, the
`.xlsx`, `data/measurements.csv`, `data/summary.csv`, `data/comparison.csv`,
`data/conditions.csv` and `charts/`. `meta.txt` holds the machine, settings,
power state, versions and resources, and `run.log` the output. The report
explains medians, p95, consistency, variants and index costs in its "How to read
this report" section.

## Reproducing the included results

After `uv run bench setup` and `uv run bench data`, the final series and its
analysis are:

```bash
uv run bench scaling --run
```

This generates the four samples and their parameters from `dblp.jsonl`, runs the
four sizes and writes the reports. The 1M point is the
`bench run custom --config bench/presets/sizes/1m.toml` configuration with the
fixed scaling profile.

For the full benchmark instead of the sample series:

```bash
uv run bench run normal
```

## Tests

`uv run bench test` runs the unit tests of the runner, the analysis, the DBLP
conversion and verification, the presets and the YCSB helpers. They need no
Docker and no database.

The YCSB binding tests need Java, Maven and the databases running, from
`YCSB-0.17.0/`:

```bash
mvn test -pl site.ycsb:mongodb-binding,site.ycsb:couchdb-binding -am
```

The benchmark itself is checked by `uv run bench run test`.

## Limitations

- **One machine, one node.** A single host and one server process per database.
- **One client thread.** Sequential latencies and one-thread throughput, not
  behaviour under concurrent load.
- **Different clients.** YCSB uses the official core with the MongoDB, CouchDB
  and PostgreNoSQL bindings; DBLP uses `pymongo` and HTTP requests, and some
  CouchDB query work runs in the client.
- **Durability is equal, not free.** MongoDB uses journaled writes and CouchDB
  syncs each write before answering.
- **CouchDB views.** Views are JavaScript, and a Mango JSON index cannot index
  array elements. CouchDB needs a view for the aggregations; MongoDB and
  PostgreSQL compute them at query time.
- **Data size.** The scaling series uses a DBLP sample of the stated size; the
  normal run uses the full DBLP file (8.7 million publications; `www` records
  are excluded).
- **Conditions.** A meaningful measurement needs AC power and the performance
  profile. The report records the actual conditions.

## Troubleshooting

- `docker/.env is missing` or `the image benchmark-client:1 is missing`: run
  `uv run bench setup`.
- `Docker does not answer`: start Docker; on Windows or macOS start Docker
  Desktop.
- A container does not start with `cpuset ... invalid`: the CPU sets in
  `docker/.env` do not exist on this machine. Remove them; the runner computes
  them.
- A script fails after a Windows clone with `\r: command not found`: line
  endings. `.gitattributes` keeps LF; clone again.
- `bench load` refuses a full target: the target holds a different number of
  documents. Use `--force` only to replace it.
