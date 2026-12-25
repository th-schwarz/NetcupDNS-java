package codes.thischwa.netcup.model;

import java.util.List;
import lombok.Data;

/**
 * Common Netcup REST response envelope fields.
 */
@Data
public abstract class AbstractResponse {
  private boolean success;
  private List<Message> errors;
  private List<Message> messages;
  private Meta meta;
}
