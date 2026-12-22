# 12. Drift och konfiguration

Del av [arkitekturen för party-overview](README.md).

```yaml
dept44:
  rabbitmq:
    enabled: true
  logback:
    pii-masking:
      enabled: true              # alla kategorier, även uuid, enligt dept44:s PII-policy (§2)
integration:
  queue: api-fabriken.party-overview.crm-object  # källornas kö (§3.2)
  sources:                       # källorna, som i cloudEvents:source (§3.1)
    - SUPPORT_MANAGEMENT
    - PARTY_ASSETS
    - CONTRACT
    - CASE_DATA
    - CONTACT_SETTINGS
    - BYGGR
    - INVOICE_CACHE
  registry-changes:
    queue:                       # ändringskön (§5.5). Utan värde finns varken lyssnaren eller dess larm.
  dead-letter-suffix: .dlq       # DLQ = kö + suffix, används av health-indikatorn
  citizen:
    url: …                       # som Logbook skriver den, eftersom undantaget i logbook.excluded.paths bygger på den
    connect-timeout: PT5S
    read-timeout: PT30S
  legalentity:
    url: …
    connect-timeout: PT5S
    read-timeout: PT30S
logbook:
  excluded:
    # alla anrop till Citizen och LegalEntity (§7.1, beslut 94) och noteringarnas bilagor (§6.1)
    paths: "${integration.citizen.url}/**,${integration.legalentity.url}/**,**/attachments,**/attachments/*"
note-attachment:
  max-per-note: 10
  memory-budget: 200MB           # filer i minnet samtidigt, vid uppladdning och nedladdning (§6.1)
  memory-wait: PT5S
technical-log:
  retention: P5Y                 # gallring (§8.2), bestäms med arkivfunktionen och dataskyddsombudet
  delete-batch-size: 1000
protection:
  batch-size: 100
  legal-entity-not-found-backoff: P7D # uppehåll efter 404 från LegalEntity i den nattliga kontrollen (§5.4)
  profile-refresh-interval: P30D # hela dagar. Varje profil hämtas om en gång per intervall utan ändringskö (beslut 59)
  unhealthy-after: PT30H         # larm när en person inte har kontrollerats på så länge (§12.3)
search:
  timeout: PT5S                # under backend.read_timeout, så att en sökning utan svar ger 504 och inte 503 (§6.2)
  relay:
    batch-size: 500
    maximum-run-time: PT4M       # under relayns shedlock-lock-at-most-for (§6.2)
    pause-after-outage: PT10S    # schemaläggningens intervall: körningarna efter commit vilar efter ett avbrott (§6.2)
    unhealthy-after: PT1H        # minst PT1M. Larm när en rad har väntat så länge (beslut 119)
  reindex:
    lock-at-most-for: PT5M       # minst PT30S. Förlängs av KeepAliveLockProvider medan ombyggnaden pågår
scheduler:
  protection-refresh:
    cron: "0 0 1 * * *"          # inte 02:00, som saknas natten då sommartiden börjar (§12.3)
    shedlock-lock-at-most-for: PT3H
    maximum-execution-time: PT3H # förvalet i @Dept44Scheduled är PT2M
  technical-log-retention:
    cron: "0 0 3 * * *"
    shedlock-lock-at-most-for: PT1H
    maximum-execution-time: PT1H
  search-index-relay:
    cron: "*/10 * * * * *"
    shedlock-lock-at-most-for: PT5M
    maximum-execution-time: PT5M
spring:
  task:
    scheduling:
      pool:
        size: 4                  # en tråd per schemalagt jobb, så att relayn inte väntar på den nattliga kontrollen
  security:
    oauth2:
      client:
        registration:            # client-id och client-secret per miljö. Providerns token-uri är WSO2:s.
          citizen:               # klientens CLIENT_ID
            authorization-grant-type: client_credentials
            provider: citizen
          legalentity:
            authorization-grant-type: client_credentials
            provider: legalentity
  rabbitmq:
    listener:
      type: direct               # försöker igen när en kö eller AMQP-användaren saknas, utan omstart (beslut 68)
      direct:
        missing-queues-fatal: false
        consumers-per-queue: 1
        de-batching-enabled: false # ett meddelande är ett objekt (§3.1)
  datasource:
    hikari:
      maximum-pool-size: 20      # två lyssnare, de schemalagda jobben och REST samtidigt (§3.7)
      connection-init-sql: SET SESSION innodb_lock_wait_timeout = 10  # låsväntan i sekunder (§3.6)
  data:
    web:
      pageable:
        max-page-size: 100
        serialization-mode: via-dto # en sida skrivs ut som content och page (beslut 98)
  servlet:
    multipart:
      max-file-size: 50MB        # bilagor (beslut 79)
      max-request-size: 51MB
  jpa:
    properties:
      hibernate:
        jdbc:
          time_zone: UTC         # tidsstämplarna lagras i UTC (beslut 91)
          batch_size: 50         # profilens arbetsställen skrivs i batchar
        timezone:
          default_storage: NORMALIZE  # som entiteterna, så att native satsers tidsparametrar lagras likadant (§4.2)
        order_inserts: true
        search:
          enabled: false         # true per miljö när OpenSearch finns
          backend:
            uris: …
            version: opensearch:3.6  # låst, så att starten inte beror på klustret (§6.2)
            version_check:
              enabled: false
            connection_timeout: 2000
            read_timeout: 10000
            analysis:
              configurer: class:se.sundsvall.partyoverview.integration.db.search.SearchAnalysisConfigurer
          indexing:
            listeners:
              enabled: false
          schema_management:
            strategy: none
resilience4j:
  circuitbreaker:
    instances:
      citizen:                   # klientens CLIENT_ID
        ignoreExceptions: se.sundsvall.dept44.exception.ClientProblem
      legalentity:
        ignoreExceptions: se.sundsvall.dept44.exception.ClientProblem
```

