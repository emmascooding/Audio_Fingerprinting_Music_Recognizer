package tuning;

import audio.AudioData;
import fingerprint.Fingerprint;

import java.util.List;
import java.util.function.Function;

/**
 * One experiment = a name, a way to fingerprint audio with certain settings,
 * and how many samples one time frame advances (the hop), so we can check offsets.
 */
public record Experiment(String name,
                         Function<AudioData, List<Fingerprint>> fingerprinter,
                         int hopSamples) {}