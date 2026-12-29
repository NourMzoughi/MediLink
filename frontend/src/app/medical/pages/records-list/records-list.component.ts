import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Subject, catchError, debounceTime, distinctUntilChanged, merge, of, switchMap, tap } from 'rxjs';
import { MedicalRecordService } from '../../services/medical-record.service';
import { MedicalRecord, Page, RECORD_STATUSES, RecordStatus, TableQuery } from '../../core/models';
import { errorMessage, saveBlob } from '../../core/http-utils';
import { sortIcon, toggleSort } from '../../core/table';

@Component({
  selector: 'app-records-list',
  standalone: true,
  imports: [FormsModule, RouterLink, DatePipe],
  templateUrl: './records-list.component.html'
})
export class RecordsListComponent implements OnInit {
  private api = inject(MedicalRecordService);
  private destroyRef = inject(DestroyRef);

  readonly statuses = RECORD_STATUSES;
  readonly sortIcon = sortIcon;

  query: TableQuery = {
    search: '', status: '', from: '', to: '',
    sortBy: 'createdAt', direction: 'desc', page: 0, size: 10
  };
  searchText = '';
  result: Page<MedicalRecord> | null = null;
  loading = false;
  exporting: 'pdf' | 'excel' | null = null;
  error = '';
  toast = '';

  private search$ = new Subject<string>();
  private reload$ = new Subject<void>();

  ngOnInit(): void {
    // Live search: every keystroke goes to search$, the request starts 300ms after the user stops typing.
    // switchMap cancels the previous request, so results always match the latest input.
    merge(
      this.search$.pipe(
        debounceTime(300),
        distinctUntilChanged(),
        tap(text => { this.query.search = text.trim(); this.query.page = 0; })
      ),
      this.reload$
    ).pipe(
      tap(() => this.loading = true),
      switchMap(() => this.api.search(this.query).pipe(
        catchError(err => { this.error = errorMessage(err); return of(null); })
      )),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe(page => {
      this.loading = false;
      if (page) { this.result = page; this.error = ''; }
    });
    this.reload$.next();
  }

  onSearch(text: string): void {
    this.search$.next(text);
  }

  /** Filters (status / dates / page size) apply immediately, no button. */
  onFilterChange(): void {
    this.query.page = 0;
    this.reload$.next();
  }

  clearFilters(): void {
    this.searchText = '';
    this.query = { ...this.query, search: '', status: '', from: '', to: '', page: 0 };
    this.search$.next('');
    this.reload$.next();
  }

  sort(field: string): void {
    toggleSort(this.query, field);
    this.reload$.next();
  }

  goTo(page: number): void {
    if (!this.result || page < 0 || page >= this.result.totalPages) return;
    this.query.page = page;
    this.reload$.next();
  }

  pages(): number[] {
    const total = this.result?.totalPages ?? 0;
    const current = this.query.page;
    const start = Math.max(0, Math.min(current - 2, total - 5));
    return Array.from({ length: Math.min(5, total) }, (_, i) => start + i);
  }

  changeStatus(record: MedicalRecord, status: RecordStatus): void {
    if (status === record.status) return;
    this.api.updateStatus(record.id, status).subscribe({
      next: updated => { Object.assign(record, updated); this.flash(`Record #${record.id} is now ${status}`); },
      error: err => this.error = errorMessage(err)
    });
  }

  remove(record: MedicalRecord): void {
    if (!confirm(`Delete record #${record.id} with all its history, documents and notes?`)) return;
    this.api.delete(record.id).subscribe({
      next: () => { this.flash(`Record #${record.id} deleted`); this.reload$.next(); },
      error: err => this.error = errorMessage(err)
    });
  }

  export(format: 'pdf' | 'excel'): void {
    this.exporting = format;
    this.api.exportList(format, this.query).subscribe({
      next: res => {
        saveBlob(res, format === 'pdf' ? 'medical-records.pdf' : 'medical-records.xlsx');
        this.exporting = null;
      },
      error: err => { this.error = errorMessage(err); this.exporting = null; }
    });
  }

  private flash(message: string): void {
    this.toast = message;
    setTimeout(() => this.toast = '', 2500);
  }
}