- RabbitMQ:s health-indikator ingår i `/actuator/health`, där Spring Boot Admin larmar när brokern inte svarar, men inte
  i `readiness` ([beslut 45]).
- Lyssnarna använder Spring AMQP:s direct-container ([beslut 68]). Saknas en kö eller AMQP-användaren försöker den igen
  tills de finns. Då markerar dept44-startern inte liveness som `BROKEN`, podden startas inte om, och REST-API:t
  fungerar. `missing-queues-fatal` är redan `false` i Spring Boots förval för direct-containern, men sätts
  uttryckligen, eftersom tjänsten bygger på det. En kö som saknas larmar i stället via `DeadLetterHealthIndicator`
  ([§12.1]).
- Spring AMQP delar som förval upp ett meddelande med headern `springBatchFormat` innan lyssnaren får det. Headern
  sätts av publiceraren, och en JSON-kropp är ingen batch, så uppdelningen misslyckas och meddelandet dead-letteras,
  också när källan inte är en av tjänstens ([beslut 116]). Ett meddelande är ett objekt, så `de-batching-enabled` är
  `false`, och headern ignoreras.
- Med direct-containern körs varje lyssnare samtidigt, i en egen virtuell tråd som startern sätter upp. Källornas kö och
  ändringskön ger två lyssnare som kan hålla en databasanslutning var. Poolen är 20 i stället för dept44:s tio, så att
  lyssnarna, de schemalagda jobben och REST får anslutningar samtidigt.
- Varje anslutning väntar högst 10 s på ett lås, i stället för MariaDB:s förval på 50 s. En transaktion som väntar på
  en annan, t.ex. på en stor företagsprofil, ger då lock timeout tidigare, och `DeadlockRetry` gör om den ([§3.6]).
  Kön står inte still lika länge.
