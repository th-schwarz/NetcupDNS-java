package codes.thischwa.netcup;

import codes.thischwa.netcup.fluent.ZoneOperations;
import codes.thischwa.netcup.fluent.ZoneOperationsImpl;
import codes.thischwa.netcup.model.AbstractMultipleResponse;
import codes.thischwa.netcup.model.AbstractResponse;
import codes.thischwa.netcup.model.BatchEntry;
import codes.thischwa.netcup.model.ChangesetRequest;
import codes.thischwa.netcup.model.Meta;
import codes.thischwa.netcup.model.Pagination;
import codes.thischwa.netcup.model.PagingRequest;
import codes.thischwa.netcup.model.RecordEntity;
import codes.thischwa.netcup.model.RecordInput;
import codes.thischwa.netcup.model.RecordMultipleResponse;
import codes.thischwa.netcup.model.RecordType;
import codes.thischwa.netcup.model.RevisionEntity;
import codes.thischwa.netcup.model.RevisionMultipleResponse;
import codes.thischwa.netcup.model.RevisionSingleResponse;
import codes.thischwa.netcup.model.Sort;
import codes.thischwa.netcup.model.ZoneEntity;
import codes.thischwa.netcup.model.ZoneMultipleResponse;
import java.net.IDN;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.core5.http.HttpStatus;
import org.jetbrains.annotations.Nullable;

/**
 * NcDnsClient is a client to interact with the netcup CloudDNS via the netcup REST API (v1). It
 * allows managing DNS records and zones (domains), including creating, updating, retrieving, and
 * deleting DNS records.
 *
 * <p>The netcup API is based on DNS revisions: records are read from a revision, and every change
 * is submitted as an atomic changeset, which results in a new revision. This client hides these
 * details and offers the same operations as CloudflareDNS-java. Notes:
 * <ul>
 *   <li>The newest revision (by creation time) is treated as the current one.</li>
 *   <li>Record IDs are bound to a revision and may change after any change of the zone. Fetch the
 *       records again before using their IDs for an update or deletion.</li>
 *   <li>An update is performed as one changeset deleting the old and creating the new record.</li>
 *   <li>Only domains managed by CloudDNS are supported.</li>
 *   <li>A timeout during changeset submission does not indicate whether netcup applied it; the client does not retry
 *       changesets automatically.</li>
 * </ul>
 *
 * <p>The client is thread-safe and should be reused. It holds a pool of HTTP connections, which is
 * released by {@link #close()}.
 *
 * <p>Example:
 * <pre><code>
 * try (NcDnsClient ncDnsClient = new NcDnsClientBuilder()
 *     .withApiKey("your-api-key")
 *     .build()) {
 *
 *   // Retrieve a zone
 *   ZoneEntity zone = ncDnsClient.zoneGet("example.com");
 *   System.out.println("Zone ID: " + zone.getId());
 *
 *   // Retrieve records of a subdomain
 *   List&lt;RecordEntity&gt; records = ncDnsClient.recordListBySubdomain(zone, "www");
 *   records.forEach(record ->
 *       System.out.println("Record Type: " + record.getType() + ", Value: " + record.getContent())
 *   );
 *
 *   // Create a record for the subdomain "api"
 *   RecordEntity created = ncDnsClient.recordCreateSubdomain(zone, "api", 300, RecordType.A, "192.168.1.10");
 *   System.out.println("Created Record ID: " + created.getId());
 * }
 * </code></pre>
 *
 * <p>Example with exception throwing enabled:
 * <pre><code>
 * // Throws exception when results are empty
 * NcDnsClient ncDnsClient = new NcDnsClientBuilder()
 *     .withApiKey("your-api-key")
 *     .withEmptyResultThrowsException(true)
 *     .build();
 * </code></pre>
 */
@Slf4j
public class NcDnsClient extends NcBasicHttpClient {

  /**
   * Conventional name for the zone apex (the zone name itself).
   */
  public static final String APEX = "@";

  /**
   * TTL in seconds, which is used if a record to create has no TTL.
   */
  public static final int DEFAULT_TTL = 3600;

  /**
   * Page size used when fetching all zones or revisions.
   */
  static final int ENTRIES_PER_PAGE = PagingRequest.DEFAULT_PAGE_SIZE;

  /**
   * Sort field and direction requested to get the newest revisions first.
   */
  private static final String REVISION_SORT_FIELD = "createdAt";
  private static final String REVISION_SORT_DIRECTION = "desc";

  /**
   * Safety limit for fetching pages, protects against endless loops caused by inconsistent paging
   * information.
   */
  private static final int MAX_PAGES = 10_000;

  /**
   * Characters which can't be part of a DNS name, but are typical for injection attempts. Further
   * validation is done by netcup. A slash isn't rejected, because it's valid in classless reverse
   * delegation names (RFC 2317).
   */
  private static final Pattern INVALID_NAME_CHARS = Pattern.compile("[\\s\\p{Cntrl}\\\\?#&;|<>\"'`]");

