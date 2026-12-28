# Changelog

- 1.0.1:
  - Replaced JetBrains nullability annotations with JSpecify annotations.
- 1.0.0:
  - Removed `emptyResultThrowsException`; `zoneGet()` returns `Optional<ZoneEntity>` and list methods return empty lists when no results are found ([#1](https://github.com/th-schwarz/NetcupDNS-java/issues/1)).
  - Initial Java 17 client for the Netcup CloudDNS REST API v1.
  - Includes zone and DNS record operations, revision-aware reads, changesets, and a fluent API.
  - Changeset submissions have a separate 120-second default response timeout.
  - Unquoted TXT content is quoted automatically (split into 255-character strings), as required by Netcup.
  