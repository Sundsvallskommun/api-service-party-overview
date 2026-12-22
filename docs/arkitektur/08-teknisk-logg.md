# 8. Teknisk logg och radering

Del av [arkitekturen för party-overview](README.md).

## 8.1 Utfall i den tekniska loggen

Ett meddelande kan ge flera rader per kund, t.ex. `ENGAGEMENT_REMOVED` följt av `CUSTOMER_DELETED`.

|          Utfall           |                                                                                                                                           När                                                                                                                                            |
|---------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `CUSTOMER_CREATED`        | Kunden skapades, via meddelande, notering eller kontaktperson från REST                                                                                                                                                                                                                  |
| `CUSTOMER_UPDATED`        | Ett `CUSTOMER UPDATE` tillämpades                                                                                                                                                                                                                                                        |
| `CUSTOMER_DELETED`        | Kunden raderades ([§3.6])                                                                                                                                                                                                                                                                |
| `ENGAGEMENT_CREATED`      | Kunden fick ett nytt engagemang                                                                                                                                                                                                                                                          |
| `ENGAGEMENT_UPDATED`      | Ett befintligt engagemang uppdaterades. Det gäller även en rättning med samma version, och varje engagemang i ett objekt som ett maskerat meddelande gäller, också hos kunder som inte finns i meddelandet ([§3.5]).                                                                     |
| `ENGAGEMENT_REMOVED`      | Objektet raderades, eller kunden är inte längre part i det                                                                                                                                                                                                                               |
| `STALE_MESSAGE_IGNORED`   | Meddelandet var äldre än det lagrade och ändrade ingenting                                                                                                                                                                                                                               |
| `PROTECTION_CHANGED`      | Kundens effektiva skyddsnivå ändrades ([§5.4]). Den nya nivån står i raden.                                                                                                                                                                                                              |
| `CONTACT_REMOVED`         | En kontaktpersons rader hos kunden raderades, eftersom parten raderades ([§5.3]). Raden har kundens partyId, inte kontaktpersonens, och kontaktradens källa i `source`, som är `REST` för en kontaktperson från REST. En kund som förlorar rader från flera källor får en rad per källa. |
| `PROFILE_UPDATED`         | Företagsprofilen skrevs av ändringskön eller den nattliga kontrollen ([§5.5])                                                                                                                                                                                                            |
| `PROFILE_NOT_FOUND`       | LegalEntity känner inte företaget som ändringskön angav, och profilen lämnades orörd ([§5.5])                                                                                                                                                                                            |
| `NAME_ADDRESS_FILLED`     | Den nattliga kontrollen fyllde i namn och adress från Citizen för en privatkund, eller namn och adresser från LegalEntity för en företagskund, som saknade dem ([§5.4])                                                                                                                  |
| `CITIZEN_ADDRESS_UPDATED` | Den nattliga kontrollen eller ändringskön ersatte eller raderade en privatkunds adress från Citizen, eftersom Citizens adress hade ändrats ([§5.4])                                                                                                                                      |
| `CONTACT_PERSON_CREATED`  | En kontaktperson lades till via REST ([§5.3]). Raden har kundens partyId och `performed_by`.                                                                                                                                                                                             |
| `CONTACT_PERSON_UPDATED`  | En kontaktperson från REST ändrades                                                                                                                                                                                                                                                      |
| `CONTACT_PERSON_DELETED`  | En kontaktperson från REST raderades                                                                                                                                                                                                                                                     |
| `CONTACT_SETTING_UPDATED` | Kundens kontaktinställning från ContactSettings skapades eller ändrades ([§5.6])                                                                                                                                                                                                         |
| `CONTACT_SETTING_DELETED` | Kundens kontaktinställning från ContactSettings togs bort ([§5.6])                                                                                                                                                                                                                       |
| `LABEL_ADDED`             | Kunden fick en etikett via REST ([§5.7]). Raden har etikettens id i `object_id` och anroparen i `performed_by`.                                                                                                                                                                          |
| `LABEL_REMOVED`           | En etikett togs bort från kunden, eller raderades för alla kunder ([§5.7]). Raden har etikettens id i `object_id` och anroparen i `performed_by`.                                                                                                                                        |
| `NOTE_CREATED`            | En notering skapades via REST ([§6.1]). Raden har noteringens id i `object_id` och anroparen i `performed_by`.                                                                                                                                                                           |
| `NOTE_UPDATED`            | En notering ändrades via REST. Raden har noteringens id i `object_id` och anroparen i `performed_by`.                                                                                                                                                                                    |
| `NOTE_DELETED`            | En notering raderades via REST. Raden har noteringens id i `object_id` och anroparen i `performed_by`.                                                                                                                                                                                   |
| `NOTE_ATTACHMENT_ADDED`   | En notering fick en bilaga via REST ([beslut 79]). Raden har bilagans id i `object_id` och anroparen i `performed_by`.                                                                                                                                                                   |
| `NOTE_ATTACHMENT_DELETED` | En bilaga raderades via REST. Raden har bilagans id i `object_id` och anroparen i `performed_by`.                                                                                                                                                                                        |

