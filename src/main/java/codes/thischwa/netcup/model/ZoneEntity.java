package codes.thischwa.netcup.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

/**
 * A CloudDNS domain managed by the Netcup account.
 */
@Data
public class ZoneEntity {
  @JsonProperty("id")
  private String id;
  @JsonProperty("fqdn")
  private String name;
  @JsonProperty("isDnsManaged")
  private Boolean dnsManaged;
}
