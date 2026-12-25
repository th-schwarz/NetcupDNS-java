package codes.thischwa.netcup;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Getter;

/**
 * Netcup CloudDNS v1 endpoint paths.
 */
@Getter
public enum NcRequest {
  /** Lists domains available to the account. */
  DOMAIN_LIST("/domain"),
  /** Lists DNS revisions for a domain. */
  DOMAIN_REVISION_LIST("/domain/{id}/dns/revision"),
  /** Lists DNS records in a domain revision. */
  DOMAIN_REVISION_RECORD_LIST("/domain/{id}/dns/revision/{revision}/record"),
  /** Submits a changeset for a domain. */
  CHANGESET("/domain/{id}/changeset");

  private static final Pattern PLACEHOLDER = Pattern.compile("\\{(id|revision)}");
  private static final Pattern ID_PATTERN = Pattern.compile("[A-Za-z0-9._~-]{1,128}");
  private final String path;

  NcRequest(String path) {
    this.path = path;
  }

  String buildPath(Object... values) {
    Matcher matcher = PLACEHOLDER.matcher(path);
    long expected = matcher.results().count();
    if (expected != values.length) {
      throw new IllegalArgumentException("Expected " + expected + " path values, received " + values.length);
    }
    matcher.reset();
    StringBuilder result = new StringBuilder();
    int index = 0;
    while (matcher.find()) {
      Object value = values[index++];
      if (value == null) {
        throw new IllegalArgumentException("Path variable must not be null: " + path);
      }
      String text = value.toString();
      if (!ID_PATTERN.matcher(text).matches()) {
        throw new IllegalArgumentException("Invalid path identifier: " + text);
      }
      matcher.appendReplacement(result, Matcher.quoteReplacement(text));
    }
    matcher.appendTail(result);
    return result.toString();
  }

  static String encodeQueryValue(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }
}
