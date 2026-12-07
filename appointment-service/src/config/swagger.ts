export const swaggerDocument = {
  openapi: '3.0.3',
  info: {
    title: 'RDV & Consultation Microservice API',
    version: '1.0.0',
    description:
      'Microservice de gestion des Rendez-vous, Questionnaires Pré-Consultation, Consultations Médicales et Disponibilités (MySQL + RabbitMQ + Eureka).'
  },
  servers: [
    {
      url: 'http://localhost:8090',
      description: 'Serveur local du microservice'
    }
  ],
  tags: [
    { name: 'Health', description: 'Statut du microservice (Eureka)' },
    { name: 'Appointments', description: 'Rendez-vous & Questionnaire pré-consultation (Appointment + AppointmentForm)' },
    { name: 'Consultations', description: 'Bilans médicaux & ordonnances (Consultation)' },
    { name: 'Availabilities', description: 'Créneaux de disponibilité des médecins (DoctorAvailability)' }
  ],
  paths: {
    '/health': {
      get: {
        tags: ['Health'],
        summary: 'Vérifier l’état de santé du microservice',
        responses: {
          '200': {
            description: 'Service UP'
          }
        }
      }
    },
    '/api/appointments': {
      get: {
        tags: ['Appointments'],
        summary: 'Lister les rendez-vous (avec formulaire et consultation)',
        parameters: [
          {
            name: 'doctorId',
            in: 'query',
            required: false,
            schema: { type: 'integer' },
            description: 'Filtrer par ID du médecin'
          },
          {
            name: 'patientId',
            in: 'query',
            required: false,
            schema: { type: 'integer' },
            description: 'Filtrer par ID du patient'
          },
          {
            name: 'status',
            in: 'query',
            required: false,
            schema: {
              type: 'string',
              enum: ['PENDING', 'CONFIRMED', 'CANCELLED', 'COMPLETED']
            },
            description: 'Filtrer par statut'
          }
        ],
        responses: {
          '200': {
            description: 'Liste des rendez-vous récupérée'
          }
        }
      },
      post: {
        tags: ['Appointments'],
        summary: 'Réserver un rendez-vous + soumettre le questionnaire pré-consultation',
        requestBody: {
          required: true,
          content: {
            'application/json': {
              schema: { $ref: '#/components/schemas/CreateAppointmentRequest' }
            }
          }
        },
        responses: {
          '201': { description: 'Rendez-vous et formulaire créés (événement RabbitMQ publié)' },
          '400': { description: 'Champs obligatoires manquants' },
          '500': { description: 'Erreur serveur / base de données' }
        }
      }
    },
    '/api/appointments/{id}': {
      get: {
        tags: ['Appointments'],
        summary: 'Obtenir un rendez-vous par son ID',
        parameters: [
          {
            name: 'id',
            in: 'path',
            required: true,
            schema: { type: 'integer' }
          }
        ],
        responses: {
          '200': { description: 'Rendez-vous trouvé' },
          '404': { description: 'Rendez-vous introuvable' }
        }
      },
      put: {
        tags: ['Appointments'],
        summary: 'Modifier un rendez-vous et son questionnaire (si PENDING ou CONFIRMED)',
        parameters: [
          {
            name: 'id',
            in: 'path',
            required: true,
            schema: { type: 'integer' }
          }
        ],
        requestBody: {
          required: true,
          content: {
            'application/json': {
              schema: { $ref: '#/components/schemas/CreateAppointmentRequest' }
            }
          }
        },
        responses: {
          '200': { description: 'Rendez-vous mis à jour (événement RabbitMQ publié)' },
          '400': { description: 'Modification impossible (RDV terminé ou annulé)' },
          '404': { description: 'Rendez-vous introuvable' }
        }
      },
      delete: {
        tags: ['Appointments'],
        summary: 'Supprimer / annuler définitivement un rendez-vous',
        parameters: [
          {
            name: 'id',
            in: 'path',
            required: true,
            schema: { type: 'integer' }
          }
        ],
        responses: {
          '200': { description: 'Rendez-vous supprimé' },
          '404': { description: 'Rendez-vous introuvable' }
        }
      }
    },
    '/api/appointments/{id}/status': {
      patch: {
        tags: ['Appointments'],
        summary: 'Mettre à jour le statut d’un rendez-vous',
        parameters: [
          {
            name: 'id',
            in: 'path',
            required: true,
            schema: { type: 'integer' }
          }
        ],
        requestBody: {
          required: true,
          content: {
            'application/json': {
              schema: {
                type: 'object',
                required: ['status'],
                properties: {
                  status: {
                    type: 'string',
                    enum: ['PENDING', 'CONFIRMED', 'CANCELLED', 'COMPLETED'],
                    example: 'CONFIRMED'
                  }
                }
              }
            }
          }
        },
        responses: {
          '200': { description: 'Statut mis à jour (événement RabbitMQ publié)' },
          '400': { description: 'Statut invalide' },
          '404': { description: 'Rendez-vous introuvable' }
        }
      }
    },
    '/api/consultations': {
      get: {
        tags: ['Consultations'],
        summary: 'Lister toutes les consultations',
        responses: {
          '200': { description: 'Liste des consultations' }
        }
      },
      post: {
        tags: ['Consultations'],
        summary: 'Enregistrer une consultation (passe le RDV à COMPLETED)',
        requestBody: {
          required: true,
          content: {
            'application/json': {
              schema: { $ref: '#/components/schemas/CreateConsultationRequest' }
            }
          }
        },
        responses: {
          '201': { description: 'Consultation enregistrée (événement RabbitMQ publié)' },
          '400': { description: 'Champs obligatoires manquants' },
          '500': { description: 'Erreur serveur ou consultation déjà existante' }
        }
      }
    },
    '/api/consultations/{id}': {
      put: {
        tags: ['Consultations'],
        summary: 'Modifier le bilan médical (diagnostic, observations, ordonnance)',
        parameters: [
          {
            name: 'id',
            in: 'path',
            required: true,
            schema: { type: 'integer' }
          }
        ],
        requestBody: {
          required: true,
          content: {
            'application/json': {
              schema: { $ref: '#/components/schemas/CreateConsultationRequest' }
            }
          }
        },
        responses: {
          '200': { description: 'Consultation mise à jour (événement RabbitMQ publié)' },
          '404': { description: 'Consultation introuvable' }
        }
      }
    },
    '/api/consultations/appointment/{appointmentId}': {
      get: {
        tags: ['Consultations'],
        summary: 'Obtenir la consultation liée à un rendez-vous',
        parameters: [
          {
            name: 'appointmentId',
            in: 'path',
            required: true,
            schema: { type: 'integer' }
          }
        ],
        responses: {
          '200': { description: 'Consultation trouvée' },
          '404': { description: 'Aucune consultation trouvée pour ce rendez-vous' }
        }
      }
    },
    '/api/availabilities': {
      get: {
        tags: ['Availabilities'],
        summary: 'Lister toutes les disponibilités des médecins',
        responses: {
          '200': { description: 'Liste des créneaux de disponibilité' }
        }
      },
      post: {
        tags: ['Availabilities'],
        summary: 'Créer ou mettre à jour un créneau de disponibilité pour un médecin',
        requestBody: {
          required: true,
          content: {
            'application/json': {
              schema: { $ref: '#/components/schemas/SetAvailabilityRequest' }
            }
          }
        },
        responses: {
          '200': { description: 'Disponibilité configurée' },
          '400': { description: 'Paramètres invalides' }
        }
      }
    },
    '/api/availabilities/doctor/{doctorId}': {
      get: {
        tags: ['Availabilities'],
        summary: 'Lister les disponibilités d’un médecin',
        parameters: [
          {
            name: 'doctorId',
            in: 'path',
            required: true,
            schema: { type: 'integer' }
          }
        ],
        responses: {
          '200': { description: 'Créneaux du médecin récupérés' }
        }
      }
    },
    '/api/availabilities/{id}': {
      delete: {
        tags: ['Availabilities'],
        summary: 'Supprimer un créneau de disponibilité',
        parameters: [
          {
            name: 'id',
            in: 'path',
            required: true,
            schema: { type: 'integer' }
          }
        ],
        responses: {
          '200': { description: 'Créneau supprimé' },
          '404': { description: 'Créneau introuvable' }
        }
      }
    }
  },
  components: {
    schemas: {
      CreateAppointmentRequest: {
        type: 'object',
        required: ['patientId', 'doctorId', 'appointmentDate', 'startTime', 'endTime', 'reason', 'formData'],
        properties: {
          patientId: { type: 'integer', example: 101 },
          doctorId: { type: 'integer', example: 1 },
          appointmentDate: { type: 'string', format: 'date', example: '2026-12-05' },
          startTime: { type: 'string', example: '10:00:00' },
          endTime: { type: 'string', example: '10:30:00' },
          reason: { type: 'string', example: 'Douleurs thoraciques et essoufflement' },
          formData: {
            type: 'object',
            required: ['symptoms', 'reasonForVisit'],
            properties: {
              symptoms: { type: 'string', example: 'Palpitations et fatigue depuis 3 jours' },
              allergies: { type: 'string', example: 'Pénicilline' },
              currentMedications: { type: 'string', example: 'Paracétamol 1g' },
              medicalHistory: { type: 'string', example: 'Hypertension artérielle' },
              reasonForVisit: { type: 'string', example: 'Contrôle cardiologique complet' }
            }
          }
        }
      },
      CreateConsultationRequest: {
        type: 'object',
        required: ['appointmentId', 'diagnosis', 'notes'],
        properties: {
          appointmentId: { type: 'integer', example: 1 },
          diagnosis: { type: 'string', example: 'Tachycardie sinusale bénigne' },
          notes: { type: 'string', example: 'Tension 120/80, ECG normal, repos conseillé.' },
          prescription: { type: 'string', example: 'Magnésium B6 - 1 comprimé/jour pendant 30 jours' }
        }
      },
      SetAvailabilityRequest: {
        type: 'object',
        required: ['doctorId', 'dayOfWeek', 'startTime', 'endTime'],
        properties: {
          doctorId: { type: 'integer', example: 1 },
          dayOfWeek: {
            type: 'string',
            enum: ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'],
            example: 'MONDAY'
          },
          startTime: { type: 'string', example: '08:30:00' },
          endTime: { type: 'string', example: '16:30:00' },
          isAvailable: { type: 'boolean', example: true }
        }
      }
    }
  }
};
