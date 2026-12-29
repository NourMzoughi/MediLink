import { registrationLabel, applicationLabel, statusLabels, eventTypes } from './event-labels';

describe('Event labels', () => {
  it('reflects registration transitions', () => {
    expect(registrationLabel()).toBe("S'inscrire");
    expect(registrationLabel('CANCELLED')).toBe("S'inscrire");
    expect(registrationLabel('PENDING')).toBe('Inscription en attente');
    expect(registrationLabel('CONFIRMED')).toBe('Déjà inscrit');
  });
  it('reflects application transitions including rejection', () => {
    expect(applicationLabel()).toBe('Postuler');
    expect(applicationLabel('CANCELLED')).toBe('Postuler');
    expect(applicationLabel('PENDING')).toBe('Candidature envoyée');
    expect(applicationLabel('ACCEPTED')).toBe('Candidature acceptée');
    expect(applicationLabel('REJECTED')).toBe('Candidature refusée');
  });
  it('covers the backend enums', () => {
    expect(Object.keys(eventTypes).length).toBe(6);
    expect(Object.keys(statusLabels).length).toBe(8);
  });
});
