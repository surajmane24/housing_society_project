# Load test: how much memory does a server need while people upload pictures?

The tool puts a server in a container with a fixed amount of memory, lets 6 threads upload pictures without a pause to three addresses (expenses,
notices and, as residents, complaints) and 200 threads read, and measures the memory of the process. It gave the figure "Java heap + 1,200 MB" of the main README, section "File storage" (F-009, run of 26 December 2026), and is
used again for every feature that adds an upload address, and for the exports of F-012.

**Only against a server and a database of its own.** The scripts make their own containers (`hspload-...`) and use their own ports (48xxx). Never
point `LOAD_API` at a server that somebody uses.

## What it needs

- Docker, Java 21 (JDK), Python 3 and bash (Git Bash on Windows). About 4 GB of free memory.
- The backend, built with its test classes: `./mvnw -DskipTests package` in `backend/`. The pictures are made with `TestPhotos` of the backend tests.
- For a long run: mains power, no sleep (`awake.ps1` on Windows), and no build or test next to it.

## How to run it

```
cd tools/load-test
./up.sh                      # own PostgreSQL, S3 server and mail catcher; the pictures (once, about a minute)
./be.sh                      # the server: 1,712 MB, -Xmx512m, MALLOC_ARENA_MAX=2, 6 processors
./seed.sh                    # the accounts
./run.sh try 120             # a try of 2 minutes with the label "try"
python win.py try            # the figures and marks (run it in the folder of the results)
./down.sh                    # removes the containers and their data
```

The real run is `./run.sh B 7200 2000` (120 minutes, at least 2,000 accepted pictures). `python watch.py B` next to it ends a run that does not count
(no samples, the computer slept) or has missed P3; leave it out when you want the figures of all 120 minutes in any case. G1 and G2 need the whole run. On Windows also run `awake.ps1 > power.log` in PowerShell: it
writes the power state every minute, so you can show afterwards that the computer did not sleep and stayed on mains power. `run.sh` reads Java's direct memory (`direct.sh`)
before and after the load, and keeps the memory areas of the process (`/proc/1/smaps`) every 10 minutes and once after the load, each as a file in
`<label>.smaps/`; `python smaps.py B.smaps/*` shows them side by side. It uses no Java native memory tracking: that adds memory and would falsify P3. `LOAD_ARENAS= ./be.sh` starts the control run
without `MALLOC_ARENA_MAX`: the server is then stopped after less than a minute.

Pictures, classes, results and the complete server log (written during the run, so Docker cannot throw old parts away) go to `LOAD_OUT` (default: `hsp-load-test` in the temporary folder), never into the repository.

## Accounts

One account may try 60 uploads an hour, and the server works on one file of a person at a time. So the tool uses many accounts, gives each of them
at most one upload at a time, and takes every accepted file back at once (`DELETE /api/v1/...-files/{id}`; at most 20 files may wait).

| Setting                    | Default                 | Who                                          |
| -------------------------- | ----------------------- | -------------------------------------------- |
| `LOAD_ACCOUNTS_EXPENSES`   | `9100000001-9100000050` | people who may upload files of expenses      |
| `LOAD_ACCOUNTS_NOTICES`    | `9100000101-9100000150` | people who may upload files of notices       |
| `LOAD_ACCOUNTS_COMPLAINTS` | `9100000201-9100000250` | residents: owners with a flat, no other role |

`seed.sh` makes them (invented people of one society: Society Admins for expenses and notices, owners for complaints). One upload address gets up to about 2,000 tries an hour, 50 accounts carry 3,000.
The tool logs in with the login code from the mail catcher; a second run within a minute must wait, because a number gets one code a minute and 5 an hour.
**When more than 1 % of the uploads are answered 429, the run does not count** (`run.sh` ends with 1): it measured refusals.

## With exports (F-012 AC-11.10)