  private static final Comparator<RevisionEntity> REVISION_AGE = Comparator
      .comparing((RevisionEntity rev) -> parseTimestamp(rev.getCreatedAt()),
          Comparator.nullsFirst(Comparator.naturalOrder()))
      .thenComparing(RevisionEntity::getCreatedAt, Comparator.nullsFirst(Comparator.naturalOrder()))
      .thenComparing(RevisionEntity::getSerial, Comparator.nullsFirst(Comparator.naturalOrder()));

  private final ResponseValidator responseValidator;

  private final boolean emptyResultThrowsException;

  /**
   * Constructs a new instance of {@code NcDnsClient}.
   *
   * @param emptyResultThrowsException A boolean value indicating whether an exception should be
   *                                   thrown when the result is empty. Default is false.
   * @param baseUrl                    The base URL for the netcup API endpoint.
   * @param apiKey                     The API key used as bearer token.
   * @param connectTimeout             The connection timeout.
   * @param responseTimeout            The response timeout.
   * @param changesetTimeout           The response timeout for changeset submissions.
   */
  NcDnsClient(boolean emptyResultThrowsException, String baseUrl, String apiKey,
              Duration connectTimeout, Duration responseTimeout, Duration changesetTimeout) {
    super(baseUrl, apiKey, connectTimeout, responseTimeout, changesetTimeout);
    this.responseValidator = new ResponseValidator(emptyResultThrowsException);
    this.emptyResultThrowsException = emptyResultThrowsException;
  }

  /**
   * Groups a list of DNS records by their fully qualified domain name (FQDN).
   *
   * @param records A list of {@link RecordEntity} objects to be grouped by FQDN.
   * @return A map where the key is the FQDN and the value is a list of {@link RecordEntity}
   *     objects that share that FQDN. Records without a name are ignored.
   */
  public static Map<String, List<RecordEntity>> groupRecordsByFqdn(List<RecordEntity> records) {
    if (records == null) {
      return new HashMap<>();
    }
    return records.stream()
        .filter(rec -> rec.getFqdn() != null)
        .collect(Collectors.groupingBy(RecordEntity::getFqdn));
  }

  /**
   * Provides fluent API access to operations in a specific zone.
   * This method returns a ZoneOperations interface that allows chaining operations
   * on DNS records within the specified zone.
   *
   * <p>Example:
   * <pre><code>
   * client.zone("example.com")
   *       .getRecord("api")
   *       .create(RecordType.A, "192.168.1.1", 300);
   * </code></pre>
   *
   * @param zoneName the name of the DNS zone (e.g., "example.com")
   * @return a ZoneOperations instance for chaining operations
   * @throws NetcupNotFoundException if the zone doesn't exist
   * @throws NetcupApiException      if the zone cannot be accessed or isn't managed by CloudDNS
   * @throws IllegalArgumentException if the name is blank or contains invalid characters
   */
  public ZoneOperations zone(String zoneName) throws NetcupApiException {
    ZoneEntity zoneEntity = zoneGet(zoneName);
    if (zoneEntity == null) {
      throw new NetcupNotFoundException("Zone not found: " + zoneName);
    }
    if (Boolean.FALSE.equals(zoneEntity.getDnsManaged())) {
      throw new NetcupApiException("Zone isn't managed by netcup CloudDNS: " + zoneName);
    }
    return new ZoneOperationsImpl(this, zoneEntity);
  }

  /**
   * Retrieves a list of all zones (domains) from the netcup API. If there are more zones than fit
   * on one page, all pages are fetched.
   *
   * @return A list of ZoneEntity objects representing the zones retrieved from the netcup API.
   * @throws NetcupApiException If an error occurs during the API request or response handling.
   */
  public List<ZoneEntity> zoneList() throws NetcupApiException {
    List<ZoneEntity> zones = getAllPages(NcRequest.DOMAIN_LIST.buildPath(), ZoneMultipleResponse.class);
    if (zones.isEmpty() && emptyResultThrowsException) {
      throw new NetcupNotFoundException("No zones found");
    }
    return zones;
  }

  /**
   * Retrieves a single page of zones (domains) using the provided paging request parameters.
   *
   * @param pagingRequest the pagination request object containing the page number and size
   * @return a list of {@code ZoneEntity} objects representing the zones retrieved from the API
   * @throws NetcupApiException if there is an error during the API request or response processing
   */
  public List<ZoneEntity> zoneList(PagingRequest pagingRequest) throws NetcupApiException {
    Objects.requireNonNull(pagingRequest, "pagingRequest must not be null");
    String endpoint = pagingRequest.addQueryString(NcRequest.DOMAIN_LIST.buildPath());
    ZoneMultipleResponse response = getRequest(endpoint, ZoneMultipleResponse.class);
    checkResponse(response);
    return nullToEmpty(response.getResult());
  }

