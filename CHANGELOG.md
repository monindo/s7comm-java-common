# Changelog

The most important changes of each version, the most recent first.

## 0.2.0 - 2026-12-25

First version.

- Addresses in the notation of STEP 7, 30 data types, values, return codes and typed exceptions.
- `Delivery` tells if a request that failed can have reached the CPU, `FailureClass` what the failure is about, and
  `InstallerHint` the likely causes.
- Exact numbers: `S7Value.asDecimal` and `S7Value.of(address, number)`. `S7ValueException` names the reason of a refusal.
- `S7AddressException` names the wrong part of an address. `S7Address.builder` makes an address from separate fields.
- `S7SymbolException`, `S7CertificateException` and `S7PasswordException` name the reason of a failure of S7comm-plus.
- `DeviceProfile`: the usual slot and the data types of a device family.
- CPU identity, operating state, protection, status lists and block information.
- Diagnostic events and counters. Reports of protocol anomalies, without values and names.
- Messages of S7comm-plus and TLS inside the ISO transport, for the client and the server.
- Messages and transport for s7comm-java-client and s7comm-java-server.
