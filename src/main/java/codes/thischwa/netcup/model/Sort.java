package codes.thischwa.netcup.model;

import lombok.Data;

/**
 * Sort details included in a Netcup response envelope.
 */
@Data
public class Sort {
  private String field;
  private String direction;
}
