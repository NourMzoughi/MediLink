import Keycloak from 'keycloak-js';
export const keycloak = new Keycloak({url:'http://localhost:8180',realm:'medilink',clientId:'medilink-angular'});
const gateway = 'http://localhost:9000';
export async function api(path, options = {}) {
  if (!path.startsWith('/api/')) throw new Error('Destination invalide');
  await keycloak.updateToken(30);
  return fetch(gateway + path, {
    ...options,
    headers: {...options.headers, Authorization:'Bearer '+keycloak.token}
  });
}
export async function downloadInvoice(id) {
  const response = await api('/api/invoices/'+id+'/pdf');
  if (!response.ok) throw new Error('Téléchargement refusé');
  const link = document.createElement('a');
  link.href = URL.createObjectURL(await response.blob());
  link.download = 'facture-'+id+'.pdf';
  link.click();
  URL.revokeObjectURL(link.href);
}