  /**
   * Retrieves detailed information about a specific zone (domain) by its name.
   *
   * @param name The name of the zone to retrieve information for. Unicode names are converted to
   *             Punycode.
   * @return A {@link ZoneEntity} object that contains details of the specified zone, or
   *     {@code null} if the zone doesn't exist and 'emptyResultThrowsException' is disabled.
   * @throws NetcupNotFoundException If the zone doesn't exist and 'emptyResultThrowsException' is
   *                                 enabled.
   * @throws NetcupApiException      If an error occurs while making the API request or processing
   *                                 the response.
   * @throws IllegalArgumentException if the name is blank or contains invalid characters
   */
  @Nullable
  public ZoneEntity zoneGet(String name) throws NetcupApiException {
    String zoneName = stripTrailingDot(toAscii(validateName(name, "zone name"), "zone name"));
    String endpoint = NcRequest.DOMAIN_LIST.buildPath() + "?fqdn=" + NcRequest.encodeQueryValue(zoneName);
    ZoneMultipleResponse response = getRequest(endpoint, ZoneMultipleResponse.class);
    ZoneEntity zone = nullToEmpty(response.getResult()).stream()
        .filter(z -> z.getName() != null && stripTrailingDot(z.getName()).equalsIgnoreCase(zoneName))
        .findFirst()
        .orElse(null);
    if (zone == null && emptyResultThrowsException) {
      throw new NetcupNotFoundException("Zone not found: " + name);
    }
    return zone;
  }

  /**
   * Retrieves all DNS revisions of a zone. If there are more revisions than fit on one page, all
   * pages are fetched.
   *
   * @param zone The zone entity containing information about the target zone.
   * @return A list of the revisions of the zone, in the order returned by the API.
   * @throws NetcupApiException If an error occurs during the API request or response processing.
   */
  public List<RevisionEntity> revisionList(ZoneEntity zone) throws NetcupApiException {
    return getAllPages(NcRequest.DOMAIN_REVISION_LIST.buildPath(zone.getId()), RevisionMultipleResponse.class);
  }

  /**
   * Determines the current DNS revision of a zone. The newest revision by creation time is treated
   * as the current one.
   *
   * @param zone The zone entity containing information about the target zone.
   * @return The current revision.
   * @throws NetcupNotFoundException If the zone has no revision.
   * @throws NetcupApiException      If an error occurs during the API request or response processing.
   */
  public RevisionEntity revisionCurrent(ZoneEntity zone) throws NetcupApiException {
    String path = NcRequest.DOMAIN_REVISION_LIST.buildPath(zone.getId())
        + "?field=" + REVISION_SORT_FIELD + "&direction=" + REVISION_SORT_DIRECTION;
    List<RevisionEntity> candidates;
    try {
      RevisionMultipleResponse response = getRequest(
          new PagingRequest(1, ENTRIES_PER_PAGE).addQueryString(path), RevisionMultipleResponse.class);
      candidates = isNewestFirst(response.getMeta()) ? nullToEmpty(response.getResult()) : revisionList(zone);
    } catch (NetcupNotFoundException e) {
      throw e;
    } catch (NetcupApiException e) {
      if (e.getStatusCode() != HttpStatus.SC_BAD_REQUEST
          && e.getStatusCode() != HttpStatus.SC_UNPROCESSABLE_ENTITY) {
        throw e;
      }
      log.debug("Sorting of revisions isn't supported ({}), fetching all revisions.", e.getMessage());
      candidates = revisionList(zone);
    }
    return candidates.stream()
        .max(REVISION_AGE)
        .orElseThrow(() -> new NetcupNotFoundException("No DNS revision found for zone: " + zone.getName()));
  }

  /**
   * Retrieves all DNS records of the current revision of a zone.
   *
   * @param zone The zone entity containing information about the target zone.
   * @return A list of RecordEntity objects representing the DNS records of the specified zone.
   * @throws NetcupNotFoundException if no records were found and 'emptyResultThrowsException' is
   *                                 enabled
   * @throws NetcupApiException If an error occurs during the API request or response processing.
   */
  public List<RecordEntity> recordList(ZoneEntity zone) throws NetcupApiException {
    return recordList(zone, null);
  }

  /**
   * Retrieves DNS records of the current revision of a zone, with optional paging support. The
   * netcup API always returns all records of a revision, the paging is applied by the client.
   *
   * @param zone          The zone entity containing information about the target zone.
   * @param pagingRequest The paging request containing the page number and size. If {@code null},
   *                      all records are returned.
   * @return A list of RecordEntity objects representing the DNS records of the specified zone.
   * @throws NetcupNotFoundException if no records were found and 'emptyResultThrowsException' is
   *                                 enabled
   * @throws NetcupApiException If an error occurs during the API request or response processing.
   */
  public List<RecordEntity> recordList(ZoneEntity zone, @Nullable PagingRequest pagingRequest)
      throws NetcupApiException {
    List<RecordEntity> recs = currentRecords(zone);
    if (pagingRequest != null) {
      long from = (long) (pagingRequest.page() - 1) * pagingRequest.perPage();
      if (from >= recs.size()) {
        recs = List.of();
      } else {
        int to = (int) Math.min(recs.size(), from + pagingRequest.perPage());
        recs = recs.subList((int) from, to);
      }
    }
    return filterRecords(zone, null, null, recs);
  }