Noteringens ämne och text loggas aldrig, och inte heller en bilagas filnamn eller innehåll. En notering som
raderas med kunden ger ingen egen rad, eftersom `CUSTOMER_DELETED` täcker den, och en bilaga som raderas med sin
notering eller kund ger ingen egen rad.

Ändringar i `registry_person` loggas inte, eftersom raden inte hör till någon kund. En kunds egen nivå loggas som
`PROTECTION_CHANGED`, också när den ändras för att personens rad har ändrats ([§5.4]). En ny kund får
`PROTECTION_CHANGED` med sin första nivå, när den inte är `NONE`, utöver `CUSTOMER_CREATED`.

Rader från REST har kanalen `REST`, anropets `request_id` och anroparen i `performed_by`. När en notering skapar,
ändrar nivån för eller raderar den kund som anropet gäller, har `CUSTOMER_CREATED`, `PROTECTION_CHANGED` och
`CUSTOMER_DELETED` inget objekt-id, eftersom raderna gäller kunden och inte noteringen.

En kund som meddelandet eller anropet inte gäller, men vars nivå ändras för att personens rad har ändrats, får
`PROTECTION_CHANGED` med kanalen och `message_id` eller `request_id`, men utan källa, objekttyp, objekt-id, operation,
version och `performed_by`. Det gäller t.ex. personens kund i en annan kommun, eller en enskild firma vars ägare är part
i ett ärende. Annars skulle kundens tekniska logg visa en annan kunds ärende, källa och handläggare, också för en annan
kommun genom API:et för den tekniska loggen ([beslut 90]).

`CONTACT_REMOVED` gäller också en annan kund än den som meddelandet eller anropet gäller. Raden har kanalen,
`message_id` eller `request_id` och kontaktradens källa, men inte objekttyp, objekt-id, operation, version och
`performed_by`, av samma skäl.

Alla rader från ett meddelande med `object.restricted = true` får `restricted = true`, också `STALE_MESSAGE_IGNORED`.
API:t lämnar inte ut `sourceVersion` för dem, eftersom versionen ökar vid varje ändring av objektet och skulle visa hur
ofta någon arbetar med det ([beslut 124]). Värdet sparas ändå i `source_version` för felsökning i databasen, och det
lämnas inte ut när begränsningen har hävts.

Vid `UPDATE` skrivs `STALE_MESSAGE_IGNORED` för meddelandets kundparter. En `DELETE` för `ERRAND`, `ASSET`,
`CONTRACT` och `INVOICE` saknar parter, så där skrivs det för de kunder som har engagemang i objektet. Ett
`CUSTOMER DELETE` har kunden som enda part. Ett inaktuellt `CONTACT_SETTING`-meddelande ger `STALE_MESSAGE_IGNORED`
för kunden, om personen är kund ([§5.6]).

Rader från ändringskön har kanalen `MESSAGE` och meddelandets id, men ingen källa, objekttyp, operation eller version.
Rader från den nattliga kontrollen har kanalen `SCHEDULER` och inget av dem ([§5.5]).

Meddelanden som dead-letteras syns inte här ([§3.7]). Ett meddelande där ingen part kunde knytas till ett partyId ger
ingen rad, eftersom loggen förs per kund.

## 8.2 Radering av den tekniska loggen

Den tekniska loggen gallras efter en lagringstid ([beslut 60]). Den raderas inte med kunden ([beslut 11]).

- `TechnicalLogRetentionScheduler` (`@Dept44Scheduled` med ShedLock) körs varje natt och raderar rader vars `created`
  är äldre än `technical-log.retention` via `idx_technical_log_created`. Lagringstiden binds som `java.time.Period`
  (förval `P5Y`), och gränsen räknas i klockans zon som `ZonedDateTime.now(clock).minus(retention)`, eftersom ett
  `Period` med år inte går att dra från ett `Instant`. Gränsen får zonens förskjutning den dag den hamnar på. Antalet
  raderade rader loggas på INFO, eller på WARN med antalet som hann raderas när en batch misslyckas.
