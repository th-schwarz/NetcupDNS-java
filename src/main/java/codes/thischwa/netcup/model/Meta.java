package codes.thischwa.netcup.model;

import lombok.Data;

/**
 * Metadata accompanying a Netcup API result.
 */
@Data
public class Meta {
  private Sort sort;
  private Pagination pagination;
}
