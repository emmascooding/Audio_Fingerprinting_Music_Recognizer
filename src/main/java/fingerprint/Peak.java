package fingerprint;

/**
 * One point of the constellation map: a spectral peak.
 *
 * @param timeFrame index of the spectrogram frame (row), not seconds
 * @param freqBin   index of the frequency bin (column), not Hz
 */
public record Peak(int timeFrame, int freqBin) { }