  /**
   * Retrieves DNS records for the specified subdomain within a zone.
   * Optionally, filters by one or more DNS record types.
   *
   * @param zone      The zone entity containing information about the domain zone.
   * @param subdomain The subdomain relative to the zone (e.g. "www" for "www.example.com");
   *                  Unicode subdomains are converted to Punycode. {@link #APEX} indicates the
   *                  zone apex.
   * @param types     Optional DNS record types to filter the results. If none are given, records of
   *                  all types are returned.
   * @return A list of {@code RecordEntity} objects representing the DNS records for the specified domain.
   * @throws NetcupNotFoundException if no records were found and 'emptyResultThrowsException' is
   *                                 enabled
   * @throws NetcupApiException      if an error occurs while interacting with the netcup API
   * @throws IllegalArgumentException if the subdomain is blank, contains invalid characters or
   *                                  cannot be converted to Punycode
   */
  public List<RecordEntity> recordListBySubdomain(ZoneEntity zone, String subdomain,
                                                  @Nullable RecordType... types)
      throws NetcupApiException {
    String relativeName = buildRelativeName(zone, subdomain);
    return filterRecords(zone, relativeName, types, currentRecords(zone));
  }

  /**
   * Retrieves all DNS records of the given types for a zone.
   *
   * @param zone  The zone entity containing information about the domain zone.
   * @param types Optional DNS record types to filter the results. If none are given, records of all
   *              types are returned.
   * @return A list of {@code RecordEntity} objects representing the DNS records for the specified zone.
   * @throws NetcupNotFoundException if no records were found and 'emptyResultThrowsException' is
   *                                 enabled
   * @throws NetcupApiException      if an error occurs while interacting with the netcup API
   */
  public List<RecordEntity> recordListByType(ZoneEntity zone, @Nullable RecordType... types)
      throws NetcupApiException {
    return filterRecords(zone, null, types, currentRecords(zone));
  }

  /**
   * Creates a new DNS record for a given subdomain within the specified zone.
   *
   * @param zone      The ZoneEntity representing the DNS zone where the record is to be created.
   * @param subdomain The subdomain relative to the zone (e.g. "api" for "api.example.com");
   *                  Unicode subdomains are converted to Punycode. {@link #APEX} indicates the
   *                  zone apex.
   * @param ttl       The time-to-live (TTL) value for the DNS record in seconds.
   * @param type      The RecordType specifying the type of the DNS record (e.g., A, AAAA, CNAME).
   * @param content   The content of the DNS record in zone file format (e.g. IP address for A/AAAA
   *                  records, "priority hostname" for MX records).
   * @return The created RecordEntity object containing details of the newly created DNS record.
   * @throws NetcupApiException If an error occurs while communicating with the netcup API or
   *                            creating the record.
   * @throws IllegalArgumentException if the subdomain is blank, contains invalid characters or
   *                                  cannot be converted to Punycode
   */
  public RecordEntity recordCreateSubdomain(ZoneEntity zone, String subdomain, int ttl, RecordType type,
                                            String content) throws NetcupApiException {
    String relativeName = buildRelativeName(zone, subdomain);
    return recordCreate(zone, relativeName, ttl, type, content);
  }

  /**
   * Creates a DNS record in the specified DNS zone with the provided details.
   *
   * @param zone    the DNS zone in which the record will be created
   * @param name    the name of the DNS record, fully qualified (e.g., www.example.com) or relative
   *                to the zone (e.g., www)
   * @param ttl     the time-to-live (TTL) value for the DNS record
   * @param type    the type of the DNS record (e.g., A, AAAA, CNAME)
   * @param content the content or value of the DNS record in zone file format
   * @return the created DNS record as a {@link RecordEntity} object
   * @throws NetcupApiException if an error occurs while interacting with the netcup API
   */
  public RecordEntity recordCreate(ZoneEntity zone, String name, int ttl, RecordType type,
                                   String content) throws NetcupApiException {
    RecordEntity rec = RecordEntity.build(name, type, ttl, content);
    return recordCreate(zone, rec);
  }

