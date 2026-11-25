package dsp;

public record Complex(double re, double im) {
    public double abs() { return Math.hypot(re, im);}
}
