## Purpose

The Polyflow View API Client is for consumers of the task-pool and data-pool query APIs. It provides simple components for
querying configured views and defines an easy-to-use API for **callers**.

## Usage

Please put the following component to you class path:

```xml
<dependency>
  <groupId>io.holunda.polyflow</groupId>
  <artifactId>polyflow-view-api-client</artifactId>
</dependency>
```

The components available are:

* `io.holunda.polyflow.view.DataEntryQueryClient`
* `io.holunda.polyflow.view.ProcessDefinitionQueryClient`
* `io.holunda.polyflow.view.ProcessInstanceQueryClient`
* `io.holunda.polyflow.view.ProcessVariableQueryClient`
* `io.holunda.polyflow.view.TaskQueryClient`

To initialize the client, you need to pass the `queryGateway` to it:

```kotlin
@Bean
fun myTaskClient(queryGateway: QueryGateway) = TaskQueryClient(queryGateway)

```

If you are using Kotlin, you might like the extension functions of the `QueryGateway` provided by `io.holunda.polyflow.view.QueryGatewayExt` object.  

## Revision-aware data-entry queries

The client uses Framework 5's native query gateway. The separate
`axon-gateway-extension` dependency and its `RevisionAwareQueryGateway` are no
longer required.

```kotlin
import io.holunda.polyflow.view.DataEntryQueryClient
import io.holunda.polyflow.view.query.RevisionQueryParameters
import io.holunda.polyflow.view.query.data.DataEntriesQuery
import java.time.Duration

val client = DataEntryQueryClient(queryGateway, Duration.ofSeconds(30))
val result = client.query(
  DataEntriesQuery(),
  RevisionQueryParameters(minimalRevision = 42, timeout = 5)
)
```

Without revision parameters the client issues an ordinary query. With a minimum
revision it observes the initial response and subsequent subscription updates
until a response has reached that revision. The timeout is in **seconds**;
omitting it uses the constructor's default of 30 seconds. A timeout completes
the future exceptionally. Cancelling the future cancels the subscription.

Producers and projections use `io.holunda.polyflow.view.query.RevisionValue`.
The metadata keys remain `projectionRevision` and `queryTimeout`, with numeric
values encoded as decimal strings to match Framework 5 metadata. Custom query
handlers can retain metadata using `QueryResponseMessages` in the same package.

Task queries for an ID retain `CompletableFuture<Optional<Task>>` and
`CompletableFuture<Optional<TaskWithDataEntries>>`: absent results produce an
empty optional; query failures remain exceptional.
