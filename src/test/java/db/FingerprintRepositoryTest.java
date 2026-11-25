package db;
import fingerprint.Fingerprint;
import matching.MatchResult;
import org.junit.jupiter.api.*;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class FingerprintRepositoryTest {

    // 1. On déclare le conteneur Docker
    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("test_db")
            .withUsername("test")
            .withPassword("test");

    private static Connection connection;
    private FingerprintRepository repository;

    @BeforeAll
    static void setupDatabase() throws SQLException {
        // On se connecte au conteneur
        connection = DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());

        // On crée les tables manuellement (ou via Liquibase si tu préfères)
        try (Statement stmt = connection.createStatement()) {
            stmt.execute("""
                CREATE TABLE songs (
                    id BIGSERIAL PRIMARY KEY,
                    title VARCHAR(255),
                    artist VARCHAR(255),
                    duration INTEGER
                );
                CREATE TABLE fingerprints (
                    hash INTEGER NOT NULL,
                    song_id BIGINT REFERENCES songs(id),
                    time_offset INTEGER
                );
                CREATE INDEX idx_fingerprints_hash ON fingerprints(hash);
            """);
        }
    }

    @BeforeEach
    void setUp() throws SQLException {
        repository = new FingerprintRepository(connection);
        // Nettoyer la base entre chaque test
        try (Statement stmt = connection.createStatement()) {
            stmt.execute("TRUNCATE TABLE fingerprints, songs RESTART IDENTITY CASCADE");
        }
    }

    @AfterAll
    static void tearDown() throws SQLException {
        if (connection != null) connection.close();
    }

    // ==========================================
    // TEST 1 : Insertion (B-02)
    // ==========================================
    @Test
    void testSaveSongAndBatchInsert() throws SQLException {
        // 1. Insérer une chanson
        long songId = repository.saveSong("Test Song", "Test Artist", 180);
        assertTrue(songId > 0, "L'ID de la chanson doit être généré");

        // 2. Insérer des empreintes (Fingerprints)
        List<Fingerprint> fps = List.of(
                new Fingerprint(1111, 10),
                new Fingerprint(2222, 20),
                new Fingerprint(3333, 30)
        );
        repository.batchInsert(songId, fps);

        // 3. Vérifier qu'elles sont en base (requête manuelle)
        try (var stmt = connection.createStatement();
             var rs = stmt.executeQuery("SELECT COUNT(*) FROM fingerprints")) {
            assertTrue(rs.next());
            assertEquals(3, rs.getInt(1), "3 empreintes doivent être insérées");
        }
    }

    // ==========================================
    // TEST 2 : Matching (B-04) - Le test du document
    // ==========================================
    @Test
    void testFindMatches_SharedHash() throws SQLException {
        // 1. On crée 2 chansons
        long song1 = repository.saveSong("Song 1", "Artist 1", 200);
        long song2 = repository.saveSong("Song 2", "Artist 2", 200);

        // 2. On insère des empreintes.
        // ⚠️ Le hash 1234 est PARTAGÉ par les deux chansons (c'est le test demandé)
        repository.batchInsert(song1, List.of(
                new Fingerprint(1234, 10),
                new Fingerprint(5678, 10)
        ));
        repository.batchInsert(song2, List.of(
                new Fingerprint(1234, 5),
                new Fingerprint(9999, 15)
        ));

        // 3. On simule un clip avec les hashs 1234 et 5678 (qui viennent de la chanson 1)
        Set<Integer> clipHashes = Set.of(1234, 5678);
        int clipOffset = 0; // Le clip commence à la seconde 0

        // 4. On lance la recherche
        List<MatchResult> results = repository.findMatches(clipHashes, clipOffset);

        // 5. Vérifications
        assertFalse(results.isEmpty(), "On doit avoir des résultats");

        // Le premier résultat doit être la chanson 1 (score de 2 car 2 hashs ont matché)
        MatchResult bestMatch = results.get(0);
        assertEquals(song1, bestMatch.songId(), "La meilleure correspondance doit être la chanson 1");
        assertEquals(2, bestMatch.score(), "Le score doit être de 2");
        assertEquals(10, bestMatch.offset(), "L'offset calculé doit être 10 (10 - 0)");

        // La chanson 2 doit avoir un score de 1 (seul le hash 1234 a matché)
        MatchResult secondMatch = results.get(1);
        assertEquals(song2, secondMatch.songId());
        assertEquals(1, secondMatch.score());
    }
}
