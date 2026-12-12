import audio.AudioData;
import audio.WavLoader;
import db.FingerprintRepository;
import fingerprint.Fingerprint;
import fingerprint.Fingerprinter;

import java.io.File;
import java.net.URL;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.List;

public class IndexSongTest {

    public static void main(String[] args) {
        // Nom du fichier à chercher dans le dossier src/test/resources/
        String fileName = "ma_chanson_test.wav";

        // Identifiants de la base
        String url = "jdbc:postgresql://localhost:5432/audio_db";
        String user = "postgres";
        String password = "postgres";

        System.out.println("Début de l'indexation...");

        try {
            // 1. Charger le fichier depuis les ressources du projet
            URL resource = IndexSongTest.class.getClassLoader().getResource(fileName);

            if (resource == null) {
                System.out.println("ERREUR : Impossible de trouver le fichier '" + fileName + "' dans le dossier src/test/resources/");
                return;
            }

            File file = new File(resource.toURI());

            // 2. Connexion à la base de données
            System.out.println("Connexion à la base de données...");
            Connection conn = DriverManager.getConnection(url, user, password);
            FingerprintRepository repo = new FingerprintRepository(conn);

            // 3. Charger le fichier WAV (Membre C)
            System.out.println("Lecture du fichier WAV...");
            AudioData audio = WavLoader.loadWav(file);
            System.out.println("Audio chargé : " + String.format("%.2f", audio.durationSeconds()) + " secondes");

            // 4. Générer les empreintes (Membre A)
            System.out.println("Génération des empreintes (FFT + Peaks + Hashing)...");
            Fingerprinter fingerprinter = new Fingerprinter();
            List<Fingerprint> fingerprints = fingerprinter.fingerprint(audio);

            System.out.println(fingerprints.size() + " empreintes générées.");

            // 5. Sauvegarder la chanson dans la base (Membre B)
            System.out.println("Sauvegarde de la chanson dans la table 'songs'...");
            long songId = repo.saveSong(file.getName(), "Artiste Inconnu", (int) audio.durationSeconds());

            // 6. Sauvegarder les empreintes dans la base (batchInsert)
            System.out.println("Sauvegarde des empreintes dans la table 'fingerprints'...");
            repo.batchInsert(songId, fingerprints);

            System.out.println("========================================");
            System.out.println("SUCCÈS ! La chanson a été indexée avec l'ID : " + songId);
            System.out.println("========================================");

            conn.close();

        } catch (Exception e) {
            System.out.println("ERREUR LORS DE L'INDEXATION :");
            e.printStackTrace();
        }
    }
}