- Circuit breakern för Citizen och LegalEntity räknar inte `ClientProblem` (4xx) som fel. Annars skulle en serie 400
  från LegalEntity, som betyder att numret inte finns, öppna den, och varje uppslag skulle bli ett avbrott ([§7.1]).
  Det gäller också 429 och 408, som integrationen sedan behandlar som att den inte svarade ([§3.7]).
  En 401 som kommer igen efter ett nytt försök med ny token, och en token-endpoint som vägrar ge en token, räknas
  däremot, eftersom felet då gäller alla anrop. När circuit breakern har öppnats av dem ger anropen
  `CallNotPermittedException` i stället för `ClientProblem`: ett uppslag av partyId blir ett avbrott, och Citizens
  skyddsstatus blir `UNKNOWN` ([§3.7], [§5.4]). Instanserna heter som klienternas `CLIENT_ID`. dept44:s förval gäller i
  övrigt: circuit breakern öppnas när minst hälften av de tio senaste anropen, och minst fem, har misslyckats.
- Varje integration behöver OAuth2-klient, URL och sealed secrets per miljö. T4 sätter upp dem ([§13.2]).
- `logbook.excluded.paths` bygger undantaget för Citizen och LegalEntity på deras URL:er. Ett mönster som inte börjar
  med `/` jämförs med hela URL:en, så undantaget gäller bara anropen till dem och inte tjänstens egna endpoints.
  Logbook jämför med URL:en som den skriver den: med schema, utan schemats standardport och utan query. URL:erna
  skrivs därför så, och utan `/` på slutet. Annars startar inte tjänsten, eftersom anropen då skulle hamna i
  payload-loggen ([beslut 94]).
- Exchangen, kön, dead letter-kön, policyerna och AMQP-användarna deklareras i rabbitmq-topology-repot, inte i tjänstens
  driftkonfiguration och inte av tjänsten själv ([§3.2]). AMQP-användarens lösenord ligger i secreten
  `api-fabriken-party-overview-user-credentials` i tjänstens namespace.
- En ny källa kräver en rad under `integration.sources`, publiceraren i `contracts/crm-object.yaml` i rabbitmq-topology
  och, om den publicerar objekt med parter, partsroller via REST. Rollerna sätts när raden är driftsatt men innan källan
  börjar publicera. Före driftsättningen ger `PUT` 400 för källan, och lyssnaren hoppar över källans meddelanden, som då
  går förlorade ([§3.1]). Efter den tillämpar lyssnaren dem direkt. Källan börjar publicera i en miljö först när raden,
  och en ny objekttyp i AsyncAPI-dokumentet, är driftsatta där. Ett meddelande med en objekttyp som party-overview inte
  känner dead-letteras direkt ([§3.7]). Källans namn har bara versaler A till Z, siffror och understreck, börjar med en
  bokstav och har högst 64 tecken, som kolumnerna `source` ([§4.3]). En källa kan inte heta `LEGAL_ENTITY` eller `REST`,
  eftersom de namnen används för funktionärerna och kontaktpersonerna från REST ([§4.3]). En källa som står två gånger
  räknas en gång. Listan står i `application.yml`. Sätts den i driftkonfigurationen eller med miljövariabler ersätter
  den hela listan, och måste då ha alla källor.
- Vid första driftsättningen i varje miljö sätts partsrollerna för `SUPPORT_MANAGEMENT`, `PARTY_ASSETS`, `CONTRACT`,
  `CASE_DATA` och `BYGGR` med `PUT /{municipalityId}/party-roles/{source}` ([beslut 33]), **innan** lyssnarna slås
  på. Rollen för `INVOICE_CACHE` sätts som för en ny källa, när dess rad är driftsatt och innan invoice-cache börjar
  publicera.
  `CONTACT_SETTINGS` behöver inga partsroller ([§5.6]). Ett meddelande som tillämpas utan roller ger ingen kund. Varje
  roll loggas på WARN med källan och rollkoden, utan partyId, och sparas som `UNCLASSIFIED`, så att
  `UnclassifiedRoleHealthIndicator` larmar ([§12.2]).
- I SupportManagement är rollerna fritext per namespace, om inte namespacet har rollvalidering, och en tom roll godkänns
  alltid. `CONTACT_PERSON` finns inte i SM:s testdata. Vilka roller som är kundroller och kontaktroller i SM, och vilka
  som ska ignoreras, tas fram ur rollerna på produktionens stakeholders tillsammans med verksamheterna innan rollerna
  sätts. Detsamma gäller Casedatas övriga roller i `SBK_MEX` och rollerna på byggr-integrators vitlista ([§11.7]). Det
  görs i T5 ([§13.2]).
