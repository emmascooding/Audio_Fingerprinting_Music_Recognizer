package db;

import fingerprint.Fingerprint;
import matching.MatchResult;
import matching.StoredHit;

import java.sql.*;
import java.util.*;

public class FingerprintRepository {
    @FunctionalInterface
    private interface SqlWork {
        void run() throws SQLException;
    }

    public static final int DEFAULT_BATCH_SIZE = 2_000;

    private final Connection connection;
    private final int batchSize;

    public FingerprintRepository(Connection connection) {
        this(connection, DEFAULT_BATCH_SIZE);
    }

    public FingerprintRepository(Connection connection, int batchSize) {
        if (batchSize <= 0) {
            throw new IllegalArgumentException("batchSize must be > 0, got " + batchSize);
        }
        this.connection = connection;
        this.batchSize = batchSize;
    }


    public long saveSong(String title, String artist, int duration) throws SQLException {
        String sql = "INSERT INTO songs (title, artist, duration) VALUES (?, ?, ?) RETURNING id";
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, title);
            stmt.setString(2, artist);
            stmt.setInt(3, duration);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return rs.getLong("id");
            }
        }
        throw new SQLException("Failed to insert song");
    }

    /**
     * Number of indexed songs (the UI uses it to detect an empty library).
     */
    public int countSongs() throws SQLException {
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM songs")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    /**
     * All indexed songs, newest first (Library tab table, and id -> title lookup).
     */
    public List<SongInfo> listSongs() throws SQLException {
        List<SongInfo> songs = new ArrayList<>();
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT id, title, artist, duration FROM songs ORDER BY id DESC")) {
            while (rs.next()) {
                songs.add(new SongInfo(rs.getLong("id"), rs.getString("title"),
                        rs.getString("artist"), rs.getInt("duration")));
            }
        }
        return songs;
    }

    /**
     * Duplicate detection (plan: by title + duration).
     */
    public boolean songExists(String title, int duration) throws SQLException {
        String sql = "SELECT 1 FROM songs WHERE title = ? AND duration = ? LIMIT 1";
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, title);
            stmt.setInt(2, duration);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        }
    }

    /**
     * Saves the song row and all its fingerprints in one transaction.
     */
    public long saveSongWithFingerprints(String title, String artist, int duration, List<Fingerprint> fingerprints) throws SQLException {
        long[] id = new long[1];
        inTransaction(() -> {
            id[0] = saveSong(title, artist, duration);
            insertInBatches(id[0], fingerprints);
        });
        return id[0];
    }

    /**
     * Inserts all fingerprints of a song, chunked, in one transaction.
     */
    public void batchInsert(long songId, List<Fingerprint> fingerprints) throws SQLException {
        inTransaction(() -> insertInBatches(songId, fingerprints));
    }

    private void insertInBatches(long songId, List<Fingerprint> fingerprints) throws SQLException {
        String sql = "INSERT INTO fingerprints (hash, song_id, time_offset) VALUES (?, ?, ?)";
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            int pending = 0;
            for (Fingerprint fp : fingerprints) {
                stmt.setInt(1, fp.hash());
                stmt.setLong(2, songId);
                stmt.setInt(3, fp.timeOffset());
                stmt.addBatch();
                if (++pending == batchSize) {
                    stmt.executeBatch();
                    pending = 0;
                }
            }
            if (pending > 0) stmt.executeBatch();
        }
    }

    /**
     * Runs the work in a transaction. If the caller already switched auto-commit off, the caller
     * owns the transaction and we just do the work.
     */
    private void inTransaction(SqlWork work) throws SQLException {
        if (!connection.getAutoCommit()) {
            work.run();
            return;
        }
        connection.setAutoCommit(false);
        try {
            work.run();
            connection.commit();
        } catch (SQLException | RuntimeException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    public List<StoredHit> findHits(Set<Integer> hashes) throws SQLException {
        if (hashes.isEmpty()) return Collections.emptyList();

        String sql = "SELECT song_id, hash, time_offset FROM fingerprints WHERE hash = ANY(?)";
        List<StoredHit> hits = new ArrayList<>();
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            Array sqlArray = connection.createArrayOf("integer", hashes.toArray(new Integer[0]));
            stmt.setArray(1, sqlArray);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    hits.add(new StoredHit((int) rs.getLong("song_id"),
                            rs.getInt("hash"), rs.getInt("time_offset")));
                }
            }
        }
        return hits;
    }

    public List<MatchResult> findMatches(Set<Integer> hashes, int clipOffset) throws SQLException {
        if (hashes.isEmpty()) return Collections.emptyList();

        String sql = """
                    SELECT song_id, (time_offset - ?) AS offset_diff, COUNT(*) AS score
                    FROM fingerprints
                    WHERE hash = ANY(?)
                    GROUP BY song_id, offset_diff
                    ORDER BY score DESC
                    LIMIT 10
                """;

        List<MatchResult> results = new ArrayList<>();

        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setInt(1, clipOffset);

            Integer[] hashArray = hashes.toArray(new Integer[0]);
            Array sqlArray = connection.createArrayOf("integer", hashArray);
            stmt.setArray(2, sqlArray);

            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    results.add(new MatchResult(
                            rs.getLong("song_id"),
                            rs.getInt("offset_diff"),
                            rs.getInt("score")
                    ));
                }
            }
        }
        return results;
    }
}