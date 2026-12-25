package codes.thischwa.netcup.model;

import lombok.Data;

/**
 * Pagination details included in a Netcup response envelope.
 */
@Data
public class Pagination {
  private Integer page;
  private Integer perPage;
  private Integer totalEntries;
  private Integer previousPage;
  private Integer nextPage;
  private Integer lastPage;
}
