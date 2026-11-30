package codes.thischwa.netcup.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RecordTypeTest {
  @Test
  void exposesEverySupportedNetcupRecordTypeByApiName() {
    assertEquals("A", RecordType.A.getType());
    assertEquals("AAAA", RecordType.AAAA.getType());
    assertEquals("CAA", RecordType.CAA.getType());
    assertEquals("CNAME", RecordType.CNAME.getType());
    assertEquals("DS", RecordType.DS.getType());
    assertEquals("MX", RecordType.MX.getType());
    assertEquals("NS", RecordType.NS.getType());
    assertEquals("OPENPGPKEY", RecordType.OPENPGPKEY.getType());
    assertEquals("SRV", RecordType.SRV.getType());
    assertEquals("SMIMEA", RecordType.SMIMEA.getType());
    assertEquals("SSHFP", RecordType.SSHFP.getType());
    assertEquals("TLSA", RecordType.TLSA.getType());
    assertEquals("TXT", RecordType.TXT.getType());
  }
}
