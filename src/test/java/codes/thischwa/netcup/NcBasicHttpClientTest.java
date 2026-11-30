package codes.thischwa.netcup;

import codes.thischwa.netcup.model.ChangesetRequest;
import codes.thischwa.netcup.model.RevisionSingleResponse;
import codes.thischwa.netcup.model.ZoneMultipleResponse;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NcBasicHttpClientTest {
  @Test
  void sendsBearerHeadersAndJsonBodyForGetAndPost() throws Exception {
    AtomicReference<String> authorization = new AtomicReference<>();
    AtomicReference<String> accept = new AtomicReference<>();
    AtomicReference<String> method = new AtomicReference<>();
    AtomicReference<String> requestBody = new AtomicReference<>();
    withServer((exchange) -> {
      authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
      accept.set(exchange.getRequestHeaders().getFirst("Accept"));
      method.set(exchange.getRequestMethod());
      requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
      respond(exchange, 200, "{\"success\":true}");
    }, baseUrl -> {
      try (NcBasicHttpClient client = client(baseUrl)) {
        client.getRequest("/domain", ZoneMultipleResponse.class);
        assertEquals("GET", method.get());
        client.postRequest("/domain/zone-1/changeset", new ChangesetRequest(), RevisionSingleResponse.class);
      }
    });
    assertEquals("Bearer test-secret", authorization.get());
    assertEquals("application/json", accept.get());
    assertEquals("POST", method.get());
    assertTrue(requestBody.get().contains("\"autoCommit\":true"));
    assertTrue(requestBody.get().contains("\"strict\":true"));
  }

  @Test
  void usesLongerTimeoutForChangesetPostsThanForReads() throws Exception {
    withServer(exchange -> {
      try {
        Thread.sleep(400);
      } catch (InterruptedException exception) {
        Thread.currentThread().interrupt();
        throw new IOException(exception);
      }
      respond(exchange, 200, "{\"success\":true}");
    }, baseUrl -> {
      try (NcBasicHttpClient client = client(baseUrl, Duration.ofMillis(100), Duration.ofSeconds(2))) {
        assertThrows(NetcupApiException.class, () -> client.getRequest("/domain", ZoneMultipleResponse.class));
        assertTrue(client.postRequest("/domain/zone-1/changeset", new ChangesetRequest(),
            RevisionSingleResponse.class).isSuccess());
      }
    });
  }

  @Test
  void mapsApiErrorsAndHttpNotFound() throws Exception {
    withServer(exchange -> respond(exchange, 404,
        "{\"success\":false,\"errors\":[{\"code\":\"notFound\",\"message\":\"missing\"}]}"), baseUrl -> {
      try (NcBasicHttpClient client = client(baseUrl)) {
        NetcupNotFoundException exception = assertThrows(NetcupNotFoundException.class,
            () -> client.getRequest("/missing", ZoneMultipleResponse.class));
        assertEquals(404, exception.getStatusCode());
        assertEquals("notFound", exception.getErrors().get(0).getCode());
      }
    });
  }

  @Test
  void reportsAuthenticationErrorFromBadRequest() throws Exception {
    withServer(exchange -> respond(exchange, 400,
        "{\"success\":false,\"errors\":[{\"code\":\"authenticationError\",\"message\":\"Invalid token\"}]}"), baseUrl -> {
      try (NcBasicHttpClient client = client(baseUrl)) {
        NetcupApiException exception = assertThrows(NetcupApiException.class,
            () -> client.getRequest("/domain", ZoneMultipleResponse.class));
        assertEquals(400, exception.getStatusCode());
        assertEquals("authenticationError", exception.getErrors().get(0).getCode());
      }
    });
  }

  @Test
  void handlesNonJsonHttpErrorsAndUnsuccessfulOrInvalidSuccessResponses() throws Exception {
    withServer(exchange -> respond(exchange, 502, "upstream unavailable"), baseUrl -> {
      try (NcBasicHttpClient client = client(baseUrl)) {
        NetcupApiException exception = assertThrows(NetcupApiException.class,
            () -> client.getRequest("/domain", ZoneMultipleResponse.class));
        assertEquals(502, exception.getStatusCode());
        assertTrue(exception.getErrors().isEmpty());
      }
    });
    withServer(exchange -> respond(exchange, 200, "{\"success\":false}"), baseUrl -> {
      try (NcBasicHttpClient client = client(baseUrl)) {
        assertThrows(NetcupApiException.class, () -> client.getRequest("/domain", ZoneMultipleResponse.class));
      }
    });
    withServer(exchange -> respond(exchange, 200, "not-json"), baseUrl -> {
      try (NcBasicHttpClient client = client(baseUrl)) {
        NetcupApiException exception = assertThrows(NetcupApiException.class,
            () -> client.getRequest("/domain", ZoneMultipleResponse.class));
        assertEquals(NetcupApiException.NO_STATUS_CODE, exception.getStatusCode());
      }
    });
  }

  private static NcBasicHttpClient client(String baseUrl) {
    return new NcBasicHttpClient(baseUrl, "test-secret", Duration.ofSeconds(2), Duration.ofSeconds(2)) { };
  }

  private static NcBasicHttpClient client(String baseUrl, Duration responseTimeout, Duration changesetTimeout) {
    return new NcBasicHttpClient(baseUrl, "test-secret", Duration.ofSeconds(2), responseTimeout, changesetTimeout) { };
  }

  private static void withServer(HttpHandler handler, ServerAction action) throws Exception {
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", handler);
    server.start();
    try {
      action.run("http://127.0.0.1:" + server.getAddress().getPort());
    } finally {
      server.stop(0);
    }
  }

  private static void respond(HttpExchange exchange, int status, String body) throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
    exchange.sendResponseHeaders(status, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }

  @FunctionalInterface
  private interface ServerAction {
    void run(String baseUrl) throws Exception;
  }
}
