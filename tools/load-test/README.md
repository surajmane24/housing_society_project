# Load test: how much memory does a server need while people upload pictures?

The tool puts a server in a container with a fixed amount of memory, lets 6 threads upload pictures without a pause to three addresses (expenses,
notices and, as residents, complaints) and 200 threads read, and measures the memory of the process. It gave the figure "Java heap + 1,050 MB" of the main README, section "File storage" (F-008 T-23b), and is
used again for every feature that adds an upload address.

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
./be.sh                      # the server: 1,562 MB, -Xmx512m, MALLOC_ARENA_MAX=2, 6 processors
./seed.sh                    # the accounts
./run.sh try 120             # a try of 2 minutes with the label "try"
python win.py try            # the figures and marks (run it in the folder of the results)
./down.sh                    # removes the containers and their data
```

The real run is `./run.sh B 7200 2000` (120 minutes, at least 2,000 accepted pictures). `python watch.py B` next to it ends a run that cannot pass
any more; leave it out when you want the figures of all 120 minutes in any case. On Windows also run `awake.ps1 > power.log` in PowerShell: it
writes the power state every minute, so you can show afterwards that the computer did not sleep and stayed on mains power. `run.sh` reads Java's direct memory (`direct.sh`)
before and after the load. `LOAD_ARENAS= ./be.sh` starts the control run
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

All other settings, with their defaults, are in `env.sh`. The passwords there are the published local ones of `.env.example`.

## The marks

| Mark | A run passes when                                                                                      |
| ---- | ------------------------------------------------------------------------------------------------------ |
| P1   | `oom_kill` is 0 and the container was not restarted                                                    |
| P2   | no HTTP 500 at all, and no `OutOfMemoryError` in the log                                               |
| P3   | the highest memory of the process (`anon`) is at most 90 % of the limit                                |
| P4   | the median of minutes 50 to 60 is at most 15 MB above the median of minutes 20 to 30                   |
| P5   | at least 120 minutes under load and 2,000 accepted pictures, some at every address in every 10 minutes |
| P6   | the median of minutes 110 to 120 is at most 20 MB above the median of minutes 50 to 60                 |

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
