# PartyOverview

_Keeps a light view of the municipality's customers and their engagements._

The service stores references and envelope data about customers, persons and organizations, and their engagements in the
municipality: errands, assets, contracts and notes. For details about an object, a caller asks the source system. Data
comes in over RabbitMQ and is read over REST. The source systems are the master of the errands, assets, contracts and
customer data, and the service never calls a source system to fetch them. The service owns only the notes, the contact
persons added over REST, the labels and the classification of party roles.

The service calls Citizen and LegalEntity. They give it the partyId for a personal or organization number, a person's
protection status and a company's profile. When a REST call creates a customer, they also give the party type, name
and address.

## Architecture

The design is in [docs/arkitektur/](docs/arkitektur/README.md), written in Swedish. `README.md` there is the index, and
the tasks with their acceptance criteria are in [14-uppgifter.md](docs/arkitektur/14-uppgifter.md).

## Message contract

party-overview owns the format that every source publishes in. The AsyncAPI 3.0 document
[src/main/resources/api/party-overview-messages.yaml](src/main/resources/api/party-overview-messages.yaml) defines it,
with `ObjectMessage` as the message, and the service serves it at `/api-docs/asyncapi.yaml`. The service generates its
message classes from the file into `generated.se.sundsvall.partyoverview`, with the same plugin and options as the
sources.

The contract is changed in the file, and `info.version` is bumped as described under "Versioning the contract".
`MessageContractTest` fails when an object type or an operation has no channel. A rule that a source has to follow goes
in the description of an object or an enum, not next to a `$ref`. JSON Schema draft-07, which AsyncAPI 3.0 builds on,
ignores the keywords next to a `$ref`, and jsonschema2pojo leaves them out of the generated classes too.
`MessageContractTest` also fails when a `$ref` points to nothing, since jsonschema2pojo would then generate the
property as `Object`, without its type and rules. The same test fails when an example breaks its schema. Quote an
example that YAML could read as something other than a string. SnakeYAML reads YAML 1.1, where an unquoted
`2026-01-01` is a timestamp, `85230` a number and `NO` false.

party-overview checks more than the generated classes do. The municipality code must exist, `objectId` and
`activities[].type` must hold more than whitespace, no list may hold `null`, and a role is at most 64 characters.
`MessageValidationConfiguration` adds these rules, and `@ValidObjectMessage` checks the blank `objectId` and the rules
that depend on another field, which are listed under "Publishing in the contract". The ids of a `CUSTOMER` party are
the exception: a message without them is ignored, not rejected.

### Publishing in the contract

A source copies the file into its own repository and generates its models from it with the ZenWave SDK Maven
plugin and these options. `zenwave-sdk.version` is a property in the source's own `pom.xml`:

```xml
<plugin>
	<groupId>io.zenwave360.sdk</groupId>
	<artifactId>zenwave-sdk-maven-plugin</artifactId>
	<version>${zenwave-sdk.version}</version>
	<dependencies>
		<dependency>
			<groupId>io.zenwave360.sdk.plugins</groupId>
			<artifactId>asyncapi-jsonschema2pojo</artifactId>
			<version>${zenwave-sdk.version}</version>
		</dependency>
	</dependencies>
	<executions>
		<execution>
			<id>party-overview-messages</id>
			<goals>
				<goal>generate</goal>
			</goals>
			<phase>generate-sources</phase>
			<configuration>
				<generatorName>jsonschema2pojo</generatorName>
				<inputSpec>${project.basedir}/src/main/resources/integrations/party-overview-messages.yaml</inputSpec>
				<configOptions>
					<modelPackage>generated.se.sundsvall.partyoverview</modelPackage>
					<jsonschema2pojo.includeAdditionalProperties>false</jsonschema2pojo.includeAdditionalProperties>
					<jsonschema2pojo.includeToString>false</jsonschema2pojo.includeToString>
					<jsonschema2pojo.initializeCollections>false</jsonschema2pojo.initializeCollections>
					<jsonschema2pojo.includeJsr303Annotations>true</jsonschema2pojo.includeJsr303Annotations>
					<jsonschema2pojo.useJakartaValidation>true</jsonschema2pojo.useJakartaValidation>
					<jsonschema2pojo.formatTypeMapping>int64=java.lang.Long</jsonschema2pojo.formatTypeMapping>
					<jsonschema2pojo.dateTimeType>java.time.OffsetDateTime</jsonschema2pojo.dateTimeType>
					<jsonschema2pojo.dateType>java.time.LocalDate</jsonschema2pojo.dateType>
				</configOptions>
			</configuration>
		</execution>
	</executions>
</plugin>
```

The date options give `OffsetDateTime` and `LocalDate`, and `formatTypeMapping` makes `version` a `Long`.
The plugin and the generator must have the same version, since the generator runs on the SDK classes that the plugin
brings. party-overview uses the version in its own `pom.xml`, which Dependabot keeps current, and a source keeps its
own version current.

party-overview generates its classes with the same options, and `MessageModelTest` checks that a message with every
field set passes through them unchanged and that the classes behave as the options below require.

`initializeCollections` must be `false`. By default jsonschema2pojo starts every list as an empty list, and the models
then write `"parties": []` when the source forgets to set the parties. In an `UPDATE` that means the object has no
parties left. party-overview removes every engagement in the object and deletes the customers that have nothing else
left, and nobody notices. With the option off, a list that is not set is left out of the message. An `UPDATE` without
`parties` breaks the contract and is dead-lettered, so the alert goes off instead.

`includeToString` must be `false` too. The generated `toString()` writes every field, so a message in a log line
would show the `legalId`, the names and the addresses.

The generated models carry the rule of each field, so a source can validate a message before it publishes it. They do
not check that the municipality code exists, that `objectId` and `activities[].type` hold more than whitespace, that
no list holds `null`, or that a role is at most 64 characters. They only cover the body, and the source also has to:

- publish with `Dept44RabbitPublisher` from dept44-starter-rabbitmq, dept44 8.2.0 or later. The starter sets
  `content-type` to `application/json` and adds `x-request-id`.
- give each message a new UUID with `withMessageId`, and the same UUID in `cloudEvents:id`
- set the other CloudEvents headers with `withHeader`: `cloudEvents:specversion` to `1.0`, `cloudEvents:source` to its
  source name in the table below and `cloudEvents:type` to the routing key. `cloudEvents:time` is `sourceModified` and
  `cloudEvents:subject` is `objectId`, each when the message has it. Give `cloudEvents:time` as a string formatted with
  `DateTimeFormatter.ISO_OFFSET_DATE_TIME`. An `OffsetDateTime` is written with `toString()`, which leaves out seconds
  that are zero.
