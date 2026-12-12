# API versioning

Tabkeeper versions both of its interfaces: the REST API of the gateway and the protobuf
contracts between services. Both are at **v1**.

## Where the version appears

| Interface | Where the version is | Example |
|---|---|---|
| REST (gateway) | First path segment | `/api/v1/groups/{id}/balance` |
| gRPC package | Last part of the protobuf package | `tabkeeper.group.v1.GroupService` |
| Proto directory | Directory below the domain | `contracts/group-contracts/src/main/proto/tabkeeper/group/v1/` |
| Generated Java | Last part of the Java package | `pl.kaitoudev.tabkeeper.proto.group.v1` |

The REST objects (`dto`) are separate from the protobuf messages. A contract change therefore
does not change the REST interface until the gateway mapper is changed on purpose.

## Compatibility policy

Changes that **do not** need a new version:

- adding a new operation (REST path or RPC);
- adding a new optional field to a request or response, with a **new** field number;
- adding a new enum value, as long as clients treat unknown values safely.

Changes that **do** need a new version (`v2`):

- removing or renaming a field, operation or path;
- changing a field's type or meaning;
- reusing or renumbering a protobuf field number;
- making an optional input mandatory.

A removed field's number and name must be marked `reserved` and never reused.

## How a new version is introduced

1. Add a `v2` package and directory next to `v1`. Do not edit `v1`.
2. Serve both versions at once: a service registers both gRPC services; the gateway adds a
   second controller path `/api/v2/...`.
3. Migrate clients, then retire `v1` when nothing calls it.

Both gRPC services can run in the same process, so no new deployment is needed for a new
protobuf version.

## Current state

Only `v1` exists, so no migration has been needed yet. This document records the rules;
no tooling (for example a compatibility check in the build) enforces them.