- När en roll eller ärendetyp läggs till på byggr-integrators vitlista, t.ex. `ANM` efter dataskyddsombudets svar, körs
  en sync över hela historiken med `activities=false` ([§11.7]). Utan den får varje ärende i kopian som får nya parter
  en `UPDATED` med sitt gamla datum i kundernas historik ([beslut 89]). När en roll eller ärendetyp tas bort från
  vitlistan körs republish.
- dept44:s PII-maskning är påslagen med alla kategorier, även `uuid`. Den maskar personnummer, telefonnummer, e-post och
  UUID:n i loggradernas meddelanden, payload-loggen inräknad, men inte i stacktraces. Därför får inga undantag ha
  personuppgifter i sina meddelanden ([§7.1]), utom den nattliga kontrollens partyId för den som gav ett fel
  ([beslut 122]). Meddelande-id är också ett UUID och maskeras i loggradernas
  meddelanden, men det finns omaskerat i den tekniska loggen. Request-id står i ett eget fält, som maskningen inte
  rör, och ett meddelandes loggrader hittas med det.
- dept44 loggar på INFO när ett schemalagt jobb startar och är klart. Sökindexets relay körs var tionde sekund, så
  `Dept44SchedulerAspect` loggar bara från WARN. Det gäller alla schemalagda jobb. Fel och för långa körningar loggas
  fortfarande, och de nattliga jobben loggar själva vad de gjorde. När relayn stoppas av ett avbrott loggas en WARN när
  avbrottet börjar och en INFO när det är över, inte en rad per försök. Från det tredje stoppet i rad står
  orsaken i detaljerna för jobbets health-indikator ([§6.2]).
- Noteringarnas bilagor är högst 50 MB och lagras i MariaDB ([beslut 79]):
  - `max_allowed_packet` i party-overviews databas är minst 128 MB i varje miljö. Förvalet är 16 MB. Drivrutinen kan
    skicka filen som text, och då kan den bli upp till dubbelt så stor ([§13.2]).
  - Filen ligger i minnet när den skrivs och läses. `note-attachment.memory-budget` räknar filernas storlek, och
    heapen dimensioneras för dubbla budgeten utöver tjänstens övriga behov.
  - `spring.servlet.multipart.file-size-threshold` står kvar på förvalet 0, så att en uppladdad fil skrivs till disk
    innan den läses in.
  - Logbook loggar inte bilagornas anrop, så varken filnamn eller innehåll hamnar i applikationsloggen.

## 12.1 Larm för dead letter-köer

- `DeadLetterHealthIndicator` gör en passiv deklaration (`queueDeclarePassive`) av källornas kö och dess dead letter-kö,
  och av ändringsköns när `integration.registry-changes.queue` har ett värde. Den läser antalet meddelanden i dead
  letter-köerna.
- En huvudkö som saknas ger `DOWN`, med köns namn. Direct-containern försöker igen utan att larma själv, och dept44:s
  `rabbitListeners` visar en container som försöker igen som `UP`. Det är indikatorn som visar att en kö saknas.
- Indikatorn finns bara när RabbitMQ är påslaget (`@ConditionalOnBooleanProperty("dept44.rabbitmq.enabled")`, [§9]).
  Med `dept44.rabbitmq.enabled=false` finns ingen `ConnectionFactory`, och tjänsten ska ändå starta (C1).
- Indikatorn blir `DOWN`, med köernas namn och antal i detaljerna, när någon dead letter-kö inte är tom. Spring Boot
  Admin notifierar då till Slack, som för andra statusändringar.
- Har en dead letter-kö redan meddelanden är indikatorn redan `DOWN`. En kö eller AMQP-användare som försvinner under
  tiden ändrar då inte statusen, och Spring Boot Admin larmar inte för den. Det syns i detaljerna och accepteras,
  eftersom det är osannolikt att båda händer samtidigt ([§13.3]).
