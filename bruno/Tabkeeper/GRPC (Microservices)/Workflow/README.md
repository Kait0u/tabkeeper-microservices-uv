# Tabkeeper authenticated gRPC workflow

Run the requests in numbered order in a Bruno version that supports gRPC scripting.
Each run creates fresh users and a fresh group, so no existing data is required.

Run all **26 requests**. Registration captures each generated email and user ID; the
separate Auth service logs Alice and Bob in and captures independent access/refresh
tokens. Protected RPCs send the selected user's bearer credentials as gRPC metadata.

Alice creates the group, resolves Bob by exact email, invites him, and pays the expense.
Bob reads and accepts his invitation, then reports his own repayment. The existing
expense/history/balance/FIFO-allocation assertions remain. Finally both sessions rotate
their refresh credentials, each user reads their own profile using the refreshed token,
and both sessions log out. Scripts accept camelCase or snake_case protobuf response fields.

Bruno currently supports these gRPC scripts only for interactive requests. Run each
request individually in sequence; Collection Runner and CLI execution are not yet
supported for gRPC scripting. The first request clears previous runtime variables.
Run this workflow independently of the REST workflow; both use the same runtime variable
names. After finishing, use the individual Auth Service login requests to resume manual calls.

See the [collection guide](../../README.md) for the identity/step table, machine credential
setup, shared variables, token-expiry handling, optional machine-auth RPC, and verification limits.
