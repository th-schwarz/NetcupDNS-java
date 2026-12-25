package codes.thischwa.netcup;

import codes.thischwa.netcup.model.AbstractResponse;
import codes.thischwa.netcup.model.Message;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.classic.methods.HttpDelete;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.ClassicHttpRequest;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.http.HttpStatus;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.Timeout;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * Shared pooled HTTP implementation for Netcup API calls.
 */
@Slf4j
abstract class NcBasicHttpClient implements AutoCloseable {
  private final String baseUrl;
  private final String apiKey;
  private final ObjectMapper objectMapper = JsonConf.initObjectMapper();
  private final CloseableHttpClient httpClient;
  private final RequestConfig changesetRequestConfig;

  private record HttpResult(int statusCode, String body) {
  }

  NcBasicHttpClient(String baseUrl, String apiKey, Duration connectTimeout, Duration responseTimeout) {
    this(baseUrl, apiKey, connectTimeout, responseTimeout, NcDnsClientBuilder.DEFAULT_CHANGESET_TIMEOUT);
  }

  NcBasicHttpClient(String baseUrl, String apiKey, Duration connectTimeout, Duration responseTimeout,
                    Duration changesetTimeout) {
    this.baseUrl = baseUrl;
    this.apiKey = apiKey;
    Timeout connect = Timeout.ofMilliseconds(connectTimeout.toMillis());
    Timeout response = Timeout.ofMilliseconds(responseTimeout.toMillis());
    Timeout changeset = Timeout.ofMilliseconds(changesetTimeout.toMillis());
    Timeout socket = responseTimeout.compareTo(changesetTimeout) >= 0 ? response : changeset;
    ConnectionConfig connectionConfig = ConnectionConfig.custom()
        .setConnectTimeout(connect).setSocketTimeout(socket).build();
    RequestConfig requestConfig = RequestConfig.custom()
        .setConnectionRequestTimeout(connect).setResponseTimeout(response).build();
    changesetRequestConfig = RequestConfig.copy(requestConfig).setResponseTimeout(changeset).build();
    httpClient = HttpClients.custom()
        .setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create()
            .setDefaultConnectionConfig(connectionConfig).build())
        .setDefaultRequestConfig(requestConfig)
        .addRequestInterceptorFirst((request, context, execChain) -> {
          request.addHeader(HttpHeaders.ACCEPT, ContentType.APPLICATION_JSON.getMimeType());
          request.addHeader(HttpHeaders.CONTENT_TYPE, ContentType.APPLICATION_JSON.getMimeType());
          request.addHeader(HttpHeaders.ACCEPT_CHARSET, StandardCharsets.UTF_8.name());
          request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + this.apiKey);
        })
        .build();
  }

  @Override
  public void close() throws IOException {
    httpClient.close();
  }

  <T extends AbstractResponse> T getRequest(String endpoint, Class<T> responseType)
      throws NetcupApiException {
    return executeRequest(new HttpGet(buildUrl(endpoint)), responseType);
  }

  <T extends AbstractResponse> T deleteRequest(String endpoint, Class<T> responseType)
      throws NetcupApiException {
    return executeRequest(new HttpDelete(buildUrl(endpoint)), responseType);
  }

  <T extends AbstractResponse> T postRequest(String endpoint, Object payload, Class<T> responseType)
      throws NetcupApiException {
    HttpPost request = new HttpPost(buildUrl(endpoint));
    request.setConfig(changesetRequestConfig);
    try {
      String json = objectMapper.writeValueAsString(payload);
      request.setEntity(new StringEntity(json, ContentType.APPLICATION_JSON));
    } catch (JacksonException exception) {
      throw new NetcupApiException("Error serializing JSON payload", exception);
    }
    return executeRequest(request, responseType);
  }

  private <T extends AbstractResponse> T executeRequest(ClassicHttpRequest request,
                                                         Class<T> responseType)
      throws NetcupApiException {
    String requestInfo = request.getMethod() + " " + request.getRequestUri();
    HttpResult result;
    try {
      result = httpClient.execute(request, (ClassicHttpResponse response) -> new HttpResult(
          response.getCode(), response.getEntity() == null ? ""
              : EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8)));
    } catch (IOException exception) {
      throw new NetcupApiException("Request failed: " + requestInfo + ": " + exception.getMessage(), exception);
    }

    boolean httpSuccess = result.statusCode() >= 200 && result.statusCode() < 300;
    T response;
    try {
      response = objectMapper.readValue(result.body(), responseType);
    } catch (JacksonException exception) {
      if (!httpSuccess) {
        throw buildException(requestInfo + " failed with HTTP status " + result.statusCode(),
            result.statusCode(), List.of());
      }
      throw new NetcupApiException("Error processing JSON response of " + requestInfo, exception);
    }
    if (!httpSuccess || !response.isSuccess()) {
      List<Message> errors = response.getErrors() == null ? List.of() : response.getErrors();
      String detail = errors.isEmpty() ? "API error" : errors.stream().map(Object::toString)
          .collect(Collectors.joining("; "));
      throw buildException(requestInfo + " failed with status " + result.statusCode() + ": " + detail,
          result.statusCode(), errors);
    }
    return response;
  }

  private static NetcupApiException buildException(String message, int statusCode, List<Message> errors) {
    if (statusCode == HttpStatus.SC_NOT_FOUND) {
      return new NetcupNotFoundException(message, statusCode, errors);
    }
    return new NetcupApiException(message, statusCode, errors);
  }

  private String buildUrl(String endpoint) {
    return baseUrl + endpoint;
  }
}
