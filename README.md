# Audio Fingerprinting Music Recognizer

A desktop application, like a small Shazam: play a few seconds of a song (from a file or through the
microphone) and it tells you which song it is.

![Recognize tab](docs/img/recognize.png)

It works in five steps, all written by the team:

1. **FFT** (our own Cooley-Tukey implementation) turns the sound into a spectrogram.
2. **Peaks**: the strongest points of the spectrogram form a "constellation".
3. **Hashing**: pairs of peaks become compact 32-bit fingerprints.
4. **Storage**: the fingerprints of every library song go into PostgreSQL (schema managed by Liquibase).
5. **Matching**: the clip's fingerprints are looked up in the database; the song whose hits line up in time wins.

## What you need

| | Needed for |
|---|---|
| **Java 21** | running from source (`mvn javafx:run`), or running the `.jar` |
| **Docker Desktop** | the PostgreSQL database (and the integration tests) |
| **Maven 3.9+** | building from source (IntelliJ's bundled Maven works) |
| WAV files, **44.1 kHz** | songs and clips. Convert anything else with `ffmpeg -i in.mp3 -ar 44100 -ac 1 out.wav` |

## Quick start

**1. Start the database** (once per session, from the project folder):

```bash
docker compose up -d db
```

The tables are created automatically the first time the app connects (Liquibase runs at startup).

**2. Start the app**, with either:

```bash
mvn javafx:run                                        # from source
```
```bash
mvn clean package -DskipTests                         # or: build once...
java -jar target/audio-fingerprint-1.0-SNAPSHOT-shaded.jar   # ...then run the jar
```

If your database is not on `localhost:5432`, set `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`
before starting the app (defaults: `localhost`, `5432`, `audio_db`, `postgres`, `postgres`).

## How to use it

### 1. Library tab: teach the app some songs
![Library tab](docs/img/library.png)

- **Add song...** indexes one WAV file. **Add folder...** indexes every WAV in a folder.
- A progress bar and a message show what is happening. **Cancel** stops after the current song.
- A song that is already in the library (same file name and duration) is skipped.
- The table lists everything indexed so far.

### 2. Recognize tab: identify a clip
![Recognize tab](docs/img/recognize.png)

- **Open WAV...** picks a clip. **Record 8 s** captures from the microphone (play the music near it).
- You get the waveform, the spectrogram, the **constellation** (red dots, can be hidden), and the
  best candidates. Each bar shows how strong a candidate is compared with the best one.
- The result is green when the match is confident, yellow when it is not.

### 3. Robustness Lab tab: how much damage can it take?
![Robustness Lab tab](docs/img/robustness.png)

- Choose the folder of songs you indexed. The lab cuts a clip from each song, adds noise, and checks that
  the right song is still found.
- Pick the sweep: **accuracy vs noise** (SNR from 40 dB, almost clean, down to 0 dB, noise as loud as the music)
  or **accuracy vs clip length** (2 to 15 seconds).
- The chart shows the percentage of songs recognised. The text box under it contains the exact numbers.

## Running the tests

```bash
mvn test        # unit tests (no Docker needed)
mvn verify      # also the integration tests: needs Docker running (Testcontainers starts PostgreSQL)
```

## CI/CD

Every push runs the Jenkins pipeline: Build, Unit tests, Integration tests (PostgreSQL container),
Quality (JaCoCo), Liquibase update and rollback check, Recognition check, Package (runnable jar archived).
See `Jenkinsfile`. *(Section on running Jenkins itself: see the DevOps notes.)*

## Project structure

| Package | Content |
|---|---|
| `audio` | WAV loading, microphone recording |
| `dsp` | FFT, windowing, spectrogram, robustness tools (noise, cut, gain) |
| `fingerprint` | peak detection, combinatorial hashing, `Fingerprinter` |
| `matching` | time-offset histogram matcher |
| `db` | JDBC repository, Liquibase startup migration, library indexing |
| `ui` | JavaFX interface (`ui.Launcher` is the entry point) |
| `tuning` | experiments used to choose the algorithm parameters |

## Troubleshooting

| You see | What it means | What to do |
|---|---|---|
| "Cannot reach the database" | PostgreSQL is not running | `docker compose up -d db`, wait a few seconds, click **Refresh** or try again |
| "The library is empty" | Nothing indexed yet | Library tab, then **Add folder...** |
| "This file is 48000 Hz" | Only 44.1 kHz audio is supported | `ffmpeg -i in.wav -ar 44100 out.wav` |
| "Unsupported or invalid WAV file" | Not a PCM WAV (for example an MP3 renamed to .wav) | Convert it with ffmpeg |
| "No microphone found" / Record is greyed out | No input device, or the OS blocks access | Plug one in; allow microphone access for Java in the OS privacy settings |
| "No confident match" | The clip is not in the library, or too noisy/short | Use a longer clip (8 s or more), or check the song was indexed |
| Window does not open from the jar | Wrong Java version | `java -version` must say 21 |
## Running the infrastructure

### Database
*   **Start the DB:** `docker-compose up -d`
*   **Port:** `5432`
*   **Database Name:** `audio_ci`
*   **User:** `ci` (Password: `ci`)
*   **Migrations:** The Liquibase changelog is located at `src/main/resources/db/changelog.xml`.
  *   Run migrations: `mvn liquibase:update`
  *   Rollback: `mvn liquibase:rollback -Dliquibase.rollbackCount=1`

### Jenkins
*   **Start Jenkins:** `docker run -d -p 8080:8080 -p 50000:50000 --name jenkins -v jenkins_home:/var/jenkins_home -v //var/run/docker.sock.raw:/var/run/docker.sock -e TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal jenkins/jenkins:lts-jdk21`
*   **Unlock:** Run `docker exec jenkins cat /var/jenkins_home/secrets/initialAdminPassword`
*   **Required Tools:** Under *Manage Jenkins → Tools*, add a JDK named `jdk-21` and Maven named `maven-3.9`.
*   **Git Fix:** Run `docker exec -u root jenkins git config --global --add safe.directory '*'` to prevent Git errors in the workspace.
*   **Webhook:** Configure a GitHub webhook to trigger the Multibranch Pipeline automatically.

### Tests
*   `mvn test` runs unit tests (no Docker needed).
*   `mvn verify` runs integration tests (`*IT`), which require Docker to be running for Testcontainers.
## Team

*(names and roles)*