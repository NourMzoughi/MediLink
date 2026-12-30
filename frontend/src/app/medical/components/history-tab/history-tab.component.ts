import { Component, DestroyRef, OnInit, inject, input, output } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { Subject, catchError, debounceTime, distinctUntilChanged, merge, of, switchMap, tap } from 'rxjs';
import { HistoryService } from '../../services/history.service';
import { MedicalHistory, TableQuery } from '../../core/models';
import { errorMessage } from '../../core/http-utils';
import { sortIcon, toggleSort } from '../../core/table';

@Component({
  selector: 'app-history-tab',
  standalone: true,
  imports: [FormsModule, ReactiveFormsModule, DatePipe],
  templateUrl: './history-tab.component.html'
})
export class HistoryTabComponent implements OnInit {
  recordId = input.required<number>();
  changed = output<void>();

  private api = inject(HistoryService);
  private fb = inject(FormBuilder);
  private destroyRef = inject(DestroyRef);

  readonly sortIcon = sortIcon;
  readonly today = new Date().toISOString().slice(0, 10);
  query: TableQuery = { search: '', sortBy: 'diagnosedAt', direction: 'desc', page: 0, size: 50 };
  items: MedicalHistory[] = [];
  loading = false;
  error = '';
  editingId: number | null = null;
  showForm = false;

  form = this.fb.group({
    conditionName: ['', [Validators.required, Validators.maxLength(150)]],
    description: ['', Validators.maxLength(2000)],
    diagnosedAt: ['' as string | null]
  });

  private search$ = new Subject<string>();
  private reload$ = new Subject<void>();

  ngOnInit(): void {
    merge(
      this.search$.pipe(debounceTime(300), distinctUntilChanged(), tap(s => this.query.search = s.trim())),
      this.reload$
    ).pipe(
      tap(() => this.loading = true),
      switchMap(() => this.api.byRecord(this.recordId(), this.query).pipe(
        catchError(err => { this.error = errorMessage(err); return of(null); }))),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe(page => {
      this.loading = false;
      if (page) { this.items = page.content; this.error = ''; }
    });
    this.reload$.next();
  }

  onSearch(text: string): void { this.search$.next(text); }

  sort(field: string): void {
    toggleSort(this.query, field);
    this.reload$.next();
  }

  openCreate(): void {
    this.editingId = null;
    this.form.reset({ conditionName: '', description: '', diagnosedAt: '' });
    this.showForm = true;
  }

  openEdit(h: MedicalHistory): void {
    this.editingId = h.id;
    this.form.reset({ conditionName: h.conditionName, description: h.description ?? '', diagnosedAt: h.diagnosedAt ?? '' });
    this.showForm = true;
  }

  cancel(): void { this.showForm = false; this.editingId = null; }

  save(): void {
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    const v = this.form.getRawValue();
    const body = {
      conditionName: v.conditionName ?? '',
      description: v.description || null,
      diagnosedAt: v.diagnosedAt || null
    };
    const request$ = this.editingId
      ? this.api.update(this.editingId, body)
      : this.api.create(this.recordId(), body);
    request$.subscribe({
      next: () => { this.cancel(); this.reload$.next(); this.changed.emit(); },
      error: err => this.error = errorMessage(err)
    });
  }

  remove(h: MedicalHistory): void {
    if (!confirm(`Delete "${h.conditionName}" from the history?`)) return;
    this.api.delete(h.id).subscribe({
      next: () => { this.reload$.next(); this.changed.emit(); },
      error: err => this.error = errorMessage(err)
    });
  }
}
