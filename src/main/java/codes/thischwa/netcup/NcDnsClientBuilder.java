package codes.thischwa.netcup;

import java.net.URI;
import java.time.Duration;
import java.util.Locale;
import org.jetbrains.annotations.Nullable;

/**
 * Builder for {@link NcDnsClient}.
 */
public class NcDnsClientBuilder {
  public static final String DEFAULT_BASEURL = "https://api.netcup.com/v1";
  public static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(10);
  public static final Duration DEFAULT_RESPONSE_TIMEOUT = Duration.ofSeconds(30);
  public static final Duration DEFAULT_CHANGESET_TIMEOUT = Duration.ofSeconds(120);

  private boolean emptyResultThrowsException;
  private String apiKey;
  private String baseUrl;
  private Duration connectTimeout = DEFAULT_CONNECT_TIMEOUT;
  private Duration responseTimeout = DEFAULT_RESPONSE_TIMEOUT;
  private Duration changesetTimeout = DEFAULT_CHANGESET_TIMEOUT;

  /**
   * Sets the API key used as a bearer token.
   *
   * @param apiKey Netcup API key
   * @return this builder
   * @throws IllegalArgumentException if the key is blank
   */
  public NcDnsClientBuilder withApiKey(String apiKey) {
    if (apiKey == null || apiKey.isBlank()) {
      throw new IllegalArgumentException("API key must not be null or blank");
    }
    this.apiKey = apiKey;
    return this;
  }

  /**
   * Sets an alternative HTTPS API base URL.
   *
   * @param baseUrl URL to use, or {@code null} to restore the default
   * @return this builder
   * @throws IllegalArgumentException if the URL is invalid or does not use HTTPS
   */
  public NcDnsClientBuilder withBaseUrl(@Nullable String baseUrl) {
    this.baseUrl = baseUrl == null ? null : validateBaseUrl(baseUrl);
    return this;
  }

  /**
   * Sets the connection timeout.
   *
   * @param timeout positive connection timeout
   * @return this builder
   */
  public NcDnsClientBuilder withConnectTimeout(Duration timeout) {
    connectTimeout = validateTimeout(timeout, "Connect timeout");
    return this;
  }

  /**
   * Sets the response timeout.
   *
   * @param timeout positive response timeout
   * @return this builder
   */
  public NcDnsClientBuilder withResponseTimeout(Duration timeout) {
    responseTimeout = validateTimeout(timeout, "Response timeout");
    return this;
  }

  /**
   * Sets the response timeout for changeset submissions.
   *
   * @param timeout positive changeset response timeout
   * @return this builder
   */
  public NcDnsClientBuilder withChangesetTimeout(Duration timeout) {
    changesetTimeout = validateTimeout(timeout, "Changeset timeout");
    return this;
  }

  /**
   * Configures whether empty results raise {@link NetcupNotFoundException}.
   *
   * @param enabled whether to throw on empty results
   * @return this builder
   */
  public NcDnsClientBuilder withEmptyResultThrowsException(boolean enabled) {
    emptyResultThrowsException = enabled;
    return this;
  }

  /**
   * Builds a configured client.
   *
   * @return new Netcup client
   * @throws IllegalStateException if no API key has been provided
   */
  public NcDnsClient build() {
    if (apiKey == null) {
      throw new IllegalStateException("No API key configured, use withApiKey(...)");
    }
    return new NcDnsClient(emptyResultThrowsException,
        baseUrl == null ? DEFAULT_BASEURL : baseUrl, apiKey, connectTimeout, responseTimeout, changesetTimeout);
  }

  private static Duration validateTimeout(Duration timeout, String name) {
    if (timeout == null || timeout.isZero() || timeout.isNegative()) {
      throw new IllegalArgumentException(name + " must be positive: " + timeout);
    }
    try {
      if (timeout.toMillis() < 1) {
        throw new IllegalArgumentException(name + " must be at least 1 ms: " + timeout);
      }
    } catch (ArithmeticException exception) {
      throw new IllegalArgumentException(name + " is too large: " + timeout, exception);
    }
    return timeout;
  }

  private static String validateBaseUrl(String baseUrl) {
    URI uri;
    try {
      uri = URI.create(baseUrl.strip());
    } catch (IllegalArgumentException exception) {
      throw new IllegalArgumentException("Invalid base URL: " + baseUrl, exception);
    }
    if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getHost().isBlank()) {
      throw new IllegalArgumentException("Base URL must be an HTTPS URL with a host: " + baseUrl);
    }
    if (uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
      throw new IllegalArgumentException("Base URL must not contain credentials, query, or fragment: " + baseUrl);
    }
    String normalized = uri.toString();
    while (normalized.endsWith("/")) {
      normalized = normalized.substring(0, normalized.length() - 1);
    }
    return normalized;
  }
}
