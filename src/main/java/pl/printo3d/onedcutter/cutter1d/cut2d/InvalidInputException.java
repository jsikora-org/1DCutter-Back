package pl.printo3d.onedcutter.cutter1d.cut2d;

/** Błędne lub zbyt duże dane wejściowe — 400 z komunikatem dla użytkownika. */
public class InvalidInputException extends RuntimeException {
    public InvalidInputException(String message) {
        super(message);
    }
}
