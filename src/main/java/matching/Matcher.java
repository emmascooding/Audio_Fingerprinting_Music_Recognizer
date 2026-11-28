package matching;

import fingerprint.Fingerprint;

import java.util.*;

public final class Matcher {

    private final HitLookup lookup;

    public Matcher(HitLookup lookup) {
        this.lookup = lookup;
    }

    /** Returns candidate songs, best first. Empty list if nothing matched. */
    public List<MatchResult> match(List<Fingerprint> clip) {
        if (clip.isEmpty()) return List.of();

        // 1. Group the clip's fingerprints by hash: hash -> its positions in the clip.
        //    (The same hash can appear several times in one clip.)
        Map<Integer, List<Integer>> clipOffsets = new HashMap<>();
        for (Fingerprint f : clip) {
            clipOffsets.computeIfAbsent(f.hash(), k -> new ArrayList<>()).add(f.timeOffset());
        }

        // 2. Ask the database where these hashes occur in the indexed songs.
        List<StoredHit> hits = lookup.findMatches(clipOffsets.keySet());

        // 3. Build the histogram: songId -> (delta -> number of hits with that delta),
        //    where delta = position in the song - position in the clip.
        Map<Integer, Map<Integer, Integer>> histogram = new HashMap<>();
        for (StoredHit hit : hits) {
            for (int clipOffset : clipOffsets.getOrDefault(hit.hash(), List.of())) {
                int delta = hit.songOffset() - clipOffset;
                histogram.computeIfAbsent(hit.songId(), k -> new HashMap<>())
                        .merge(delta, 1, Integer::sum);
            }
        }

        // 4. For each song keep only its tallest bar, then sort songs by score.
        List<MatchResult> results = new ArrayList<>();
        histogram.forEach((songId, bars) -> results.add(tallestBar(songId, bars)));
        results.sort(Comparator.comparingDouble(MatchResult::score).reversed());
        return results;
    }

    /**

     */
    private MatchResult tallestBar(int songId, Map<Integer, Integer> bars) {
        int bestCenter = 0, bestScore = -1;
        for (int delta : bars.keySet()) {
            int score = bars.get(delta)
                    + bars.getOrDefault(delta - 1, 0)
                    + bars.getOrDefault(delta + 1, 0);
            if (score > bestScore) {
                bestScore = score;
                bestCenter = delta;
            }
        }
        // Report the delta with the most hits inside the winning window.
        int offset = bestCenter, bestOwn = bars.get(bestCenter);
        for (int d = bestCenter - 1; d <= bestCenter + 1; d++) {
            int own = bars.getOrDefault(d, 0);
            if (own > bestOwn) { bestOwn = own; offset = d; }
        }
        return new MatchResult(songId, bestScore, offset);
    }
}