// Real Keycloak and isolated business APIs; only the successful AI response is simulated in the browser.
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const {chromium}=require('playwright');
const config=Object.fromEntries(fs.readFileSync(path.join(__dirname,'../../docker/keycloak/.env'),'utf8').trim()
  .split(/\r?\n/).map(line=>line.split(/=(.*)/s).slice(0,2)));
const app='http://localhost:4200', gateway='http://localhost:9000';
let stage='setup';
async function run(){
  const browser=await chromium.launch({headless:true});
  const fixtureSuffix=String(Date.now());
  const page=await browser.newPage({viewport:{width:1280,height:800}});
  let token, generations=0;
  page.on('request',request=>{
    if(request.url().startsWith(gateway+'/api/')&&request.headers().authorization)token=request.headers().authorization;
    if(request.method()==='POST'&&request.url()===gateway+'/api/missions/recommendations')generations++;
  });
  const api=(url,options={})=>fetch(gateway+url,{...options,headers:{Authorization:token,'Content-Type':'application/json',...options.headers}});
  const button=name=>page.getByRole('button',{name,exact:true});
  const login=async role=>{
    await page.goto(app+'/events');
    await page.locator('#username').fill(role.toLowerCase()+'.medilink');
    await page.locator('#password').fill(config['DEMO_'+role+'_PASSWORD']);
    await page.locator('#kc-login').click();
    await page.getByRole('heading',{name:'Événements & bénévolat'}).waitFor();
    await page.locator('.user-name').filter({hasText:new RegExp(role,'i')}).waitFor();
  };
  const logout=async()=>{await button('Déconnexion').click();await page.waitForURL(app+'/signed-out');};
  try {
    stage='ADMIN access and isolated fixtures';
    await login('ADMIN');
    assert.equal(await button('Recommandations IA').count(),0);
    assert.equal((await api('/api/missions/preferences')).status,403);
    assert.equal((await api('/api/missions/recommendations',{method:'POST',body:'{"consent":true}'})).status,403);
    const availableEvents=(await (await api('/api/events/search?keyword=Atelier%20fictif&status=PUBLISHED&size=10')).json()).content;
    assert.ok(availableEvents.length>=2);
    for(const [index,event] of availableEvents.slice(0,3).entries()){
      const title=['Accueil et communication — Test IA','Logistique solidaire — Test IA','Animation et prévention — Test IA'][index]+' '+fixtureSuffix;
      const created=await api('/api/missions',{method:'POST',body:JSON.stringify({eventId:event.id,title,
        description:'Mission fictive : accueil, communication, organisation et logistique.',
        requiredVolunteers:3,startTime:event.startDate,endTime:event.endDate})});
      assert.equal(created.status,201);
    }
    await logout();
    console.log('PASS restricted ADMIN and fictitious mission fixtures');

    stage='VOLUNTEER preferences';
    await login('VOLUNTEER');await button('Recommandations IA').click();
    await page.getByRole('heading',{name:'Mes préférences de bénévolat'}).waitFor();
    assert.equal(generations,0);
    const skill=page.getByLabel('Accueil',{exact:true});
    await skill.check();
    await page.getByLabel('Solidarité',{exact:true}).check();
    await page.getByLabel('Ville souhaitée').selectOption('Tunis');
    await page.getByLabel('Expérience',{exact:true}).selectOption('Débutant');
    await button('Enregistrer mes préférences').click();
    await page.getByText('Préférences enregistrées.',{exact:true}).waitFor();
    await page.reload();await page.getByRole('heading',{name:'Mes préférences de bénévolat'}).waitFor();
    assert.ok(await skill.isChecked());assert.equal(await page.getByLabel('Ville souhaitée').inputValue(),'Tunis');
    assert.equal(generations,0);
    console.log('PASS preferences save and F5; no automatic provider request');

    stage='real disabled provider';
    const consent=page.getByLabel(/J’autorise cet envoi externe/);
    assert.ok(await button('Générer mes recommandations').isDisabled());
    if(!process.argv.includes('--simulate-only')){
      await consent.check();const disabled=page.waitForResponse(r=>r.url()===gateway+'/api/missions/recommendations'&&r.request().method()==='POST');
      await button('Générer mes recommandations').click();assert.equal((await disabled).status(),503);
      await page.getByRole('alert').filter({hasText:/désactivée/}).waitFor();
      assert.equal(await page.locator('.match-card').count(),0);
      console.log('PASS real backend reports disabled Groq; no invented results');
    } else {
      console.log('PASS no automatic Groq call; successful generation intercepted for simulation');
    }

    stage='simulated provider UI and real application';
    const list=(await (await api('/api/missions/search?size=50&available=true&period=upcoming')).json()).content;
    const ids=list.filter(m=>m.title.includes(fixtureSuffix)&&(!m.ownStatus||m.ownStatus==='CANCELLED')).slice(0,3).map(m=>m.id);
    const eligible=await(await api('/api/missions/recommendations/availability',{method:'POST',body:JSON.stringify({missionIds:ids})})).json();
    assert.ok(eligible.length>=2);
    await page.route(gateway+'/api/missions/recommendations',async route=>{
      assert.equal(route.request().method(),'POST');
      const request=route.request().postDataJSON();
      assert.deepEqual(request,{consent:true});
      await route.fulfill({status:200,contentType:'application/json',body:JSON.stringify({
        recommendations:eligible.slice(0,2).map((mission,index)=>({mission,score:90-index*5,
          reason:'Simulation de test uniquement : compétence accueil.',matchingSkills:['Accueil']}))
      })});
    });
    await consent.check();await button('Générer mes recommandations').click();
    const cards=page.locator('.match-card');await cards.first().waitFor();
    assert.equal(await cards.count(),2);
    const first=cards.filter({hasText:eligible[0].title});
    await first.getByRole('button',{name:'Détails'}).click();
    await first.getByText(eligible[0].description,{exact:true}).waitFor();
    await page.setViewportSize({width:390,height:844});
    assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));
    await page.setViewportSize({width:1280,height:800});
    const applied=page.waitForResponse(r=>r.url()===gateway+'/api/applications'&&r.request().method()==='POST');
    await first.getByRole('button',{name:'Postuler',exact:true}).click();
    assert.equal((await applied).status(),201);
    await page.getByText(/Candidature envoyée. Les missions disponibles ont été actualisées/).waitFor();
    assert.equal(await first.count(),0);assert.equal(await cards.count(),1);
    const application=(await(await api('/api/applications/search?missionId='+eligible[0].id)).json()).content;
    assert.equal(application.length,1);assert.equal(application[0].status,'PENDING');
    await page.unroute(gateway+'/api/missions/recommendations');
    await button('Missions').click();await page.getByRole('heading',{name:'Missions',exact:true}).waitFor();
    await button('Candidatures').click();await page.getByRole('heading',{name:'Mes candidatures'}).waitFor();
    await page.getByText(eligible[0].title,{exact:true}).waitFor();
    await logout();
    console.log('PASS simulated AI cards, responsive layout, real application and refresh; existing tabs');
  }finally{await browser.close();}
}
run().catch(e=>{console.error('FAIL',stage,e.name,e.stack?.match(/event-recommendations.cjs:\d+/)?.[0]);process.exitCode=1;});
