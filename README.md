# s7comm-java-common

[![Maven](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Fmaven.monindo.com%2Fcom%2Fmonindo%2Fprotocol%2Fs7comm-common%2Fmaven-metadata.xml&label=maven.monindo.com)](https://maven.monindo.com/com/monindo/protocol/s7comm-common/maven-metadata.xml)
[![Javadoc](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Fmaven.monindo.com%2Fcom%2Fmonindo%2Fprotocol%2Fs7comm-common%2Fmaven-metadata.xml&label=Javadoc&color=blue)](https://maven.monindo.com/com/monindo/protocol/s7comm-common/0.2.0/javadoc/index.html)
[![SBOM](https://img.shields.io/badge/SBOM-CycloneDX-blue)](https://maven.monindo.com/com/monindo/protocol/s7comm-common/0.2.0/s7comm-common-0.2.0-cyclonedx.json)
[![Licence](https://img.shields.io/github/license/monindo/s7comm-java-common)](LICENSE)
[![Java 21](https://img.shields.io/badge/Java-21%2B-orange)](https://openjdk.org/projects/jdk/21/)

The shared part of the Monindo S7 libraries for Java: addresses, values, exceptions and diagnostics, and the messages and the
transport that the client and the server use. It is part of the [Monindo protocol libraries](#monindo-protocol-libraries).

`com.monindo.protocol:s7comm-common` · Java 21 or later · AGPL-3.0-only · no runtime dependency outside the JDK

**Tested through the client and the server:** see the compatibility matrices of
[s7comm-java-client](https://github.com/monindo/s7comm-java-client/blob/main/docs/reference/compatibility.md) and
[s7comm-java-server](https://github.com/monindo/s7comm-java-server/blob/main/docs/reference/compatibility.md).

## Good at

- One set of addresses, data types and values for the client and the server: `S7Address`, `S7Type` and `S7Value`.
- Checked values: an address or a value that is not correct fails when you create it, before anything is sent.
- Typed exceptions: `S7Exception` has a subclass for each kind of failure.
- Diagnostics: `DiagnosticEvent`, `DiagnosticListener` and `Statistics`.
- Defensive decoding: each length is checked before use.
- No runtime dependency outside the JDK.

## Good to know

- Version 0.x: the API can change before 1.0.
- Not yet tried on a physical CPU.
- Applications do not add this library themselves. The client and the server bring it with them.
- It implements the classic S7 protocol, and S7comm-plus with and without TLS, on TCP port 102. Only the client and the
  server modules can use the messages and the transport.
- The public types are listed in [Types](docs/reference/types.md).

## Quick start

Add the client or the server, not this library:

- [s7comm-java-client](https://github.com/monindo/s7comm-java-client#quick-start) to read and write a SIMATIC S7 CPU.
- [s7comm-java-server](https://github.com/monindo/s7comm-java-server#quick-start) to show data to S7 clients, or to simulate a CPU.

## Documentation

| You want to | Read |
|---|---|
| Read and write a CPU | [s7comm-java-client](https://github.com/monindo/s7comm-java-client) |
| Show data to S7 clients, or simulate a CPU | [s7comm-java-server](https://github.com/monindo/s7comm-java-server) |
| Look up the shared types | [Types](docs/reference/types.md) |
| Read an anomaly report | [Anomaly reports](docs/reference/anomaly-reports.md) |
| See every public class and method | [Javadoc](https://maven.monindo.com/com/monindo/protocol/s7comm-common/0.2.0/javadoc/index.html) |
| See every page | [Documentation](docs/README.md) |
| See what changed in each version | [Changelog](CHANGELOG.md) |

## Tested with

This library is tested through the client and the server. Their compatibility matrices list the third-party
implementations: [s7comm-java-client](https://github.com/monindo/s7comm-java-client/blob/main/docs/reference/compatibility.md) and
[s7comm-java-server](https://github.com/monindo/s7comm-java-server/blob/main/docs/reference/compatibility.md).

## Build

You need JDK 21 or later and Maven 3.9 or later. Clone `s7comm-java-common`, `s7comm-java-client` and
`s7comm-java-server` into the same parent directory. Build them in that order. In each repository, run:

```bash
mvn -B install
```

## Security

Classic S7 has no encryption and no real authentication. S7comm-plus uses TLS by default. The shared layer checks
each length before use. Put your devices in a protected network zone, and do not expose port 102 to an office
network or to the Internet. The project does not claim IEC 62443 compliance or certification.

To report a vulnerability, read [SECURITY.md](SECURITY.md). To report a bug or ask for a feature, read
[CONTRIBUTING.md](CONTRIBUTING.md).

## SBOM and signatures

Each release in the Maven repository has an SBOM, in the CycloneDX format. It lists the library and its dependencies,
with their versions and licences. Read the
[SBOM of the latest release](https://maven.monindo.com/com/monindo/protocol/s7comm-common/0.2.0/s7comm-common-0.2.0-cyclonedx.json).

Monindo signs each file of a release with its release key. The signature of a file is the file with `.asc` added to
its name, in the same folder. The release key:

- User ID: `Monindo <dev@monindo.com>`
- Fingerprint: `9B89 50E0 AE27 1249 B236  D753 7F60 8781 D422 5E28`

To verify the jar of the latest release, download the jar and its signature, get the key from a key server, then
verify the signature:

```bash
URL=https://maven.monindo.com/com/monindo/protocol/s7comm-common/0.2.0
curl -fsSLO "$URL/s7comm-common-0.2.0.jar"
curl -fsSLO "$URL/s7comm-common-0.2.0.jar.asc"
gpg --keyserver hkps://keys.openpgp.org --recv-keys 9B8950E0AE271249B236D7537F608781D4225E28
gpg --verify s7comm-common-0.2.0.jar.asc s7comm-common-0.2.0.jar
```

gpg must print `Good signature from "Monindo <dev@monindo.com>"`. If it warns that the key is not certified, make
sure that the fingerprint that it prints is the fingerprint above.

## Monindo protocol libraries

Monindo publishes open-source Java libraries and command-line tools for building and industrial automation protocols.
They share one design: Java 21 or later, no third-party runtime dependency in the core libraries, network writes
refused by a server until the application allows them, and tests against independent third-party implementations.

| Protocol | Shared layer | Client | Server | Command line | Other |
|---|---|---|---|---|---|
| BACnet | [bacnet-java-common](https://github.com/monindo/bacnet-java-common) | [bacnet-java-client](https://github.com/monindo/bacnet-java-client) | [bacnet-java-server](https://github.com/monindo/bacnet-java-server) | [bacnet-cli](https://github.com/monindo/bacnet-cli) (`bacnet`) | |
| EtherNet/IP and CIP | [ethip-java-common](https://github.com/monindo/ethip-java-common) | [ethip-java-client](https://github.com/monindo/ethip-java-client) | [ethip-java-server](https://github.com/monindo/ethip-java-server) | [ethip-cli](https://github.com/monindo/ethip-cli) (`ethip`) | |
| Modbus | [modbus-java-common](https://github.com/monindo/modbus-java-common) | [modbus-java-client](https://github.com/monindo/modbus-java-client) | [modbus-java-server](https://github.com/monindo/modbus-java-server) | [modbus-cli](https://github.com/monindo/modbus-cli) (`modbus`) | [modbus-java-serial](https://github.com/monindo/modbus-java-serial) (serial ports) |
| S7comm | [s7comm-java-common](https://github.com/monindo/s7comm-java-common) | [s7comm-java-client](https://github.com/monindo/s7comm-java-client) | [s7comm-java-server](https://github.com/monindo/s7comm-java-server) | [s7comm-cli](https://github.com/monindo/s7comm-cli) (`s7`) | |

## Licence

AGPL-3.0-only. See [LICENSE](LICENSE) and [NOTICE](NOTICE).

SIMATIC, S7, STEP 7, LOGO! and TIA Portal are trademarks of Siemens AG. This project is not affiliated with or endorsed
by Siemens AG and claims no conformance.
