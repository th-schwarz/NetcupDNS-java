package codes.thischwa.netcup.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class RecordEntityTest {
  @Test
  void derivesSubdomainAndFqdnForApexAndSubdomains() {
    RecordEntity apex = RecordEntity.build("@", RecordType.A, 300, "192.0.2.1");
    apex.setZoneName("mein-dns-lab.de");
    assertEquals("@", apex.getSubdomain());
    assertEquals("mein-dns-lab.de", apex.getFqdn());

    RecordEntity subdomain = RecordEntity.build("api", RecordType.A, 300, "192.0.2.1");
    subdomain.setZoneName("mein-dns-lab.de");
    assertEquals("api", subdomain.getSubdomain());
    assertEquals("api.mein-dns-lab.de", subdomain.getFqdn());
  }

  @Test
  void derivesSubdomainFromFullyQualifiedNameAndHandlesMissingName() {
    RecordEntity record = RecordEntity.build("WWW.MEIN-DNS-LAB.DE", RecordType.A, 300, "192.0.2.1");
    record.setZoneName("mein-dns-lab.de");
    assertEquals("WWW", record.getSubdomain());
    assertEquals("WWW.mein-dns-lab.de", record.getFqdn());
    assertNull(new RecordEntity().getSubdomain());
  }

  @Test
  void partialBuilderSetsOnlyIdentifierAndContent() {
    RecordEntity partial = RecordEntity.build("record-id", "192.0.2.2");
    assertEquals("record-id", partial.getId());
    assertEquals("192.0.2.2", partial.getContent());
    org.junit.jupiter.api.Assertions.assertNull(partial.getType());
  }
}
