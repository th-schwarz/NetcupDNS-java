package codes.thischwa.netcup.model;

/**
 * DNS record types supported by Netcup CloudDNS.
 */
public enum RecordType {
  A,
  AAAA,
  CAA,
  CNAME,
  DS,
  MX,
  NS,
  OPENPGPKEY,
  SRV,
  SMIMEA,
  SSHFP,
  TLSA,
  TXT;

  /**
   * Returns the DNS wire name of this type.
   *
   * @return the record type name
   */
  public String getType() {
    return name();
  }
}
