# Audio Fingerprinting Music Recognizer

A Java 21 audio fingerprinting and song recognition application backed by PostgreSQL. The system extracts spectral peaks from `.wav` audio files, generates landmark constellation hashes, stores them in PostgreSQL, and matches query audio clips against the indexed catalog.

## Prerequisites
* **Java Development Kit (JDK):** Version 21
* **Apache Maven:** 3.9+ (or use IntelliJ IDEA's bundled Maven runner)
* **Docker Desktop:** Running (required for Testcontainers integration tests and containerized deployment)

## Project Structure
* `src/main/java/audio` — `.wav` audio loading and preprocessing
* `src/main/java/dsp` — FFT, spectrogram generation, and signal robustness utilities
* `src/main/java/fingerprint` — Peak detection, constellation hashing, and fingerprint extraction
* `src/main/java/matching` — Time-offset histogram matching engine
* `src/main/java/db` — PostgreSQL JDBC repository and schema persistence
* `src/main/java/ui` — JavaFX desktop interface (`ui.Launcher`)
* `src/test/java` — JUnit 5 unit tests and Testcontainers PostgreSQL integration tests

## Build & Run Tests
Ensure Docker Desktop is running before executing tests, as `FingerprintRepositoryTest` uses Testcontainers to spin up an isolated PostgreSQL instance.

```bash
mvn clean package