  /**
   * Creates a new DNS record in the specified zone using the netcup API.
   *
   * @param zone The zone entity where the record will be created. Contains details such as zone
   *             ID.
   * @param rec  The record entity representing the DNS record to be created. Only name, type,
   *             content and TTL are used; if the TTL is {@code null}, {@link #DEFAULT_TTL} is used.
   *             The given object isn't modified.
   * @return The created record entity, as read from the resulting revision.
   * @throws NetcupApiException If an error occurs while interacting with the netcup API.
   * @throws IllegalArgumentException if name, type or content are missing
   */
  public RecordEntity recordCreate(ZoneEntity zone, RecordEntity rec) throws NetcupApiException {
    RecordInput input = toInput(rec, zone);
    RevisionEntity revision = submitChangeset(zone, List.of(input), List.of());
    log.info("Record {} of type {} successful created.", input.getName(), input.getType());
    return findCreatedRecord(zone, recordsOfRevision(zone, revision.getId()), input);
  }

  /**
   * Deletes a DNS record within a given zone.
   *
   * @param zone The zone entity that specifies the zone in which the record exists.
   * @param rec  The record entity that represents the DNS record to be deleted; only its ID is used.
   * @return {@code true} if the DNS record was successfully deleted; {@code false} otherwise.
   * @throws NetcupNotFoundException if the record doesn't exist in the current revision
   * @throws NetcupApiException      if there is an issue during the API communication, the record
   *                                 is immutable, or the request fails for any reason.
   */
  public boolean recordDelete(ZoneEntity zone, RecordEntity rec) throws NetcupApiException {
    boolean changed = recordDelete(zone, rec.getId());
    if (changed) {
      log.debug("Record {} of the type [{}] successful deleted.", rec.getSubdomain(), rec.getType());
    } else {
      log.warn("Record {} of the type [{}] was not deleted.", rec.getSubdomain(), rec.getType());
    }
    return changed;
  }

  /**
   * Deletes a DNS record within a given zone.
   *
   * @param zone The zone entity that specifies the zone in which the record exists.
   * @param id   The ID of the DNS record to be deleted, as read from the current revision.
   * @return {@code true} if the changeset deleting the record was accepted.
   * @throws NetcupNotFoundException if the record doesn't exist in the current revision
   * @throws NetcupApiException      if there is an issue during the API communication, the record
   *                                 is immutable, or the request fails for any reason.
   */
  public boolean recordDelete(ZoneEntity zone, String id) throws NetcupApiException {
    RecordEntity existing = findById(currentRecords(zone), id);
    requireMutable(existing);
    submitChangeset(zone, List.of(), List.of(RecordInput.from(existing, zone)));
    log.debug("Record id#{} successfully deleted.", id);
    return true;
  }

  /**
   * Updates an existing DNS record in a specified zone (partial update, attributes which are
   * {@code null} remain unchanged). The update is performed as one atomic changeset, which deletes
   * the old and creates the new record.
   *
   * @param zone the zone entity containing the ID of the target zone
   * @param rec  the record entity containing the ID of the DNS record to be updated and its updated
   *             data (name, type, content, TTL). The given object isn't modified.
   * @return the updated record entity, as read from the resulting revision
   * @throws NetcupNotFoundException if the record doesn't exist in the current revision
   * @throws NetcupApiException      if an error occurs while interacting with the netcup API or the
   *                                 record is immutable
   */
  public RecordEntity recordUpdate(ZoneEntity zone, RecordEntity rec) throws NetcupApiException {
    RecordEntity existing = findById(currentRecords(zone), rec.getId());
    requireMutable(existing);
    RecordInput oldInput = RecordInput.from(existing, zone);
    RecordInput newInput = toInput(merge(existing, rec), zone);
    if (oldInput.equals(newInput)) {
      log.debug("Record id#{} is unchanged, no update required.", rec.getId());
      return existing;
    }
    RevisionEntity revision = submitChangeset(zone, List.of(newInput), List.of(oldInput));
    log.info("Record {} of type {} successful updated.", newInput.getName(), newInput.getType());
    return findCreatedRecord(zone, recordsOfRevision(zone, revision.getId()), newInput);
  }

  /**
   * Attempts to delete DNS records of the specified types within a given zone. If no record types
   * are specified, all types for the subdomain are selected. If no matching record exists, this is
   * treated as a no-op. Immutable records are skipped. All selected records are deleted with one
   * atomic changeset; an error while submitting it is logged, so a normal return does not guarantee
   * that the records were deleted.
   *
   * @param zone        The DNS zone entity in which the record exists.
   * @param subdomain   The subdomain relative to the zone for which the records are being checked.
   * @param recordTypes The DNS record types to delete; if empty or {@code null}, all types are selected.
   * @throws NetcupApiException If an error occurs while retrieving the records to delete.
   * @throws IllegalArgumentException if the subdomain is blank or contains invalid characters
   */
  public void recordDeleteTypeIfExists(ZoneEntity zone, String subdomain, RecordType... recordTypes)
      throws NetcupApiException {
    String relativeName = buildRelativeName(zone, subdomain);
    List<RecordEntity> recs;
    try {
      recs = recordListBySubdomain(zone, subdomain, recordTypes);
    } catch (NetcupNotFoundException e) {
      log.trace("No record of type {} found for {} in zone {}.", recordTypes, relativeName, zone.getName());
      return;
    }
    List<RecordInput> deletes = new ArrayList<>();
    for (RecordEntity rec : recs) {
      if (Boolean.TRUE.equals(rec.getImmutable())) {
        log.warn("Immutable record {} of type {} in zone {} is skipped.", relativeName, rec.getType(), zone.getName());
      } else {
        deletes.add(RecordInput.from(rec, zone));
      }
    }
    if (deletes.isEmpty()) {
      return;
    }
    try {
      submitChangeset(zone, List.of(), deletes);
      log.info("{} record(s) {} of type {} successful deleted.", deletes.size(), relativeName, recordTypes);
    } catch (NetcupApiException e) {
      log.error("Failed to delete records {} of type {} for zone {}: {}", relativeName, recordTypes,
          zone.getName(), e.getMessage());
    }
  }

