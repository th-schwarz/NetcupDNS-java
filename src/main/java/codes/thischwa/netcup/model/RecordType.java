package codes.thischwa.netcup.model;

/**
 * DNS record types supported by Netcup CloudDNS.
 */
public enum RecordType {
  /** IPv4 address record. */
  A,
  /** IPv6 address record. */
  AAAA,
  /** Certification Authority Authorization record. */
  CAA,
  /** Canonical name record. */
  CNAME,
  /** DNSSEC Delegation Signer record. */
  DS,
  /** Mail exchanger record. */
  MX,
  /** Name server record. */
  NS,
  /** OpenPGP public key record. */
  OPENPGPKEY,
  /** Service locator record. */
  SRV,
  /** S/MIME certificate association record. */
  SMIMEA,
  /** Secure Shell fingerprint record. */
  SSHFP,
  /** TLS certificate association record. */
  TLSA,
  /** Text record. */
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
