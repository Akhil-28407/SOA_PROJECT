# Consumer-driven API contracts

Each file describes one interaction between two microservices: the request the **consumer** sends
and the response shape the **provider** promises.

| Contract | Provider | Consumers |
|---|---|---|
| `election-service/get-election-status.json` | ELECTION-SERVICE | VOTING-SERVICE, RESULT-SERVICE |
| `election-service/get-candidates.json` | ELECTION-SERVICE | VOTING-SERVICE, RESULT-SERVICE |
| `result-service/post-record-vote.json` | RESULT-SERVICE | VOTING-SERVICE |

Both sides are tested against the **same file**:
- **Provider tests** (`*ContractProviderIT`) call the real provider and assert the response satisfies
  `requiredFields` (JSON-pointer → JSON type) and `allowedValues`.
- **Consumer tests** (`*ContractConsumerIT`) run the consumer's real OpenFeign client against a WireMock stub
  that returns the contract's example `response.body`, and assert the outgoing request satisfies
  `requiredRequestFields`, `requiredRequestHeaders` and `forbiddenRequestFields`.

If a provider renames or removes a field, or a consumer starts sending something it must not (such as a
voter id to the Result Service), `mvn verify` fails on that side.
