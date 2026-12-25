package codes.thischwa.netcup;

import java.time.Duration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NcDnsClientBuilderTest {
  @Test
  void buildRequiresApiKey() {
    assertThrows(IllegalStateException.class, () -> {
      try (NcDnsClient client = new NcDnsClientBuilder().build()) {
        assertNotNull(client);
      }
    });
  }

  @Test
  void rejectsBlankApiKey() {
    assertThrows(IllegalArgumentException.class, () -> new NcDnsClientBuilder().withApiKey("  "));
  }

  @Test
  void acceptsHttpsBaseUrlAndNormalizesTrailingSlash() {
    assertDoesNotThrow(() -> new NcDnsClientBuilder()
        .withApiKey("test-key")
        .withBaseUrl("https://api.example.test/v1///")
        .build().close());
  }

  @Test
  void rejectsUnsafeBaseUrls() {
    NcDnsClientBuilder builder = new NcDnsClientBuilder();
    assertThrows(IllegalArgumentException.class, () -> builder.withBaseUrl("http://api.example.test"));
    assertThrows(IllegalArgumentException.class, () -> builder.withBaseUrl("https://user:pass@example.test"));
    assertThrows(IllegalArgumentException.class, () -> builder.withBaseUrl("https://api.example.test/v1?token=x"));
    assertThrows(IllegalArgumentException.class, () -> builder.withBaseUrl("https://api.example.test/v1#fragment"));
  }

  @Test
  void rejectsNonPositiveAndSubMillisecondTimeouts() {
    NcDnsClientBuilder builder = new NcDnsClientBuilder();
    assertThrows(IllegalArgumentException.class, () -> builder.withConnectTimeout(Duration.ZERO));
    assertThrows(IllegalArgumentException.class, () -> builder.withResponseTimeout(Duration.ofNanos(1)));
    assertThrows(IllegalArgumentException.class, () -> builder.withConnectTimeout(null));
    assertThrows(IllegalArgumentException.class, () -> builder.withChangesetTimeout(Duration.ZERO));
    assertThrows(IllegalArgumentException.class, () -> builder.withChangesetTimeout(Duration.ofNanos(1)));
    assertThrows(IllegalArgumentException.class, () -> builder.withChangesetTimeout(null));
  }
}
