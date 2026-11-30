package codes.thischwa.netcup.fluent;

import codes.thischwa.netcup.NetcupApiException;
import codes.thischwa.netcup.model.RecordEntity;
import codes.thischwa.netcup.model.RecordType;
import java.util.List;

/**
 * Fluent interface for record-level operations.
 * Provides a chainable API for CRUD operations on DNS records.
 */
public interface RecordOperations {

  /**
   * Retrieves DNS records for the selected subdomain.
   *
   * @return a list of RecordEntity objects matching the criteria
   * @throws NetcupApiException if an error occurs while retrieving records
   */
  List<RecordEntity> get() throws NetcupApiException;

  /**
   * Creates a new DNS record with the specified parameters.
   *
   * @param type    the DNS record type (e.g., A, AAAA, CNAME)
   * @param content the content of the DNS record in zone file format (e.g., IP address)
   * @param ttl     the time-to-live value in seconds
   * @return the created RecordEntity
   * @throws NetcupApiException if an error occurs while creating the record
   */
  RecordEntity create(RecordType type, String content, int ttl) throws NetcupApiException;

  /**
   * Updates an existing DNS record with new content.
   *
   * @param newContent the new content for the DNS record
   * @return the updated RecordEntity
   * @throws NetcupApiException if an error occurs while updating the record, or if not exactly one
   *                            record is selected
   */
  RecordEntity update(String newContent) throws NetcupApiException;

  /**
   * Deletes DNS records of the specified types for the selected subdomain. The types passed here
   * determine which records are deleted, independently of any type filter used to select the
   * subdomain. If no types are specified, records of all types for that subdomain are selected for
   * deletion. Immutable records are skipped. The records are deleted with one atomic changeset; a
   * {@link NetcupApiException} while submitting it is logged, so returning normally does not
   * guarantee that the selected records were deleted.
   *
   * @param types the DNS record types to delete
   * @throws NetcupApiException if an error occurs while retrieving records to delete
   */
  void delete(RecordType... types) throws NetcupApiException;
}