- publish on the shared exchange `api-fabriken.crm-object`, with the routing key `<objectType>.<operation>` in lower
  case, e.g. `errand.update` or `contact_setting.delete`
- run the relay asynchronously after each commit, so that no request waits for the broker, and every minute on a
  schedule. Both runs take the same ShedLock lock, and a run after a commit is skipped while the lock is held.
- stop a relay run at the first `AmqpException` from a publish, and start again from the oldest row at the next run.
  That is any `RabbitPublishException`, whatever its reason, and any other `AmqpException`, such as when the broker
  cannot be reached. After a run that stopped, skip the runs after commits for one schedule interval, so that only the
  scheduled run tries again.
- publish the changes of an object in the order they were made. A message with an older version than the stored one
  changes nothing, and its activities are lost.
- keep every text field within its `maxLength` and send at most 10 addresses per party. One value that is too long
  dead-letters the whole message.
- agree with party-overview on how its role codes are classified, also the empty role that a party without roles
  has. A role that party-overview has not classified raises an alarm there. Until it is classified, a party with only
  such roles does not become a customer, and an existing engagement stays as it was.
- follow every rule in the descriptions, in particular these, where one field decides whether another is required:
  - `sourceModified` and `parties` for `UPDATE`
  - `objectId` for every object type except `CUSTOMER`
  - exactly one party for `CUSTOMER`, also for `DELETE`, with a `partyId` or a `legalId` that is not blank.
    party-overview ignores a `CUSTOMER` message whose party has neither.
  - exactly one party, with `partyId`, for a `CONTACT_SETTING` `UPDATE`
  - `partyType` when a party has a `partyId` or a `legalId` that is not blank, except in `CONTACT_SETTING`

|          Source           | `cloudEvents:source` |
|---------------------------|----------------------|
| SupportManagement         | `SUPPORT_MANAGEMENT` |
| party-assets              | `PARTY_ASSETS`       |
| contract                  | `CONTRACT`           |
| Casedata                  | `CASE_DATA`          |
| ContactSettings           | `CONTACT_SETTINGS`   |
| byggr-integrator (ByggR)  | `BYGGR`              |
| invoice-cache (Raindance) | `INVOICE_CACHE`      |

The exchange is a topic exchange that every source publishes on, and no service owns it. Producers and consumers are
many-to-many: a new source is added as a producer, and a new consumer binds its own queue. The exchange, its producers
and party-overview's queue are declared in the rabbitmq-topology repository, in `contracts/crm-object.yaml`, and each
service's AMQP user comes from `services.yaml` there. A source's AMQP user can write to the exchange but not configure
it, so the source's code declares nothing. The contract has `kind: events`, so a message that matches no binding goes to
the alternate exchange `api-fabriken.unroutable`, where it is kept for at most seven days. The publisher sees a
successful publish. The broker does not check `cloudEvents:source`, so a source must never send another source's name.
party-overview skips a message whose `cloudEvents:source` is not one of its sources, and logs the source on WARN the
first time. A source that publishes before its row is deployed, or with a misspelled name, loses those messages. A
message without `cloudEvents:source`, or with a blank one, is dead-lettered.

A message that breaks the contract is dead-lettered. `legalId` is the exception. The source removes hyphens, and a
leading `16` on an organization number with 12 digits. A number that still breaks the format in the description is not
sent, and the party is sent without ids. A `CUSTOMER` message with such a party is ignored. When a `legalId` does
break the format, party-overview skips that party and applies the rest of the message. A blank `legalId` counts as no
`legalId`, so the party is a party without ids.

### Versioning the contract

The contract has a version of its own, `info.version` in the file. It is not the service's version, so a change of
the REST API does not look like a change of the contract. A source sees which version party-overview runs in an
environment in `info.version` from `/api-docs/asyncapi.yaml` there.

The sources adapt to the contract, so what decides the bump is whether a source that has not been updated keeps
working:

- Minor: a new optional field, a new enum value, a rule that gets looser, or a removed field. party-overview ignores
  properties it does not know, so a source that still sends a removed field keeps working. party-overview ships the
  change first, and a source starts using it when party-overview runs that version in the environment. Until then a new
  enum value, or a value that only the looser rule allows, is dead-lettered, and a new field is ignored.
- Major: a new required field, a rule that gets stricter or a removed enum value. party-overview dead-letters the
  messages of a source that has not been updated, so every source ships the change before party-overview does.

A field is not renamed in one step, since whichever side ships first breaks the other. The new field is added as a
minor change, every source starts sending it, and then the old field is removed. If the field is required, making the
new one required is a major change that every source already meets.

## Getting started

### Prerequisites

- Java 25
- Maven
- MariaDB
- RabbitMQ
- A container runtime for the tests, which start MariaDB, RabbitMQ and OpenSearch with Testcontainers

### Run

```bash
mvn spring-boot:run
```

`mvn verify` needs a `.git` directory with at least one commit, for the git-commit-id plugin. In a fresh clone without
commits, add `-Dmaven.gitcommitid.skip=true`.

## Configuration

