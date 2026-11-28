package matching;

import java.util.List;
import java.util.Set;

/** Anything that can find stored hits for a set of hashes (B's repository, or a fake in tests). */
@FunctionalInterface
public interface HitLookup {
    List<StoredHit> findMatches(Set<Integer> hashes);
}