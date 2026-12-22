# 2. Principer och regler

Del av [arkitekturen för party-overview](README.md).

1. **Envelope-data, inte detaljer.** party-overview lagrar det som behövs för att lista och känna igen ett objekt: id i
   källsystemet, referens, typ, titel, status, datum, namespace och parter. Allt annat hämtas från källan.
2. **Inga personnummer eller organisationsnummer.** De lagras inte i någon tabell, skrivs inte till någon logg och
   hamnar inte i något undantagsmeddelande. Även partyId räknas som personuppgift i applikationsloggar, enligt
   `dept44/docs/pii-logging-policy.md`. Undantaget är den kund eller person som ger ett fel i den nattliga kontrollen
   ([beslut 122]). partyId står i sökvägar, både i API:t och mot Citizen och LegalEntity, och
   därför är dept44:s PII-maskning påslagen med alla kategorier ([§12]). Alla anrop till Citizen och LegalEntity
   undantas från payload-loggen ([§7.1], [beslut 94]).
3. **Källan är master.** Meddelanden innehåller alltid hela tillståndet, och party-overview gör upsert. party-overview
   äger bara noteringarna, kontaktpersonerna som läggs till via REST, etiketterna och konfigurationen av partsroller.
4. **Allt som hör till en kund raderas med kunden.** Det gäller både via JPA och via `DELETE FROM customer` direkt i
   databasen, eftersom varje FK under `customer` har `on delete cascade`. Undantagen saknar FK. Den tekniska loggen
   raderas för sig ([§8.2]), och sökindexets kö töms av relayn ([§6.2]). Versionsregistrets rader för `CUSTOMER` blir
   tombstones när kunden raderas med `CUSTOMER DELETE` eller via REST, och den nattliga kontrollen gallrar dem efter 30
   dagar ([§3.6], [beslut 101]). Registrets övriga rader innehåller inga kunduppgifter ([§4.3]). Tjänsten raderar
   personens kontaktrader hos andra kunder via `party_id` ([§5.3]). `registry_person` hör inte till någon kund och
   rensas av den nattliga kontrollen ([§5.4]). `contact_setting` hör inte heller till någon kund. Raden följer
   ContactSettings och raderas också när personen raderas med `CUSTOMER DELETE` eller via REST ([§5.6]). Vid en
   radering direkt i databasen raderas personens rader i den tekniska loggen, i versionsregistret för `CUSTOMER`, som
   kontaktrad hos andra kunder och i `contact_setting` för sig, på partyId, och README beskriver hur. Etiketterna i
   `label` hör inte heller till någon kund. Kundens referenser till dem i `customer_label` raderas med kunden och med
   etiketten ([§5.7]).
5. **Spårbarhet.** Varje tabell har `created`, och de tabeller vars rader ändras har också `modified`, så att kandidater
   för gallring kan väljas ut. Undantagen är kanaltabellerna, vars rader raderas med sin förälder, och ramverkens
   tabeller ([beslut 77]). Noteringar och kontaktpersoner från REST har
   `created_by`/`modified_by`, och noteringarnas bilagor, partsroller, etiketter och kundens etiketter `created_by`.
   För andra ändringar via REST står anroparen i den tekniska loggens `performed_by`. Varje ändring av en kund, dess
   engagemang eller dess noteringar, vare sig den kom via meddelande, REST, ändringskön eller ett schemalagt jobb, syns
   i den tekniska loggen med id:t på meddelandet eller anropet bakom den ([beslut 47]). Noteringar har dessutom en egen
   historik.
6. **Skyddad identitet syns alltid.** Uppgifterna om en kund eller kontaktperson med skyddade personuppgifter sparas,
   och skyddsnivån visas i varje svar och varje sökträff, så att konsumenten kan pröva ett utlämnande ([§5.4]).
7. **Ingen över-engineering.** Det finns en lyssnarklass för källornas kö och en för ändringskön, en tabell för alla
   engagemangstyper och inga generiska ramverk. Kod, kommentarer och javadoc beskriver vad koden gör, inte hur den kom
   till.

[§3.6]: 03-meddelanden.md#36-kundradering
[§4.3]: 04-datamodell.md#43-tabellerna
[§6.2]: 06-rest-api.md#62-kundsökning-opensearch
[§8.2]: 08-teknisk-logg.md#82-radering-av-den-tekniska-loggen
[§12]: 12-drift.md
[§5.4]: 05-synlighet-och-kunddata.md#54-skyddad-identitet
[beslut 47]: 00-beslutslogg.md#beslut-47-meddelandets-id-finns-bara-i-den-tekniska-loggen
[§7.1]: 07-integrationer.md#71-uppslag-av-partyid
[§5.3]: 05-synlighet-och-kunddata.md#53-kunder-kontaktpersoner-och-kontaktuppgifter
[§5.6]: 05-synlighet-och-kunddata.md#56-kontaktinställningar
[§5.7]: 05-synlighet-och-kunddata.md#57-etiketter
[beslut 77]: 00-beslutslogg.md#beslut-77-alla-tabeller-har-tidsstämplar-för-gallring
[beslut 94]: 00-beslutslogg.md#beslut-94-alla-anrop-till-citizen-och-legalentity-undantas-från-payload-loggen
[beslut 101]: 00-beslutslogg.md#beslut-101-en-raderad-kund-får-en-tombstone-i-30-dagar
[beslut 122]: 00-beslutslogg.md#beslut-122-den-nattliga-kontrollen-namnger-den-kund-eller-person-som-ger-ett-fel

