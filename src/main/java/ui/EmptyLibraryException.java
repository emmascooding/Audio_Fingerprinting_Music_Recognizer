package ui;

/** Recognition was requested but no song has been indexed yet. */
public class EmptyLibraryException extends Exception {
    public EmptyLibraryException() {
        super("The library is empty. Add songs in the Library tab first.");
    }
}
