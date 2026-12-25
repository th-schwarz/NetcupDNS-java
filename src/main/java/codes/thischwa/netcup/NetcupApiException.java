package codes.thischwa.netcup;

import codes.thischwa.netcup.model.Message;
import java.io.Serial;
import java.util.List;

/**
 * An error encountered while communicating with or processing a Netcup API response.
 */
public class NetcupApiException extends Exception {
  /** Sentinel value indicating that no HTTP status code is available. */
  public static final int NO_STATUS_CODE = -1;

  @Serial
  private static final long serialVersionUID = 1L;

  /** HTTP status code associated with the error, or {@link #NO_STATUS_CODE}. */
  private final int statusCode;
  private final transient List<Message> errors;

  /**
   * Creates an exception without HTTP status and API error details.
   *
   * @param message the error message
   */
  public NetcupApiException(String message) {
    this(message, NO_STATUS_CODE, List.of());
  }

  /**
   * Creates an exception caused by another exception, e.g. an I/O or JSON error.
   *
   * @param message the error message
   * @param cause   the cause
   */
  public NetcupApiException(String message, Throwable cause) {
    super(message, cause);
    statusCode = NO_STATUS_CODE;
    errors = List.of();
  }

  /**
   * Creates an exception for an error response of the API.
   *
   * @param message    the error message
   * @param statusCode the HTTP status code
   * @param errors     the error details returned by the API
   */
  public NetcupApiException(String message, int statusCode, List<Message> errors) {
    super(message);
    this.statusCode = statusCode;
    this.errors = errors == null ? List.of() : List.copyOf(errors);
  }

  /**
   * Gets the HTTP status code associated with the error.
   *
   * @return HTTP status or {@link #NO_STATUS_CODE} if no response was received
   */
  public int getStatusCode() {
    return statusCode;
  }

  /**
   * Gets error details returned by the API.
   *
   * @return immutable API error list
   */
  public List<Message> getErrors() {
    return errors == null ? List.of() : errors;
  }
}
