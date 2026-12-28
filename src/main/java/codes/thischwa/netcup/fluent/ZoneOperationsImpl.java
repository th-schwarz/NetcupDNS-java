package codes.thischwa.netcup.fluent;

import codes.thischwa.netcup.NcDnsClient;
import codes.thischwa.netcup.NetcupApiException;
import codes.thischwa.netcup.model.RecordEntity;
import codes.thischwa.netcup.model.RecordType;
import codes.thischwa.netcup.model.ZoneEntity;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Implementation of ZoneOperations for fluent API access to zone-level operations.
 */
public class ZoneOperationsImpl implements ZoneOperations {

  private final NcDnsClient client;
  private final ZoneEntity zone;

  /**
   * Constructs a ZoneOperationsImpl instance.
   *
   * @param client the NcDnsClient instance to use for operations
   * @param zone   the ZoneEntity representing the DNS zone
   */
  public ZoneOperationsImpl(NcDnsClient client, ZoneEntity zone) {
    this.client = client;
    this.zone = zone;
  }

  @Override
  public RecordOperations getRecord(String subdomain) throws NetcupApiException {
    return new RecordOperationsImpl(client, zone, subdomain, null);
  }

  @Override
  public RecordOperations getRecord(String subdomain, RecordType @Nullable ... types) throws NetcupApiException {
    return new RecordOperationsImpl(client, zone, subdomain, types);
  }

  @Override
  public List<RecordEntity> list(RecordType @Nullable ... types) throws NetcupApiException {
    return client.recordListByType(zone, types);
  }
}
