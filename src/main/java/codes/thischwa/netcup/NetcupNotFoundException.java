package codes.thischwa.netcup;

import codes.thischwa.netcup.model.Message;
import java.io.Serial;
import java.util.List;

/**
 * Indicates that the requested Netcup resource does not exist.
 */
public class NetcupNotFoundException extends NetcupApiException {
  @Serial
  private static final long serialVersionUID = 1L;

  /**
   * Creates an exception without HTTP status and API error details.
   *
   * @param message the error message
   */
  public NetcupNotFoundException(String message) {
    super(message);
  }

  /**
   * Creates an exception for a 'not found' response of the API.
   *
   * @param message    the error message
   * @param statusCode the HTTP status code
   * @param errors     the error details returned by the API
   */
  public NetcupNotFoundException(String message, int statusCode, List<Message> errors) {
    super(message, statusCode, errors);
  }
}
