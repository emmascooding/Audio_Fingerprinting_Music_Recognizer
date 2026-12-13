# Audio Fingerprinting Music Recognizer

A desktop application, like a small Shazam: give it a few seconds of a song, from an audio file or through the microphone, and it tells you which song it is.

Built with Java 21, JavaFX, PostgreSQL, Liquibase and Jenkins.

## Features

- **Recognition** from a WAV or MP3 file, or from an 8-second microphone recording
- **Visualisation** of the waveform, spectrogram and peak constellation
- **Song library**: add one file, a whole folder, or download tracks from Jamendo
- **Robustness Lab**: measures accuracy against added noise or clip length

## How it works

```mermaid
flowchart LR
    A[Audio] --> B[Spectrogram<br/>FFT]
    B --> C[Peaks<br/>constellation]
    C --> D[Hashes<br/>peak pairs]
    D --> E{Library or clip?}
    E -->|library song| F[(PostgreSQL)]
    E -->|clip| G[Matcher<br/>time-offset histogram]
    F --> G
    G --> H[Ranked candidates]
```

1. Our own Cooley-Tukey **FFT** turns the sound into a spectrogram.
2. The strongest points of the spectrogram form a **constellation** of peaks.
3. Pairs of peaks are combined into 32-bit **hashes**.
4. The hashes of each library song are **stored** in PostgreSQL.
5. The clip's hashes are looked up, and the song whose hits **line up in time** wins.

## Requirements

| Tool | Used for |
|---|---|
| Java 21 (JDK) | Building and running the application |
| Maven 3.9+ | Build and tests (IntelliJ's bundled Maven works) |
| Docker Desktop | The database, the tests and Jenkins |

An internet connection is also needed for the Jamendo download.

## Quick start

```bash
git clone https://github.com/emmascooding/Audio_Fingerprinting_Music_Recognizer.git
cd Audio_Fingerprinting_Music_Recognizer
docker compose up -d db     # start PostgreSQL
mvn javafx:run              # start the application
```

The tables are created by Liquibase the first time the application connects.

To run a packaged jar instead:

```bash
mvn clean package -DskipTests
java -jar target/audio-fingerprint-1.0-SNAPSHOT-shaded.jar
```

### Database settings

The defaults match `docker-compose.yml`. Override them with environment variables if needed.

| Variable | Default |
|---|---|
| `DB_HOST` | `localhost` |
| `DB_PORT` | `5432` |
| `DB_NAME` | `audio_db` |
| `DB_USER` | `postgres` |
| `DB_PASSWORD` | `postgres` |

## Using the application

### Library

- **Add song...** indexes one WAV or MP3 file.
- **Add folder...** indexes every WAV and MP3 file in a folder.
- **Download Jamendo...** searches Jamendo and indexes up to 10 downloadable tracks.
- **Cancel** stops a running import. A song with the same title and duration is skipped.

### Recognize

- **Open WAV...** (also accepts MP3) or **Record 8 s** (play the music near the microphone).
- The five best candidates are listed with their relative strength.
- A match is confident when its score is at least 10 and at least 1.5 times the runner-up's.

### Robustness Lab

- Choose a folder of **WAV** files that are already in the library.
- Run **accuracy vs noise** (SNR from 40 dB down to 0 dB) or **accuracy vs clip length**.
- Results appear as a chart and as exact numbers.

## Tests

```bash
mvn test      # unit and repository tests (Docker must be running)
mvn verify    # also the integration tests (*IT)
```

Testcontainers starts temporary PostgreSQL containers, so no manual database setup is needed.

## Database migrations

The changelog is `src/main/resources/db/changelog/db.changelog-master.yaml`.

```bash
mvn liquibase:update
mvn liquibase:rollback -Dliquibase.rollbackCount=1
```

## CI/CD

The `Jenkinsfile` defines these stages:

| Stage | What it does |
|---|---|
| Build | Compiles the project |
| Unit tests | Runs `mvn test` |
| Quality | Produces a JaCoCo coverage report |
| Start CI database | Starts a temporary PostgreSQL container |
| Integration tests | Checks Liquibase update and rollback |
| Recognition check | Indexes test songs and verifies that clips are recognised |
| Package | Builds and archives the jar |
| Deploy | On `main` or a tag, publishes the jar as a GitHub release |

### Running Jenkins

```bash
docker build -t audio-jenkins ci/jenkins
docker run -d --name jenkins -p 8080:8080 -p 50000:50000 --group-add 0 \
  -v jenkins_home:/var/jenkins_home \
  -v //var/run/docker.sock.raw:/var/run/docker.sock \
  audio-jenkins
docker exec jenkins cat /var/jenkins_home/secrets/initialAdminPassword
```

The socket path above is for Docker Desktop. On Linux, use `/var/run/docker.sock` on both sides.

Then, in Jenkins at <http://localhost:8080>:

1. Under **Manage Jenkins → Tools**, add a JDK named `jdk-21` and a Maven installation named `maven-3.9`.
2. Add a "Secret text" credential with the ID `github-token-secret` (used by Deploy).
3. Create a Multibranch Pipeline pointing to this repository.

The Deploy stage also needs the GitHub CLI (`gh`) inside the Jenkins container.

## Project structure

| Package | Content |
|---|---|
| `audio` | WAV/MP3 loading, resampling to 44.1 kHz, microphone recording |
| `dsp` | FFT, windowing, spectrogram, noise and cutting tools |
| `fingerprint` | Peak detection, hashing, `Fingerprinter` |
| `matching` | Time-offset histogram matcher |
| `db` | JDBC repository, Liquibase startup, library indexing, Jamendo client |
| `ui` | JavaFX interface (entry point: `ui.Launcher`) |
| `tuning` | Experiments used to choose the algorithm parameters |

## Troubleshooting

| Problem | What to do |
|---|---|
| "Cannot reach the database" | Run `docker compose up -d db`, wait a few seconds, click **Refresh** |
| Port 5432 is already in use | Stop the local PostgreSQL service, then start the container again |
| "The library is empty" | Add songs in the Library tab |
| "Unsupported or invalid audio file" | Convert it: `ffmpeg -i input -ar 44100 output.wav` |
| No microphone found | Plug one in and allow microphone access in the system settings |
| No confident match | Use a longer, cleaner clip, and check that the song is in the library |

## Contributors

- Imane Sindi
- Yasmin Bouaboud
- Nissrine Benallal