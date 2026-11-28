package matching;

import fingerprint.Fingerprint;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class  MatcherTest {

    private static final int CLIP_START = 100;   // the clip begins at offset 100 of song 1

    /** Fake database: song 1 has the real fingerprints; song 2 shares the same hashes
     *  at random positions, like chance collisions. */
    private HitLookup fakeDb() {
        List<StoredHit> all = new ArrayList<>();
        Random rnd = new Random(1);
        for (int i = 0; i < 200; i++) {
            all.add(new StoredHit(1, 1000 + i, i * 2));
            all.add(new StoredHit(2, 1000 + i, rnd.nextInt(1000)));
        }
        return hashes -> all.stream().filter(h -> hashes.contains(h.hash())).toList();
    }

    /** A slice of song 1: fingerprints i = 50..99, with positions counted from the clip start. */
    private List<Fingerprint> clip() {
        List<Fingerprint> c = new ArrayList<>();
        for (int i = 50; i < 100; i++) {
            c.add(new Fingerprint(1000 + i, i * 2 - CLIP_START));
        }
        return c;
    }

    @Test
    void identifiesTheCorrectSongAtTheCorrectOffset() {
        List<MatchResult> results = new Matcher(fakeDb()).match(clip());

        MatchResult best = results.get(0);
        assertEquals(1, best.songId());
        assertEquals(CLIP_START, best.offset());
        assertEquals(50, best.score(), 1e-9);
    }

    @Test
    void chanceCollisionsScoreFarLower() {
        List<MatchResult> results = new Matcher(fakeDb()).match(clip());

        MatchResult other = results.stream().filter(r -> r.songId() == 2).findFirst().orElseThrow();
        assertTrue(other.score() < 10, "song 2 should only have scattered hits, got " + other.score());
    }

    @Test
    void emptyClipGivesNoResults() {
        assertTrue(new Matcher(fakeDb()).match(List.of()).isEmpty());
    }

    @Test
    void unknownHashesGiveNoResults() {
        List<Fingerprint> noise = List.of(new Fingerprint(-1, 0), new Fingerprint(-2, 5));
        assertTrue(new Matcher(fakeDb()).match(noise).isEmpty());
    }
}
