package db;

import matching.HitLookup;
import matching.StoredHit;

import java.sql.SQLException;
import java.util.List;
import java.util.Set;

public final class DbHitLookup implements HitLookup {

    private final FingerprintRepository repository;

    public DbHitLookup(FingerprintRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<StoredHit> findMatches(Set<Integer> hashes) {
        try {
            return repository.findHits(hashes);
        } catch (SQLException e) {
            throw new IllegalStateException("Database lookup failed", e);
        }
    }
}
