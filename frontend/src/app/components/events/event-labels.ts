export const statusLabels: Record<string, string> = {
  DRAFT: 'Brouillon', PUBLISHED: 'Publié', CANCELLED: 'Annulé', PENDING: 'En attente',
  CONFIRMED: 'Confirmé', ACCEPTED: 'Accepté', REJECTED: 'Refusé', COMPLETED: 'Terminé'
};

export const eventTypes: Record<string, string> = {
  AWARENESS: 'Sensibilisation', SCREENING: 'Dépistage', BLOOD_DONATION: 'Don de sang',
  CONFERENCE: 'Conférence', WORKSHOP: 'Atelier', OTHER: 'Autre'
};

export function registrationLabel(status?: string): string {
  return status === 'PENDING' ? 'Inscription en attente' : status === 'CONFIRMED' ? 'Déjà inscrit' : "S'inscrire";
}

export function applicationLabel(status?: string): string {
  return status === 'PENDING' ? 'Candidature envoyée' : status === 'ACCEPTED' ? 'Candidature acceptée'
    : status === 'REJECTED' ? 'Candidature refusée' : 'Postuler';
}
