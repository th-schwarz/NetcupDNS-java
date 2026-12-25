package codes.thischwa.netcup;

import codes.thischwa.netcup.model.AbstractMultipleResponse;
import codes.thischwa.netcup.model.AbstractResponse;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Validates successful response envelopes and requested result cardinality.
 */
class ResponseValidator {
  void validate(AbstractResponse response, boolean singleResultExpected) throws NetcupApiException {
    if (!response.isSuccess()) {
      List<codes.thischwa.netcup.model.Message> errors = response.getErrors();
      String detail = errors == null ? "" : errors.stream().map(Object::toString).collect(Collectors.joining(", "));
      throw new NetcupApiException("Error in Netcup response" + (detail.isBlank() ? "" : ": " + detail));
    }
    if (response instanceof AbstractMultipleResponse<?> multiple) {
      int count = multiple.getResult() == null ? 0 : multiple.getResult().size();
      if (singleResultExpected && count > 1) {
        throw new NetcupApiException("Unexpected result count: " + count);
      }
    }
  }
}