  /**
   * Processes a batch of DNS record operations for a specified zone. All operations are submitted
   * as one atomic changeset, so either all or none of them are applied.
   *
   * @param zone          The zone entity to which the records belong.
   * @param createRecords A list of DNS records to be created. This parameter is nullable.
   * @param updateRecords A list of DNS records to be updated (partial update, identified by their
   *                      IDs). This parameter is nullable.
   * @param deleteRecords A list of DNS records to be deleted, only the IDs are used. This parameter
   *                      is nullable.
   * @return The resulting {@link BatchEntry} containing the created and updated records as read
   *     from the resulting revision, and the deleted records.
   * @throws NetcupNotFoundException if a record to update or delete doesn't exist in the current
   *                                 revision
   * @throws NetcupApiException      If an error occurs while communicating with the netcup API or a
   *                                 record to update or delete is immutable.
   */
  public BatchEntry recordBatch(ZoneEntity zone, @Nullable List<RecordEntity> createRecords,
                                @Nullable List<RecordEntity> updateRecords,
                                @Nullable List<RecordEntity> deleteRecords)
      throws NetcupApiException {
    List<RecordEntity> creates = nullToEmpty(createRecords);
    List<RecordEntity> updates = nullToEmpty(updateRecords);
    List<RecordEntity> deletes = nullToEmpty(deleteRecords);
    List<RecordEntity> current = (updates.isEmpty() && deletes.isEmpty()) ? List.of() : currentRecords(zone);

    List<RecordInput> deleteInputs = new ArrayList<>();
    List<RecordEntity> deleted = new ArrayList<>();
    for (RecordEntity rec : deletes) {
      RecordEntity existing = findById(current, rec.getId());
      requireMutable(existing);
      deleteInputs.add(RecordInput.from(existing, zone));
      deleted.add(existing);
    }
    List<RecordInput> updateInputs = new ArrayList<>();
    for (RecordEntity rec : updates) {
      RecordEntity existing = findById(current, rec.getId());
      requireMutable(existing);
      deleteInputs.add(RecordInput.from(existing, zone));
      updateInputs.add(toInput(merge(existing, rec), zone));
    }
    List<RecordInput> createInputs = new ArrayList<>();
    for (RecordEntity rec : creates) {
      createInputs.add(toInput(rec, zone));
    }

    BatchEntry result = new BatchEntry();
    List<RecordInput> allCreates = new ArrayList<>(createInputs);
    allCreates.addAll(updateInputs);
    if (allCreates.isEmpty() && deleteInputs.isEmpty()) {
      result.setCreates(List.of());
      result.setUpdates(List.of());
      result.setDeletes(List.of());
      return result;
    }
    RevisionEntity revision = submitChangeset(zone, allCreates, deleteInputs);
    List<RecordEntity> recs = recordsOfRevision(zone, revision.getId());
    List<RecordEntity> created = new ArrayList<>();
    for (RecordInput input : createInputs) {
      created.add(findCreatedRecord(zone, recs, input));
    }
    List<RecordEntity> updated = new ArrayList<>();
    for (RecordInput input : updateInputs) {
      updated.add(findCreatedRecord(zone, recs, input));
    }
    result.setCreates(created);
    result.setUpdates(updated);
    result.setDeletes(deleted);
    log.info("Batch for zone {} successful processed: {} created, {} updated, {} deleted.", zone.getName(),
        created.size(), updated.size(), deleted.size());
    return result;
  }

  private List<RecordEntity> currentRecords(ZoneEntity zone) throws NetcupApiException {
    return recordsOfRevision(zone, revisionCurrent(zone).getId());
  }

  private List<RecordEntity> recordsOfRevision(ZoneEntity zone, String revisionId) throws NetcupApiException {
    String endpoint = NcRequest.DOMAIN_REVISION_RECORD_LIST.buildPath(zone.getId(), revisionId);
    RecordMultipleResponse response = getRequest(endpoint, RecordMultipleResponse.class);
    List<RecordEntity> recs = new ArrayList<>(nullToEmpty(response.getResult()));
    recs.forEach(rec -> assignZone(rec, zone));
    return recs;
  }

