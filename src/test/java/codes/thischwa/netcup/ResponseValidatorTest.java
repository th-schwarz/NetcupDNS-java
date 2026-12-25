package codes.thischwa.netcup;

import codes.thischwa.netcup.model.Message;
import codes.thischwa.netcup.model.RevisionSingleResponse;
import codes.thischwa.netcup.model.ZoneMultipleResponse;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ResponseValidatorTest {
  @Test
  void validatesSuccessWithEmptyResult() {
    ZoneMultipleResponse response = TestData.zones();
    assertDoesNotThrow(() -> new ResponseValidator().validate(response, false));
  }

  @Test
  void rejectsFailedResponseAndUnexpectedMultipleResults() {
    ZoneMultipleResponse failed = TestData.zones();
    failed.setSuccess(false);
    Message message = new Message();
    message.setCode("badRequest");
    message.setMessage("Invalid request");
    failed.setErrors(List.of(message));
    assertThrows(NetcupApiException.class, () -> new ResponseValidator().validate(failed, false));

    ZoneMultipleResponse multiple = TestData.zones(TestData.zone(), TestData.zone("zone-2", "other.test"));
    assertThrows(NetcupApiException.class, () -> new ResponseValidator().validate(multiple, true));
  }

  @Test
  void acceptsEmptySingleResult() {
    RevisionSingleResponse response = new RevisionSingleResponse();
    response.setSuccess(true);
    assertDoesNotThrow(() -> new ResponseValidator().validate(response, false));
  }
}