`LOAD_EXPORTS=2` (default 0) before `seed.sh` and `run.sh` adds two threads that ask for the largest file of each kind in turn, without a pause, while the uploads
and the readers go on: 50,000 payments, 20,000 expenses and 10,000 flats as Excel, 2,000 flats with long names in Devanagari as PDF, and both reports in both
formats. Two is what one server makes at the same moment. `seed.sh` then also makes these rows and 40 people who are Treasurer and Committee member
(`LOAD_ACCOUNTS_EXPORTS`, default `9100000301-9100000340`; each may make 30 files an hour, so 40 people carry 1,200). The run is

```
export LOAD_EXPORTS=2
./up.sh && ./be.sh && ./seed.sh
./run.sh X 900               # 15 minutes
python win.py X
```

P1, P2 and P3 are judged; P5, G1 and G2 need 120 minutes and are not. An export that is answered 500 counts in P2. The output also has, for each kind, the
number of files, the largest size and the slowest answer; the answers 200, 409 and 429 apart; and for how long both threads waited for a file at the same moment.
A run in which one kind was never made does not count (`run.sh` ends with 1).

All other settings, with their defaults, are in `env.sh`. The passwords there are the published local ones of `.env.example`.

## The marks

| Mark | A run passes when all are true                                                                                                                  |
| ---- | ----------------------------------------------------------------------------------------------------------------------------------------------- |
| P1   | `oom_kill` is 0 and the container was not restarted                                                                                             |
| P2   | no HTTP 500 at all, and no `OutOfMemoryError` in the complete log                                                                               |
| P3   | the highest memory of the process (`anon`) in the whole run is at most 90 % of the limit (1,540.8 MB of 1,712)                                  |
| P5   | at least 120 minutes under load and 2,000 accepted pictures, some at every address in every 10 minutes; at most 1 % of the uploads answered 429 |
| G1   | the straight line (least squares) through all samples of minutes 20 to 120: slope + 2 x standard error at most +20.0 MB an hour                 |
| G2   | the 5 % value of minutes 90 to 120 is at most 15.0 MB above the 5 % value of minutes 20 to 50                                                   |

The Manager fixed them on 2026-12-26 (`docs/features/F-009-complaints/01-requirements.md`, AC-17.2, with the exact definitions). G1 and G2 replaced P4 and P6, which
compared medians of 10-minute windows and failed more than one good server in three by chance; `win.py` still prints both for information. What the pair
finds: a constant leak of 15 MB an hour or more; a smaller one can stay unseen. **A mark is never changed to make a run pass.**

Answers 503 (both picture places are taken for 5 seconds) and 422 (the picture with 50 scans; a heavy picture that meets the time limit of 6
seconds) are intended.

## Files

| File                                              | What                                                                 |
| ------------------------------------------------- | -------------------------------------------------------------------- |
| `Load.java`, `Pics.java`                          | the load; the pictures. CI compiles both                             |
| `env.sh`, `up.sh`, `be.sh`, `seed.sh`, `seed.sql` | settings and the test server                                         |
| `run.sh`, `win.py`, `watch.py`                    | one run, its figures, its watcher                                    |
| `direct.sh`, `smaps.py`                           | where the memory is: Java's direct buffers; the areas of the process |
| `awake.ps1`, `down.sh`                            | no sleep on Windows; remove everything                               |

## Do others still get their pictures stored? (B-004, AC-B004.9)

`HeavyPictures` uploads the heaviest pictures with two and three accounts, one and 20 at a time, while another person uploads a phone photo every 4 seconds. After
`up.sh`, `be.sh` and `seed.sh`:

```
( . ./env.sh; cd "$LOAD_OUT"; LOAD_SECONDS=120 java -Xmx400m -cp classes HeavyPictures )
```

It takes about 13 minutes and prints the answers and times of each scene; the result is 1 when the other person was refused. It needs 23 accounts and logs in with each
of them once, so a second run within an hour needs `LOAD_ACCOUNTS_COMPLAINTS` with a later start.
