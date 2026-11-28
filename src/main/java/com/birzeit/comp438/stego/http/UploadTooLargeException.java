package com.birzeit.comp438.stego.http;

/**
 * Thrown when a request body exceeds the configured limit.
 *
 * <p>Replaces Spring's {@code MaxUploadSizeExceededException}; the router turns
 * it into the same HTTP 413 error page the old {@code GlobalExceptionHandler}
 * produced.</p>
 */
public class UploadTooLargeException extends RuntimeException {

    public UploadTooLargeException(String message) {
        super(message);
    }
}
