# Deploying the daily paper run on Render

The agent is a batch job: it wakes, advances the paper run through any new trading sessions, saves its
state, prints a status block, and exits. "Run daily" just means triggering that once a day. On Render
that's a **Cron Job**, with the track record stored in **Postgres** (a cron job's own filesystem is
wiped between runs, so a file wouldn't survive — see [ARCHITECTURE.md](ARCHITECTURE.md) for how the
`PaperStateStore` port makes this a one-adapter swap).

Everything needed is in the repo: a [`Dockerfile`](../Dockerfile), the `render` Spring profile
([`application-render.properties`](../src/main/resources/application-render.properties)), and a
[`render.yaml`](../render.yaml) blueprint that creates the cron job **and** the database and wires them
together.

## One-time setup

1. Make sure this repo is on GitHub (it is: `amitrangra-labs/trade-sentinel`).
2. In Render: **New ▸ Blueprint**, pick this repo, and **Apply**. Render reads `render.yaml` and
   creates two resources: the `trade-sentinel-db` Postgres database and the `trade-sentinel-paper`
   cron job. It injects the database's connection string into the job as `DATABASE_URL` automatically.
3. Add a payment method when prompted. Cron jobs are **not** free — roughly **$1–2/month** (a small
   per-second charge for a run that lasts a few seconds, with a ~$1/month minimum). The free Postgres
   plan works but **expires after ~30 days**; switch it to a paid plan to keep the history beyond that.

That's it. The job then runs on its schedule with no further action.

## What it does each run

At **22:30 UTC, Monday–Friday** (just after the US market close, so the day's bars exist) it:

1. fetches recent daily bars for `AAPL,MSFT,SPY` from Yahoo,
2. loads the saved state from Postgres,
3. advances the agent through every session since it last ran, up to today,
4. saves the new state, and
5. prints the status block to the job's logs — equity, today's decision, holdings, running record.

Open the job in Render and read its **Logs** to watch it over time; each run ends with the same block
you see locally:

```
 trade-sentinel · PAPER · as of 2024-12-27
 equity    : 10810.95 EUR   (+8.11% vs 10000.00 EUR start)
 today     : STAND DOWN — no strategy signals today
 holding   : CCC x8
 record    : 520 days · 20 trades · 50% win · PF 1.82 · max drawdown 3.8%
 verdict   : PASS ✅
```

To run it immediately rather than waiting for the schedule, use **Trigger Run** on the job's page.

## Changing settings

- **Schedule** — edit `schedule` in `render.yaml` (standard cron, UTC) and redeploy, or change it in the
  Render dashboard.
- **Symbols / starting capital** — edit `application-render.properties` and push; or override per-run in
  the dashboard by adding env vars (e.g. `TRADESENTINEL_YAHOO_SYMBOLS`).
- **Reset the track record** — in the Postgres dashboard run `DELETE FROM paper_state;` (or
  `TRUNCATE paper_state;`); the next run starts fresh from the initial capital.

## Caveats

- **Yahoo from a datacenter IP** can be rate-limited or blocked. The data source sits behind the
  `MarketDataProvider` port, so if Yahoo misbehaves the fix is a new adapter (a keyed provider), not a
  change to the agent.
- **This is paper only** — a simulated broker, no real orders, no real money. Connecting a live broker
  is a separate, deliberate step (a future `LiveBroker` behind the `BrokerGateway` port).

## Free alternative: run it daily on your Mac

No cloud, no cost, no database — the file store is the default. A `launchd` agent triggers the run on
weekdays. Scripts are in [`scripts/`](../scripts):

```bash
./scripts/install-launchd.sh
```

That installs `~/Library/LaunchAgents/com.amitrangralabs.trade-sentinel.paper.plist`, which runs
[`scripts/paper-daily.sh`](../scripts/paper-daily.sh) **Mon–Fri at 22:30 local time** (after the US
close). State persists to `data/paper-state.json` and resumes exactly like the cloud version; each
run's output is appended to `data/paper-daily.log`.

- **Watch it:** `tail -f data/paper-daily.log` — every run ends with the status block.
- **Run it now** (don't wait for the schedule): `./scripts/paper-daily.sh`
- **Change the time:** `TS_HOUR=18 TS_MINUTE=0 ./scripts/install-launchd.sh` (re-run to refresh).
- **Pick the JDK:** the script finds a Java 26 runtime itself (sdkman, `JAVA_HOME`, `java_home`, or
  `PATH`); override with `TS_JAVA=/path/to/jdk26/bin/java`.
- **Reset the record:** `rm data/paper-state.json` — the next run starts fresh.
- **Uninstall:** `./scripts/uninstall-launchd.sh` (keeps your data and logs).

### Replaying past data

The same script can replay historical data instead of fetching live — useful to see a full track
record build up without waiting day by day. Use the bundled offline history (`csv`, covering
2023‑01‑02 → 2024‑12‑27), a separate state file so it won't touch your live record, and `TS_AS_OF` as
a stand‑in "today":

```bash
TS_DATA_SOURCE=csv TS_AS_OF=2024-12-27 TS_STATE=data/paper-replay.json ./scripts/paper-daily.sh
```

Run it again with a later `TS_AS_OF` (same `TS_STATE`) to step forward from where it stopped, exactly
as the daily job does. To pull an older Yahoo window instead of the CSV, pass flags through, e.g.
`TS_AS_OF=2023-06-30 ./scripts/paper-daily.sh --trade-sentinel.yahoo.from=2022-01-01`.

The one caveat: `launchd` only fires while your Mac is awake and logged in. If it's asleep at 22:30 the
run is skipped that day — it simply catches up the missed sessions on the next run, because the agent
advances through *every* unprocessed day, not just one.
