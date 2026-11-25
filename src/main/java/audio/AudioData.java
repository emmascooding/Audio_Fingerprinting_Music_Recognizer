package audio;
 public record AudioData(float[] samples,int sampleRate) {
     public double durationSeconds() {
         return (double) samples.length / sampleRate;
     }
 }