# Changelog

The most important changes of each version, the most recent first.

## 0.2.2 - 2026-12-30

- An I/O thread that ends on an error now gives a `HANDLER_ERROR` event, "the I/O thread ended". Before, its channels closed without an event.

## 0.2.1 - 2026-12-27

- Fix: a sparse array of S7comm-plus decodes with every type of element. Before, only texts and octets did.
- Fix: the request for the next part of a user-data answer always has the long form of the parameters, also after the sequence number 0.
- Fix: the count of blocks leaves out a block type without a `BlockType`. Before, the whole answer was refused.
- The TLS tunnel refuses data before the end of the handshake. Before, such a call never came back.
- Fix: `S7Address.parse` reads a bit of the periphery, `PX0.1`. The text of every address now reads back.
- `DataItem.success` gives the values of `CHAR`, `INT` and `REAL` elements the transport sizes 9, 5 and 7. New constants
  `DataItem.INTEGER`, `DINTEGER` and `REAL`.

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
