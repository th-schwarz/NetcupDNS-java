package codes.thischwa.netcup;

import codes.thischwa.netcup.model.BatchEntry;
import codes.thischwa.netcup.model.ChangesetRequest;
import codes.thischwa.netcup.model.PagingRequest;
import codes.thischwa.netcup.model.RecordEntity;
import codes.thischwa.netcup.model.RecordMultipleResponse;
import codes.thischwa.netcup.model.RecordType;
import codes.thischwa.netcup.model.RevisionEntity;
import codes.thischwa.netcup.model.RevisionMultipleResponse;
import codes.thischwa.netcup.model.RevisionSingleResponse;
import codes.thischwa.netcup.model.ZoneEntity;
import codes.thischwa.netcup.model.ZoneMultipleResponse;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

class NcDnsClientMockTest {
  @Test
  void zoneListFetchesAllPagesAndExplicitPagingUsesRequestedPage() throws Exception {
    try (NcDnsClient client = spyClient()) {
      ZoneEntity first = TestData.zone("zone-1", "one.test");
      ZoneEntity second = TestData.zone("zone-2", "two.test");
      doAnswer(invocation -> {
        String endpoint = invocation.getArgument(0);
        if (endpoint.contains("page=2&perPage=10")) {
          return TestData.zonesWithLastPage(second);
        }
        if (endpoint.contains("page=1&perPage=50")) {
          return TestData.zonesWithLastPage(first);
        }
        return TestData.zonesWithLastPage(second);
      }).when(client).getRequest(anyString(), eq(ZoneMultipleResponse.class));

      assertEquals(List.of(first, second), client.zoneList());
      assertEquals(List.of(second), client.zoneList(new PagingRequest(2, 10)));
      verify(client).getRequest("/domain?page=1&perPage=50", ZoneMultipleResponse.class);
      verify(client).getRequest("/domain?page=2&perPage=50", ZoneMultipleResponse.class);
      verify(client).getRequest("/domain?page=2&perPage=10", ZoneMultipleResponse.class);
    }
  }

  @Test
  void zoneGetNormalizesTrailingDotAndUnicodeAndHandlesMissingOrInvalidNames() throws Exception {
    try (NcDnsClient client = spyClient()) {
      doReturn(TestData.zones(TestData.zone())).when(client)
          .getRequest("/domain?fqdn=MEIN-DNS-LAB.DE", ZoneMultipleResponse.class);
      ZoneEntity punycodeZone = TestData.zone("zone-idn", "xn--mnchen-3ya.de");
      doReturn(TestData.zones(punycodeZone)).when(client)
          .getRequest("/domain?fqdn=xn--mnchen-3ya.de", ZoneMultipleResponse.class);
      doReturn(TestData.zones(TestData.zone("other", "other.test"))).when(client)
          .getRequest("/domain?fqdn=missing.test", ZoneMultipleResponse.class);

      Optional<ZoneEntity> domain = client.zoneGet("MEIN-DNS-LAB.DE.");
      Optional<ZoneEntity> idn = client.zoneGet("münchen.de");
      assertEquals(TestData.ZONE_ID, domain.orElseThrow().getId());
      assertEquals("zone-idn", idn.orElseThrow().getId());
      assertTrue(client.zoneGet("missing.test").isEmpty());
      assertThrows(IllegalArgumentException.class, () -> client.zoneGet("bad?name.test"));
      assertThrows(IllegalArgumentException.class, () -> client.zoneGet("  "));
    }
  }

  @Test
  void revisionCurrentUsesSortedResponseAndFallsBackToAllRevisions() throws Exception {
    try (NcDnsClient client = spyClient()) {
      RevisionEntity older = TestData.revision("rev-old", "2025-01-01T00:00:00Z");
      RevisionEntity newest = TestData.revision("rev-new", "2026-01-01T00:00:00Z");
      doReturn(TestData.sortedRevisions(older, newest)).when(client)
          .getRequest(contains("field=createdAt"), eq(RevisionMultipleResponse.class));
      assertEquals("rev-new", client.revisionCurrent(TestData.zone()).getId());
      verify(client, never()).getRequest(startsWith("/domain/zone-1/dns/revision?page="),
          eq(RevisionMultipleResponse.class));
    }

    try (NcDnsClient client = spyClient()) {
      RevisionEntity older = TestData.revision("rev-old", "2025-01-01T00:00:00Z");
      RevisionEntity newest = TestData.revision("rev-new", "2026-01-01T00:00:00Z");
      doAnswer(invocation -> {
        String endpoint = invocation.getArgument(0);
        if (endpoint.contains("field=createdAt")) {
          throw new NetcupApiException("sorting unsupported", 400, List.of());
        }
        return TestData.revisions(newest, older);
      }).when(client).getRequest(anyString(), eq(RevisionMultipleResponse.class));
      assertEquals("rev-new", client.revisionCurrent(TestData.zone()).getId());
      verify(client).getRequest("/domain/zone-1/dns/revision?page=1&perPage=50", RevisionMultipleResponse.class);
    }
  }

