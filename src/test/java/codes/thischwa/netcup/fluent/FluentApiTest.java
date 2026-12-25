package codes.thischwa.netcup.fluent;

import codes.thischwa.netcup.NcDnsClient;
import codes.thischwa.netcup.NetcupApiException;
import codes.thischwa.netcup.model.RecordEntity;
import codes.thischwa.netcup.model.RecordType;
import codes.thischwa.netcup.model.ZoneEntity;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FluentApiTest {
  @Mock
  private NcDnsClient client;

  private ZoneEntity zone;
  private ZoneOperations operations;

  @BeforeEach
  void setUp() {
    zone = new ZoneEntity();
    zone.setId("zone-1");
    zone.setName("mein-dns-lab.de");
    operations = new ZoneOperationsImpl(client, zone);
  }

  @Test
  void delegatesZoneListAndRecordSelection() throws Exception {
    List<RecordEntity> records = List.of(RecordEntity.build("api", RecordType.A, 300, "192.0.2.1"));
    when(client.recordListByType(zone, RecordType.TXT)).thenReturn(records);
    when(client.recordListBySubdomain(zone, "api", RecordType.A)).thenReturn(records);

    assertEquals(records, operations.list(RecordType.TXT));
    assertEquals(records, operations.getRecord("api", RecordType.A).get());
    verify(client).recordListByType(zone, RecordType.TXT);
    verify(client).recordListBySubdomain(zone, "api", RecordType.A);
  }

  @Test
  void delegatesCreateAndUpdate() throws Exception {
    RecordEntity existing = RecordEntity.build("api", RecordType.A, 300, "192.0.2.1");
    existing.setId("record-1");
    RecordEntity created = RecordEntity.build("api", RecordType.A, 300, "192.0.2.2");
    RecordEntity updated = RecordEntity.build("api", RecordType.A, 300, "192.0.2.3");
    when(client.recordCreateSubdomain(zone, "api", 300, RecordType.A, "192.0.2.2")).thenReturn(created);
    when(client.recordListBySubdomain(zone, "api", RecordType.A)).thenReturn(List.of(existing));
    when(client.recordUpdate(eq(zone), org.mockito.ArgumentMatchers.any(RecordEntity.class))).thenReturn(updated);

    assertEquals(created, operations.getRecord("api").create(RecordType.A, "192.0.2.2", 300));
    assertEquals(updated, operations.getRecord("api", RecordType.A).update("192.0.2.3"));
    verify(client).recordUpdate(eq(zone), org.mockito.ArgumentMatchers.argThat(record ->
        "record-1".equals(record.getId()) && "192.0.2.3".equals(record.getContent())));
  }

  @Test
  void updateRequiresExactlyOneSelectedRecord() throws Exception {
    when(client.recordListBySubdomain(zone, "api", RecordType.A)).thenReturn(List.of());
    assertThrows(NetcupApiException.class, () -> operations.getRecord("api", RecordType.A).update("192.0.2.4"));

    when(client.recordListBySubdomain(zone, "many", RecordType.A)).thenReturn(List.of(
        RecordEntity.build("many", RecordType.A, 300, "192.0.2.1"),
        RecordEntity.build("many", RecordType.A, 300, "192.0.2.2")));
    assertThrows(NetcupApiException.class, () -> operations.getRecord("many", RecordType.A).update("192.0.2.5"));
  }

  @Test
  void delegatesDeleteWithExplicitTypes() throws Exception {
    operations.getRecord("api", RecordType.A).delete(RecordType.AAAA);
    verify(client).recordDeleteTypeIfExists(zone, "api", RecordType.AAAA);
  }
}
