import { TableQuery } from './models';

/** Click on a column header: same column toggles asc/desc, another column starts ascending. */
export function toggleSort(query: TableQuery, field: string): void {
  if (query.sortBy === field) {
    query.direction = query.direction === 'asc' ? 'desc' : 'asc';
  } else {
    query.sortBy = field;
    query.direction = 'asc';
  }
  query.page = 0;
}

export function sortIcon(query: TableQuery, field: string): string {
  if (query.sortBy !== field) return 'bi-arrow-down-up text-muted opacity-50';
  return query.direction === 'asc' ? 'bi-sort-up' : 'bi-sort-down';
}
