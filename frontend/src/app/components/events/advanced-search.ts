export type EventTab = 'events' | 'missions' | 'registrations' | 'applications' | 'statistics' | 'recommendations';
export interface SearchFilters {
  keyword?: string; status?: string; type?: string; city?: string; startDate?: string; endDate?: string;
  minCapacity?: number | string; maxCapacity?: number | string; available?: string; period?: string;
  eventId?: number | string; missionId?: number | string; userId?: number | string; sort?: string;
  page?: number; size?: number;
}
export interface SearchPage<T> {
  content: T[]; totalElements: number; totalPages: number; page: number; size: number; first: boolean; last: boolean;
}
export interface Kpis {
  events: number; published: number; registrations: number; availableMissions: number;
  pendingApplications: number; occupancy: number;
}
export interface EventAnalytics {
  kpis: Kpis; charts: Record<string, {label: string; value: number}[]>;
}
export const tabLabels: Record<EventTab,string> = {
  events:'Événements', missions:'Missions', registrations:'Inscriptions', applications:'Candidatures', statistics:'Statistiques', recommendations:'Recommandations IA'
};
export const defaults = (tab: EventTab): SearchFilters => ({
  page: 0, size: 10, sort: ({events:'startDate',missions:'startTime',registrations:'registeredAt',applications:'appliedAt',statistics:'startDate',recommendations:'startTime'})[tab]+',desc'
});
export function cleanFilters(filters: SearchFilters): SearchFilters {
  return Object.fromEntries(Object.entries(filters).filter(([, value]) => value !== undefined && value !== null && value !== '')) as SearchFilters;
}
