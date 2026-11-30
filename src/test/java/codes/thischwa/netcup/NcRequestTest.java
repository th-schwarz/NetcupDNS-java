package codes.thischwa.netcup;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NcRequestTest {
  @Test
  void buildsPathsWithExpectedIdentifiers() {
    assertEquals("/domain", NcRequest.DOMAIN_LIST.buildPath());
    assertEquals("/domain/d-1/dns/revision", NcRequest.DOMAIN_REVISION_LIST.buildPath("d-1"));
    assertEquals("/domain/d-1/dns/revision/r-1/record",
        NcRequest.DOMAIN_REVISION_RECORD_LIST.buildPath("d-1", "r-1"));
    assertEquals("/domain/d-1/changeset", NcRequest.CHANGESET.buildPath("d-1"));
  }

  @Test
  void rejectsWrongNumberOrUnsafePathValues() {
    assertThrows(IllegalArgumentException.class, () -> NcRequest.DOMAIN_LIST.buildPath("unexpected"));
    assertThrows(IllegalArgumentException.class, NcRequest.CHANGESET::buildPath);
    assertThrows(IllegalArgumentException.class, () -> NcRequest.CHANGESET.buildPath((Object) null));
    assertThrows(IllegalArgumentException.class, () -> NcRequest.CHANGESET.buildPath("../zone"));
    assertThrows(IllegalArgumentException.class, () -> NcRequest.CHANGESET.buildPath("a/b"));
  }

  @Test
  void encodesQueryValuesAsUtf8() {
    assertEquals("m%C3%BCnchen+%26+mail", NcRequest.encodeQueryValue("münchen & mail"));
  }
}
