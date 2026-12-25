package codes.thischwa.netcup.model;

import java.util.List;
import lombok.Data;

/**
 * Atomic DNS changeset request.
 */
@Data
public class ChangesetRequest {
  private boolean autoCommit = true;
  private boolean strict = true;
  private List<RecordInput> create;
  private List<RecordInput> delete;
}
