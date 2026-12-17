---
title: JPA View
pageId: view-jpa
---
### Purpose

The JPA View is component responsible for creating read-projections of tasks and business data entries. It currently implements
Datapool View API and Taskpool API and persists the projection as entities and relations in a RDBMS using JPA. It is useful
if the JPA persistence is already used in the project setup.

### Features

* stores representation of business data entries
* stores representation of process definitions
* stores representation of process instances
* provides single query API supporting single and subscription queries


### Configuration options

To activate the JPA View implementation, include the following dependency on your classpath:

```xml
<dependency>
  <groupId>io.holunda.polyflow</groupId>
  <artifactId>polyflow-view-jpa</artifactId>
  <version>${polyflow.version}</version>
</dependency>
```

The implementation relies on Spring Data JPA and needs to activate those. 

```java
@Configuration
@EnablePolyflowJpaView
public class MyViewConfiguration {

}
```

In addition, configure a database connection to database using `application.properties` or `application.yaml`:

```yml
spring:
  jpa:
    show-sql: false
    open-in-view: true # disable JPA warning
  datasource:
    url: <jdbc-connection-string>
    username: <db-user>
    password: <db-password>
```

The JPA view uses a special facility for creating search indexes on unstructured payload. For this purpose
it converts the payload into a recursive map structure (in which every primitive type is a leaf and every
complex type is decomposed via the map) using Jackson ObjectMapper and then create search indexes for all 
property paths (`myObj1.myProperty2.myOtherEmbeddedProperty3`) and their values. You can provide some 
configuration of this indexing process by the following configuration options:

```yml
polyflow.view.jpa:
  stored-items: task, data-entry, process-instance, process-definition
  payload-attribute-level-limit: 2
  payload-attribute-column-length: 255
  include-correlated-data-entries-in-data-entry-queries: false
  process-outdated-events: false
  data-entry-filters:
    include: myProperty2.myOtherEmbeddedProperty3, myProperty2.myOtherEmbeddedProperty2
#    exclude: myProperty
  task-filters:
    exclude: processVariableWithVeryLongText

```

In the example above you see the configuration of the limit of keying depth and usage of include/exclude filters of the keys.
In addition, the `stored-items` property is holding a set of items to be persisted to the database. The possible values of 
stored items are: `task`, `data-entry`, `process-instance` and `process-definition`. By setting this property, you can disable
storage of items not required by your application and save space consumption of your database. The property defaults to `data-entry`.

With the `payload-attribute-column-length` property one can specify a maximum length for payload attribute values if they are strings. Values that exceed
this length are automatically trimmed to the maximum length to prevent exceptions while handling the event. This is especially necessary because
relational databases have limits on the length of composite primary keys. Since the combination of (id, path, value) for tasks or (id, type, path, value) for
data entries must be unique, the primary key is very large, which limits the amount of space available for the value.

The `include-correlated-data-entries-in-data-entry-queries` flag controls whether a data entry query (`DataEntriesForUserQuery` or `DataEntriesQuery`) considers
the payload of correlated data entries. The data entry attributes (such as `entry_type`, `state.state`, ...) of correlated data entries are not considered.
*Note:* Only one level of correlation depth is considered here and there is no option yet to change the depth.

With the property `process-outdated-events` you can configure the view such that all events are processed, even when the event timestamp is older than a different event 
that was already processed. This might be helpful when doing technical updates but should be used with care as old event will override more recent changes if the 
order is not guaranteed. Defaults to `false`.

The attributes `data-entry-filters` and `task-filters` hold `include` / `exclude` lists of property paths which will be taken in 
consideration during the search index creation.


!!! note
    Please make sure you understand that the **payload enrichment** performed during collection and **indexing for search** are two different
    operations. It is perfectly fine to have a large JSON payload attached to the task, but it makes no sense to make the entire payload searchable,
    at least when using JPA View.

### Entity Scan

The JPA View utilizes Spring Data repositories and Hibernate entities inside the persistence layer. As a result, it declares a `@EntityScan` 
and `@EnableJpaRepositories` annotations pointing at the corresponding locations. If you are using Spring Data JPA on your own, you will
need to add the `@EntityScan` and `@EnableJpaRepositores` annotation pointing at your packages. In addition, please check
[Persistence configuration](../configuration/persistence.md).


### Logging

The view implementation provides runtime details using standard logging facility. If you
want to increase the logging level, please setup it e.g. in your `application.yaml`:

```yml
logging.level:
  io.holunda.polyflow.view.jpa: DEBUG
```

### DB Tables

The JPA View uses several tables to store the results. These are:

* `plf_data_entry`: table for business data entries
* `plf_data_entry_authorizations`: table for authorization information of data entries
* `plf_data_entry_payload_attributes`: table for data entry attribute search index
* `plf_data_entry_protocol`: table for data entry protocol entry (users, groups)
* `plf_proc_def`: table for process definitions
* `plf_proc_def_authorizations`: table for authorization information of process definitions
* `plf_proc_instance`: table for process instances
* `plf_task`: table for user tasks
* `plf_task_authorizations`: table for authorization information of user tasks
* `plf_task_correlations`: table for user task correlation information
* `plf_task_payload_attributes`: table for user task attribute search index
* `plf_view_task_and_data_entry_payload`: view for convenient taskWithDataEntry queries execution
* `plf_view_data_entry_payload`: view for convenient data entry queries with correlations
* `token_entry`: table for Axon processor tokens
* `dead_letter_entry`: retained baseline table; the selected open-source Framework 5 setup does not configure a DLQ

Create these tables and views through the Polyflow Liquibase changelog. Add
`polyflow-liquibase` to the application and include
`polyflow-view-changelog.xml` from the application's central master
changelog. It includes the required event-processing tables but not optional
aggregate or saga persistence; see [Persistence configuration](../configuration/persistence.md).

### Process lifecycle persistence

Liquibase 4.7 evolves existing process tables without modifying the 4.6 baseline.
`PLF_PROC_DEF` receives `STATE` and serialized `PAYLOAD` columns; existing rows
are migrated to `ACTIVE`. `PLF_PROC_INSTANCE` receives serialized `PAYLOAD` and
`CORRELATIONS` columns. A `NULL` serialized value is read as an empty map, so
existing rows remain valid without storing artificial `{}` values.

Use the database-specific 4.7 Liquibase scripts through the normal master
changelog rather than executing them manually. This preserves Liquibase checksums
and applies identical migration semantics to H2, PostgreSQL, MariaDB, SQL Server,
and Oracle.


### Framework 5 handler and entity configuration

Data-entry creation and update handlers use the native `eventhandling.annotation.Timestamp` annotation.
The event-message timestamp continues to control the projection version and rejection of older events.
`@EnablePolyflowJpaView` scans projection entities and Axon's `TokenEntry`.

The former `DeadLetterEntry` scan is removed because it is absent from the selected open-source
Framework 5.4.3 artifacts. The documented replacement belongs to the separate Axoniq DLQ module;
see the [module catalog](https://docs.axoniq.io/axon-framework-reference/5.4/modules/).
No DLQ is configured by this setup. Existing Liquibase table definitions and stored rows remain intact;
a database table by itself does not provide queueing or replay behavior.
