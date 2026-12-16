---
title: Datapool Sender
pageId: engine-datapool-sender
---
### Purpose

Datapool sender is a component usually deployed as a part of the process application (but not necessary) that
collects Business Data Events fired by the application to create
a business data projection. In doing so, it collects and transmits it to Datapool Core.

### Features
 * Provides an API to submit arbitrary changes of business entities
 * Provides an API to track changes (aka. Audit Log)
 * Authorization on business entries
 * Transmission of business entries commands

### Usage and configuration


```xml
    <dependency>
      <groupId>io.holunda.polyflow</groupId>
      <artifactId>polyflow-datapool-sender</artifactId>
      <version>${camunda-taskpool.version}</version>
    </dependency>
```

Then activate the datapool sender by providing the annotation on any Spring Configuration:

```java

@Configuration
@EnableDataEntrySender
class MyDataEntryCollectorConfiguration {

}

```

### Command transmission

To control command dispatch to the command gateway, use the command-sender activation property
`polyflow.integration.sender.data-entry.enabled` (default is `true`) is available. If disabled, the command sender
will log any command instead of sending it to the command gateway.

### Command sender types

Out of the box, Polyflow supplies two command senders to match your deployment scenario. The property
`polyflow.integration.sender.data-entry.type`  is used to switch between different commands senders.


| Sender type          | Property value | Description                                                                                                 |
|----------------------|----------------|-------------------------------------------------------------------------------------------------------------|
| Simple               | simple         | Simple command sender, used to send every command directly to Command Bus.                                  |
| Transactional Direct | tx             | Transactional accumulating command sender, sending accumulated commands along with the running transaction. |
| Custom               | custom         | Setting to provide your own sender implementation                                                           |

!!! note
       If you want to implement a custom command sending, please provide your own implementation of the interface `DataEntryCommandSender`
       (register a Spring Component of the type) and set the property `polyflow.integration.sender.data-entry.type` to `custom`.

#### Serialization of payload

By default, the data-entry sender serialises the `DataEntry` payload into a JSON-map structure so that projections (Data Pool View) can receive it.
and storage of it, independent of the classes which might be not on the classpath of the projection (generic structure instead of a typed Java object structure).
This serialization can be disabled by the sender property `polyflow.integration.sender.data-entry.serialize-payload=false`. 

#### Handling command transmission

The commands sent by the `Datapool Sender` are received by Command Handlers. The latter may accept or reject commands, depending
on the state of the aggregate and other components. The `SimpleDataEntryCommandSender` is informed about the command outcome. By default, it will log the outcome
to console (success is logged in `DEBUG` log level, errors are using `ERROR` log level).

In some situations, you need to handle the command outcome. For example, you may want to add a command-dispatch-error metric to monitoring. To do so,
it is possible to provide own handlers for success and error command outcome.

For Data Entry Command Sender (as a part of `Datapool Sender`) please provide a Spring Bean implementing the `io.holunda.polyflow.datapool.sender.gateway.CommandSuccessHandler`
 and `io.holunda.polyflow.datapool.sender.gateway.CommandErrorHandler` accordingly.


```kotlin
  @Bean
  @Primary
  fun dataEntryCommandSuccessHandler() = object: CommandSuccessHandler {
    override fun apply(commandMessage: Any, commandResultMessage: CommandResultMessage) {
      // do something here
      logger.info { "Success" }
    }
  }

  @Bean
  @Primary
  fun dataEntryCommandErrorHandler() = object: CommandErrorHandler {
    override fun apply(commandMessage: Any, failure: Throwable) {
      logger.error(failure) { "Error" }
    }
  }
```


#### Framework 5 message and callback APIs

The sender preserves command payloads and metadata while constructing native messages with explicit,
annotation-resolved message types. Metadata values must be non-null strings. The gateway dispatches each
command after the previous command completes, and continues after a failed command result. An immediate
first-dispatch failure propagates to the caller. Disabled senders do not dispatch commands or invoke
outcome callbacks.

Success callbacks use the non-generic Framework 5 `CommandResultMessage`; access a typed payload with
`payloadAs(MyResult::class.java)`. Error callbacks receive `Throwable` directly. The standalone
`DataEntryCommandSuccessHandler` and `DataEntryCommandErrorHandler` interfaces use these same outcome
signatures. Custom subclasses of `AbstractDataEntryCommandSender` override
`send(command: CommandMessage)` without a method type parameter.

Transactional sending retains its existing `send-within-transaction` setting: `true` selects the before-commit
phase, and `false` selects after commit. Buffered commands are cleared on transaction completion, including
rollback, so a later transaction on the same thread starts with an empty buffer.