|                                 Property                                 |                                                                Description                                                                |
|--------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------|
| `dept44.rabbitmq.enabled`                                                | On in `application.yml`. `false` gives neither listeners nor a connection to the broker                                                   |
| `integration.queue`                                                      | The sources' queue, `api-fabriken.party-overview.crm-object`                                                                              |
| `integration.sources`                                                    | The names of the sources, as in `cloudEvents:source`. See below                                                                           |
| `integration.dead-letter-suffix`                                         | `.dlq`. A queue's dead letter queue is the queue's name and the suffix                                                                    |
| `spring.rabbitmq.listener.type`                                          | `direct`, so that a missing queue or AMQP user is retried without a restart                                                               |
| `spring.rabbitmq.listener.direct.de-batching-enabled`                    | `false`, since a message is one object. A publisher's `springBatchFormat` header is ignored                                               |
| `spring.rabbitmq.*`                                                      | The broker and the service's AMQP user                                                                                                    |
| `spring.datasource.*`                                                    | The database                                                                                                                              |
| `spring.flyway.enabled`                                                  | Off in `application.yml`. `true` runs the migrations at startup                                                                           |
| `spring.jpa.properties.hibernate.jdbc.time_zone`                         | `UTC`, since local time in Europe/Stockholm repeats an hour when summer time ends                                                         |
| `spring.jpa.properties.hibernate.timezone.default_storage`               | `NORMALIZE`, as the entities, so that native statements store timestamps the same way                                                     |
| `spring.jpa.properties.hibernate.jdbc.batch_size`                        | `50`, so that a company profile with thousands of workplaces is written in batches                                                        |
| `spring.jpa.properties.hibernate.order_inserts`                          | `true`, so that the inserts are grouped per table and the batches are not broken up                                                       |
| `dept44.logback.pii-masking.enabled`                                     | On, with every category, as in [section 2][principer]                                                                                     |
| `spring.task.scheduling.pool.size`                                       | At least one thread per scheduled job                                                                                                     |
| `spring.datasource.hikari.maximum-pool-size`                             | Enough connections for every listener, the scheduled jobs and REST at the same time                                                       |
| `integration.citizen.url`                                                | Citizen v3 in the API gateway, written as described below                                                                                 |
| `integration.legalentity.url`                                            | LegalEntity v2 in the API gateway, written as described below                                                                             |
| `integration.{citizen,legalentity}.connect-timeout`                      | `PT5S`                                                                                                                                    |
| `integration.{citizen,legalentity}.read-timeout`                         | `PT30S`                                                                                                                                   |
| `spring.security.oauth2.client.registration.{citizen,legalentity}.*`     | The OAuth2 clients: `client-id` and `client-secret`                                                                                       |
| `spring.security.oauth2.client.provider.{citizen,legalentity}.token-uri` | The API gateway's token endpoint                                                                                                          |
| `logbook.excluded.paths`                                                 | Leaves every call to Citizen and LegalEntity out of the payload log. See below                                                            |
| `spring.data.web.pageable.max-page-size`                                 | `100`. A larger page size in a request is cut to 100                                                                                      |
| `spring.data.web.pageable.serialization-mode`                            | `via-dto`. A page is written as `content` and `page`                                                                                      |
| `technical-log.retention`                                                | `P5Y`. The nightly purge deletes older rows in the technical log. A positive `Period`                                                     |
| `technical-log.delete-batch-size`                                        | `1000`. Rows per transaction when the technical log is deleted                                                                            |
| `scheduler.technical-log-retention.*`                                    | The purge's `cron` (`0 0 3 * * *`), `shedlock-lock-at-most-for` and `maximum-execution-time` (`PT1H`)                                     |
| `integration.registry-changes.queue`                                     | Empty. Without the change queue the nightly check fetches each company's profile again once per `protection.profile-refresh-interval`     |
| `protection.batch-size`                                                  | `100`. Customers or persons per transaction in the nightly check                                                                          |
| `protection.legal-entity-not-found-backoff`                              | `P7D`. Nights the nightly check leaves a company out after LegalEntity answered 404, from the 404's night. A `Period`, not negative       |
| `protection.profile-refresh-interval`                                    | `P30D`. A whole number of days, at least one                                                                                              |
| `protection.unhealthy-after`                                             | `PT30H`. How long a person may go unchecked before `protectionRefresh` in `/actuator/health` is `DOWN`                                    |
| `scheduler.protection-refresh.*`                                         | The nightly check's `cron` (`0 0 1 * * *`, in the JVM's time zone), `shedlock-lock-at-most-for` and `maximum-execution-time` (`PT3H`)     |
| `spring.jpa.properties.hibernate.search.enabled`                         | `false`. `true` turns the customer search on, with `backend.uris`. See [OpenSearch](#opensearch)                                          |
| `spring.jpa.properties.hibernate.search.backend.uris`                    | The environment's OpenSearch, e.g. `http://<opensearch-service>:9200`                                                                     |
| `spring.jpa.properties.hibernate.search.backend.version`                 | `opensearch:3.6`, with `version_check.enabled: false`, so that the service starts without asking OpenSearch                               |
| `spring.jpa.properties.hibernate.search.backend.connection_timeout`      | `2000` milliseconds                                                                                                                       |
| `spring.jpa.properties.hibernate.search.backend.read_timeout`            | `10000` milliseconds                                                                                                                      |
| `spring.jpa.properties.hibernate.search.indexing.listeners.enabled`      | `false`. Only the relay and the reindexing write to the index                                                                             |
| `spring.jpa.properties.hibernate.search.schema_management.strategy`      | `none`. The service updates an existing index after the start, and a reindexing creates it                                                |
| `search.timeout`                                                         | `PT5S`. A search that OpenSearch has not answered in this time gives 504. Must be shorter than `backend.read_timeout`                     |
| `search.relay.batch-size`                                                | `500`. Rows of the search index queue per batch                                                                                           |
| `search.relay.maximum-run-time`                                          | `PT4M`. A run of the relay ends after this long. Must be shorter than `scheduler.search-index-relay.shedlock-lock-at-most-for`            |
| `search.relay.pause-after-outage`                                        | `PT10S`. After a run that stopped because OpenSearch or the database could not be used, only the scheduled run tries again this long      |
| `search.relay.unhealthy-after`                                           | `PT1H`, at least `PT1M`. How long a customer may wait in the search index queue before `openSearch` in `/actuator/health` is `RESTRICTED` |
| `search.reindex.lock-at-most-for`                                        | `PT5M`, at least `PT30S`. How long the reindexing's lock outlives a pod that dies                                                         |
| `logging.level.se.sundsvall.dept44.scheduling.Dept44SchedulerAspect`     | `WARN`. Leaves out dept44's start and done rows of every scheduled job, which the relay would log every ten seconds                       |
| `scheduler.search-index-relay.*`                                         | The relay's `cron` (`*/10 * * * * *`), `shedlock-lock-at-most-for` and `maximum-execution-time` (`PT5M`)                                  |

`integration.sources` is the list of sources that party-overview applies. A source name has only upper case letters A to
Z, digits and underscores, starts with a letter and has at most 64 characters. The service does not start if
`integration.queue` is missing, if the list is empty, if a source breaks the name rule, or if a source is named
`LEGAL_ENTITY` or `REST`, since those names are used for contact rows. A source listed twice counts once. The list is in
`application.yml`. A list set in the deployment configuration or in environment variables replaces the whole list, so it
must have every source. A message from a source that is not in the list is skipped.

The other settings, and the reason for each value, are in [section 12][drift].

## Citizen and LegalEntity

The clients are generated from `src/main/resources/integrations/citizen.yaml` (Citizen v3) and `legalentity.yaml`
(LegalEntity v2). Every call to Citizen is made with `ShowClassified=true`, also `guid/batch`, so that persons with
protected personal data are in the answer. The URLs hold partyIds and organization numbers, and the bodies personal
data, so `logbook.excluded.paths` leaves every call to Citizen and LegalEntity out of the payload log. The pattern is
built from `integration.citizen.url` and `integration.legalentity.url`, and Logbook matches it against the called URL
as Logbook writes it. Write each URL with `http` or `https` and the host, without the default port, a query or a
trailing slash, such as `https://api.example.se/citizen/3.0`. The service does not start with a URL written another way.

### Citizen answers 401

`ShowClassified=true` only works for an application in the API gateway that has a permission in Metakatalogen. Without
it Citizen answers 401 to every call. The service then throws a `ClientProblem` whose detail says so, and the messages
that needed Citizen are dead-lettered, which sets off the dead letter alarm. A note on a party that is not yet a
customer gets 502, and the service logs an ERROR that Citizen refused a call that decides a party type. The nightly
check leaves every person unchecked, as described in [The nightly check's alarm](#the-nightly-checks-alarm).

1. Register party-overview's application in the API gateway as allowed to call Citizen with `ShowClassified=true`, in
   Metakatalogen's table.
2. Check that a call to Citizen with the service's client and `ShowClassified=true` answers 200.
3. Delete each `CUSTOMER UPDATE` whose `sourceModified` is 30 days old or older, as under [Dead letters](#dead-letters),
   and move the other messages back from the dead letter queue to the queue.

### Verified in the test environment

These are checked against Citizen and LegalEntity in the test environment, with the service's client and test persons.

|                                                                                Check                                                                                 |     Result      |
|----------------------------------------------------------------------------------------------------------------------------------------------------------------------|-----------------|
| Without the permission in Metakatalogen, Citizen answers 401 and not a filtered answer                                                                               | Not checked yet |
| `guid/batch` gives `personId` for persons with protected personal data                                                                                               | Not checked yet |
| `guid/batch` gives back each `personNumber` with 12 digits, as it was sent, which the mapping to partyIds requires                                                   | Not checked yet |
| Citizen answers 5xx on the whole `guid/batch` call, not per element, when the failure is temporary                                                                   | Not checked yet |
| The version of LegalEntity that has `…/{organizationNumber}/guid`                                                                                                    | Not checked yet |
| The format in which LegalEntity gives a sole trader's organization number, and what `…/guid` takes                                                                   | Not checked yet |
| The values of Citizen's `addressType`, with `POPULATION_REGISTRATION_ADDRESS` for the registration and `SEPARATE_ADDRESS` for a separate address                     | Not checked yet |
| `identity.code`, `identity.type` and `relations[]` of the engagements call, for a company with a board and an auditor, and its answer for a company without officers | Not checked yet |
| `classified` for a person with a secrecy marking, and `protectedNR` for one with protected registration                                                              | Not checked yet |

If `identity.code` is not the officer's personal identity number or organization number, decision 70 is taken up
again before the officers are used.

## Database

The Flyway migrations in `src/main/resources/db/migration` create the tables in [section 4.3][datamodell]. Every
migration can run again, since each statement has `if not exists` or `if exists`, and `SchemaParityTest` runs them a
second time to show that the schema stays the same.

The entities give the schema too. A test with the `junit` profile writes it to `target/database/generated-schema.sql`,
and `SchemaVerificationTest` fails until that file is copied to `src/test/resources/db/schema/schema.sql`.
`SchemaParityTest` compares a database that Flyway migrates with one created from `schema.sql`: tables, columns,
indexes and foreign keys. `CascadeTest` deletes a customer in both and shows that the foreign keys delete its rows and
nothing else.

Integration tests check their results through the service's GET endpoints, and the searches, which take the query in
the body. They never check with SQL, but test data may be inserted and removed with SQL scripts. What only shows in the
database is tested in JUnit tests, as above.

## Reading customers

- `GET /{municipalityId}/customers/{partyId}` returns the customer with its own contact details and contact persons,
  and for a company its profile. Nothing from the engagements is shown on the customer.
- `POST /{municipalityId}/customers/lookup` takes `legalId` and `partyType` in the body and returns the same customer.
  The number is mapped to a partyId with Citizen or LegalEntity, and it is never stored or logged. A sole trader is
  looked up with `ENTERPRISE` and the owner's personal identity number.
- `GET /{municipalityId}/customers/{partyId}/engagements` returns the engagements, each with its own contact details
  and contact persons. One engagement and its history are read under `/engagements/{engagementId}`.
- `GET /{municipalityId}/customers/{partyId}/workplaces` returns a company's workplaces, with the main workplace first.
- `POST /{municipalityId}/customers/search` searches the municipality's customers. See
  [Searching customers](#searching-customers).

`namespace` is an optional query parameter that may be repeated. With it, only the details in those namespaces and the
global ones are returned. Lists are pages of at most 100 items, with the items in `content` and `size`, `number`,
`totalElements` and `totalPages` in `page`. The rules are in [section 6][rest-api].

## Deleting customers

- `DELETE /{municipalityId}/customers/{partyId}` deletes the customer with everything it owns. It also deletes the
  person's contact rows at other customers in the municipality, from every source, also when the person is only a
  contact person. The answer is 404 only when the person is neither a customer nor a contact person in the
  municipality. The customer's rows for `CUSTOMER` in `source_object` become tombstones, so that an older
  `CUSTOMER UPDATE` does not create the customer again ([section 3.6][kundradering]).
- The sole traders that the person owns are customers of their own and are not deleted with the person. When a request
  under the GDPR covers them, look each one up with `POST /{municipalityId}/customers/lookup`, the owner's personal
  identity number and `ENTERPRISE`, and delete it with its own partyId.
- The technical log is kept, and is deleted separately, as described below.

### Deleting a customer directly in the database

Delete over REST when the service runs, since that also writes the technical log and marks the customers that lost
contact rows for the search index. Without the service, delete by the municipality and the person's partyId, in lower
case, in one transaction. The foreign keys delete what the customer owns, and the other statements delete the rows that
have no foreign key to the customer:

```sql
start transaction;
delete from customer where municipality_id = :municipalityId and party_id = :partyId;
delete from technical_log where municipality_id = :municipalityId and party_id = :partyId;
delete from source_object where municipality_id = :municipalityId and object_type = 'CUSTOMER' and object_id = :partyId;
delete from contact where party_id = :partyId and customer_id in (select id from customer where municipality_id = :municipalityId);
commit;
```

- The person's sole traders are found without the service as the customers in the municipality whose
  `registry_party_id` is the person's partyId. Each one is deleted with the statements above and its own partyId. A sole
  trader whose owner could not be decided (`registry_party_unknown`) has no `registry_party_id` and is found only with
  the lookup over REST.

  ```sql
  select party_id from customer where municipality_id = :municipalityId and registry_party_id = :partyId and party_type = 'ENTERPRISE';
  ```
- The person's row in `registry_person` stays, and must not be deleted by the partyId here. The row is shared by the
  person's customers and contact rows in every municipality, and the nightly check deletes it when nothing points at it
  any longer ([section 5.4][skydd]).
- The search index is not told of the deletion. Run a reindexing afterwards, as described in [Reindexing](#reindexing).

## The technical log

- `GET /{municipalityId}/customers/{partyId}/technical-log` returns what has happened to the customer, newest first,
  also after the customer was deleted. Only `created` can be sorted by.
- `DELETE /{municipalityId}/customers/{partyId}/technical-log` deletes the party's rows, and with `createdBefore` only
  the older ones. `DELETE /{municipalityId}/technical-log?createdBefore=` deletes the municipality's rows that are
  older than `createdBefore`, which is required there.
- `createdBefore` is a point in time with a zone in ISO 8601, such as `2021-01-01T00:00:00Z`. A `+` in the offset is
  written as `%2B` in the URL. A value without a zone, an empty value or one in the future gives 400. Both deletions
  require `X-Sent-By`.
- Each deletion over REST is written to the application log on INFO with the caller, `createdBefore`, whether it
  concerned one party and the number of rows deleted, but never with the partyId:

  ```
  The technical log was deleted over REST by joe01doe; type=adAccount: municipality 2281, createdBefore 2021-01-01T00:00Z, one party: true, rows deleted: 12
  ```
- A deletion over REST that a failed batch stops is written on WARN instead, with the rows deleted before the failure:

  ```
  A deletion of the technical log over REST by joe01doe; type=adAccount failed: municipality 2281, createdBefore 2021-01-01T00:00Z, one party: false, rows deleted before the failure: 3000
  ```
- `TechnicalLogRetentionScheduler` deletes the rows in every municipality that are older than
  `technical-log.retention`, every night at 03:00, and logs the number of rows on INFO, or on WARN with the rows deleted
  before a batch failed. ShedLock lets one pod at a time run it.
- The rows are deleted in batches of `technical-log.delete-batch-size`, each in a transaction of its own. A deletion
  that fails part of the way leaves the earlier batches deleted, and can be run again. The rules are in
  [section 8.2][teknisk-logg].

## Party roles

The role codes of a party in a message decide whether it becomes a customer or a contact person. Each source's role
codes are classified over REST, as `CUSTOMER`, `CONTACT_PERSON` or `IGNORED`. The rules are in
[section 5.3][partsroller].

- `GET /{municipalityId}/party-roles` returns all roles in the municipality, with `source` and `roles` for each source.
- `GET /{municipalityId}/party-roles/{source}` returns the roles of one source, as the list that `PUT` takes.
- `PUT /{municipalityId}/party-roles/{source}` replaces all roles of the source with the list in the body. A role that
  is left out is removed, and an empty list removes them all. The caller is required in the header `X-Sent-By`.

The source in the path is written as in `integration.sources`: upper case letters A to Z, digits and underscores,
starting with a letter. Any other name gives 400.

```http
PUT /2281/party-roles/SUPPORT_MANAGEMENT
X-Sent-By: joe01doe; type=adAccount
Content-Type: application/json

[
  {"role": "", "classification": "IGNORED"},
  {"namespace": "CONTACTCENTER", "role": "APPLICANT", "classification": "CUSTOMER"}
]
```

A classification without `namespace` applies to all namespaces of the source, and one with the object's namespace takes
precedence. Roles and namespaces are compared regardless of case. The empty role `""` classifies parties without roles.

### Unclassified roles

A role that occurs in a message without being classified is saved as `UNCLASSIFIED`. While there is such a role,
`unclassifiedRole` in `/actuator/health` is `RESTRICTED`. The details have the number of roles per municipality and
source, but not the role codes. Spring Boot Admin alerts in Slack when the status of the service changes, so a new role
gives no alert of its own while another one waits. To classify the roles:

1. Read the source's roles with `GET /{municipalityId}/party-roles/{source}`.
2. Replace every `UNCLASSIFIED` with a classification and send the whole list back with `PUT` to the same path.
   `UNCLASSIFIED` is not accepted in a `PUT`.

The `PUT` also removes a role that was saved after the `GET`. It comes back as `UNCLASSIFIED` the next time it occurs in
a message, so read the roles right before you replace them.

An object with the role is updated at its next change in the source, or when the source publishes all its objects again.
The activities in the messages that came before the role was classified are not recovered.

At the first deployment in each environment, the roles of `SUPPORT_MANAGEMENT`, `PARTY_ASSETS`, `CONTRACT`, `CASE_DATA`
and `BYGGR` are set before the listeners are switched on. `dept44.rabbitmq.enabled` is on in `application.yml`, so
deploy the first time with it set to `false` in the deployment configuration, set the roles, and then remove the
setting. A message that is applied without roles gives no customer, and each of its roles is saved as `UNCLASSIFIED`.

The roles of a new source are set after its row in `integration.sources` is deployed, since `PUT` gives 400 for it until
then, but before the source starts to publish.

To pause a source, set `integration.party-overview.outbox-publisher.enabled` to `false` in its publisher. Its changes
wait in the publisher's outbox, and the publisher's health indicator goes `DOWN` when the oldest row gets too old.
Removing the source from `integration.sources` does not pause it, since party-overview then skips its messages.

To remove a source, follow these steps. If another consumer still reads the source, the publisher keeps publishing and
steps 1 and 2 are skipped.

1. Stop the publisher from writing the source's changes to its outbox, and let the relay run until the outbox is empty.
2. Wait until the publisher's outbox is empty and party-overview's queue has been empty once after that. The queue
   delivers in order, so the source's messages are then applied or dead-lettered.
3. Move the source's dead letters back, or delete them, while the source is still in `integration.sources`. After that
   party-overview would skip them.
4. Remove the source from `integration.sources`, and party-overview then skips its messages. If no other consumer reads
   the source, also remove the publisher from `contracts/crm-object.yaml` in rabbitmq-topology, so that it can no longer
   write to the exchange. Remove the service from `services.yaml` too if no other contract names it. Before that, remove
   the secret of its AMQP user from the publisher's deployment configuration and deploy the publisher. The secret is
   deleted with the user, and a pod that reads it would not start.
5. Send an empty list with `PUT` in every municipality where the source has roles. `PUT` gives 400 for a source that is
   not configured, except with an empty list, so that an unclassified role it left behind does not keep the service
   `RESTRICTED`.

## Protection levels

Every customer and contact person has a protection level, and every engagement and workplace has its customer's level.
A level other than `NONE` means that the details must not be disclosed without an assessment, and the consumer of the
service is responsible for the assessment. A customer's level is the highest of the population register's and the
sources'. The rules are in [section 5.4][skydd].

|          Level           |                                                                                                                                                                                                                Meaning                                                                                                                                                                                                                 |
|--------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `NONE`                   | No protection is known.                                                                                                                                                                                                                                                                                                                                                                                                                |
| `UNVERIFIED`             | Only for contact persons. The protection cannot be checked, since the contact person has neither partyId nor legalId, it could not be told whether a company is a sole trader or who owns it, or an officer from LegalEntity has a number that is not found or an unknown identity type. The level is not replaced until the source writes the contact person again, or, for an officer, until the company's profile is written again. |
| `UNKNOWN`                | The population register's status could not be fetched: Citizen did not answer or has no record of the person, Citizen gave a protection flag a value other than `J` and `N`, or it could not be told whether a new company customer is a sole trader or who owns it. The customer is handled as protected, and the nightly check replaces the level.                                                                                   |
| `SECRECY_MARKING`        | The person has a secrecy marking in the population register, or a source states one.                                                                                                                                                                                                                                                                                                                                                   |
| `PROTECTED_REGISTRATION` | The person has protected registration in the population register, or a source states it. The highest level.                                                                                                                                                                                                                                                                                                                            |

A source's `SECRECY_MARKING` or `PROTECTED_REGISTRATION` takes precedence over `UNKNOWN`, while a source that states no
protection leaves `UNKNOWN` as it is.

### A protection flag with an unknown value

Citizen's `protectedNR` and `classified` are read as `J` or `N`, in either case. Any other value makes the person
`UNKNOWN`, and each answer with it logs a WARN without the value or the person, such as `Citizen's classified has a
value other than J and N, so the person's protection is UNKNOWN`. The nightly check gets the same value again, so the
person stays `UNKNOWN` and the WARN comes back every night until the interpretation in section 5.4 and
`CitizenMapper` is updated. The persons, with the values, are found with:

```sql
select municipality_id, party_id, classified, protected_nr
from registry_person
where classified collate utf8mb4_nopad_bin not in ('J', 'j', 'N', 'n')
   or protected_nr collate utf8mb4_nopad_bin not in ('J', 'j', 'N', 'n');
```

The collation compares the values as they are, also a trailing space or an accent, which the table's collation
ignores. A missing value is not listed, since `not in` is not true for null. Once the interpretation is updated, the
nightly check gives the persons their levels.

### The nightly check's alarm

The nightly check runs at 01:00 ([section 5.4][skydd]). It logs a line per pass, a WARN per integration that did not
answer, and a WARN per batch, person, company or customer that failed and is skipped until the next run. When Citizen or
LegalEntity denies access, with 401, 403 or a refused token, it logs an ERROR and ends that pass, since every later call
would be denied too. A partyId is only given for a person, company or customer that failed on its own.

- `protectionRefresh` in `/actuator/health` is `DOWN` when a person in `registry_person` has not been checked within
  `protection.unhealthy-after`, with the number of persons in `personsNotCheckedInTime` but no partyIds. It is not in
  the `liveness` and `readiness` groups, so the service keeps taking traffic.
- `protection-refresh`, the job's own health, is `RESTRICTED` after a run where anything failed, until a later run
  succeeds. See [The scheduled jobs' health](#the-scheduled-jobs-health). Its `Reason` has the number of failures and
  the first ten partyIds that failed on their own:

  ```
  Failures in the nightly check: 1. What failed is tried again in the next run. Failed partyIds: 81471222-5798-11e9-ae24-57fa13b361e1
  ```

  The log has the same text in the exception after `Scheduled method protection-refresh fail`.

1. Read the job's log from the night. `Citizen did not answer in the nightly check's pass over persons` means a
   timeout, 408, 429, 5xx or an open circuit breaker. `was refused (citizen answered 401 Unauthorized` means that the
   permission in Metakatalogen is missing, as described in [Citizen answers 401](#citizen-answers-401).
   `A person (partyId 8147...) in the nightly check's pass over persons failed (citizen answered 400 Bad Request)` means
   that Citizen does not accept that person's partyId. The others in the batch are checked. The WARN has only the start
   of the partyId, since the log masks it. The whole partyId is in `Reason`, as above. `A batch … failed` with a 4xx
   means that the failure could not be tied to one person: Citizen answered another 4xx than 400, or the run had already
   split 100 calls to find such persons. The next run tries again.
2. Check that a call to Citizen with the service's client and `ShowClassified=true` answers 200.
3. Check that the job ran at all: its start and end are logged as `Scheduled method protection-refresh start` and
   `done`. A run that takes longer than `maximum-execution-time` is not stopped, but makes `protection-refresh`
   `RESTRICTED` while it runs.

`protectionRefresh` is `UP` again when every person has been checked again, normally the night after the cause is fixed.

## The scheduled jobs' health

Each scheduled job has its own health under `dept44CompositeScheduler` in `/actuator/health`. It is `RESTRICTED` after a
run that failed, as the table says, or that takes longer than its `maximum-execution-time`, until a later run succeeds,
and so is the service's overall status. The detail `Reason` says why, and Spring Boot Admin shows it. It is kept in
memory in the pod that ran the job, so another pod does not show it, and it is gone when the pod restarts.

|            Job            |                                                              `RESTRICTED` when                                                               |
|---------------------------|----------------------------------------------------------------------------------------------------------------------------------------------|
| `protection-refresh`      | Anything in the nightly check failed. See [The nightly check's alarm](#the-nightly-checks-alarm)                                             |
| `technical-log-retention` | A batch of the nightly purge could not be deleted. The next night's run goes on where it stopped                                             |
| `search-index-relay`      | Three scheduled runs in a row in the pod stopped because OpenSearch or the database could not be used. They run every ten seconds by default |

A reindexing is started over REST and is not a scheduled job. One that fails or is interrupted makes `openSearch`
`RESTRICTED`, as described in [The search index](#the-search-index).

## RabbitMQ topology

The service declares no exchanges, queues or bindings, and its AMQP user cannot configure any. Every source publishes on
the shared exchange `api-fabriken.crm-object`, and party-overview's queue `api-fabriken.party-overview.crm-object` is
bound to it with `#`. The queue is a quorum queue with `x-single-active-consumer: true`, and the rest is set by a
policy. The topology is declared in the rabbitmq-topology repository, and the AMQP user's password is in the secret
`api-fabriken-party-overview-user-credentials`. The queue, the policy and the reasons are in [section 3.2][topologi].

### Dead letters

A message that breaks the contract, or that keeps failing, ends up in the dead letter queue
`api-fabriken.party-overview.crm-object.dlq`. `deadLetter` in `/actuator/health` is then `DOWN`, with the dead letter
queue's name and its number of messages, and Spring Boot Admin alerts in Slack. It is also `DOWN` when the queue or the
dead letter queue is missing, with the queue's name and `missing`, with the reply code when the broker refuses the
check for another reason, such as a missing read permission, and with the error when it cannot connect, for example
when the AMQP user is missing. It is not part of `liveness` or `readiness`, so the service keeps taking
traffic. The rules are in [section 12.1][dead-letters].

1. Read the dead letters and fix the cause. Find the reason in the log lines with the message's request id, which is
   not masked: the starter's line gives the queue and what became of the message, and a WARN gives the reason. The
   message's id is masked in the log. When the service rejected the message itself, for a header or the body, the
   reason is in that WARN's stack trace, and the container also logs an ERROR with the same stack trace but without
   the request id. No line has the body.
2. Delete each `CUSTOMER UPDATE` whose `sourceModified` is 30 days old or older, and ask the source to publish the
   customer again if it still has the customer. A deleted customer's
   tombstone is kept for 30 days, so after that an older `CUSTOMER UPDATE` creates the customer again. The technical
   log cannot tell whether the customer was deleted, since it can be deleted on the person's request. A bulk load
   sends each customer with its `sourceModified` from the source, often months or years old, so its `CUSTOMER UPDATE`s
   are deleted even after a day in the dead letter queue, and the source runs the bulk load again.
3. Move the messages back to the queue, with "Move messages" in RabbitMQ Management or a shovel. The dead letter queue
   holds every source's messages, and all of them are moved. A message that is still wrong is dead-lettered again, and
   the version check keeps an old message from overwriting a newer one.

The dead letters hold personal data: legalIds, partyIds, names, addresses, contact channels and who performed an
activity. Read them in RabbitMQ only, and never copy a message into a ticket, a chat or an e-mail. In RabbitMQ
Management, read them with "Get messages" in the mode "Nack message requeue true", which leaves them in the queue.
"Automatic ack" and "Reject requeue false" delete them, and "Reject requeue true" counts against the dead letter queue's
`delivery-limit`.

To delete messages, such as one source's or the old `CUSTOMER UPDATE`s, read them out with a script. It filters on
`cloudEvents:source`, or on `cloudEvents:type` and the body's `sourceModified`, which it reads in memory. The service
does not check `cloudEvents:time`, so it may differ from `sourceModified`. The script never prints, logs or saves a
message. It acks the messages it deletes. It keeps the others unacked until the queue is empty, and then puts them all
back with one `basic.nack` with `multiple` and `requeue`. A message put back is delivered again first, so putting them
back one at a time returns the same message over and over. A `basic.reject`, or a channel that closes with messages
unacked, counts against the dead letter queue's `delivery-limit`: the queue has only rabbitmq-topology's base policy,
and so the quorum queue's default of 20. A message is deleted when it is rejected a 21st time.

## OpenSearch

Each environment has an OpenSearch 3.6 container of its own until a real cluster exists ([decision 38][beslut-38]). It
is set up as SupportManagement's: `opensearch-chart` in the service's deployment chart, with the chart and its image
from Quay. The service reaches it on port 9200 in its own namespace. The customer search and its index are described
in [section 6.2][sok].

- The security plugin is off, so there is no login. The container has no route, and the network policies let only pods
  in the service's namespace reach port 9200.
- The index is kept in an `emptyDir`, so a restarted pod starts without it, and it is rebuilt from the database.
- `indices.query.bool.max_clause_count` is 4096, the ceiling the search queries are sized for.

Operations reach the container through OpenShift, with the namespace and the container's service from the deployment
chart:

```bash
oc port-forward -n <namespace> svc/<opensearch-service> 9200:9200
curl -s localhost:9200
curl -s 'localhost:9200/_cluster/settings?include_defaults=true&filter_path=**.max_clause_count'
```

### The search index

- The search is off by default. With it off the service needs no OpenSearch, `POST /search/reindex-jobs` answers 503,
  and the jobs can still be read.
- Every change to a customer marks it in `search_index_queue`, in the same transaction. The relay writes the marked
  customers to the index right after the commit, and every 10 seconds as a safety net. Hibernate Search's automatic
  indexing is off.
- When OpenSearch cannot be reached, or answers with a timeout, 5xx, 429, `cluster_block_exception` or
  `index_not_found_exception`, the relay stops and leaves the queue as it is. Only the scheduled run tries again for
  the next `search.relay.pause-after-outage`, ten seconds by default. The health of the job `search-index-relay` is
  `RESTRICTED` when three scheduled runs in a row in the pod have stopped, until one does not.
- `openSearch` in `/actuator/health` is `RESTRICTED`, and Spring Boot Admin alerts in Slack, when:
  - OpenSearch does not answer, the cluster is red or the index is missing (detail `index`)
  - a customer could not be indexed in five attempts (detail `queue`)
  - a customer has waited in the queue for longer than `search.relay.unhealthy-after`, an hour by default, counted
    from the end of a reindexing that held the relay meanwhile (detail `relay`). The relay is stuck, for example
    because OpenSearch's disk is full and it refuses writes. The log has a WARN for each run that stops. When
    OpenSearch answers 429 to every batch, the batches are too large for it, and a smaller `search.relay.batch-size`
    helps.
  - the latest reindexing ended with `FAILED` or `INTERRUPTED` (detail `reindexing`), until a reindexing completes
  - the index's mapping could not be updated when the pod started (detail `mapping`), until a reindexing started later
    completes. When OpenSearch could not be reached, a restart of the pod also tries the update again.

  It is `DOWN` when the queue or the reindexing jobs cannot be read from the database. The details give the type of an
  error, never OpenSearch's message. It is not in the `readiness` group, so the service keeps taking traffic.

To turn the search on in an environment:

1. Set `spring.jpa.properties.hibernate.search.enabled` to `true` and `backend.uris` to the environment's OpenSearch,
   and deploy.
2. The service does not create a missing index, since an empty index would look healthy while every customer is
   missing. Until a reindexing has created it, `openSearch` is `RESTRICTED` with the detail `index`, and the relay
   leaves the queue as it is.
3. Start a reindexing, as described below, to create the index and fill it from the database.

### Searching customers

`POST /{municipalityId}/customers/search` takes `query` and an optional `partyType` in the body. It returns a page of
the customers where every word of the query is found in the name, the addresses, the contact details and contact
persons, the engagements, the notes, or a company's business and workplaces. `namespace` limits the namespaces as for
the lists. The query is in the body so that it never reaches a URL or a log row.

- `400` for a query that is empty, longer than 255 characters or has more than 10 words, for more than 10 namespaces,
  for a page beyond the first 10 000 hits, and for a query that OpenSearch refuses, for example with too many clauses.
  A refused query gets a fixed text, never OpenSearch's message, and the log has a WARN without the query. With the
  ceilings it happens only when the index has more namespaces than `max_clause_count` allows, about 90 for the largest
  query without a filter.
- `503` when the search is off, or when OpenSearch cannot be reached or answers with 5xx, 429 or
  `cluster_block_exception`. The log has a WARN with the error's type.
- `504` when OpenSearch has not answered within `search.timeout`, five seconds by default.

A hit has the database's values when the search is made. A customer deleted directly in the database is not a hit,
but it is counted in `totalElements` until a reindexing.

### A document that OpenSearch rejects

The relay writes a batch of customers with an explicit indexing plan and the `writeSync` strategy, and deletes their
rows in the queue only when the write succeeded. A spike in `SearchIndexIT` verified that this works with OpenSearch
3.6 and Hibernate Search 8.4.2: when OpenSearch rejects a document in the bulk request, for example with
`400 document_parsing_exception` for a value that does not fit the mapping, `execute()` throws a `SearchException` with
`HSEARCH400008`. The rejection is not swallowed.

- The relay then writes the batch's customers one by one. A customer whose document is rejected on its own, or cannot
  be built, gets `attempts + 1`. The others are written and leave the queue. The run then ends, and the next run goes
  on with the queue.
- After five attempts the relay skips the customer, and `openSearch` is `RESTRICTED`. The log has a WARN per attempt, with
  the error's type and code but not its message. The customers are found with:

  ```sql
  select customer_id, attempts, created from search_index_queue where attempts >= 5;
  ```
- When the cause is fixed, run a reindexing. A later change to the customer also marks it again, with `attempts = 0`.

### Reindexing

A reindexing drops the index and builds it anew from the database. Run it:

- when the search is turned on for the first time
- after a version of the service that changes the index's mapping
- after a customer is deleted directly in the database
- after OpenSearch has lost its index, for example when its pod has restarted
- after a reindexing that ended with `FAILED` or `INTERRUPTED`
- when customers could not be indexed in five attempts, and the cause is fixed

```bash
curl -si -X POST -H 'X-Sent-By: <ad-account>; type=adAccount' <service-url>/search/reindex-jobs
curl -s <service-url>/search/reindex-jobs/<jobId>
curl -s <service-url>/search/reindex-jobs
```

- `202` gives the job, with `RUNNING`, and its `Location`. The job runs in the pod that took the call, and the answer
  comes right away. `X-Sent-By` is required and saved as `createdBy`.
- `409` means that a job runs, or that the relay kept its lock for more than about five seconds. Try again later.
- `503` means that the search is off.

The job drops and creates the index, empties the queue and then builds the index, in that order. While the job runs,
the relay pauses, since the job holds the relay's lock. The relay catches up with the changes made during the job when
the job ends. The search finds only the customers indexed so far. The job empties the queue also of customers that had
failed five times, since it reads every customer from the database. When the index cannot be dropped, for example
because OpenSearch's disk is full, the job ends with `FAILED` and leaves the queue as it is.

|    Status     |                                                                                                                                                      Meaning                                                                                                                                                      |
|---------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `RUNNING`     | The job runs. It writes a heartbeat five times per `search.reindex.lock-at-most-for`, once a minute by default.                                                                                                                                                                                                   |
| `COMPLETED`   | The index is built. A customer that could not be indexed is put back in the queue with `attempts = 5`, so `openSearch` is `RESTRICTED` until the cause is fixed. The log has a WARN per such customer.                                                                                                            |
| `FAILED`      | An error stopped the job, for example OpenSearch or the database stopped answering. The log has an ERROR with the error's type. The queue is kept if the index could not be dropped, and emptied otherwise, and the index may be half built, so run it again. `openSearch` is `RESTRICTED` until a job completes. |
| `INTERRUPTED` | The pod stopped while the job ran: its heartbeat is older than `search.reindex.lock-at-most-for`. The index may be half built, so run it again once the lock has expired, at most `search.reindex.lock-at-most-for` after the pod stopped. `openSearch` is `RESTRICTED` until a job completes.                    |

The ten latest ended jobs are kept, and older ones are deleted when a job starts.

## API documentation

The OpenAPI specification is served at `/api-docs` and kept in
[src/integration-test/resources/api/openapi.yaml](src/integration-test/resources/api/openapi.yaml). The AsyncAPI
document of the message contract is served at `/api-docs/asyncapi.yaml` and kept in
[src/main/resources/api/party-overview-messages.yaml](src/main/resources/api/party-overview-messages.yaml).

## License

This project is licensed under the [MIT License](LICENSE).

## Code status

[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-party-overview&metric=alert_status)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-party-overview)
[![Reliability Rating](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-party-overview&metric=reliability_rating)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-party-overview)
[![Security Rating](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-party-overview&metric=security_rating)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-party-overview)
[![Maintainability Rating](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-party-overview&metric=sqale_rating)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-party-overview)
[![Vulnerabilities](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-party-overview&metric=vulnerabilities)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-party-overview)
[![Bugs](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-party-overview&metric=bugs)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-party-overview)

Copyright (c) 2026 Sundsvalls kommun

[principer]: docs/arkitektur/02-principer.md
[datamodell]: docs/arkitektur/04-datamodell.md#43-tabellerna
[drift]: docs/arkitektur/12-drift.md
[topologi]: docs/arkitektur/03-meddelanden.md#32-topologi
[kundradering]: docs/arkitektur/03-meddelanden.md#36-kundradering
[teknisk-logg]: docs/arkitektur/08-teknisk-logg.md#82-radering-av-den-tekniska-loggen
[dead-letters]: docs/arkitektur/12-drift.md#121-larm-för-dead-letter-köer
[partsroller]: docs/arkitektur/05-synlighet-och-kunddata.md#53-kunder-kontaktpersoner-och-kontaktuppgifter
[skydd]: docs/arkitektur/05-synlighet-och-kunddata.md#54-skyddad-identitet
[rest-api]: docs/arkitektur/06-rest-api.md
[sok]: docs/arkitektur/06-rest-api.md#62-kundsökning-opensearch
[beslut-38]: docs/arkitektur/00-beslutslogg.md#beslut-38-egen-opensearch-container-per-miljö