- Rader kan också raderas via REST ([§6.1]):
  - `DELETE /{municipalityId}/customers/{partyId}/technical-log` raderar partens rader, och med `createdBefore` bara de
    som är äldre. Det används t.ex. för en enskild persons begäran enligt GDPR ([beslut 29]), också när kunden redan är
    raderad.
  - `DELETE /{municipalityId}/technical-log?createdBefore=` raderar kommunens rader som är äldre än `createdBefore`,
    som krävs. Kommunens logg har ingen `GET`, eftersom loggen läses per kund ([beslut 99]).
  - `createdBefore` är en tidpunkt med zon enligt ISO 8601 och får inte ligga i framtiden, annars blir svaret 400. Ett
    tomt `createdBefore` ger också 400, så att det inte raderar alla partens rader som ett utelämnat gör.
- Varje radering via REST loggas på INFO i applikationsloggen med anroparen från `X-Sent-By`, `createdBefore`, om den
  gällde en part och antalet raderade rader. Stoppas raderingen av ett fel loggas den på WARN med samma uppgifter och
  antalet rader som hann raderas. partyId:t loggas aldrig, så raderingen går att spåra utan att den raderade personen
  pekas ut.
- Båda raderar i batchar om `technical-log.delete-batch-size` (förval 1 000) med `LIMIT` och en transaktion per batch,
  så att låsen hålls korta. Varje batch körs med `DeadlockRetry` ([§3.6]). En batch som misslyckas stoppar raderingen,
  och de tidigare batcharna förblir raderade.
- Partens rader läses via `idx_technical_log_municipality_id_party_id_created` och kommunens via
  `idx_technical_log_municipality_id_created` ([§4.3]). Varje batch börjar då vid den äldsta raden som är kvar, så att
  en batch inte läser om de rader som är nyare än `createdBefore`.

Inget annat gallras efter en lagringstid, utom tombstones för `CUSTOMER`:

- Historik och kontakter följer sina engagemang och sin kund. Undantaget är en kontaktpersons rader från källornas
  objekt, som också raderas när parten raderas, även automatiskt. Funktionärernas rader och kontaktpersonerna från
  REST raderas bara när parten raderas med `CUSTOMER DELETE` eller via REST ([§5.3]).
- En kund som inte har något kvar raderas av den nattliga kontrollen ([§3.6], [§5.4]).
- En persons rad i `registry_person` raderas av den nattliga kontrollen när varken någon kund eller någon kontaktrad
  pekar på den ([§5.4]).
- En persons rad i `contact_setting` följer ContactSettings och raderas när inställningen tas bort där, eller när
  personen raderas med `CUSTOMER DELETE` eller via REST ([§5.6]).
- Tombstones i `source_object` sparas för alltid ([beslut 12]). Undantaget är tombstones för `CUSTOMER`, som innehåller
  partyId. De uppstår när kunden raderas med `CUSTOMER DELETE` eller via REST, och den nattliga kontrollen gallrar dem
  efter 30 dagar ([§3.6], [beslut 101]).

[§3.6]: 03-meddelanden.md#36-kundradering
[§3.7]: 03-meddelanden.md#37-felhantering
[§4.3]: 04-datamodell.md#43-tabellerna
[§5.4]: 05-synlighet-och-kunddata.md#54-skyddad-identitet
[beslut 11]: 00-beslutslogg.md#beslut-11-den-tekniska-loggen-har-ingen-fk-till-kunden
[beslut 12]: 00-beslutslogg.md#beslut-12-versionsvakt-i-ett-register-per-källobjekt
[§5.3]: 05-synlighet-och-kunddata.md#53-kunder-kontaktpersoner-och-kontaktuppgifter
[§5.5]: 05-synlighet-och-kunddata.md#55-företagsuppgifter
[beslut 60]: 00-beslutslogg.md#beslut-60-den-tekniska-loggen-gallras-efter-en-lagringstid
[§5.6]: 05-synlighet-och-kunddata.md#56-kontaktinställningar
[§5.7]: 05-synlighet-och-kunddata.md#57-etiketter
[§6.1]: 06-rest-api.md#61-endpoints
[beslut 29]: 00-beslutslogg.md#beslut-29-den-tekniska-loggen-raderas-inte-automatiskt-vid-gdpr-radering
[beslut 79]: 00-beslutslogg.md#beslut-79-noteringarnas-bilagor-lagras-i-databasen
[beslut 90]: 00-beslutslogg.md#beslut-90-folkbokföringens-status-lagras-en-gång-per-person
[beslut 99]: 00-beslutslogg.md#beslut-99-api-designen-följer-rest-på-nivå-2
[beslut 101]: 00-beslutslogg.md#beslut-101-en-raderad-kund-får-en-tombstone-i-30-dagar
[§3.5]: 03-meddelanden.md#35-tillämpning
[beslut 124]: 00-beslutslogg.md#beslut-124-begränsade-ärenden-i-sm-publiceras-maskerade

