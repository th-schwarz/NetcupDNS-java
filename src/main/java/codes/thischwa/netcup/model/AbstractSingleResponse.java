package codes.thischwa.netcup.model;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * Response envelope with one result entry.
 *
 * @param <T> result entity type
 */
@Data
@EqualsAndHashCode(callSuper = true)
public abstract class AbstractSingleResponse<T> extends AbstractResponse {
  private T result;
}
