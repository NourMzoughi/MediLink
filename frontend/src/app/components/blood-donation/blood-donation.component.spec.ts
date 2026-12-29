import { of } from 'rxjs';
import { AuthService } from '../../auth/auth.service';
import { BloodDonationService, Campagne } from '../../services/blood-donation.service';
import { BloodDonationComponent } from './blood-donation.component';

describe('Blood Donation role-aware interface', () => {
  const campaign: Campagne = {id: 1, titre:'Collecte fictive', type:'DON_DE_SANG', lieu:'Tunis',
    dateDebut:'2030-01-01', dateFin:'2030-01-02', objectifDons:5, statut:'PLANIFIEE', sourceEventId:42};
  function component(role: string) {
    const api = jasmine.createSpyObj<BloodDonationService>('BloodDonationService',
      ['campagnes','progression','statistiques','donsCampagne','saveCampagne','enregistrerDon','analyseIa','eligibilite']);
    api.campagnes.and.returnValue(of([campaign]));
    api.progression.and.returnValue(of({campagneId:1,titre:campaign.titre,objectifDons:5,donsEffectues:0,pourcentage:0}));
    api.statistiques.and.returnValue(of({A_POSITIF:0,A_NEGATIF:0,B_POSITIF:0,B_NEGATIF:0,AB_POSITIF:0,AB_NEGATIF:0,O_POSITIF:0,O_NEGATIF:0}));
    api.donsCampagne.and.returnValue(of([]));
    const auth = {hasRole:(...roles:string[])=>roles.includes(role)} as unknown as AuthService;
    return {api, view:new BloodDonationComponent(api,auth)};
  }
  it('consults campaigns without requesting donor data for patient and volunteer',()=>{
    for (const role of ['PATIENT','VOLUNTEER']) {
      const {api,view}=component(role);
      view.ngOnInit();
      view.selectionner(campaign);
      view.nouvelleCampagne();
      expect(view.canReadDons).toBeFalse();
      expect(api.campagnes).toHaveBeenCalled();
      expect(api.statistiques).not.toHaveBeenCalled();
      expect(api.donsCampagne).not.toHaveBeenCalled();
      expect(view.formCampagneOuvert).toBeFalse();
    }
  });
  it('allows doctor to read donations but not open a creation form',()=>{
    const {api,view}=component('DOCTOR');
    view.ngOnInit();
    view.selectionner(campaign);
    view.nouvelleCampagne();
    expect(api.statistiques).toHaveBeenCalled();
    expect(api.donsCampagne).toHaveBeenCalledWith(1);
    expect(view.formCampagneOuvert).toBeFalse();
    view.enregistrerDon();
    expect(api.enregistrerDon).not.toHaveBeenCalled();
  });
  it('preserves admin campaign management',()=>{
    const {view}=component('ADMIN');
    view.nouvelleCampagne();
    expect(view.admin).toBeTrue();
    expect(view.formCampagneOuvert).toBeTrue();
  });
});
