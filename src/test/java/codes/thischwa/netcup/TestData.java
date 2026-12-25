package codes.thischwa.netcup;

import codes.thischwa.netcup.model.Meta;
import codes.thischwa.netcup.model.Pagination;
import codes.thischwa.netcup.model.RecordEntity;
import codes.thischwa.netcup.model.RecordMultipleResponse;
import codes.thischwa.netcup.model.RecordType;
import codes.thischwa.netcup.model.RevisionEntity;
import codes.thischwa.netcup.model.RevisionMultipleResponse;
import codes.thischwa.netcup.model.RevisionSingleResponse;
import codes.thischwa.netcup.model.Sort;
import codes.thischwa.netcup.model.ZoneEntity;
import codes.thischwa.netcup.model.ZoneMultipleResponse;
import java.util.Arrays;

final class TestData {
  static final String ZONE_ID = "zone-1";
  static final String ZONE_NAME = "mein-dns-lab.de";
  static final String REVISION_ID = "rev-1";

  private TestData() {
  }

  static ZoneEntity zone() {
    return zone(ZONE_ID, ZONE_NAME);
  }

  static ZoneEntity zone(String id, String name) {
    ZoneEntity zone = new ZoneEntity();
    zone.setId(id);
    zone.setName(name);
    zone.setDnsManaged(true);
    return zone;
  }

  static RecordEntity record(String id, String name, RecordType type, Integer ttl, String content) {
    RecordEntity record = RecordEntity.build(name, type, ttl, content);
    record.setId(id);
    record.setImmutable(false);
    return record;
  }

  static RevisionEntity revision(String id, String createdAt) {
    RevisionEntity revision = new RevisionEntity();
    revision.setId(id);
    revision.setCreatedAt(createdAt);
    return revision;
  }

  static ZoneMultipleResponse zones(ZoneEntity... values) {
    ZoneMultipleResponse response = new ZoneMultipleResponse();
    response.setSuccess(true);
    response.setResult(Arrays.asList(values));
    return response;
  }

  static ZoneMultipleResponse zonesWithLastPage(ZoneEntity... values) {
    ZoneMultipleResponse response = zones(values);
    response.setMeta(meta());
    return response;
  }

  static RevisionMultipleResponse revisions(RevisionEntity... values) {
    RevisionMultipleResponse response = new RevisionMultipleResponse();
    response.setSuccess(true);
    response.setResult(Arrays.asList(values));
    return response;
  }

  static RevisionMultipleResponse sortedRevisions(RevisionEntity... values) {
    RevisionMultipleResponse response = revisions(values);
    Meta meta = new Meta();
    Sort sort = new Sort();
    sort.setField("createdAt");
    sort.setDirection("desc");
    meta.setSort(sort);
    response.setMeta(meta);
    return response;
  }

  static RevisionSingleResponse revisionResult(String id) {
    RevisionSingleResponse response = new RevisionSingleResponse();
    response.setSuccess(true);
    response.setResult(revision(id, "2026-01-01T00:00:00Z"));
    return response;
  }

  static RecordMultipleResponse records(RecordEntity... values) {
    RecordMultipleResponse response = new RecordMultipleResponse();
    response.setSuccess(true);
    response.setResult(Arrays.asList(values));
    return response;
  }

  private static Meta meta() {
    Meta meta = new Meta();
    Pagination pagination = new Pagination();
    pagination.setLastPage(2);
    meta.setPagination(pagination);
    return meta;
  }
}
