package codes.thischwa.netcup.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

/**
 * A DNS revision returned by Netcup CloudDNS.
 *
 * <p>The timestamps are kept as returned by the API, because their format isn't specified.
 */
@Data
public class RevisionEntity {
  @JsonProperty("identifier")
  private String id;
  private String createdAt;
  private String modifiedAt;
  private String state;
  private Long serial;
}
