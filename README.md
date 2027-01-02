# NetcupDNS-java

[![Build and Analyse](https://git.mein-gateway.de/thischwa/NetcupDNS-java/actions/workflows/build-and-analyse.yml/badge.svg?branch=develop)](https://git.mein-gateway.de/thischwa/NetcupDNS-java/actions?workflow=build-and-analyse.yml)

[![release](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Fgit.mein-gateway.de%2Fapi%2Fpackages%2Fthischwa%2Fmaven%2Fcodes%2Fthischwa%2Fnetcupdns%2Fmaven-metadata.xml&label=release)](https://git.mein-gateway.de/thischwa/-/packages/maven/codes.thischwa:netcupdns/)

[![javadoc](https://img.shields.io/badge/javadoc%40JdVS-1.0.0-green)](https://javadoc.mein-gateway.de/NetcupDNS-java/index.html)

[Test report](reports/test.md)

## Preface

This project provides a java client for minimalistic access to the [netcup REST API](https://www.netcup.com/en/helpcenter/documentation/netcup-api)
(version 1, `https://api.netcup.com/v1`), which is used here for managing the DNS settings of domains hosted by
netcup, such as creating, updating and deleting DNS records.

---

## Disclaimer

This guide comes without any warranty. Use at your own risk. The author is not responsible for potential data loss, hardware damage or keyboard mishaps!

---

## Get It

Java 17 or higher is required.

The project has its own maven repository. Follow the instructions on the latest [package](https://git.mein-gateway.de/thischwa/NetcupDNS-java/packages) to add the repository to your project.

## Changelog

See [changelog](changelog.md)

## Methods Overview

The methods can be categorized as follows:

- `Zone`: list, info
- `Revision`: list, current
- `Record`: list, create, update, delete, batch

The API provides two styles for working with DNS records:

1. **Traditional API**: Direct method calls with explicit parameters
2. **Fluent API**: Chainable method calls for more readable code

### Netcup specifics

The netcup API differs fundamentally from the Cloudflare API. The client hides these differences as far as possible:

- Only domains managed by **CloudDNS** are supported. The legacy CCP API (customer number, API key and API password)
  isn't supported.
- DNS records are read from a **revision**. The newest revision (by creation time) is treated as the current one.
- Every change is submitted as an **atomic changeset**, which results in a new revision.
  - An update is performed as one changeset, which deletes the old and creates the new record.
  - A batch is submitted as one changeset, so either all or none of the operations are applied.
  - A timeout while submitting a changeset does not show whether netcup applied it; the client does not retry it
    automatically.
- **Record IDs are bound to a revision** and may change after any change of the zone. Fetch the records again before
  using their IDs for an update or deletion.
- Record names are relative to the zone (`@` for the zone apex). Fully qualified names are converted automatically.
- The record content (`rdata`) is in zone file format; the priority of MX and SRV records is part of it,
  e.g. `10 mail.example.com.`.
- Records marked as `immutable` by netcup can't be updated or deleted.
- If a record to create has no TTL, `NcDnsClient.DEFAULT_TTL` (3600 s) is used.

### Instantiation of `NcDnsClient`

The client authenticates with an API key, which is sent as bearer token. The key can be created in the netcup
customer control panel.

```java
NcDnsClient ncDnsClient = new NcDnsClientBuilder()
    .withApiKey("your-api-key")
    .build();
```

#### Further options:
```java
NcDnsClient ncDnsClient = new NcDnsClientBuilder()
    .withApiKey("your-api-key")
    .withBaseUrl("https://api.netcup.com/v1")    // HTTPS required
    .withConnectTimeout(Duration.ofSeconds(5))   // default: 10 s
    .withResponseTimeout(Duration.ofSeconds(15)) // default: 30 s
    .withChangesetTimeout(Duration.ofSeconds(120)) // default: 120 s
    .build();
```

`build()` throws an `IllegalStateException` if no API key is configured.

The client is thread-safe and should be reused, it holds a pool of HTTP connections. It implements `AutoCloseable`,
call `close()` to release the connections.

### Traditional API

#### Zones
```java
List<ZoneEntity> zones = ncDnsClient.zoneList();
ZoneEntity zone = ncDnsClient.zoneGet("example.com")
    .orElseThrow(() -> new NetcupNotFoundException("Zone not found"));
```

#### Records
```java
// read
List<RecordEntity> all = ncDnsClient.recordList(zone);
List<RecordEntity> www = ncDnsClient.recordListBySubdomain(zone, "www");
List<RecordEntity> mx = ncDnsClient.recordListByType(zone, RecordType.MX);

// create
RecordEntity api = ncDnsClient.recordCreateSubdomain(zone, "api", 300, RecordType.A, "192.168.1.10");
RecordEntity mail = ncDnsClient.recordCreate(zone, "example.com", 3600, RecordType.MX, "10 mail.example.com.");

// update (partial, attributes which are null remain unchanged)
RecordEntity updated = ncDnsClient.recordUpdate(zone, RecordEntity.build(api.getId(), "192.168.1.11"));

// delete
ncDnsClient.recordDelete(zone, updated);
ncDnsClient.recordDeleteTypeIfExists(zone, "api", RecordType.A, RecordType.AAAA);

// batch: one atomic changeset, the records to delete are fetched freshly (IDs are revision-bound)
BatchEntry result = ncDnsClient.recordBatch(zone,
    List.of(RecordEntity.build("v4", RecordType.A, 300, "192.168.1.20")), // creates
    null,                                                                 // updates
    ncDnsClient.recordListByType(zone, RecordType.MX));                   // deletes
```

### Fluent API

```java
ZoneOperations zone = ncDnsClient.zone("example.com");

RecordEntity created = zone.getRecord("api").create(RecordType.A, "192.168.1.10", 300);
List<RecordEntity> records = zone.getRecord("api", RecordType.A).get();
RecordEntity updated = zone.getRecord("api", RecordType.A).update("192.168.1.11");
zone.getRecord("api").delete(RecordType.A);
List<RecordEntity> txtRecords = zone.list(RecordType.TXT);
```

### Exceptions

- `NetcupApiException`: any error while communicating with the API. `getStatusCode()` returns the HTTP status
  (or `NetcupApiException.NO_STATUS_CODE`), `getErrors()` the error details returned by netcup.
- `NetcupNotFoundException`: the requested resource doesn't exist. `zoneGet()` returns an
  `Optional<ZoneEntity>`; list methods return an empty list when no results are found.

## Logging

The client uses SLF4J; add a binding of your choice (e.g. Logback) to your project.