  private RevisionEntity submitChangeset(ZoneEntity zone, List<RecordInput> creates, List<RecordInput> deletes)
      throws NetcupApiException {
    ChangesetRequest request = new ChangesetRequest();
    request.setCreate(creates.isEmpty() ? null : creates);
    request.setDelete(deletes.isEmpty() ? null : deletes);
    RevisionSingleResponse response = postRequest(NcRequest.CHANGESET.buildPath(zone.getId()), request,
        RevisionSingleResponse.class);
    RevisionEntity revision = response.getResult();
    if (revision == null || revision.getId() == null) {
      throw new NetcupApiException("Changeset response contains no revision for zone: " + zone.getName());
    }
    log.debug("Changeset for zone {} resulted in revision {}.", zone.getName(), revision.getId());
    return revision;
  }

  /**
   * Finds a record matching the given input in the records of a revision. The content is compared
   * tolerantly, because netcup may normalize it (e.g. case, quotes or trailing dots). If no record
   * can be determined, a record built from the input (without ID) is returned.
   */
  private static RecordEntity findCreatedRecord(ZoneEntity zone, List<RecordEntity> recs, RecordInput input) {
    List<RecordEntity> sameNameAndType = recs.stream()
        .filter(rec -> input.getName().equalsIgnoreCase(rec.getName()) && input.getType().equals(rec.getType()))
        .toList();
    List<RecordEntity> sameContent = sameNameAndType.stream()
        .filter(rec -> normalizeContent(input.getContent()).equals(normalizeContent(rec.getContent())))
        .toList();
    RecordEntity found = sameContent.stream()
        .filter(rec -> Objects.equals(input.getTtl(), rec.getTtl()))
        .findFirst()
        .orElse(sameContent.isEmpty() ? null : sameContent.get(0));
    if (found == null && sameNameAndType.size() == 1) {
      found = sameNameAndType.get(0);
    }
    if (found == null) {
      log.warn("Record {} of type {} couldn't be determined in the resulting revision.", input.getName(),
          input.getType());
      found = new RecordEntity();
      found.setName(input.getName());
      found.setType(input.getType());
      found.setContent(input.getContent());
      found.setTtl(input.getTtl());
      assignZone(found, zone);
    }
    return found;
  }

  private static String normalizeContent(@Nullable String content) {
    if (content == null) {
      return "";
    }
    String normalized = content.strip().replace("\" \"", "").replace("\\\"", "\"").replace("\"", "");
    if (normalized.endsWith(".")) {
      normalized = normalized.substring(0, normalized.length() - 1);
    }
    return normalized.toLowerCase(Locale.ROOT);
  }

  private static RecordEntity findById(List<RecordEntity> recs, @Nullable String id) throws NetcupApiException {
    if (id == null || id.isBlank()) {
      throw new IllegalArgumentException("Record ID must not be null or blank");
    }
    return recs.stream()
        .filter(rec -> id.equals(rec.getId()))
        .findFirst()
        .orElseThrow(() -> new NetcupNotFoundException("Record not found in the current revision: " + id));
  }

  private static void requireMutable(RecordEntity rec) throws NetcupApiException {
    if (Boolean.TRUE.equals(rec.getImmutable())) {
      throw new NetcupApiException("Record " + rec.getName() + " of type " + rec.getType() + " is immutable");
    }
  }

  /**
   * Builds the record resulting from a partial update: attributes of the update which are
   * {@code null} are taken from the existing record.
   */
  private static RecordEntity merge(RecordEntity existing, RecordEntity update) {
    RecordEntity merged = new RecordEntity();
    merged.setName(update.getName() != null ? update.getName() : existing.getName());
    merged.setType(update.getType() != null ? update.getType() : existing.getType());
    merged.setContent(update.getContent() != null ? update.getContent() : existing.getContent());
    merged.setTtl(update.getTtl() != null ? update.getTtl() : existing.getTtl());
    return merged;
  }

  private static RecordInput toInput(RecordEntity rec, ZoneEntity zone) {
    if (rec.getType() == null || rec.getType().isBlank()) {
      throw new IllegalArgumentException("Record type must not be null or blank");
    }
    if (rec.getContent() == null) {
      throw new IllegalArgumentException("Record content must not be null");
    }
    RecordInput input = RecordInput.from(rec, zone);
    if (input.getTtl() == null) {
      input.setTtl(DEFAULT_TTL);
    }
    return input;
  }