  @Test
  void revisionCurrentRejectsAnEmptyRevisionList() throws Exception {
    try (NcDnsClient client = spyClient()) {
      doReturn(TestData.sortedRevisions()).when(client)
          .getRequest(contains("field=createdAt"), eq(RevisionMultipleResponse.class));
      assertThrows(NetcupNotFoundException.class, () -> client.revisionCurrent(TestData.zone()));
    }
  }

  @Test
  void recordListsApplyClientPagingSubdomainAndTypeFilters() throws Exception {
    try (NcDnsClient client = spyClient()) {
      RecordEntity first = TestData.record("r1", "api", RecordType.A, 300, "192.0.2.1");
      RecordEntity second = TestData.record("r2", "www", RecordType.AAAA, 300, "2001:db8::1");
      RecordEntity third = TestData.record("r3", "api", RecordType.AAAA, 300, "2001:db8::2");
      RecordEntity apex = TestData.record("r4", "@", RecordType.TXT, 300, "apex");
      stubCurrentRecords(client, first, second, third, apex);

      assertEquals(List.of(second), client.recordList(TestData.zone(), new PagingRequest(2, 1)));
      assertEquals(List.of(first, third), client.recordListBySubdomain(TestData.zone(), "api.mein-dns-lab.de."));
      assertEquals(List.of(first), client.recordListBySubdomain(TestData.zone(), "api", RecordType.A));
      assertEquals(List.of(apex), client.recordListBySubdomain(TestData.zone(), TestData.ZONE_NAME));
      assertEquals(List.of(second, third), client.recordListByType(TestData.zone(), RecordType.AAAA));
      assertEquals(TestData.ZONE_NAME, first.getZoneName());
      assertEquals(TestData.ZONE_ID, first.getZoneId());
    }
  }

  @Test
  void recordCreateUsesRelativeNameDefaultTtlAndFindsNormalizedResult() throws Exception {
    try (NcDnsClient client = spyClient()) {
      stubCurrentRecords(client);
      RecordEntity created = TestData.record("created-id", "api", RecordType.TXT, NcDnsClient.DEFAULT_TTL,
          "junit.example.");
      stubChangedRecords(client, "rev-created", created);
      doReturn(TestData.revisionResult("rev-created")).when(client)
          .postRequest(eq("/domain/zone-1/changeset"), any(), eq(RevisionSingleResponse.class));

      RecordEntity result = client.recordCreate(TestData.zone(),
          RecordEntity.build("api.mein-dns-lab.de.", RecordType.TXT, null, "\"JUNIT.EXAMPLE.\""));
      assertEquals("created-id", result.getId());
      assertEquals(TestData.ZONE_NAME, result.getZoneName());
      ArgumentCaptor<ChangesetRequest> request = ArgumentCaptor.forClass(ChangesetRequest.class);
      verify(client).postRequest(eq("/domain/zone-1/changeset"), request.capture(), eq(RevisionSingleResponse.class));
      assertTrue(request.getValue().isAutoCommit());
      assertTrue(request.getValue().isStrict());
      assertEquals("api", request.getValue().getCreate().get(0).getName());
      assertEquals("\"JUNIT.EXAMPLE.\"", request.getValue().getCreate().get(0).getContent());
      assertEquals(NcDnsClient.DEFAULT_TTL, request.getValue().getCreate().get(0).getTtl());
      assertNull(request.getValue().getDelete());
    }
  }

