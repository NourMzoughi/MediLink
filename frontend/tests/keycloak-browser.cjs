// Real browser E2E on the isolated demo only. Credentials and JWTs stay in memory.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { chromium } = require('playwright');
const config = Object.fromEntries(fs.readFileSync(path.join(__dirname, '../../docker/keycloak/.env'), 'utf8')
  .trim().split(/\r?\n/).map(line => line.split(/=(.*)/s).slice(0, 2)));
const app = 'http://localhost:4200';
const gateway = 'http://localhost:9000';
const issuer = 'http://localhost:8180/realms/medilink';
let stage = 'setup';
let currentToken;
const violations = [];
const pageErrors = [];
const unexpectedConsoleErrors = [];
let expectedHttpErrors = 0;
let refreshes = 0;

async function run() {
  const args = process.argv.includes('--parallel')
    ? ['--host-resolver-rules=MAP localhost:4200 localhost:14200, MAP localhost:9000 127.0.0.1:19000']
    : [];
  const browser = await chromium.launch({ headless: true, args });
  const page = await browser.newPage();
  await page.clock.install();
  page.on('request', request => {
    const target = new URL(request.url());
    const bearer = request.headers()['authorization'];
    if (bearer && !(target.origin === gateway && target.pathname.startsWith('/api/'))) violations.push(target.origin);
    if (bearer && target.origin === gateway) currentToken = bearer.slice(7);
    if (target.pathname.endsWith('/protocol/openid-connect/token') &&
        new URLSearchParams(request.postData() || '').get('grant_type') === 'refresh_token') refreshes++;
  });
  page.on('pageerror', () => pageErrors.push(stage));
  page.on('console', message => {
    if (message.type() !== 'error') return;
    if (/Failed to load resource.*(400|401|403|409)/i.test(message.text())) expectedHttpErrors++;
    else unexpectedConsoleErrors.push(stage);
  });
  const response = (method, pathname, action) => {
    const pending = page.waitForResponse(r => new URL(r.url()).origin === gateway &&
      new URL(r.url()).pathname === pathname && r.request().method() === method);
    return Promise.all([pending, action()]).then(([result]) => result);
  };
  const click = name => page.getByRole('button', {name, exact: true}).click();
  const tab = name => page.getByRole('navigation',{name:'Sections événements et bénévolat'}).getByRole('button',{name,exact:true}).click();
  const visible = locator => locator.waitFor({state:'visible',timeout:25000});
  const eventCard = title => page.locator('article.event-card').filter({hasText:title});
  const jwtClaims = () => JSON.parse(Buffer.from(currentToken.split('.')[1], 'base64url').toString('utf8'));
  async function bloodPermissions(role, title) {
    await page.goto(app+'/blood-donation');
    await visible(page.getByRole('heading',{name:'Campagnes',exact:true}));
    const row = page.locator('tr').filter({hasText:title});
    await visible(row);
    assert.equal(await page.getByRole('button',{name:/Nouvelle campagne/}).count(),role==='ADMIN'?1:0);
    await row.click();
    if (['ADMIN','DOCTOR'].includes(role)) {
      await visible(page.getByRole('heading',{name:'Dons · '+title}));
      await visible(page.getByRole('heading',{name:/Éligibilité d'un donneur/}));
      assert.equal(await page.getByRole('button',{name:/Enregistrer le don/}).count(),role==='ADMIN'?1:0);
    } else {
      assert.equal(await page.getByRole('heading',{name:/Dons ·/}).count(),0);
      assert.equal(await page.getByRole('heading',{name:/Éligibilité/}).count(),0);
      assert.equal(await page.getByRole('button',{name:/Analyse IA/}).count(),0);
    }
    console.log('PASS Blood UI',role);
  }
  async function login(role, route='/events') {
    stage = 'login ' + role;
    const navigation = await page.goto(app + route);
    if (process.argv.includes('--parallel') && new URL(navigation.url()).origin === app) {
      assert.equal((await navigation.serverAddr()).port, 14200);
    }
    await visible(page.locator('#username'));
    assert.equal(new URL(page.url()).origin, new URL(issuer).origin);
    await page.locator('#username').fill(role.toLowerCase()+'.medilink');
    await page.locator('#password').fill(config['DEMO_'+role+'_PASSWORD']);
    await page.locator('#kc-login').click();
    await page.waitForURL(app + route, {timeout:25000});
    await visible(page.getByRole('heading', {name:'Événements & bénévolat'}));
    await visible(page.locator('.user-name').filter({hasText:new RegExp(role,'i')}));
    assert.equal(jwtClaims().realm_access.roles.includes(role), true);
    await page.getByText('Mon compte',{exact:true}).click();
    await visible(page.locator('.user-menu').getByText(role.toLowerCase()+'.medilink',{exact:true}));
    await visible(page.locator('.user-menu').getByText(role.toLowerCase()+'@example.invalid',{exact:true}));
    await page.getByText('Mon compte',{exact:true}).click();
    assert.equal(await page.getByText('BUS PARTAGÉ (ASYNC)',{exact:true}).count(), role === 'ADMIN' ? 1 : 0);
    if(process.argv.includes('--event-advanced')){
      const headers={Authorization:'Bearer '+currentToken};
      for(const base of [gateway,'http://localhost:8087']){
        const list=await fetch(base+'/api/events/search?size=5',{headers});
        assert.equal(list.status,200);
        const rows=(await list.json()).content;
        if(role!=='ADMIN')assert.ok(rows.every(row=>row.status==='PUBLISHED'));
        const stats=await fetch(base+'/api/events/statistics',{headers});
        assert.equal(stats.status,role==='ADMIN'?200:403);
        const missions=await fetch(base+'/api/missions/search?size=5',{headers});
        assert.equal(missions.status,['ADMIN','VOLUNTEER'].includes(role)?200:403);
        const registrations=await fetch(base+'/api/registrations/search?size=5',{headers});
        assert.equal(registrations.status,role==='DOCTOR'?403:200);
        if(['PATIENT','VOLUNTEER'].includes(role)){
          const own=await fetch(base+'/api/registrations/search?userId=99999999',{headers});
          assert.equal((await own.json()).totalElements,0);
          const exports=await fetch(base+'/api/registrations/export?format=xlsx',{headers});
          assert.equal(exports.status,200);
          const bytes=Buffer.from(await exports.arrayBuffer());assert.equal(bytes.subarray(0,2).toString(),'PK');
        }
        const apps=await fetch(base+'/api/applications/search?size=5',{headers});
        assert.equal(apps.status,['ADMIN','VOLUNTEER'].includes(role)?200:403);
        if(role!=='ADMIN'){
          const drafts=await fetch(base+'/api/events/search?status=DRAFT',{headers});
          assert.equal((await drafts.json()).totalElements,0);
          assert.equal((await fetch(base+'/api/events/export',{headers})).status,403);
        }
        assert.equal((await fetch(base+'/api/events/search')).status,401);
      }
    }
    console.log('PASS', stage);
  }
  async function logout() {
    stage = 'logout';
    await click('Déconnexion');
    await page.waitForURL(app+'/signed-out', {timeout:25000});
    await visible(page.getByRole('button',{name:'Se connecter'}));
    assert.equal(await page.locator('app-sidebar').count(),0);
    console.log('PASS',stage);
  }
  try {
    await login('ADMIN');
    stage = 'Forum configuration and stack isolation';
    if (process.argv.includes('--parallel')) {
      const check = await response('GET','/api/events/search',()=>click('Actualiser'));
      assert.equal((await check.serverAddr()).port,19000);
    }
    const settings = await page.evaluate(async ({gateway, token}) => {
      const response = await fetch(gateway+'/api/forum/settings',{headers:{Authorization:'Bearer '+token}});
      return response.json();
    }, {gateway,token:currentToken});
    assert.equal(settings.configSource, 'config-server');
    assert.equal(settings.eventsEnabled, true);
    stage = 'responsive layout';
    await page.setViewportSize({width:390,height:844});
    const sidebarWidth = (await page.locator('.sidebar').boundingBox()).width;
    assert.ok(sidebarWidth<=390);
    if(process.argv.includes('--event-advanced'))assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));
    await page.setViewportSize({width:768,height:1024});
    assert.ok((await page.locator('.sidebar').boundingBox()).width<=768);
    if(process.argv.includes('--event-advanced'))assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));
    await page.setViewportSize({width:1280,height:720});
    console.log('PASS',stage);
    if(process.argv.includes('--event-advanced')){
      stage='ADMIN advanced search filters pagination exports';
      stage='ADMIN advanced keyword';
      await page.getByRole('textbox',{name:'Rechercher',exact:true}).fill('Atelier fictif');
      await click('Rechercher');
      await visible(page.getByText('8 résultat(s)',{exact:false}).first());
      stage='ADMIN advanced page size';
      assert.equal(await page.getByLabel('Taille de page').inputValue(),'10');
      await page.getByLabel('Taille de page').selectOption('5');
      await page.waitForURL(/size=5/);
      await visible(page.getByText('Page 1 / 2',{exact:false}));
      stage='ADMIN advanced next page';
      await click('Suivante');
      await visible(page.getByText('Page 2 / 2',{exact:false}));
      stage='ADMIN advanced reload page';
      await page.reload();
      await visible(page.getByText('Page 2 / 2',{exact:false}));
      assert.equal(await page.getByLabel('Taille de page').inputValue(),'5');
      stage='ADMIN advanced sorting';
      await page.getByLabel('Trier par').selectOption('title,asc');
      await click('Rechercher');
      await visible(page.getByText('Page 1 / 2',{exact:false}));
      stage='ADMIN advanced table view';
      await click('Tableau');
      await visible(page.getByRole('table'));
      await page.setViewportSize({width:390,height:844});
      assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));
      await page.setViewportSize({width:1280,height:720});
      stage='ADMIN advanced status filter';
      await page.getByLabel('Filtrer par statut').selectOption('DRAFT');
      await click('Rechercher');
      await visible(page.getByText('1 résultat(s)',{exact:false}).first());
      stage='ADMIN advanced combined filters';
      await page.getByLabel('Filtrer par statut').selectOption('PUBLISHED');
      await page.getByLabel('Filtrer par type').selectOption('AWARENESS');
      await click('Filtres avancés');
      await page.getByLabel('Ville',{exact:true}).fill('Tunis');
      await click('Rechercher');
      await visible(page.getByText('Atelier fictif 01',{exact:true}));
      await visible(page.getByText('1 résultat(s)',{exact:false}).first());
      stage='ADMIN advanced reset cards';
      await click('Réinitialiser');
      await click('Cartes');
      await visible(page.locator('article.event-card').first());
      if(process.env.EVENT_815A_SCREENSHOTS) await page.screenshot({path:process.env.EVENT_815A_SCREENSHOTS+'/event-dashboard.png',fullPage:true});
      stage='ADMIN advanced PDF';
      const pdf=page.waitForEvent('download');await click('Export PDF');assert.ok((await pdf).suggestedFilename().endsWith('.pdf'));
      stage='ADMIN advanced XLSX';
      const excel=page.waitForEvent('download');await click('Export Excel');assert.ok((await excel).suggestedFilename().endsWith('.xlsx'));
      stage='ADMIN advanced charts';
      await tab('Statistiques');
      await visible(page.getByRole('heading',{name:/Analyse de l/}));
      await visible(page.locator('app-event-chart').first());
      assert.equal(await page.locator('app-event-chart').count(),8);
      if(process.env.EVENT_815A_SCREENSHOTS) await page.screenshot({path:process.env.EVENT_815A_SCREENSHOTS+'/event-statistics.png',fullPage:true});
      stage='ADMIN advanced statistics range';
      await page.getByLabel('Période statistique',{exact:true}).selectOption('30');
      await page.waitForURL(/startDate=/);
      await tab('Événements');
      await click('Réinitialiser');
      await page.getByLabel('Taille de page').selectOption('10');
      await visible(page.locator('article.event-card').first());
      console.log('PASS',stage);
    }
    stage = 'ADMIN create and edit';
    const title = 'Collecte navigateur ' + Date.now();
    await click('Créer un événement');
    await page.getByLabel('Titre',{exact:true}).fill(title);
    await page.getByLabel('Ville',{exact:true}).fill('Tunis');
    await page.getByLabel('Lieu',{exact:true}).fill('ESPRIT');
    await page.getByLabel('Description',{exact:true}).fill('Démonstration fictive');
    let result = await response('POST','/api/events',()=>click("Enregistrer l'événement"));
    assert.equal(result.status(),201);
    const event = await result.json();
    await visible(eventCard(title));
    await visible(eventCard(title).getByText('Brouillon',{exact:true}));
    assert.match(await eventCard(title).innerText(), /\d{2}\/\d{2}\/\d{4} à \d{2}:\d{2}/);
    await eventCard(title).getByRole('button',{name:'Modifier',exact:true}).click();
    await page.getByLabel('Description',{exact:true}).fill('Démonstration modifiée');
    result = await response('PUT','/api/events/'+event.id,()=>click("Enregistrer l'événement"));
    assert.equal(result.status(),200);
    await visible(eventCard(title).getByText('Démonstration modifiée'));
    await eventCard(title).getByRole('button',{name:'Détails'}).click();
    await visible(page.getByRole('heading',{name:'Détails : '+title}));
    await click('Fermer les détails');
    console.log('PASS',stage);

    stage = 'ADMIN publish and mission';
    result = await response('PATCH','/api/events/'+event.id+'/status',()=>eventCard(title).getByRole('button',{name:'Publier'}).click());
    assert.equal(result.status(),200);
    await visible(eventCard(title).getByText('Publié', {exact:true}));
    await eventCard(title).locator('summary').click();
    await eventCard(title).getByRole('button',{name:'Créer une mission'}).click();
    const missionTitle = 'Mission navigateur '+event.id;
    await page.getByLabel('Titre de mission').fill(missionTitle);
    result = await response('POST','/api/missions',()=>click('Enregistrer la mission'));
    assert.equal(result.status(),201);
    const mission = await result.json();
    await visible(page.getByText(missionTitle,{exact:true}));
    console.log('PASS',stage);

    stage = 'Blood and Forum UI';
    await page.goto(app+'/blood-donation');
    await visible(page.getByRole('heading',{name:'Campagnes',exact:true}));
    for (let i=0;i<12 && !(await page.getByText(title,{exact:true}).count());i++) {
      await page.getByRole('button',{name:'Actualiser'}).click();
      await page.waitForTimeout(1000);
    }
    await visible(page.getByText(title,{exact:true}));
    await bloodPermissions('ADMIN',title);
    await page.getByRole('button',{name:/Analyse IA/}).click();
    await visible(page.getByText(/Analyse locale par règles métier/));
    await page.goto(app+'/forum');
    await visible(page.getByRole('heading',{name:'Forum Santé'}));
    await visible(page.getByRole('heading',{name:new RegExp(title)}));
    console.log('PASS',stage);

    stage = 'ADMIN users and forum';
    await page.goto(app+'/users');
    await visible(page.getByRole('heading',{name:'Utilisateurs & Profils'}));
    await visible(page.getByText('patient@example.invalid',{exact:true}));
    await click('Mon profil');
    await visible(page.getByText(/Profil connecté/));
    console.log('PASS',stage);
    stage = 'ADMIN medical records';
    await page.goto(app+'/medical-documents/records');
    await visible(page.getByRole('heading',{name:'Medical records',exact:true}));
    await visible(page.getByText(/Patient #\d+/).first());
    await page.locator('tr').filter({hasText:'Patient #2'}).locator('a[title="Open"]').click();
    await visible(page.getByRole('heading',{name:/Medical record #/}));
    await visible(page.getByText('Demo PATIENT',{exact:false}).first());
    await page.getByRole('button',{name:/notes/i}).click();
    await visible(page.getByText(/Demo MS5/).first());
    stage = 'ADMIN medical history and documents';
    await page.getByRole('button',{name:/Medical history/i}).click();
    await page.getByRole('button',{name:/Add antecedent/}).click();
    const condition = 'Synthetic history ' + Date.now();
    await page.locator('#h-cond').fill(condition);
    await page.locator('#h-desc').fill('Fictitious validation');
    await click('Add');
    await visible(page.getByText(condition,{exact:true}));
    await page.getByRole('button',{name:/Documents/}).click();
    await page.getByRole('button',{name:/Upload document/}).click();
    const documentName='synthetic-browser-'+Date.now()+'.txt';
    await page.locator('#d-file').setInputFiles({name:documentName,mimeType:'text/plain',buffer:Buffer.from('Synthetic validation')});
    await click('Upload');
    const uploaded = page.locator('tr').filter({hasText:documentName});
    await visible(uploaded);
    const download = page.waitForEvent('download');
    await uploaded.locator('button[title="Download"]').click();
    assert.equal((await download).suggestedFilename(),documentName);
    await page.goto(app+'/medical-documents/statistics');
    await visible(page.getByRole('heading',{name:'Statistics',exact:true}));
    await visible(page.getByText('Doctor notes',{exact:true}).first());
    console.log('PASS',stage);
    stage = 'ADMIN billing UI';
    await page.goto(app+'/billing');
    await visible(page.getByRole('heading',{name:'Facturation',exact:true}));
    await click('Nouvelle facture');
    const invoiceNumber='BROWSER-'+Date.now();
    await page.getByLabel('Numéro',{exact:true}).fill(invoiceNumber);
    await page.locator('select[name=patient]').selectOption({label:'Demo PATIENT (#2)'});
    await page.getByLabel('Montant total (TND)').fill('75');
    await click('Enregistrer la facture');
    const invoiceRow = page.locator('.row-card').filter({hasText:invoiceNumber}).filter({has:page.getByRole('button',{name:'Détails'})});
    await visible(invoiceRow);
    await invoiceRow.getByRole('button',{name:'Détails'}).click();
    await page.getByRole('button',{name:'Évaluer le risque'}).click();
    await visible(page.getByText(/Risque indicatif/));
    await page.getByLabel('Montant (TND)',{exact:true}).fill('75');
    await page.getByLabel('Référence',{exact:true}).fill('BROWSER-PAY-'+Date.now());
    page.once('dialog',d=>d.accept());
    await click('Enregistrer le paiement');
    await visible(invoiceRow.getByText('Payée',{exact:true}));
    const billingPdf=page.waitForEvent('download');
    await invoiceRow.getByRole('button',{name:'PDF',exact:true}).click();
    assert.ok((await billingPdf).suggestedFilename().endsWith('.pdf'));
    console.log('PASS',stage);
    stage = 'ADMIN reload and RDV';
    await page.goto(app+'/dashboard');
    await visible(page.getByRole('heading',{name:'Administration MediLink'}));
    await page.reload();
    await visible(page.getByRole('heading',{name:'Administration MediLink'}));
    await page.goto(app+'/appointments');
    await visible(page.getByRole('heading',{name:/Rendez-vous/i}).first());
    console.log('PASS',stage);
    await logout();
    stage = 'back after ADMIN logout';
    await page.goBack({waitUntil:'domcontentloaded'}).catch(()=>{});
    await page.waitForURL(url => url.origin===new URL(issuer).origin || url.pathname==='/signed-out',{timeout:25000});
    assert.equal(await page.locator('article.event-card').count(),0);
    console.log('PASS',stage);

    await login('DOCTOR');
    await bloodPermissions('DOCTOR',title);
    stage = 'DOCTOR forum and optional AI';
    const topic = 'Discussion fictive ' + Date.now();
    await page.goto(app+'/forum');
    await click('Nouvelle discussion');
    await page.getByLabel('Catégorie').selectOption({index:0});
    await page.getByLabel('Titre',{exact:true}).fill(topic);
    const ai = await page.evaluate(async ({gateway, token}) => {
      return (await fetch(gateway+'/api/forum/ai/status',{headers:{Authorization:'Bearer '+token}})).json();
    }, {gateway,token:currentToken});
    if (ai.engine === 'aucune') {
      await click('Proposer un brouillon IA');
      await visible(page.getByText(/Assistant non configuré/));
    }
    await page.getByLabel('Contenu').fill('Message fictif de validation');
    await click('Publier la discussion');
    await visible(page.getByRole('heading',{name:topic}));
    console.log('PASS',stage);
    await logout();

    await login('PATIENT');
    await bloodPermissions('PATIENT',title);
    stage = 'PATIENT forum';
    await page.goto(app+'/forum');
    const discussion = page.locator('article').filter({hasText:topic});
    await visible(discussion);
    assert.equal(await page.getByRole('button',{name:'Nouvelle discussion'}).count(),0);
    await discussion.getByRole('button',{name:/Réponses/}).click();
    await discussion.getByLabel('Votre réponse').fill('Réponse fictive de validation');
    await discussion.getByRole('button',{name:'Répondre'}).click();
    await visible(discussion.getByText('Réponse fictive de validation',{exact:true}));
    await discussion.getByLabel('Votre réponse').fill('c0nn4rd va');
    await discussion.getByRole('button',{name:'Répondre'}).click();
    await visible(page.locator('.warning'));
    await visible(discussion.getByText(/Signalé par la modération IA/));
    assert.equal(await page.getByRole('button',{name:/Modération IA/}).count(),0);
    await page.getByRole('button',{name:'Notifications',exact:true}).click();
    await visible(page.getByRole('heading',{name:'Notifications du forum'}));
    await page.getByRole('button',{name:'Notifications',exact:true}).click();
    await visible(page.getByRole('heading',{name:'Forum Santé'}));
    assert.equal(await page.locator('.bell-count').count(), 0);
    await page.goto(app+'/medical-documents/records');
    await page.waitForURL(app+'/forbidden');
    await page.goto(app+'/billing');
    await visible(page.locator('.row-card').filter({hasText:invoiceNumber}));
    assert.equal(await page.getByRole('button',{name:'Nouvelle facture'}).count(),0);
    assert.equal(await page.locator('.row-card').filter({hasText:/OTHER-/}).count(),0);
    await page.goto(app+'/users');
    await page.waitForURL(app+'/forbidden');
    await page.goto(app+'/events');
    await visible(eventCard(title));
    console.log('PASS',stage);
    stage = 'PATIENT read and enrollment';
    assert.equal(await page.getByRole('button',{name:'Créer un événement'}).count(),0);
    assert.equal(await page.getByRole('button',{name:'Publier'}).count(),0);
    await visible(eventCard(title));
    result = await response('POST','/api/registrations',()=>eventCard(title).getByRole('button',{name:"S'inscrire"}).click());
    assert.equal(result.status(),201);
    const reg = await result.json();
    const duplicateRegistration = await page.evaluate(async ({gateway,token,eventId,userId}) =>
      (await fetch(gateway+'/api/registrations',{method:'POST',headers:{Authorization:'Bearer '+token,'Content-Type':'application/json'},body:JSON.stringify({eventId,userId})})).status,
      {gateway,token:currentToken,eventId:event.id,userId:reg.userId});
    assert.equal(duplicateRegistration,409);
    await eventCard(title).getByRole('button',{name:'Inscription en attente'}).waitFor();
    assert.ok(await eventCard(title).getByRole('button',{name:'Inscription en attente'}).isDisabled());
    await page.reload();
    await eventCard(title).getByRole('button',{name:'Inscription en attente'}).waitFor();
    assert.ok(await eventCard(title).getByRole('button',{name:'Inscription en attente'}).isDisabled());
    await tab('Inscriptions');
    await visible(page.getByRole('heading',{name:'Mes inscriptions'}));
    await visible(page.locator('section.card').filter({has:page.getByRole('heading',{name:'Mes inscriptions'})}).getByText(title,{exact:true}));
    const ownReg = page.locator('.event-row').filter({hasText:title});
    page.once('dialog', dialog => dialog.accept());
    result = await response('PATCH','/api/registrations/'+reg.id+'/cancel',()=>ownReg.getByRole('button',{name:"Annuler l'inscription"}).click());
    assert.equal(result.status(),200);
    await tab('Événements');
    await eventCard(title).getByRole('button',{name:"S'inscrire"}).waitFor();
    result = await response('POST','/api/registrations',()=>eventCard(title).getByRole('button',{name:"S'inscrire"}).click());
    assert.equal(result.status(),201);
    assert.equal((await result.json()).id,reg.id);
    await page.goto(app+'/events/admin');
    await page.waitForURL(app+'/forbidden');
    await visible(page.getByRole('heading',{name:'403 — Accès interdit'}));
    assert.equal(await page.getByRole('button',{name:'Déconnexion',exact:true}).count(),1);
    console.log('PASS',stage);
    await logout();

    await login('VOLUNTEER');
    await bloodPermissions('VOLUNTEER',title);
    await page.goto(app+'/events');
    stage = 'VOLUNTEER application and foreign data';
    await tab('Missions');
    const missionRow = page.locator('.event-row').filter({hasText:missionTitle});
    await visible(missionRow);
    result = await response('POST','/api/applications',()=>missionRow.getByRole('button',{name:'Postuler'}).click());
    assert.equal(result.status(),201);
    const application = await result.json();
    const appId = application.id;
    const duplicateApplication = await page.evaluate(async ({gateway,token,missionId,userId}) =>
      (await fetch(gateway+'/api/applications',{method:'POST',headers:{Authorization:'Bearer '+token,'Content-Type':'application/json'},body:JSON.stringify({missionId,userId})})).status,
      {gateway,token:currentToken,missionId:mission.id,userId:application.userId});
    assert.equal(duplicateApplication,409);
    stage = 'VOLUNTEER pending and reload';
    const pending = missionRow.filter({has:page.getByRole('button',{name:'Candidature envoyée'})});
    await pending.waitFor();
    assert.ok(await pending.getByRole('button',{name:'Candidature envoyée'}).isDisabled());
    await page.reload();
    await pending.waitFor();
    assert.ok(await pending.getByRole('button',{name:'Candidature envoyée'}).isDisabled());
    stage = 'VOLUNTEER cancel and reapply';
    await tab('Candidatures');
    await visible(page.getByRole('heading',{name:'Mes candidatures'}));
    const ownApplication = page.locator('.event-row').filter({hasText:missionTitle}).filter({has:page.getByRole('button',{name:'Annuler la candidature'})});
    page.once('dialog', dialog => dialog.accept());
    result = await response('PATCH','/api/applications/'+appId+'/cancel',()=>ownApplication.getByRole('button',{name:'Annuler la candidature'}).click());
    assert.equal(result.status(),200);
    await tab('Missions');
    result = await response('POST','/api/applications',()=>missionRow.getByRole('button',{name:'Postuler'}).click());
    assert.equal(result.status(),201);
    assert.equal((await result.json()).id,appId);
    stage = 'VOLUNTEER foreign data';
    const foreignStatus = await page.evaluate(async ({ gateway, token, id }) =>
      (await fetch(gateway+'/api/registrations/'+id,{headers:{Authorization:'Bearer '+token}})).status,
      {gateway,token:currentToken,id:reg.id});
    assert.equal(foreignStatus,403);
    console.log('PASS',stage);
    await logout();

    await login('ADMIN');
    stage = 'ADMIN Forum moderation';
    await page.goto(app+'/forum');
    await visible(page.locator('.bell-count'));
    await page.getByRole('button',{name:/Modération IA/}).click();
    const flagged = page.locator('.flagged').filter({hasText:topic}).filter({hasText:'c0nn4rd va'});
    await visible(flagged);
    await flagged.getByRole('button',{name:/Valider/}).click();
    await flagged.waitFor({state:'detached'});
    await page.goto(app+'/events');
    await visible(eventCard(title));
    console.log('PASS',stage);
    stage = 'ADMIN confirm and accept';
    await tab('Inscriptions');
    result = await response('PATCH','/api/registrations/'+reg.id+'/confirm',()=>page.locator('.event-row').filter({hasText:title}).getByRole('button',{name:'Confirmer'}).click());
    assert.equal(result.status(),200);
    await tab('Candidatures');
    result = await response('PATCH','/api/applications/'+appId+'/accept',()=>page.locator('.event-row').filter({hasText:missionTitle}).getByRole('button',{name:'Accepter'}).click());
    assert.equal(result.status(),200);
    await logout();
    await login('PATIENT');
    assert.ok(await eventCard(title).getByRole('button',{name:'Déjà inscrit'}).isDisabled());
    await logout();
    await login('VOLUNTEER');
    await tab('Missions');
    await visible(missionRow);
    assert.ok(await missionRow.getByRole('button',{name:'Candidature acceptée'}).isDisabled());
    stage = 'VOLUNTEER cancel accepted and reapply';
    await tab('Candidatures');
    const acceptedRow = page.locator('.event-row').filter({hasText:missionTitle}).filter({has:page.getByRole('button',{name:'Annuler la candidature'})});
    page.once('dialog', dialog => dialog.accept());
    result = await response('PATCH','/api/applications/'+appId+'/cancel',()=>acceptedRow.getByRole('button',{name:'Annuler la candidature'}).click());
    assert.equal(result.status(),200);
    await tab('Missions');
    result = await response('POST','/api/applications',()=>missionRow.getByRole('button',{name:'Postuler'}).click());
    assert.equal(result.status(),201);
    await logout();
    await login('ADMIN');
    stage = 'ADMIN reject';
    await tab('Candidatures');
    result = await response('PATCH','/api/applications/'+appId+'/reject',()=>page.locator('.event-row').filter({hasText:missionTitle}).getByRole('button',{name:'Refuser'}).click());
    assert.equal(result.status(),200);
    await logout();
    await login('VOLUNTEER');
    await tab('Missions');
    await visible(missionRow);
    assert.ok(await missionRow.getByRole('button',{name:'Candidature refusée'}).isDisabled());
    await page.reload();
    await missionRow.getByRole('button',{name:'Candidature refusée'}).waitFor();
    assert.ok(await missionRow.getByRole('button',{name:'Candidature refusée'}).isDisabled());
    await logout();
    console.log('PASS confirmed, accepted and rejected views');

    await login('DOCTOR');
    stage = 'DOCTOR permissions';
    assert.equal(await page.getByRole('button',{name:"S'inscrire"}).count(),0);
    assert.equal(await page.getByRole('button',{name:'Postuler'}).count(),0);
    assert.equal(await page.getByRole('button',{name:'Créer un événement'}).count(),0);
    await visible(eventCard(title));
    await page.reload();
    await visible(eventCard(title));
    console.log('PASS',stage);

    stage = 'automatic refresh against real Keycloak';
    const count = refreshes;
    const lifetime = (jwtClaims().exp-jwtClaims().iat+5)*1000;
    const refreshed = page.waitForResponse(r => r.url().endsWith('/protocol/openid-connect/token') &&
      new URLSearchParams(r.request().postData() || '').get('grant_type')==='refresh_token' && r.status()===200,{timeout:20000});
    await page.clock.fastForward(lifetime);
    await refreshed;
    await click('Actualiser');
    await visible(eventCard(title));
    assert.ok(refreshes>count);
    console.log('PASS',stage);

    stage = 'revoked session and expiry';
    const sessionId = jwtClaims().sid || jwtClaims().session_state;
    assert.ok(sessionId);
    const adminResponse = await fetch('http://localhost:8180/realms/master/protocol/openid-connect/token',{
      method:'POST', body:new URLSearchParams({grant_type:'password',client_id:'admin-cli',
        username:config.KC_BOOTSTRAP_ADMIN_USERNAME,password:config.KC_BOOTSTRAP_ADMIN_PASSWORD})
    });
    assert.equal(adminResponse.status,200);
    const adminToken = (await adminResponse.json()).access_token;
    // Revoke only the browser session created by this test.
    const revoked = await fetch('http://localhost:8180/admin/realms/medilink/sessions/'+encodeURIComponent(sessionId),
      {method:'DELETE',headers:{Authorization:'Bearer '+adminToken}});
    assert.equal(revoked.status,204);
    await page.clock.fastForward(lifetime);
    await page.waitForURL('**/signed-out?expired=1',{timeout:25000});
    await visible(page.getByText('Votre session a expiré. Connectez-vous à nouveau.',{exact:true}));
    console.log('PASS',stage);
    stage = 'back after logout';
    await page.goBack({waitUntil:'domcontentloaded'}).catch(()=>{});
    await page.waitForURL(url => url.origin===new URL(issuer).origin || url.pathname==='/signed-out',{timeout:25000});
    assert.equal(await page.locator('article.event-card').count(),0);
    console.log('PASS',stage);
    assert.deepEqual(violations,[]);
    assert.deepEqual(pageErrors,[]);
    console.log('Console HTTP error count',expectedHttpErrors,'other error count',unexpectedConsoleErrors.length);
    assert.deepEqual(unexpectedConsoleErrors,[]);
    console.log('PASS token destination and JavaScript error checks');
  } finally {
    await browser.close();
  }
}
run().catch(error => {
  // Never print Playwright call logs, headers, form data or tokens.
  console.error('FAIL',stage,error.name,error.stack?.match(/keycloak-browser.cjs:\d+/)?.[0]);
  process.exitCode=1;
});