  private List<RecordEntity> filterRecords(ZoneEntity zone, @Nullable String relativeName,
                                           @Nullable RecordType[] types, List<RecordEntity> recs)
      throws NetcupNotFoundException {
    Set<String> allowedTypes = types == null ? Set.of() : Arrays.stream(types).filter(Objects::nonNull)
        .map(RecordType::getType).collect(Collectors.toSet());
    List<RecordEntity> filtered = recs.stream()
        .filter(rec -> relativeName == null || relativeName.equalsIgnoreCase(rec.getName()))
        .filter(rec -> allowedTypes.isEmpty() || allowedTypes.contains(rec.getType()))
        .collect(Collectors.toCollection(ArrayList::new));
    if (filtered.isEmpty() && emptyResultThrowsException) {
      throw new NetcupNotFoundException("No records exist after filtering zone: " + zone.getName());
    }
    return filtered;
  }

  /**
   * Validates a zone name or subdomain before it's used in a request.
   *
   * @throws IllegalArgumentException if the name is {@code null}, blank or contains invalid
   *                                  characters
   */
  private static String validateName(String name, String kind) {
    if (name == null || name.isBlank()) {
      throw new IllegalArgumentException(kind + " must not be null or blank");
    }
    if (INVALID_NAME_CHARS.matcher(name).find()) {
      throw new IllegalArgumentException("Invalid characters in " + kind + ": " + name);
    }
    return name;
  }

  private static String buildRelativeName(ZoneEntity zone, String subdomain) {
    validateName(subdomain, "subdomain");
    if (APEX.equals(subdomain)) {
      return APEX;
    }
    return RecordInput.relativeName(toAscii(subdomain, "subdomain"), zone);
  }

  private static String toAscii(String name, String kind) {
    if (name.chars().allMatch(character -> character <= 0x7f)) {
      return name;
    }
    try {
      // IDN implements IDNA2003 (Unicode 3.2), newer code points (e.g. emojis) must be allowed
      return IDN.toASCII(name, IDN.ALLOW_UNASSIGNED);
    } catch (IllegalArgumentException exception) {
      throw new IllegalArgumentException("Invalid internationalized " + kind + ": " + name, exception);
    }
  }

  private static String stripTrailingDot(String name) {
    return name.length() > 1 && name.endsWith(".") ? name.substring(0, name.length() - 1) : name;
  }

  private static boolean isNewestFirst(@Nullable Meta meta) {
    Sort sort = meta == null ? null : meta.getSort();
    return sort != null && REVISION_SORT_FIELD.equals(sort.getField())
        && REVISION_SORT_DIRECTION.equalsIgnoreCase(sort.getDirection());
  }

  /**
   * Parses a timestamp of the API. The format isn't specified, so ISO-8601 with and without offset
   * (interpreted as UTC) is supported. Returns {@code null} if the timestamp can't be parsed.
   */
  @Nullable
  static Instant parseTimestamp(@Nullable String timestamp) {
    if (timestamp == null || timestamp.isBlank()) {
      return null;
    }
    String value = timestamp.strip().replace(' ', 'T');
    try {
      return OffsetDateTime.parse(value).toInstant();
    } catch (DateTimeParseException e) {
      try {
        return LocalDateTime.parse(value).toInstant(ZoneOffset.UTC);
      } catch (DateTimeParseException e2) {
        return null;
      }
    }
  }

  private static void assignZone(@Nullable RecordEntity rec, ZoneEntity zone) {
    if (rec != null) {
      rec.setZoneId(zone.getId());
      rec.setZoneName(zone.getName());
    }
  }

  private static <T> List<T> nullToEmpty(@Nullable List<T> list) {
    return list == null ? List.of() : list;
  }

  /**
   * Fetches all pages of a paginated endpoint and returns the combined results.
   *
   * @param endpoint     the endpoint path, may already contain a query string
   * @param responseType the expected response type
   */
  private <E, R extends AbstractMultipleResponse<E>> List<E> getAllPages(String endpoint, Class<R> responseType)
      throws NetcupApiException {
    List<E> all = new ArrayList<>();
    PagingRequest pagingRequest = new PagingRequest(1, ENTRIES_PER_PAGE);
    for (int i = 0; i < MAX_PAGES; i++) {
      R response = getRequest(pagingRequest.addQueryString(endpoint), responseType);
      List<E> pageResult = nullToEmpty(response.getResult());
      all.addAll(pageResult);
      Pagination pagination = response.getMeta() == null ? null : response.getMeta().getPagination();
      Integer lastPage = pagination == null ? null : pagination.getLastPage();
      log.debug("Fetched page {} of {} from {}: {} entries", pagingRequest.page(), lastPage == null ? "?" : lastPage,
          endpoint, pageResult.size());
      if (lastPage == null || pageResult.isEmpty() || pagingRequest.page() >= lastPage) {
        return all;
      }
      pagingRequest = pagingRequest.next();
    }
    log.warn("Paging of {} exceeded {} pages, the result may be incomplete.", endpoint, MAX_PAGES);
    return all;
  }

  private void checkResponse(AbstractResponse resp) throws NetcupApiException {
    responseValidator.validate(resp, false);
  }
}