  @Test
  void recordUpdateMergesPartialDataIntoOneDeleteAndCreateChangeset() throws Exception {
    try (NcDnsClient client = spyClient()) {
      RecordEntity original = TestData.record("record-1", "api", RecordType.A, 300, "192.0.2.1");
      stubCurrentRecords(client, original);
      RecordEntity updated = TestData.record("record-2", "api", RecordType.A, 300, "192.0.2.2");
      stubChangedRecords(client, "rev-updated", updated);
      doReturn(TestData.revisionResult("rev-updated")).when(client)
          .postRequest(eq("/domain/zone-1/changeset"), any(), eq(RevisionSingleResponse.class));

      assertEquals("record-2", client.recordUpdate(TestData.zone(), RecordEntity.build("record-1", "192.0.2.2"))
          .getId());
      ArgumentCaptor<ChangesetRequest> request = ArgumentCaptor.forClass(ChangesetRequest.class);
      verify(client).postRequest(eq("/domain/zone-1/changeset"), request.capture(), eq(RevisionSingleResponse.class));
      assertEquals(1, request.getValue().getCreate().size());
      assertEquals(1, request.getValue().getDelete().size());
      assertEquals("192.0.2.1", request.getValue().getDelete().get(0).getContent());
      assertEquals("192.0.2.2", request.getValue().getCreate().get(0).getContent());
    }
  }

  @Test
  void recordUpdateSkipsUnchangedRecordsAndRejectsImmutableOrUnknownIds() throws Exception {
    try (NcDnsClient client = spyClient()) {
      RecordEntity same = TestData.record("record-1", "api", RecordType.A, 300, "192.0.2.1");
      stubCurrentRecords(client, same);
      assertEquals(same, client.recordUpdate(TestData.zone(), RecordEntity.build("record-1", "192.0.2.1")));
      verify(client, never()).postRequest(anyString(), any(), eq(RevisionSingleResponse.class));

      RecordEntity immutable = TestData.record("immutable", "locked", RecordType.A, 300, "192.0.2.5");
      immutable.setImmutable(true);
      stubCurrentRecords(client, immutable);
      assertThrows(NetcupApiException.class,
          () -> client.recordUpdate(TestData.zone(), RecordEntity.build("immutable", "192.0.2.6")));

      stubCurrentRecords(client);
      assertThrows(NetcupNotFoundException.class,
          () -> client.recordUpdate(TestData.zone(), RecordEntity.build("missing", "192.0.2.6")));
    }
  }

  @Test
  void recordDeleteSubmitsCurrentRecordAndTypeDeleteSkipsImmutableRecords() throws Exception {
    try (NcDnsClient client = spyClient()) {
      RecordEntity record = TestData.record("delete-me", "api", RecordType.A, 300, "192.0.2.10");
      stubCurrentRecords(client, record);
      doReturn(TestData.revisionResult("rev-deleted")).when(client)
          .postRequest(eq("/domain/zone-1/changeset"), any(), eq(RevisionSingleResponse.class));
      assertTrue(client.recordDelete(TestData.zone(), "delete-me"));
      ArgumentCaptor<ChangesetRequest> request = ArgumentCaptor.forClass(ChangesetRequest.class);
      verify(client).postRequest(eq("/domain/zone-1/changeset"), request.capture(), eq(RevisionSingleResponse.class));
      assertEquals("api", request.getValue().getDelete().get(0).getName());
      assertNull(request.getValue().getCreate());
    }

    try (NcDnsClient client = spyClient()) {
      RecordEntity immutable = TestData.record("locked", "api", RecordType.A, 300, "192.0.2.20");
      immutable.setImmutable(true);
      stubCurrentRecords(client, immutable);
      client.recordDeleteTypeIfExists(TestData.zone(), "api", RecordType.A);
      verify(client, never()).postRequest(anyString(), any(), eq(RevisionSingleResponse.class));
    }
  }

  @Test
  void recordDeleteTypeIfExistsNoMatchesIsNoopAndSubmissionFailureIsSwallowed() throws Exception {
    try (NcDnsClient client = spyClient()) {
      stubCurrentRecords(client);
      client.recordDeleteTypeIfExists(TestData.zone(), "api", RecordType.A);
      verify(client, never()).postRequest(anyString(), any(), eq(RevisionSingleResponse.class));
    }

    try (NcDnsClient client = spyClient()) {
      stubCurrentRecords(client, TestData.record("delete-me", "api", RecordType.A, 300, "192.0.2.10"));
      doThrow(new NetcupApiException("changeset failed")).when(client)
          .postRequest(eq("/domain/zone-1/changeset"), any(), eq(RevisionSingleResponse.class));

      client.recordDeleteTypeIfExists(TestData.zone(), "api", RecordType.A);
      verify(client).postRequest(eq("/domain/zone-1/changeset"), any(), eq(RevisionSingleResponse.class));
    }
  }

