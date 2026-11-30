package codes.thischwa.netcup;

import codes.thischwa.netcup.model.BatchEntry;
import codes.thischwa.netcup.model.PagingRequest;
import codes.thischwa.netcup.model.RecordEntity;
import codes.thischwa.netcup.model.RecordType;
import codes.thischwa.netcup.model.RevisionEntity;
import codes.thischwa.netcup.model.ZoneEntity;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NcClientIntegrationTest {
  private static final Logger log = LoggerFactory.getLogger(NcClientIntegrationTest.class);
  private static final String ZONE_NAME = "mein-dns-lab.de";

  @Test
  void exercisesReadAndChangesetOperationsAgainstTestDomain() throws Exception {
    String apiKey = System.getenv("NETCUP_API_KEY");
    Assumptions.assumeTrue(apiKey != null && !apiKey.isBlank(),
        "Set NETCUP_API_KEY to run live tests against " + ZONE_NAME);

    String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    String host = "junit-" + suffix;
    String txtHost = host + "-txt";
    String mxHost = host + "-mx";
    String batchHost = host + "-batch";
    String longTxtHost = host + "-longtxt";
    List<String> cleanupHosts = List.of(host, txtHost, mxHost, batchHost, longTxtHost);
    log.info("Starting live test against {} with host prefix {}", ZONE_NAME, host);

    try (NcDnsClient client = new NcDnsClientBuilder().withApiKey(apiKey).build()) {
      log.info("Step: zoneGet({})", ZONE_NAME);
      ZoneEntity zone = client.zoneGet(ZONE_NAME);
      assertNotNull(zone, "The test domain must be present in the API account");
      log.info("Zone found: id={}, name={}, dnsManaged={}", zone.getId(), zone.getName(), zone.getDnsManaged());
      assertEquals(Boolean.TRUE, zone.getDnsManaged(), "The test domain must be CloudDNS-managed");

      log.info("Step: zoneList()");
      List<ZoneEntity> zones = client.zoneList();
      log.info("zoneList returned {} zone(s)", zones.size());
      assertTrue(zones.stream().anyMatch(candidate -> ZONE_NAME.equalsIgnoreCase(candidate.getName())));

      log.info("Step: revisionList()");
      List<RevisionEntity> revisions = client.revisionList(zone);
      log.info("revisionList returned {} revision(s)", revisions.size());
      assertFalse(revisions.isEmpty());

      log.info("Step: revisionCurrent()");
      RevisionEntity current = client.revisionCurrent(zone);
      assertNotNull(current);
      log.info("Current revision: id={}, createdAt={}", current.getId(), current.getCreatedAt());

      log.info("Step: recordList() and zoneList() with paging (page 1, perPage 2)");
      List<RecordEntity> pagedRecords = client.recordList(zone, new PagingRequest(1, 2));
      log.info("Paged recordList returned {} record(s)", pagedRecords.size());
      assertTrue(pagedRecords.size() <= 2);
      List<ZoneEntity> pagedZones = client.zoneList(new PagingRequest(1, 2));
      log.info("Paged zoneList returned {} zone(s)", pagedZones.size());
      assertTrue(pagedZones.size() <= 2);

      try {
        log.info("Step: create A record {} -> 192.0.2.31", host);
        RecordEntity a = client.recordCreateSubdomain(zone, host, 300, RecordType.A, "192.0.2.31");
        log.info("Created A record: id={}, content={}", a.getId(), a.getContent());
        assertEquals("192.0.2.31", a.getContent());

        log.info("Step: update A record {} -> 192.0.2.32", a.getId());
        RecordEntity updated = client.recordUpdate(zone, RecordEntity.build(a.getId(), "192.0.2.32"));
        log.info("Updated A record: id={}, content={}", updated.getId(), updated.getContent());
        assertEquals("192.0.2.32", updated.getContent());

        log.info("Step: create AAAA record {} -> 2001:db8::31", host);
        RecordEntity aaaa = client.recordCreateSubdomain(zone, host, 300, RecordType.AAAA, "2001:db8::31");
        log.info("Created AAAA record: id={}, content={}", aaaa.getId(), aaaa.getContent());
        assertEquals(RecordType.AAAA.name(), aaaa.getType());

        log.info("Step: recordListBySubdomain({})", host);
        List<RecordEntity> hostRecords = client.recordListBySubdomain(zone, host);
        log.info("recordListBySubdomain returned {} record(s)", hostRecords.size());
        assertTrue(hostRecords.stream().anyMatch(record -> RecordType.A.name().equals(record.getType())));

        log.info("Step: create TXT record {}", txtHost);
        RecordEntity txt = client.recordCreateSubdomain(zone, txtHost, 300, RecordType.TXT, "junit-" + suffix);
        log.info("Created TXT record: id={}, content={}", txt.getId(), txt.getContent());
        assertEquals(RecordType.TXT.name(), txt.getType());

        String longTxtValue = ("v=junit-" + suffix + "-" + "abcdefghijklmnopqrstuvwxyz0123456789".repeat(8))
            .substring(0, 300);
        log.info("Step: create TXT record {} with {} characters", longTxtHost, longTxtValue.length());
        RecordEntity longTxt = client.recordCreateSubdomain(zone, longTxtHost, 300, RecordType.TXT, longTxtValue);
        log.info("Created long TXT record: id={}, content={}", longTxt.getId(), longTxt.getContent());
        assertEquals(RecordType.TXT.name(), longTxt.getType());
        assertTrue(longTxt.getContent().contains("\" \""),
            "TXT content longer than 255 characters must be split into several character strings");
        assertEquals(longTxtValue, unquoteTxt(longTxt.getContent()));

        log.info("Step: recordListBySubdomain({}) for the long TXT record", longTxtHost);
        List<RecordEntity> longTxtRecords = client.recordListBySubdomain(zone, longTxtHost, RecordType.TXT);
        log.info("recordListBySubdomain returned {} long TXT record(s)", longTxtRecords.size());
        assertEquals(1, longTxtRecords.size());
        assertEquals(longTxtValue, unquoteTxt(longTxtRecords.get(0).getContent()));

        log.info("Step: create MX record {}", mxHost);
        RecordEntity mx = client.recordCreateSubdomain(zone, mxHost, 300, RecordType.MX,
            "10 mail." + ZONE_NAME + ".");
        log.info("Created MX record: id={}, content={}", mx.getId(), mx.getContent());
        assertEquals(RecordType.MX.name(), mx.getType());

        log.info("Step: recordBatch() creating A record {}", batchHost);
        BatchEntry batch = client.recordBatch(zone,
            List.of(RecordEntity.build(batchHost, RecordType.A, 300, "192.0.2.33")), null, null);
        log.info("Batch result: {} create(s), {} update(s), {} delete(s)", batch.getCreates().size(),
            batch.getUpdates() == null ? 0 : batch.getUpdates().size(),
            batch.getDeletes() == null ? 0 : batch.getDeletes().size());
        assertEquals(1, batch.getCreates().size());
        assertEquals(RecordType.A.name(), batch.getCreates().get(0).getType());

        log.info("Step: recordDeleteTypeIfExists({})", host);
        client.recordDeleteTypeIfExists(zone, host);
        List<RecordEntity> remaining = client.recordListBySubdomain(zone, host);
        log.info("After deletion {} record(s) remain for {}", remaining.size(), host);
        assertFalse(remaining.stream()
            .anyMatch(record -> RecordType.A.name().equals(record.getType())
                || RecordType.AAAA.name().equals(record.getType())));

        log.info("Step: recordListBySubdomain() for a missing host with emptyResultThrowsException");
        try (NcDnsClient strictClient = new NcDnsClientBuilder().withApiKey(apiKey)
            .withEmptyResultThrowsException(true).build()) {
          assertThrows(NetcupNotFoundException.class,
              () -> strictClient.recordListBySubdomain(zone, "junit-missing-" + suffix));
        }
        log.info("NetcupNotFoundException thrown as expected");
      } finally {
        for (String cleanupHost : cleanupHosts) {
          log.info("Cleanup: recordDeleteTypeIfExists({})", cleanupHost);
          client.recordDeleteTypeIfExists(zone, cleanupHost);
        }
      }

      log.info("Step: zoneList() with an invalid API key");
      try (NcDnsClient invalidKeyClient = new NcDnsClientBuilder().withApiKey("invalid-junit-key").build()) {
        NetcupApiException exception = assertThrows(NetcupApiException.class, invalidKeyClient::zoneList);
        log.info("Invalid key rejected: status={}, errors={}", exception.getStatusCode(), exception.getErrors());
        assertEquals(400, exception.getStatusCode());
        assertTrue(exception.getErrors().stream().anyMatch(error -> "authenticationError".equals(error.getCode())));
      }
    }
    log.info("Live test against {} finished successfully", ZONE_NAME);
  }

  private static String unquoteTxt(String content) {
    String stripped = content.strip();
    if (stripped.startsWith("\"") && stripped.endsWith("\"")) {
      stripped = stripped.substring(1, stripped.length() - 1);
    }
    return stripped.replaceAll("\"\\s+\"", "").replace("\\\"", "\"").replace("\\\\", "\\");
  }
}
