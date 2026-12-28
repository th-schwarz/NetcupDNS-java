package codes.thischwa.netcup.fluent;

import codes.thischwa.netcup.NetcupApiException;
import codes.thischwa.netcup.model.RecordEntity;
import codes.thischwa.netcup.model.RecordType;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Fluent interface for zone-level operations.
 * Provides a chainable API for accessing and manipulating DNS records within a specific zone.
 */
public interface ZoneOperations {

  /**
   * Selects a record (subdomain) within the zone for further operations.
   *
   * @param subdomain the subdomain relative to the zone (e.g. "www"), or "@" for the zone apex
   * @return a RecordOperations instance for chaining record-specific operations
   * @throws NetcupApiException if the zone cannot be found or accessed
   */
  RecordOperations getRecord(String subdomain) throws NetcupApiException;

  /**
   * Selects a record with specific types within the zone for further operations.
   *
   * <p>The type filter does not restrict a subsequent {@link RecordOperations#delete(RecordType...)} call;
   * that method uses its own type arguments, and calling it without arguments deletes all record types
   * for the selected subdomain. A {@link NetcupApiException} from the deletion is logged; see
   * {@link RecordOperations#delete(RecordType...)}.
   *
   * @param subdomain the subdomain relative to the zone (e.g. "www"), or "@" for the zone apex
   * @param types     optional DNS record types to filter by
   * @return a RecordOperations instance for chaining record-specific operations
   * @throws NetcupApiException if the zone cannot be found or accessed
   */
  RecordOperations getRecord(String subdomain, RecordType @Nullable ... types) throws NetcupApiException;

  /**
   * Lists all DNS records within the zone, optionally filtered by types.
   *
   * @param types optional DNS record types to filter by
   * @return a list of RecordEntity objects matching the criteria
   * @throws NetcupApiException if an error occurs while retrieving records
   */
  List<RecordEntity> list(RecordType @Nullable ... types) throws NetcupApiException;
}
