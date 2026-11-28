package tuning;

import fingerprint.Fingerprint;
import matching.HitLookup;
import matching.StoredHit;

import java.util.*;

/** A fake database that lives in memory: hash -> every place it occurs. */
class InMemoryIndex implements HitLookup {

    private final Map<Integer, List<StoredHit>> byHash = new HashMap<>();
    private int totalFingerprints = 0;

    void addSong(int songId, List<Fingerprint> fingerprints) {
        for (Fingerprint f : fingerprints) {
            byHash.computeIfAbsent(f.hash(), k -> new ArrayList<>())
                    .add(new StoredHit(songId, f.hash(), f.timeOffset()));
        }
        totalFingerprints += fingerprints.size();
    }

    int totalFingerprints() {
        return totalFingerprints;
    }

    @Override
    public List<StoredHit> findMatches(Set<Integer> hashes) {
        List<StoredHit> out = new ArrayList<>();
        for (int h : hashes) {
            List<StoredHit> found = byHash.get(h);
            if (found != null) out.addAll(found);
        }
        return out;
    }
}