- En dead letter-kö som saknas ger också `DOWN`, eftersom det är ett fel i topologin.
- Vägrar brokern kontrollen av en kö av ett annat skäl, t.ex. för att read saknas (403), står kön med felkoden i
  detaljerna. Indikatorn kontrollerar på lyssnarnas anslutning, som dept44:s egen kontroll av RabbitMQ, och öppnar
  ingen anslutning för publicering.
- Kan indikatorn inte ansluta, t.ex. när AMQP-användaren saknas eller brokern inte svarar, är den `DOWN` med
  felet.
- Indikatorn ingår inte i grupperna `liveness` och `readiness`, så tjänsten fortsätter att ta emot trafik.
- T1 och T3 verifierar att AMQP-användaren får göra en passiv deklaration av sina köer och dead letter-köer. Det kräver
  en rättighet på kön, och från RabbitMQ 4.3.1 räcker read, så användaren har read på dem ([§3.2]).
- Hur dead letters hanteras står i README: läs dem och åtgärda orsaken. Flytta sedan tillbaka meddelandena till kön,
  t.ex. med RabbitMQ Management ("Move messages") eller en shovel. Meddelanden som inte ska behandlas raderas.
- Dead letter-kön har alla källors meddelanden, och "Move messages" flyttar alla ([beslut 112]). Ett meddelande som
  fortfarande är fel dead-letteras igen, och versionsvakten hindrar att ett gammalt meddelande skriver över ett nyare
  ([§3.4]). Undantaget är ett `CUSTOMER UPDATE` vars `sourceModified` är 30 dagar gammalt eller äldre. Det kan skapa
  en raderad kund igen och flyttas därför aldrig tillbaka. Det raderas, och källan publicerar kunden igen om den finns
  kvar där ([§3.4]).
- Meddelanden som inte ska behandlas, t.ex. en källas eller de gamla `CUSTOMER UPDATE`, läses ut och raderas med ett
  skript. Det filtrerar på `cloudEvents:source`, eller på `cloudEvents:type` och kroppens `sourceModified`, som det
  läser i minnet. Tjänsten kontrollerar inte `cloudEvents:time` ([§3.1]), så den kan skilja sig från `sourceModified`.
  Skriptet skriver aldrig ut, loggar eller sparar ett meddelande, eftersom dead letters har personuppgifter ([§13.3]).
  Det ackar det som raderas. Det som behålls håller skriptet oackat tills kön är tom, och lägger sedan tillbaka allt
  med en `basic.nack` med `multiple` och `requeue`. Ett meddelande som läggs tillbaka levereras först igen, så ett i
  taget ger samma meddelande om och om igen. En `basic.reject`, eller en kanal som stängs med oackade meddelanden,
  räknas mot dead letter-köns `delivery-limit`: kön har bara rabbitmq-topologys grundpolicy och därmed quorum-köns
  förval 20. Ett meddelande raderas när det avvisas för 21:a gången.

## 12.2 Larm för oklassade partsroller

- `UnclassifiedRoleHealthIndicator` räknar raderna i `party_role` med `classification = UNCLASSIFIED`, per kommun och
  källa ([§5.3]).
- Indikatorn är `RESTRICTED` så länge någon sådan rad finns, med antalen i detaljerna men utan rollkoderna
  ([beslut 96]). Spring Boot Admin notifierar till Slack när tjänsten går från `UP` till `RESTRICTED`, och igen om något
  annat, t.ex. ett dead letter ([§12.1]), gör den `DOWN`. Går raderna inte att läsa är indikatorn `DOWN`.
- Indikatorn ingår inte i grupperna `liveness` och `readiness`, så tjänsten fortsätter att ta emot trafik.
- Rollerna läses med `GET /{municipalityId}/party-roles`, eller för en källa med
  `GET /{municipalityId}/party-roles/{source}`, och klassas med `PUT` på källans URI, som ersätter källans rader, också
  de med `UNCLASSIFIED` ([§6.1]). Objekten med rollen räknas om vid nästa ändring i källan eller vid en grundladdning,
  men aktiviteterna från tiden innan kommer inte tillbaka ([§13.3]). README beskriver det.
