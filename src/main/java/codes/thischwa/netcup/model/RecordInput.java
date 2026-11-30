package codes.thischwa.netcup.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Locale;
import lombok.Data;

/**
 * Writable record representation used in a Netcup changeset.
 */
@Data
public class RecordInput {
  private static final int MAX_TXT_STRING_LENGTH = 255;
  private String name;
  private String type;
  @JsonProperty("rdata")
  private String content;
  private Integer ttl;

  /**
   * Converts a record entity to the changeset representation.
   *
   * @param record source record
   * @param zone target zone
   * @return writable API input with a relative name
   */
  public static RecordInput from(RecordEntity record, ZoneEntity zone) {
    RecordInput input = new RecordInput();
    input.setName(relativeName(record.getName(), zone));
    input.setType(record.getType());
    input.setContent(RecordType.TXT.name().equalsIgnoreCase(record.getType())
        ? quoteTxt(record.getContent()) : record.getContent());
    input.setTtl(record.getTtl());
    return input;
  }

  /**
   * Converts TXT content to the quoted format required by Netcup. Content that is already enclosed in
   * quotation marks is returned unchanged. Otherwise, backslashes and quotation marks are escaped and
   * the content is split into quoted character strings of at most 255 characters.
   *
   * @param content TXT content
   * @return quoted TXT content, or {@code null} if the content is {@code null}
   */
  public static String quoteTxt(String content) {
    if (content == null) {
      return null;
    }
    String stripped = content.strip();
    if (stripped.length() >= 2 && stripped.startsWith("\"") && stripped.endsWith("\"")) {
      return stripped;
    }
    StringBuilder quoted = new StringBuilder();
    int start = 0;
    do {
      int end = Math.min(start + MAX_TXT_STRING_LENGTH, content.length());
      if (quoted.length() > 0) {
        quoted.append(' ');
      }
      quoted.append('"')
          .append(content.substring(start, end).replace("\\", "\\\\").replace("\"", "\\\""))
          .append('"');
      start = end;
    } while (start < content.length());
    return quoted.toString();
  }

  /**
   * Converts a record name to the Netcup zone-relative format. A trailing dot of a fully qualified
   * name is ignored.
   *
   * @param name record name
   * @param zone target zone
   * @return relative name or {@code @} for the zone apex
   * @throws IllegalArgumentException if the name is {@code null} or blank
   */
  public static String relativeName(String name, ZoneEntity zone) {
    if (name == null || name.isBlank()) {
      throw new IllegalArgumentException("Record name must not be null or blank");
    }
    String stripped = name.strip();
    if (stripped.length() > 1 && stripped.endsWith(".")) {
      stripped = stripped.substring(0, stripped.length() - 1);
    }
    String zoneName = zone.getName();
    if ("@".equals(stripped) || stripped.equalsIgnoreCase(zoneName)) {
      return "@";
    }
    if (zoneName != null && !zoneName.isBlank()) {
      String suffix = "." + zoneName.toLowerCase(Locale.ROOT);
      if (stripped.toLowerCase(Locale.ROOT).endsWith(suffix)) {
        return stripped.substring(0, stripped.length() - suffix.length());
      }
    }
    return stripped;
  }
}
