# Tabkeeper authenticated gateway workflow

Run all requests in numbered order with the gateway available at localhost:8443 and
its user, group, and expense services running. Every run creates fresh users and a
fresh group, so no existing data is required.

Run all **26 requests**. Registration captures each generated email and user ID; login
stores Alice's and Bob's access/refresh tokens separately. Alice creates the group,
looks up Bob's minimal invitee identity, invites him, and pays the expense. Bob reads
and accepts his invitation, then reports his own repayment. Protected reads explicitly
use a group member's token.

The workflow retains expense/history/balance/FIFO-allocation assertions. It then rotates
both refresh credentials, checks each user's own profile with the replacement access
token, and logs out both sessions. Successful logout clears only that user's local
tokens; the server does not immediately revoke existing access JWTs.

Unlike the gRPC workflow, these HTTP scripts support Bruno Collection Runner and CLI.
Run this Workflow folder alone, not the entire REST folder/collection. The first request
clears previous runtime variables; later requests capture IDs, emails, and tokens.
After finishing, use the individual Auth login requests to resume manual calls.

See the [collection guide](../../README.md) for the identity/step table, required machine
credential setup, shared variables, token-expiry handling, and verification limits.
