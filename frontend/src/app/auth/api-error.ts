import { HttpErrorResponse } from '@angular/common/http';
export function apiError(error: unknown): string {
  if (!(error instanceof HttpErrorResponse)) return 'Une erreur est survenue. Réessayez.';
  switch (error.status) {
    case 401: return 'Votre session a expiré. Connectez-vous à nouveau.';
    case 403: return 'Accès interdit pour votre profil.';
    case 404: return 'La ressource demandée est introuvable.';
    case 409: {
      const message = typeof error.error?.message === 'string' ? error.error.message : '';
      if (message.includes('déjà inscrit')) return 'Vous êtes déjà inscrit.';
      if (message.includes('déjà candidat')) return 'Vous avez déjà postulé.';
      if (message.includes('Capacité maximale')) return 'Événement complet.';
      if (message.includes('Nombre maximal de bénévoles')) return 'Mission complète.';
      return message || 'Conflit métier. Vérifiez le statut et les capacités.';
    }
    case 400: return 'Données invalides. Vérifiez les champs, les dates et les conditions métier.';
    default: return 'Service indisponible. Réessayez ultérieurement.';
  }
}
