/**
 * InvalidDirectoryException is a USER-DEFINED (custom) CHECKED exception.
 *
 * Concept: Inheritance. By writing "extends Exception" we create our own
 * exception type. Because it extends Exception (not RuntimeException), the
 * compiler FORCES every caller to either catch it or declare it with "throws".
 *
 * It is thrown by SearchEngine when the data folder is missing, is not a
 * folder, or contains no .txt / .log files.
 */
public class InvalidDirectoryException extends Exception {

    private static final long serialVersionUID = 1L; // version id for serialization (silences a compiler warning)

    /**
     * @param message a human-readable explanation of what went wrong
     */
    public InvalidDirectoryException(String message) {
        // super(message) passes the message to the parent Exception class,
        // so that e.getMessage() returns it later.
        super(message);
    }
}