- En källa pausas hos publiceraren med `integration.party-overview.outbox-publisher.enabled: false` ([§11.1],
  [beslut 117]). Ändringarna väntar då i outboxen, och publicerarens health-indikator larmar när den äldsta raden blir
  för gammal. Att ta bort källan ur `integration.sources` pausar den inte, eftersom lyssnaren då hoppar över dess
  meddelanden ([§3.1]).
- En källa tas bort i den här ordningen. Läser en annan konsument källan fortsätter publiceraren att publicera, och steg
  1 och 2 hoppas över:
  1. Publiceraren slutar skriva källans ändringar i outboxen, och relayn får köra tills outboxen är tom.
  2. Publicerarens outbox ska vara tom, och party-overviews kö ska ha varit tom minst en gång efter det. Kön levereras
     i ordning, så då är källans meddelanden tillämpade eller dead-letterade.
  3. Källans dead letters flyttas tillbaka eller raderas medan källan finns i `integration.sources`. Efteråt hoppar
     lyssnaren över dem.
  4. Källan tas bort ur `integration.sources`, och lyssnaren hoppar sedan över dess meddelanden ([beslut 116]). Läser
     ingen annan konsument källan tas publiceraren också bort ur `contracts/crm-object.yaml` i rabbitmq-topology, så
     att den inte längre får skriva på exchangen. Finns tjänsten inte i något annat kontrakt tas den också bort ur
     `services.yaml`. Innan dess tar publiceraren bort AMQP-användarens secret ur sin driftkonfiguration och
     driftsätts. Secreten raderas med användaren, och en pod som läser den startar annars inte.
  5. Rollerna töms med ett `PUT` med en tom lista, i varje kommun där källan har roller. En tom lista godtas för en
     källa som inte finns i konfigurationen, eftersom den bara kan radera ([beslut 95]).

## 12.3 Larm för den nattliga kontrollen

- `ProtectionRefreshHealthIndicator` räknar de personer i `registry_person` som inte har kontrollerats inom
  `protection.unhealthy-after` ([§5.4], [beslut 97]). Tiden räknas från `checked`, och från `created` för en person som
  aldrig har kontrollerats.
- Indikatorn är `DOWN` så länge någon sådan person finns, med antalet i detaljerna men utan partyId. Spring Boot Admin
  notifierar då till Slack, som för dead letters ([§12.1]), också när en oklassad partsroll redan har gjort tjänsten
  `RESTRICTED` ([§12.2]).
- Förvalet är 30 timmar. Jobbet startar 01:00 och ska vara klart inom tre timmar. Då går det högst 28 timmar mellan två
  kontroller av samma person, också natten då sommartiden slutar. Ett jobb som tar längre tid avbryts inte, men ger
  `RESTRICTED`. En natt som uteblir larmar samma förmiddag. Ändras jobbets tider ändras gränsen med dem.
- Jobbet startar inte mellan 02:00 och 03:00. Den timmen saknas natten då sommartiden börjar, och Spring hoppar då över
  körningen. Det skulle gå 47 timmar till nästa, och larmet skulle gå varje vår. Natten då sommartiden slutar skulle
  jobbet köras två gånger.
- Cron-uttrycket tolkas i JVM:ens tidszon, eftersom `@Dept44Scheduled` inte tar någon zon. Med Europe/Stockholm går
  det högst 25 timmar mellan två starter, och med UTC alltid 24.
- Indikatorn ingår inte i grupperna `liveness` och `readiness`, så tjänsten fortsätter att ta emot trafik.
- Den blir `UP` när alla personer har kontrollerats igen, normalt natten efter att felet har åtgärdats. README beskriver
  vad som ska kontrolleras: loggen från jobbet, att Citizen svarar och behörigheten i Metakatalogen ([§7.2]).
