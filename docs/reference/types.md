# Types

Reference. How to write an address, and which Java value each data type has.

## Addresses

| Text | Meaning |
|---|---|
| `DB1.DBX0.3` | Bit 3 of octet 0 of data block 1 |
| `DB1.DBB2`, `DB1.DBW2`, `DB1.DBD4` | An octet, a word, a double word, without sign |
| `DB1.DBW2:INT` | The word as another type |
| `DB1.DBD4:REAL[10]` | Ten values, one after the other |
| `DB1.DBB10:STRING[20]` | A text of up to 20 characters |
| `DB1.DBB10:STRING[20][3]` | Three such texts |
| `M10.2`, `IB0`, `QW4`, `PIW256` | Marker bit, input octet, output word, periphery word |
| `T5`, `C5` | Timer 5, counter 5 |

The German letters `E`, `A` and `Z` also work, for inputs, outputs and counters. A type of another size than 1, 2 or 4 octets
goes with `B`. A bit of the periphery needs the letter `X`: `PX0.1` or `PIX0.1`.

## Data types

| Type | Octets | Java value |
|---|---|---|
| BOOL | 1 bit | `Boolean` |
| BYTE, WORD, DWORD, LWORD | 1, 2, 4, 8 | Integer without sign |
| SINT, INT, DINT, LINT | 1, 2, 4, 8 | Integer with sign |
| USINT, UINT, UDINT, ULINT | 1, 2, 4, 8 | Integer without sign |
| REAL, LREAL | 4, 8 | Floating point number |
| CHAR, WCHAR | 1, 2 | Text of one character |
| STRING[n] | n + 2 | Text of at most n characters |
| WSTRING[n] | 2n + 4 | Text of at most n characters |
| S5TIME | 2 | `Duration`, in steps of 10 ms to 10 s |
| TIME, LTIME | 4, 8 | `Duration`, with sign |
| DATE | 2 | `LocalDate` from 1990 |
| TIME_OF_DAY, LTIME_OF_DAY | 4, 8 | `LocalTime` |
| DATE_AND_TIME, LDT, DTL | 8, 8, 12 | `LocalDateTime` |
| TIMER | 2 | `Duration`, for the area T |
| COUNTER | 2 | Integer 0 to 999, for the area C |

`S7Value` gives the value with `asLong`, `asDouble`, `asBoolean`, `asText`, `asDuration` or `elements`. An array has several elements.

A text is in Latin-1 for `CHAR` and `STRING`, and in UTF-16 for `WCHAR` and `WSTRING`. A value that does not fit its type gives an
`IllegalArgumentException` before anything is sent.
