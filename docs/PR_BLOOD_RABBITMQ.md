## Import des événements de collecte

Cette PR ajoute au service Blood Donation un consommateur du contrat
`HealthEventPublished` enrichi dans la branche Event & Volunteer. Sa queue
dédiée est liée à `medilink.events`. Un événement BLOOD_DONATION crée une
campagne planifiée avec une référence externe. Inbox et campagne partagent une
transaction H2. Les campagnes manuelles et le client Medical Record restent utilisables.

Les 9 tests Maven ont passé, dont le test de messages invalides avec un broker
RabbitMQ Testcontainers. Le scénario entre processus a aussi vérifié les
redélivraisons et le redémarrage sur H2 persistante.

À examiner ensemble avant fusion : politique de troncature des descriptions,
réconciliation des publications v1 historiques et traitement des annulations.