- En körning där något misslyckades, t.ex. en batch, en kund i passet över kunder utan innehåll eller ett pass som
  Citizen avslutade med 401, gör också jobbets egen indikator i dept44, `dept44CompositeScheduler` →
  `protection-refresh`, `RESTRICTED` tills en senare körning lyckas ([§5.4], [beslut 97]).
  Detaljen `Reason` har antalet fel och de första tio partyId som gav fel ([beslut 122]), och syns i Spring Boot Admin
  för den pod som körde jobbet, tills den startas om. Tjänstens samlade status blir då också `RESTRICTED`. Indikatorn
  visar även fel i de pass som inte ändrar `checked`, t.ex. när LegalEntity vägrar. De personer som inte kontrollerades
  behåller sitt `checked`, så `ProtectionRefreshHealthIndicator` blir `DOWN` om felet består.

[§9]: 09-kodstruktur.md
[§13.2]: 13-risker-och-oppna-fragor.md#132-förutsättningar-före-driftsättning
[beslut 33]: 00-beslutslogg.md#beslut-33-partsrollerna-sätts-via-rest-vid-driftsättning
[beslut 45]: 00-beslutslogg.md#beslut-45-rabbitmq-ingår-inte-i-readiness
[§7.1]: 07-integrationer.md#71-uppslag-av-partyid
[§3.2]: 03-meddelanden.md#32-topologi
[§12.1]: #121-larm-för-dead-letter-köer
[§12.2]: #122-larm-för-oklassade-partsroller
[§5.3]: 05-synlighet-och-kunddata.md#53-kunder-kontaktpersoner-och-kontaktuppgifter
[§6.1]: 06-rest-api.md#61-endpoints
[§13.3]: 13-risker-och-oppna-fragor.md#133-risker
[beslut 68]: 00-beslutslogg.md#beslut-68-lyssnarna-använder-direct-containern
[§5.6]: 05-synlighet-och-kunddata.md#56-kontaktinställningar
[§4.3]: 04-datamodell.md#43-tabellerna
[beslut 79]: 00-beslutslogg.md#beslut-79-noteringarnas-bilagor-lagras-i-databasen
[§11.7]: 11-publicerare.md#117-byggr-via-byggr-integrator-errand-källan-byggr
[beslut 89]: 00-beslutslogg.md#beslut-89-byggr-integrators-sync-tar-fram-aktiviteter-som-det-schemalagda-jobbet
[beslut 94]: 00-beslutslogg.md#beslut-94-alla-anrop-till-citizen-och-legalentity-undantas-från-payload-loggen
[§3.7]: 03-meddelanden.md#37-felhantering
[§5.4]: 05-synlighet-och-kunddata.md#54-skyddad-identitet
[beslut 96]: 00-beslutslogg.md#beslut-96-en-oklassad-partsroll-ger-restricted
[beslut 97]: 00-beslutslogg.md#beslut-97-den-nattliga-kontrollen-har-ett-eget-larm
[§7.2]: 07-integrationer.md#72-citizen-och-legalentity
[beslut 95]: 00-beslutslogg.md#beslut-95-partsrollerna-läses-och-ersätts-som-hela-listor
[§3.6]: 03-meddelanden.md#36-kundradering
[§3.1]: 03-meddelanden.md#31-krav-på-det-gemensamma-formatet
[§3.4]: 03-meddelanden.md#34-versionsmatrisen
[beslut 112]: 00-beslutslogg.md#beslut-112-en-gemensam-exchange-för-alla-källor
[beslut 116]: 00-beslutslogg.md#beslut-116-lyssnaren-hoppar-över-en-källa-den-inte-känner
[§11.1]: 11-publicerare.md#111-gemensamt-för-alla-publicerare
[beslut 117]: 00-beslutslogg.md#beslut-117-en-källa-pausas-med-en-brytare-för-relayn
[beslut 122]: 00-beslutslogg.md#beslut-122-den-nattliga-kontrollen-namnger-den-kund-eller-person-som-ger-ett-fel
[§6.2]: 06-rest-api.md#62-kundsökning-opensearch