  @Test
  void recordBatchSendsAllOperationsAsOneChangeset() throws Exception {
    try (NcDnsClient client = spyClient()) {
      RecordEntity toUpdate = TestData.record("update-id", "update", RecordType.A, 300, "192.0.2.1");
      RecordEntity toDelete = TestData.record("delete-id", "delete", RecordType.TXT, 300, "old");
      stubCurrentRecords(client, toUpdate, toDelete);
      RecordEntity created = TestData.record("created-id", "new", RecordType.AAAA, 300, "2001:db8::2");
      RecordEntity updated = TestData.record("updated-id", "update", RecordType.A, 300, "192.0.2.2");
      stubChangedRecords(client, "rev-batch", created, updated);
      doReturn(TestData.revisionResult("rev-batch")).when(client)
          .postRequest(eq("/domain/zone-1/changeset"), any(), eq(RevisionSingleResponse.class));

      BatchEntry batch = client.recordBatch(TestData.zone(),
          List.of(RecordEntity.build("new", RecordType.AAAA, 300, "2001:db8::2")),
          List.of(RecordEntity.build("update-id", "192.0.2.2")),
          List.of(RecordEntity.build("delete-id", null)));
      assertEquals("created-id", batch.getCreates().get(0).getId());
      assertEquals("updated-id", batch.getUpdates().get(0).getId());
      assertEquals("delete-id", batch.getDeletes().get(0).getId());
      ArgumentCaptor<ChangesetRequest> request = ArgumentCaptor.forClass(ChangesetRequest.class);
      verify(client).postRequest(eq("/domain/zone-1/changeset"), request.capture(), eq(RevisionSingleResponse.class));
      assertEquals(2, request.getValue().getCreate().size());
      assertEquals(2, request.getValue().getDelete().size());
    }
  }

  @Test
  void emptyBatchDoesNotSubmitChangeset() throws Exception {
    try (NcDnsClient client = spyClient()) {
      BatchEntry result = client.recordBatch(TestData.zone(), null, null, null);
      assertEquals(List.of(), result.getCreates());
      assertEquals(List.of(), result.getUpdates());
      assertEquals(List.of(), result.getDeletes());
      verify(client, never()).postRequest(anyString(), any(), eq(RevisionSingleResponse.class));
    }
  }

  @Test
  void zoneRequiresExistingCloudDnsDomainAndGroupingUsesFqdn() throws Exception {
    try (NcDnsClient client = spyClient()) {
      doReturn(TestData.zones()).when(client).getRequest("/domain?fqdn=missing.test", ZoneMultipleResponse.class);
      assertThrows(NetcupNotFoundException.class, () -> client.zone("missing.test"));

      ZoneEntity unmanaged = TestData.zone("unmanaged", "unmanaged.test");
      unmanaged.setDnsManaged(false);
      doReturn(TestData.zones(unmanaged)).when(client)
          .getRequest("/domain?fqdn=unmanaged.test", ZoneMultipleResponse.class);
      assertThrows(NetcupApiException.class, () -> client.zone("unmanaged.test"));

      RecordEntity one = TestData.record("r1", "api", RecordType.A, 300, "192.0.2.1");
      one.setZoneName(TestData.ZONE_NAME);
      RecordEntity two = TestData.record("r2", "api", RecordType.AAAA, 300, "2001:db8::1");
      two.setZoneName(TestData.ZONE_NAME);
      Map<String, List<RecordEntity>> grouped = NcDnsClient.groupRecordsByFqdn(List.of(one, two));
      assertEquals(List.of(one, two), grouped.get("api.mein-dns-lab.de"));
      assertTrue(NcDnsClient.groupRecordsByFqdn(null).isEmpty());
    }
  }

  private static NcDnsClient spyClient() {
    return spy(new NcDnsClientBuilder().withApiKey("mock-key").build());
  }

  private static void stubCurrentRecords(NcDnsClient client, RecordEntity... records) throws NetcupApiException {
    RevisionEntity revision = TestData.revision(TestData.REVISION_ID, "2026-01-01T00:00:00Z");
    doReturn(TestData.sortedRevisions(revision)).when(client)
        .getRequest(contains("field=createdAt"), eq(RevisionMultipleResponse.class));
    doReturn(TestData.records(records)).when(client)
        .getRequest(eq("/domain/zone-1/dns/revision/" + TestData.REVISION_ID + "/record"),
            eq(RecordMultipleResponse.class));
  }

  private static void stubChangedRecords(NcDnsClient client, String revisionId, RecordEntity... records)
      throws NetcupApiException {
    doReturn(TestData.records(records)).when(client)
        .getRequest(eq("/domain/zone-1/dns/revision/" + revisionId + "/record"),
            eq(RecordMultipleResponse.class));
  }
}
