package codes.thischwa.netcup;

import codes.thischwa.netcup.model.ChangesetRequest;
import codes.thischwa.netcup.model.RecordEntity;
import codes.thischwa.netcup.model.RecordInput;
import codes.thischwa.netcup.model.RevisionMultipleResponse;
import codes.thischwa.netcup.model.ZoneMultipleResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ObjectMapperTest {
  private final ObjectMapper mapper = JsonConf.initObjectMapper();

  @Test
  void deserializesNetcupEnvelopeAndNumericZoneId() {
    String json = """
        {"success":true,"errors":[],"messages":[],"meta":{"pagination":{"page":1,"perPage":10,"lastPage":1}},
         "result":[{"id":42,"fqdn":"mein-dns-lab.de","isDnsManaged":true,"newField":"ignored"}],"unknown":"ignored"}
        """;
    ZoneMultipleResponse response = mapper.readValue(json, ZoneMultipleResponse.class);
    assertTrue(response.isSuccess());
    assertEquals("42", response.getResult().get(0).getId());
    assertEquals("mein-dns-lab.de", response.getResult().get(0).getName());
    assertTrue(response.getResult().get(0).getDnsManaged());
    assertEquals(1, response.getMeta().getPagination().getLastPage());
  }

  @Test
  void deserializesRevisionAndRecordApiFieldNames() {
    String json = """
        {"success":true,"result":[{"identifier":"rev-1","createdAt":"2026-01-01T00:00:00Z","serial":7}],
         "meta":{"sort":{"field":"createdAt","direction":"desc"}}}
        """;
    RevisionMultipleResponse revisions = mapper.readValue(json, RevisionMultipleResponse.class);
    assertEquals("rev-1", revisions.getResult().get(0).getId());
    assertEquals(7L, revisions.getResult().get(0).getSerial());
    assertEquals("desc", revisions.getMeta().getSort().getDirection());

    RecordEntity record = mapper.readValue("""
        {"identifier":"rec-1","name":"@","type":"A","rdata":"192.0.2.1","ttl":300,
         "immutable":false,"unknown":"ignored"}
        """, RecordEntity.class);
    assertEquals("rec-1", record.getId());
    assertEquals("192.0.2.1", record.getContent());
    assertFalse(record.getImmutable());
  }

  @Test
  void serializesChangesetWithNetcupNamesAndOmitsNullLists() {
    ChangesetRequest request = new ChangesetRequest();
    request.setCreate(List.of(new RecordInput()));
    request.getCreate().get(0).setName("api");
    request.getCreate().get(0).setType("A");
    request.getCreate().get(0).setContent("192.0.2.3");
    request.getCreate().get(0).setTtl(300);
    String json = mapper.writeValueAsString(request);
    Map<?, ?> envelope = mapper.readValue(json, Map.class);
    assertEquals(true, envelope.get("autoCommit"));
    assertEquals(true, envelope.get("strict"));
    assertTrue(json.contains("\"rdata\":\"192.0.2.3\""));
    assertFalse(json.contains("\"content\""));
    assertFalse(json.contains("\"delete\""));
  }
}
