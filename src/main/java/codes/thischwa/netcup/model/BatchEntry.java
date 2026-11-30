package codes.thischwa.netcup.model;

import java.util.List;
import lombok.Data;

/**
 * Result summary for one atomic set of record creates, updates, and deletes.
 */
@Data
public class BatchEntry {
  private List<RecordEntity> creates;
  private List<RecordEntity> updates;
  private List<RecordEntity> deletes;
}
