package codes.thischwa.netcup.model;

import java.util.Objects;

/**
 * Immutable pagination parameters. Page numbers start at one.
 *
 * @param page one-based page number
 * @param perPage page size
 */
public record PagingRequest(int page, int perPage) {
  /** Default number of items requested per page. */
  public static final int DEFAULT_PAGE_SIZE = 50;
  /** Maximum number of items allowed per page. */
  public static final int MAX_PER_PAGE = 1000;

  /**
   * Validates the paging parameters.
   *
   * @param page one-based page number
   * @param perPage page size
   * @throws IllegalArgumentException if the page is less than 1 or the page size is out of range
   */
  public PagingRequest {
    if (page < 1) {
      throw new IllegalArgumentException("page must be at least 1, but was " + page);
    }
    if (perPage < 1 || perPage > MAX_PER_PAGE) {
      throw new IllegalArgumentException("perPage must be between 1 and " + MAX_PER_PAGE
          + ", but was " + perPage);
    }
  }

  /**
   * Creates a request for the first page with the default page size.
   *
   * @return the paging request
   */
  public static PagingRequest defaultPaging() {
    return new PagingRequest(1, DEFAULT_PAGE_SIZE);
  }

  /**
   * Creates a paging request for DNS records.
   *
   * @param page    one-based page number
   * @param perPage page size
   * @return the paging request
   */
  public static PagingRequest forRecords(int page, int perPage) {
    return new PagingRequest(page, perPage);
  }

  /**
   * Creates a paging request for zones.
   *
   * @param page    one-based page number
   * @param perPage page size
   * @return the paging request
   */
  public static PagingRequest forZones(int page, int perPage) {
    return new PagingRequest(page, perPage);
  }

  /**
   * Creates a request for the next page.
   *
   * @return the paging request for the next page
   */
  public PagingRequest next() {
    return new PagingRequest(page + 1, perPage);
  }

  /**
   * Creates a request for another page with the same page size.
   *
   * @param page one-based page number
   * @return the paging request
   */
  public PagingRequest withPage(int page) {
    return new PagingRequest(page, perPage);
  }

  /**
   * Appends the paging parameters to the endpoint.
   *
   * @param endpoint the endpoint, may already contain a query string
   * @return the endpoint including the paging parameters
   */
  public String addQueryString(String endpoint) {
    Objects.requireNonNull(endpoint, "endpoint must not be null");
    return endpoint + (endpoint.contains("?") ? "&" : "?") + "page=" + page + "&perPage=" + perPage;
  }
}
