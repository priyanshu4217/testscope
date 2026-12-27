package testscope;

/** A problem the user can fix. Printed as a plain message, without a stack trace. */
class UserError extends RuntimeException {
    UserError(String message) {
        super(message);
    }
}
