# HealthEventPublished v1

Exchange topic durable `medilink.events`. Clé `medilink.event-volunteer.health-event.published.v1`.
Le relais envoie un document JSON UTF-8 persistant après le commit PostgreSQL et
attend un publisher confirm avec routage obligatoire. Livraison au moins une fois.

Exemple lu dans la colonne `event_outbox.payload` lors de la validation locale.

```json
{
  "eventId": "4e192170-d1c9-4413-b314-c88aefe2b5a7",
  "eventType": "HealthEventPublished",
  "occurredAt": "2026-12-01T14:06:05.870550300Z",
  "schemaVersion": 1,
  "healthEventId": 6,
  "healthEvent": {
    "type": "BLOOD_DONATION",
    "title": "Collecte fictive c9f40d44",
    "description": "Collecte universitaire fictive",
    "city": "Tunis",
    "location": "Centre fictif",
    "startDate": "2026-12-09T15:06:05",
    "endDate": "2026-12-09T18:06:05",
    "capacity": 24,
    "organizerId": 1001
  }
}
```

`eventId` identifie le message (UUID). `healthEventId` est l’identifiant numérique
du métier. `occurredAt` est un instant UTC. Le champ additionnel `healthEvent`
est une photographie prise à la publication. Ses dates sont locales et sans
décalage. Les textes optionnels peuvent être nuls ou absents. `capacity` limite
les inscriptions, `organizerId` référence le service Utilisateur.

La structure et la clé des anciens messages sont conservées. Les lecteurs v1
doivent ignorer les propriétés inconnues. Les anciens messages déjà sérialisés
ne contiennent pas la photographie. Blood les route en DLQ pour réconciliation.
La compatibilité du véritable lecteur Forum reste à vérifier avec son équipe.
Chaque lecteur lie sa propre queue à l’exchange. Le futur Forum ne doit pas
consommer la queue Blood ou la queue de démonstration.
