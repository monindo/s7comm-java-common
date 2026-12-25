# Anomaly reports

Reference. The format of the lines that s7comm-java-client and s7comm-java-server write with `anomalyReports(true)`. To turn the
reports on and to send one, read the guide "Report a protocol anomaly" of the library that you use.

## The line

| Item | Value |
|---|---|
| Logger | `System.Logger` named `com.monindo.protocol.s7comm.anomaly` |
| Level | `WARNING` |
| Start | `S7comm anomaly report <id> (<event type>)` |
| Then | A link to the issue form of the library, and the request to paste the line |
| End | The report, as one JSON object on the same line |
| Characters | Printable ASCII only |

A report with `"security": true` has no link to a public issue. Its line asks to send it privately.

The detail of the diagnostic event also ends with `(report <id>)`.

## Report

| Key | Content |
|---|---|
| `schema` | `s7comm-anomaly/1` |
| `id` | 8 hexadecimal digits, random |
| `signature` | `<stage>/<event type>/<service>/<hash>`. Two reports with the same signature describe the same anomaly |
| `security` | `true` when an unexpected exception started in the library |
| `time` | ISO 8601 time, UTC |
| `library`, `java`, `role` | The library with its version, the Java runtime, and `client` or `server` |
| `event` | `type`, `stage`, `service` and `message`; with `security`, also `stack`: at most 16 frames of the library |
| `cpu` | The order number and the firmware, when the client read the identity before |
| `frame` | One message: see below |
| `occurrences` | How many times the anomaly occurred since the last line |

| Stage | Where the decoding stopped |
|---|---|
| `cotp` | The connection messages under the S7 protocol |
| `header` | The header of the S7 message |
| `service` | The parameters or the data of the service |
| `transaction` | Nowhere: the message decodes, but it answers no request |

## Frame

| Key | Content |
|---|---|
| `layer` | Where the message starts: `s7` or `cotp` |
| `hex` | The octets after the redaction |
| `redacted` | What zeros replaced: a list of `[offset, length]` |

Zeros replace the values of variables, passwords, the content of blocks, names, and each part that the library does not know. The
length stays. Data block numbers, addresses, codes and lengths stay.

## Limits

| Limit | Value |
|---|---|
| Lines for one signature | 1, then 1 an hour with the count |
| Lines in one minute | 10 |
| Signatures kept | 256 |

A refusal that a setting of the library can avoid gives no report: its event names the setting.
