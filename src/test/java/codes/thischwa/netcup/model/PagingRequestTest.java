package codes.thischwa.netcup.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PagingRequestTest {
  @Test
  void validatesAndBuildsPagingRequests() {
    PagingRequest paging = PagingRequest.defaultPaging();
    assertEquals(new PagingRequest(2, PagingRequest.DEFAULT_PAGE_SIZE), paging.next());
    assertEquals(new PagingRequest(3, 10), PagingRequest.forRecords(2, 10).withPage(3));
    assertEquals("/domain?page=2&perPage=10", new PagingRequest(2, 10).addQueryString("/domain"));
    assertEquals("/domain?fqdn=x&page=2&perPage=10",
        new PagingRequest(2, 10).addQueryString("/domain?fqdn=x"));
  }

  @Test
  void rejectsInvalidPagingBounds() {
    assertThrows(IllegalArgumentException.class, () -> new PagingRequest(0, 10));
    assertThrows(IllegalArgumentException.class, () -> new PagingRequest(1, 0));
    assertThrows(IllegalArgumentException.class, () -> new PagingRequest(1, PagingRequest.MAX_PER_PAGE + 1));
  }
}
