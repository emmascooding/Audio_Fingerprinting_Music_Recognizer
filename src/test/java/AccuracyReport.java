import audio.AudioData;
import audio.WavLoader;
import db.FingerprintRepository;
import audio.AudioData;
import audio.WavLoader;
import db.FingerprintRepository;
import dsp.RobustnessEngine;
import fingerprint.Fingerprint;
import fingerprint.Fingerprinter;

import java.io.File;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Random;
import java.util.Set;

public class AccuracyReport {

    public static void main(String[] args) throws Exception {
        // 1. Charger le fichier de configuration
        Properties props = new Properties();
        try (InputStream input = AccuracyReport.class.getClassLoader().getResourceAsStream("db.properties")) {
            if (input == null) {
                System.out.println("Désolé, impossible de trouver db.properties dans src/main/resources");
                return;
            }
            props.load(input);
        }

        // 2. Lire les valeurs
        String url = props.getProperty("db.url");
        String user = props.getProperty("db.user");
        String password = props.getProperty("db.password");

        try (Connection conn = DriverManager.getConnection(url, user, password)) {
            FingerprintRepository repo = new FingerprintRepository(conn);

            // 3. Charger une chanson qui est DÉJÀ indexée
            String fileName = "ma_chanson_test.wav"; // ⚠️ Mets le même nom que celui dans IndexSongTest
            java.net.URL resource = AccuracyReport.class.getClassLoader().getResource(fileName);
            if (resource == null) {
                System.out.println("Impossible de trouver le fichier " + fileName + " dans src/test/resources/");
                return;
            }
            File testFile = new File(resource.toURI());
            AudioData originalAudio = WavLoader.loadWav(testFile);

            // Instanciation du Fingerprinter (qui n'est pas statique)
            Fingerprinter fingerprinter = new Fingerprinter();

            System.out.println("Début du rapport de précision...");
            System.out.println("========================================");

            // ========================================================
            // TEST 1 : L'effet du BRUIT
            // ========================================================
            double[] noiseLevels = {20.0, 10.0, 5.0, 0.0, -5.0};

            System.out.println("TEST 1 : Impact du bruit");
            for (double snr : noiseLevels) {
                AudioData noisyAudio = RobustnessEngine.addNoise(originalAudio, snr, new Random(42));

                List<Fingerprint> fps = fingerprinter.fingerprint(noisyAudio);
                Set<Integer> hashes = new HashSet<>();
                for (Fingerprint fp : fps) hashes.add(fp.hash());

                List<matching.MatchResult> results = repo.findMatches(hashes, 0);

                boolean success = !results.isEmpty() && results.get(0).score() > 0;
                System.out.printf("Bruit SNR %5.1f dB -> %s (Score max: %d)%n",
                        snr, success ? "Réussi" : "Échec",
                        results.isEmpty() ? 0 : results.get(0).score());
            }

            // ========================================================
            // TEST 2 : L'effet de la DURÉE du clip
            // ========================================================
            double[] durations = {3.0, 2.0, 1.5, 1.0, 0.5};

            System.out.println("\nTEST 2 : Impact de la durée du clip");
            for (double sec : durations) {
                AudioData cutAudio = RobustnessEngine.cut(originalAudio, sec);

                List<Fingerprint> fps = fingerprinter.fingerprint(cutAudio);
                Set<Integer> hashes = new HashSet<>();
                for (Fingerprint fp : fps) hashes.add(fp.hash());

                List<matching.MatchResult> results = repo.findMatches(hashes, 0);

                boolean success = !results.isEmpty() && results.get(0).score() > 0;
                System.out.printf("Durée %1f secondes -> %s (Score max: %d)%n",
                        sec, success ? "Réussi" : "Échec",
                        results.isEmpty() ? 0 : results.get(0).score());
            }

            System.out.println("========================================");
            System.out.println("Fin du rapport.");
        }
    }
}