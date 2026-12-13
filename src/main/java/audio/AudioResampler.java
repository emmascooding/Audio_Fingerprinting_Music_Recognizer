package audio;

public class AudioResampler {

    /**
     * Convertit un AudioData de n'importe quelle fréquence vers 44100 Hz (par interpolation linéaire).
     */
    public static AudioData resampleTo44100(AudioData audio) {
        int targetSampleRate = 44100;
        if (audio.sampleRate() == targetSampleRate) {
            return audio; // Déjà au bon format
        }

        float[] input = audio.samples();
        int sourceSampleRate = audio.sampleRate();

        // Calcul du nombre d'échantillons cibles
        int targetLength = (int) ((double) input.length * targetSampleRate / sourceSampleRate);
        float[] output = new float[targetLength];

        // Interpolation linéaire
        for (int i = 0; i < targetLength; i++) {
            double srcIndex = (double) i * sourceSampleRate / targetSampleRate;
            int index1 = (int) Math.floor(srcIndex);
            int index2 = Math.min(index1 + 1, input.length - 1);
            double fraction = srcIndex - index1;

            // Formule d'interpolation
            output[i] = (float) ((1.0 - fraction) * input[index1] + fraction * input[index2]);
        }

        return new AudioData(output, targetSampleRate);
    }
}