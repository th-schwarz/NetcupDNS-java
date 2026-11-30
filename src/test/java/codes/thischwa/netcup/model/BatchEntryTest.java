package codes.thischwa.netcup.model;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BatchEntryTest {
  @Test
  void carriesCreatedUpdatedAndDeletedRecords() {
    RecordEntity created = RecordEntity.build("new", RecordType.A, 300, "192.0.2.10");
    RecordEntity updated = RecordEntity.build("changed", RecordType.A, 300, "192.0.2.11");
    RecordEntity deleted = RecordEntity.build("old", RecordType.A, 300, "192.0.2.12");
    BatchEntry entry = new BatchEntry();
    entry.setCreates(List.of(created));
    entry.setUpdates(List.of(updated));
    entry.setDeletes(List.of(deleted));
    assertEquals(List.of(created), entry.getCreates());
    assertEquals(List.of(updated), entry.getUpdates());
    assertEquals(List.of(deleted), entry.getDeletes());
  }
}
