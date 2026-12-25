package codes.thischwa.netcup.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RecordInputTest {
  private final ZoneEntity zone = zone();

  @Test
  void convertsNamesToZoneRelativeFormat() {
    assertEquals("@", RecordInput.relativeName("@", zone));
    assertEquals("@", RecordInput.relativeName("MEIN-DNS-LAB.DE.", zone));
    assertEquals("api", RecordInput.relativeName("api.mein-dns-lab.de.", zone));
    assertEquals("api", RecordInput.relativeName("api", zone));
    assertEquals("api", RecordInput.relativeName(" api. ", zone));
  }

  @Test
  void rejectsMissingRecordName() {
    assertThrows(IllegalArgumentException.class, () -> RecordInput.relativeName(null, zone));
    assertThrows(IllegalArgumentException.class, () -> RecordInput.relativeName(" ", zone));
  }

  @Test
  void quotesTxtContent() {
    assertEquals("\"junit\"", RecordInput.quoteTxt("junit"));
    assertEquals("\"already\"", RecordInput.quoteTxt(" \"already\" "));
    assertEquals("\"a \\\"b\\\" c\\\\d\"", RecordInput.quoteTxt("a \"b\" c\\d"));
    assertEquals("\"\"", RecordInput.quoteTxt(""));
    assertEquals(null, RecordInput.quoteTxt(null));
    String longContent = "x".repeat(300);
    assertEquals("\"" + "x".repeat(255) + "\" \"" + "x".repeat(45) + "\"", RecordInput.quoteTxt(longContent));
  }

  @Test
  void quotesOnlyTxtRecordsOnConversion() {
    assertEquals("\"junit\"", RecordInput.from(RecordEntity.build("txt", RecordType.TXT, 300, "junit"), zone)
        .getContent());
    assertEquals("192.0.2.1", RecordInput.from(RecordEntity.build("a", RecordType.A, 300, "192.0.2.1"), zone)
        .getContent());
  }

  private static ZoneEntity zone() {
    ZoneEntity zone = new ZoneEntity();
    zone.setName("mein-dns-lab.de");
    return zone;
  }
}
