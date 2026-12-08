### Purpose

`polyflow-bus-jackson3` provides Jackson 3 type mappings and polymorphic metadata
for Polyflow commands, queries, views, and payloads. It is the Jackson 3 counterpart
of [Bus Jackson](other-bus-jackson.md), using `tools.jackson` mapper types and the
`io.holunda.polyflow.bus.jackson3` package.

#### Dependencies

The artifact version is managed by the Polyflow datapool and taskpool BOMs:

```xml
<dependency>
  <groupId>io.holunda.polyflow</groupId>
  <artifactId>polyflow-bus-jackson3</artifactId>
</dependency>
```

Jackson and Spring dependencies have provided scope. Supply Jackson 3
`tools.jackson.core:jackson-databind`, `tools.jackson.module:jackson-module-kotlin`,
and Spring context in your application, aligning Jackson versions through
`tools.jackson:jackson-bom`. Polyflow builds this module against Jackson 3.3.0;
the repository property `jackson3.version` selects the version for source builds.
Jackson 3 continues to use `com.fasterxml.jackson.annotation` annotations.

#### Mapper configuration

Jackson 3 mappers are immutable. Configure the builder before calling `build()`:

```kotlin
import io.holunda.polyflow.bus.jackson3.configurePolyflowJacksonObjectMapper
import tools.jackson.module.kotlin.jacksonMapperBuilder

val mapper = jacksonMapperBuilder()
  .configurePolyflowJacksonObjectMapper()
  .build()
```

The extension registers the Camunda `VariableMap` and Polyflow `DataEntryState`
implementations. It also adds `@class` type information for `SourceReference`,
`AuthorizationChange`, `Criterion`, and `ProcessVariableFilter`. Kotlin support
comes from `jacksonMapperBuilder()`. Java callers can configure their builder with
`ObjectMapperConfigurationHelper.configurePolyflowJacksonObjectMapper(builder)`
and then call `build()`.

#### Spring fallback and customization

Spring Boot discovers a fallback Jackson 3 mapper when this artifact is present.
It includes Kotlin support, discovers additional Jackson 3 modules, and applies
Polyflow mappings. To customize it, provide a qualified Jackson 3 mapper:

```kotlin
import io.holunda.polyflow.bus.jackson3.configurePolyflowJacksonObjectMapper
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import tools.jackson.databind.ObjectMapper
import tools.jackson.module.kotlin.jacksonMapperBuilder

@Configuration
class PayloadMapperConfiguration {
  @Bean
  @Qualifier("payloadObjectMapper")
  fun customPayloadMapper(): ObjectMapper = jacksonMapperBuilder()
    .configurePolyflowJacksonObjectMapper()
    .build()
}
```

An unqualified Jackson 3 mapper or a Jackson 2 mapper does not suppress this
fallback. Both versions use the qualifier `payloadObjectMapper`, with distinct
mapper types and fallback bean names.

#### Adoption

Existing Polyflow integrations and Axon 4 configuration continue to expect
Jackson 2. Adding this module does not switch those integrations to Jackson 3.
Use the new mapper where your application or serializer accepts Jackson 3 types;
keep the Jackson 2 module for consumers that require its mapper type. Java time
support is built into Jackson 3 and needs no separate `JavaTimeModule`.

For upstream API differences, see the
[Jackson 3 migration guide](https://github.com/FasterXML/jackson/blob/main/jackson3/MIGRATING_TO_JACKSON_3.md).
