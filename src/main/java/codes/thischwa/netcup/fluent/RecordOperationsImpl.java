package codes.thischwa.netcup.fluent;

import codes.thischwa.netcup.NcDnsClient;
import codes.thischwa.netcup.NetcupApiException;
import codes.thischwa.netcup.model.RecordEntity;
import codes.thischwa.netcup.model.RecordType;
import codes.thischwa.netcup.model.ZoneEntity;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Implementation of RecordOperations for fluent API access to record-level operations.
 */
public class RecordOperationsImpl implements RecordOperations {

  private final NcDnsClient client;
  private final ZoneEntity zone;
  private final String subdomain;
  private final RecordType[] types;

  /**
   * Constructs a RecordOperationsImpl instance.
   *
   * @param client    the NcDnsClient instance to use for operations
   * @param zone      the ZoneEntity representing the DNS zone
   * @param subdomain the subdomain relative to the zone, or "@" for the zone apex
   * @param types     optional array of RecordType to filter by
   */
  public RecordOperationsImpl(NcDnsClient client, ZoneEntity zone, String subdomain,
                              RecordType @Nullable [] types) {
    this.client = client;
    this.zone = zone;
    this.subdomain = subdomain;
    this.types = types;
  }

  @Override
  public List<RecordEntity> get() throws NetcupApiException {
    return client.recordListBySubdomain(zone, subdomain, types);
  }

  @Override
  public RecordEntity create(RecordType type, String content, int ttl) throws NetcupApiException {
    return client.recordCreateSubdomain(zone, subdomain, ttl, type, content);
  }

  @Override
  public RecordEntity update(String newContent) throws NetcupApiException {
    List<RecordEntity> recs = get();
    if (recs.isEmpty()) {
      throw new NetcupApiException("No recs found to update for subdomain: " + subdomain);
    }
    if (recs.size() > 1) {
      throw new NetcupApiException("Multiple recs found. Please use recordUpdate() directly for precise control.");
    }
    // partial update: only the content is changed
    return client.recordUpdate(zone, RecordEntity.build(recs.get(0).getId(), newContent));
  }

  @Override
  public void delete(RecordType... types) throws NetcupApiException {
    client.recordDeleteTypeIfExists(zone, subdomain, types);
  }
}
