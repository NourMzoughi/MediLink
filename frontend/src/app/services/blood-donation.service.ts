import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { environment } from '../../environments/environment';

export type TypeCampagne = 'DON_DE_SANG' | 'VACCINATION' | 'DEPISTAGE' | 'SENSIBILISATION';
export type StatutCampagne = 'PLANIFIEE' | 'EN_COURS' | 'TERMINEE' | 'ANNULEE';
export type StatutDon = 'PLANIFIE' | 'EFFECTUE' | 'ANNULE' | 'REJETE';
export type GroupeSanguin = 'A_POSITIF' | 'A_NEGATIF' | 'B_POSITIF' | 'B_NEGATIF' | 'AB_POSITIF' | 'AB_NEGATIF' | 'O_POSITIF' | 'O_NEGATIF';

export interface CampagneInput {
  titre: string;
  description?: string;
  type: TypeCampagne;
  lieu: string;
  dateDebut: string;
  dateFin: string;
  objectifDons?: number | null;
}
export interface Campagne extends CampagneInput { id: number; statut: StatutCampagne; sourceEventId: number | null; }
export interface DonInput { donneurId: number | null; groupeSanguin: GroupeSanguin; quantiteMl: number | null; }
export interface Don extends DonInput { id: number; dateDon: string; statut: StatutDon; }
export interface Progression { campagneId: number; titre: string; objectifDons: number | null; donsEffectues: number; pourcentage: number | null; }
export interface AnalyseStocks { moteur: string; analyse: string; alertes: string[]; statistiques: Record<string, number>; genereLe: string; }
export interface Eligibilite { donneurId: number; eligible: boolean; dernierDon?: string; prochaineDatePossible?: string; message?: string; }

@Injectable({ providedIn: 'root' })
export class BloodDonationService {
  private readonly api = environment.gateway + '/api';
  constructor(private http: HttpClient) {}

  campagnes() { return this.http.get<Campagne[]>(this.api + '/campagnes'); }
  saveCampagne(body: CampagneInput, id?: number) {
    return id ? this.http.put<Campagne>(this.api + '/campagnes/' + id, body) : this.http.post<Campagne>(this.api + '/campagnes', body);
  }
  statutCampagne(id: number, statut: StatutCampagne) {
    return this.http.patch<Campagne>(this.api + '/campagnes/' + id + '/statut', null, { params: { statut } });
  }
  deleteCampagne(id: number) { return this.http.delete(this.api + '/campagnes/' + id); }
  progression(id: number) { return this.http.get<Progression>(this.api + '/campagnes/' + id + '/progression'); }
  donsCampagne(id: number) { return this.http.get<Don[]>(this.api + '/campagnes/' + id + '/dons'); }
  enregistrerDon(campagneId: number, body: DonInput) { return this.http.post<Don>(this.api + '/campagnes/' + campagneId + '/dons', body); }

  statutDon(id: number, statut: StatutDon) { return this.http.patch<Don>(this.api + '/dons/' + id + '/statut', null, { params: { statut } }); }
  deleteDon(id: number) { return this.http.delete(this.api + '/dons/' + id); }
  donsDonneur(donneurId: number) { return this.http.get<Don[]>(this.api + '/dons/donneur/' + donneurId); }
  eligibilite(donneurId: number) { return this.http.get<Eligibilite>(this.api + '/dons/donneur/' + donneurId + '/eligibilite'); }
  analyseIa() { return this.http.get<AnalyseStocks>(this.api + '/dons/analyse-ia'); }
  statistiques() { return this.http.get<Record<GroupeSanguin, number>>(this.api + '/dons/statistiques'); }
}
