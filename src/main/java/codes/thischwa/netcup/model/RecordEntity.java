package codes.thischwa.netcup.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Locale;
import lombok.Data;
import org.jetbrains.annotations.Nullable;

/**
 * A DNS record read from a Netcup DNS revision.
 *
 * <p>Record identifiers are revision-bound and may change after a changeset is committed.
 */
@Data
public class RecordEntity {
  private static final String APEX = "@";

  @JsonProperty("identifier")
  private String id;
  private String name;
  private String type;
  @JsonProperty("rdata")
  private String content;
  private Integer ttl;
  private Boolean immutable;
  @JsonIgnore
  @Nullable
  private String zoneId;
  @JsonIgnore
  @Nullable
  private String zoneName;

  /**
   * Creates a writable DNS record description.
   *
   * @param name record name, relative to its zone or fully qualified
   * @param type DNS record type
   * @param ttl time to live in seconds
   * @param content record data
   * @return the new record entity
   */
  public static RecordEntity build(String name, RecordType type, Integer ttl, String content) {
    RecordEntity record = new RecordEntity();
    record.setName(name);
    record.setType(type.getType());
    record.setTtl(ttl);
    record.setContent(content);
    return record;
  }

  /**
   * Creates a partial record update.
   *
   * @param id revision record identifier
   * @param content new record data
   * @return the partial entity
   */
  public static RecordEntity build(String id, String content) {
    RecordEntity record = new RecordEntity();
    record.setId(id);
    record.setContent(content);
    return record;
  }

  /**
   * Gets the record name relative to its zone.
   *
   * @return relative record name, or {@code @} for the zone apex
   */
  @JsonIgnore
  @Nullable
  public String getSubdomain() {
    if (name == null) {
      return null;
    }
    if (APEX.equals(name)) {
      return APEX;
    }
    if (zoneName == null || zoneName.isBlank()) {
      return name;
    }
    String lowerName = name.toLowerCase(Locale.ROOT);
    String lowerZone = zoneName.toLowerCase(Locale.ROOT);
    if (lowerName.equals(lowerZone)) {
      return APEX;
    }
    if (lowerName.endsWith("." + lowerZone)) {
      return name.substring(0, name.length() - zoneName.length() - 1);
    }
    return name;
  }

  /**
   * Gets the fully qualified record name.
   *
   * @return the FQDN, or the stored name if zone information is unavailable
   */
  @JsonIgnore
  @Nullable
  public String getFqdn() {
    if (name == null || zoneName == null || zoneName.isBlank()) {
      return name;
    }
    String subdomain = getSubdomain();
    return APEX.equals(subdomain) ? zoneName : subdomain + "." + zoneName;
  }
}
