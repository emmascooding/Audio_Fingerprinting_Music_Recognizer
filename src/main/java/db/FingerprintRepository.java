package db;
import fingerprint.Fingerprint;
import matching.MatchResult;
import java.sql.*;
import java.util.*;

public class FingerprintRepository {
    private final Connection connection;

    public FingerprintRepository(Connection connection) {
        this.connection = connection;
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

    public void batchInsert(long songId, List<Fingerprint> fingerprints) throws SQLException {
        String sql = "INSERT INTO fingerprints (hash, song_id, time_offset) VALUES (?, ?, ?)";
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            for (Fingerprint fp : fingerprints) {
                stmt.setInt(1, fp.hash());
                stmt.setLong(2, songId);
                stmt.setInt(3, fp.timeOffset());
                stmt.addBatch();
            }
            stmt.executeBatch();
        }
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