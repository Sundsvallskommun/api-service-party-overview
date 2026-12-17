# 1. Översikt

Del av [arkitekturen för party-overview](README.md).

```mermaid
flowchart LR
    SM[SupportManagement] -->|outbox + relay| EX((api-fabriken.<br/>crm-object))
    PA[party-assets] -->|outbox + relay| EX
    CT[contract] -->|outbox + relay| EX
    CD[Casedata] -->|outbox + relay| EX
    CS[ContactSettings] -->|outbox + relay| EX
    BR[ByggR] -->|hämtas var 15:e minut| BI[byggr-integrator]
    BI -->|outbox + relay| EX
    BI -->|personnummer → partyId| PTY[api-service-party]
    RD[Raindance] -->|läses varje natt| IC[invoice-cache]
    IC -->|outbox + relay| EX
    IC -->|personnummer → partyId| PTY
    EX --> Q[[api-fabriken.party-overview.<br/>crm-object]]
    Q --> PO[party-overview]
    QREG[[ändringskö för företag och personer]] -->|företag och personer som ändrats| PO
    PO --> DB[(MariaDB)]
    PO -->|sökindex via kö + relay| OS[(OpenSearch)]
    PO -->|personnummer → partyId; skyddsstatus; partytyp, namn/adress när REST skapar kunden| CIT[Citizen]
    PO -->|organisationsnummer → partyId; företagsprofil; partytyp, namn/adress när REST skapar kunden| LE[LegalEntity]
    FE[Kundvy, frontend] -->|REST| PO
    FE -->|detaljer om ett objekt| SM
    FE -->|detaljer om ett objekt| PA
    FE -->|detaljer om ett objekt| CT
    FE -->|detaljer om ett objekt| CD
    FE -->|detaljer om ett objekt| IC
```

|      Del       |                                                                                                                                                Ansvar                                                                                                                                                |
|----------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Publicerare    | Äger sina objekt. Varje ändring publiceras som hela objektets tillstånd (`UPDATE`) eller som `DELETE`. Kan publicera om allt (grundladdning). byggr-integrator äger inte ärendena utan hämtar dem ur ByggR ([§11.7]), och invoice-cache äger inte fakturorna utan hämtar dem ur Raindance ([§11.8]). |
| RabbitMQ       | En gemensam exchange för alla källor, med en kö för party-overview, och en kö för ändringar av företag och personer. Varje kö har en dead letter-kö. Topologin deklareras i rabbitmq-topology-repot ([beslut 112]).                                                                                  |
| party-overview | Gör upsert av kunder och engagemang, för historik och teknisk logg, äger noteringarna, kontaktpersonerna som läggs till via REST och etiketterna och exponerar kundvyn via REST.                                                                                                                     |
| OpenSearch     | Sökindex för fritextsökning bland kunderna. MariaDB är master, och indexet kan alltid byggas om därifrån.                                                                                                                                                                                            |
| Frontend       | Bygger kundvyn från party-overview och hämtar detaljer om ett objekt från källsystemet med `source` och `objectId`. ByggR-ärenden visas utan detaljer tills vidare ([beslut 88]).                                                                                                                    |

[§11.7]: 11-publicerare.md#117-byggr-via-byggr-integrator-errand-källan-byggr
[beslut 88]: 00-beslutslogg.md#beslut-88-byggr-ärenden-visas-utan-detaljer-tills-vidare
[§11.8]: 11-publicerare.md#118-invoice-cache-invoice
[beslut 112]: 00-beslutslogg.md#beslut-112-en-gemensam-exchange-för-alla-källor

