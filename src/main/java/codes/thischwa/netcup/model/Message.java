package codes.thischwa.netcup.model;

import lombok.Data;

/**
 * An API message or error detail returned in the Netcup response envelope.
 */
@Data
public class Message {
  private String code;
  private String message;

  @Override
  public String toString() {
    return code == null ? String.valueOf(message) : code + ": " + message;
  }
}
