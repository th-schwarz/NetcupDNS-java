package codes.thischwa.netcup.model;

import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * Response envelope with multiple result entries.
 *
 * @param <T> result entity type
 */
@Data
@EqualsAndHashCode(callSuper = true)
public abstract class AbstractMultipleResponse<T> extends AbstractResponse {
  private List<T> result;
}
